package cn.intelliexam.ai.paper;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.common.Db;
import cn.intelliexam.common.Problem;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.paper.Blueprint;
import cn.intelliexam.paper.Inventory;
import cn.intelliexam.paper.Quality;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.*;

/**
 * R11 自然语言组卷蓝图解析服务。
 * 仅向模型提供当前课程已授权且审核通过的库存聚合摘要，禁止模型指定题号或直接写库；
 * 解析结果经结构校验、权限白名单过滤与库存预检后，返回可编辑蓝图由教师确认再交 R04/R17 确定性引擎求解。
 */
@Service
public class NlPaperService {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> VALID_KINDS = Set.of("SINGLE", "MULTIPLE", "TRUE_FALSE", "SHORT", "FILL");
    private static final String SYSTEM_PROMPT = """
            你是智考云组卷规则解析器。根据教师的自然语言组卷需求和课程已审核题库库存摘要，生成严格 JSON 格式的组卷蓝图提案。
            规则：
            1. 只能使用库存摘要中存在的题型（SINGLE/MULTIPLE/TRUE_FALSE/SHORT/FILL）和知识点 ID（pointId），绝不能编造题号或外部知识点。
            2. 各题型 count * points 之和必须严格等于 total。
            3. 难度比例 ratios 为 [简单%, 中等%, 困难%] 三个非负整数且之和为 100；basis 为 COUNT（按题量）或 SCORE（按分值）。
            4. 所有需求中未明确说明的口径（例如百分比按题量还是按分值、“尽量避开上次试题”为软目标）必须写入 ambiguities；所有默认补全项必须写入 assumptions。
            输出 JSON 结构：
            {
              "title": "试卷标题",
              "minutes": 90,
              "total": 100,
              "basis": "COUNT",
              "ratios": [30, 50, 20],
              "bands": [{"kind":"SINGLE","count":20,"points":2,"minimum":[0,0,0]}],
              "quotas": [{"pointId": 1, "basis":"SCORE", "minimum": 20}],
              "avoidLast": false,
              "preferGenetic": false,
              "ambiguities": ["..."],
              "assumptions": ["..."]
            }
            """;

    public record ParseRequest(long courseId, String description, Boolean preferGenetic) {}
    public record Proposal(String title, int minutes, Blueprint rule, Quality.Optimization optimization,
                           List<String> ambiguities, List<String> assumptions, List<String> inventoryWarnings,
                           Inventory.Summary inventory, String model, String traceId) {}

    private final ModelGateway gateway;
    private final Inventory inventory;
    private final CourseAccess access;
    private final Db db;

    public NlPaperService(ModelGateway gateway, Inventory inventory, CourseAccess access, Db db) {
        this.gateway = gateway;
        this.inventory = inventory;
        this.access = access;
        this.db = db;
    }

    public ModelGateway.Route status() {
        Actor.require("paper.manage");
        return gateway.route(ModelGateway.Data.INSTRUCTION);
    }

    public Proposal parse(ParseRequest req) {
        Actor.require("paper.manage");
        Problem.require(req != null && req.courseId() > 0, "请先选择课程");
        Problem.require(req.description() != null && !req.description().isBlank() && req.description().length() <= 2000,
                "请输入 1 到 2000 字的组卷需求描述");
        access.teacher(req.courseId());

        Inventory.Summary stock = inventory.summary(req.courseId());
        var points = db.list("select id, name, parent_id from knowledge_point where course_id=? order by sort_no, id",
                req.courseId());
        Map<Long, String> allowedPoints = new LinkedHashMap<>();
        for (var p : points) allowedPoints.put(p.id(), p.str("name"));

        Map<String, Object> promptPayload = new LinkedHashMap<>();
        promptPayload.put("teacherRequest", req.description().trim());
        promptPayload.put("preferGenetic", Boolean.TRUE.equals(req.preferGenetic()));
        promptPayload.put("approvedQuestionCount", stock.count());
        promptPayload.put("breakdownByTypeAndDifficulty", stock.breakdown());
        promptPayload.put("averageExposure", Math.round(stock.averageExposure() * 100.0) / 100.0);
        promptPayload.put("knowledgePoints", points.stream().map(p -> Map.of(
                "pointId", p.id(),
                "name", p.str("name"),
                "stockCount", stock.tags().getOrDefault(p.id(), 0)
        )).toList());

        String input = JSON.writeValueAsString(promptPayload);
        var reply = gateway.structured(new ModelGateway.Request(
                Actor.userId(), req.courseId(), ModelGateway.Data.INSTRUCTION,
                "paper.nl_blueprint", "v1", SYSTEM_PROMPT, input));

        return sanitizeAndBuild(reply.text(), stock, allowedPoints, Boolean.TRUE.equals(req.preferGenetic()),
                reply.model(), reply.traceId());
    }

    Proposal sanitizeAndBuild(String rawJson, Inventory.Summary stock, Map<Long, String> allowedPoints,
                              boolean preferGenetic, String model, String traceId) {
        JsonNode root;
        try {
            root = JSON.readTree(rawJson);
            if (!root.isObject()) throw new ModelGateway.Unavailable("AI_INVALID_OUTPUT");
        } catch (tools.jackson.core.JacksonException e) {
            throw new ModelGateway.Unavailable("AI_INVALID_OUTPUT");
        }

        List<String> ambiguities = readStrings(root.path("ambiguities"));
        List<String> assumptions = readStrings(root.path("assumptions"));
        List<String> warnings = new ArrayList<>();

        String title = root.path("title").asString("").trim();
        if (title.isBlank()) {
            title = "AI 建议试卷";
            assumptions.add("未识别到试卷标题，已默认设为“AI 建议试卷”");
        } else if (title.length() > 120) {
            title = title.substring(0, 120);
        }

        int minutes = root.path("minutes").asInt(90);
        if (minutes < 5 || minutes > 600) {
            minutes = 90;
            assumptions.add("考试时长超出常规范围，已默认调整为 90 分钟");
        }

        String basis = root.path("basis").asString("COUNT").trim().toUpperCase(Locale.ROOT);
        if (!"COUNT".equals(basis) && !"SCORE".equals(basis)) {
            basis = "COUNT";
            ambiguities.add("难度比例口径未明确，已默认按题量（COUNT）计算");
        }

        List<Integer> ratios = new ArrayList<>();
        JsonNode ratiosNode = root.path("ratios");
        if (ratiosNode.isArray() && ratiosNode.size() == 3) {
            for (JsonNode n : ratiosNode) ratios.add(Math.max(0, n.asInt(0)));
        }
        if (ratios.size() != 3 || ratios.stream().mapToInt(i -> i).sum() != 100) {
            ratios = List.of(30, 50, 20);
            assumptions.add("难度比例缺失或总和不为 100%，已默认采用 30% / 50% / 20%");
        }

        List<Blueprint.Band> bands = new ArrayList<>();
        Set<String> seenKinds = new HashSet<>();
        BigDecimal computedTotal = BigDecimal.ZERO;
        JsonNode bandsNode = root.path("bands");
        if (bandsNode.isArray()) {
            for (JsonNode b : bandsNode) {
                String kind = b.path("kind").asString("").trim().toUpperCase(Locale.ROOT);
                int count = b.path("count").asInt(0);
                BigDecimal points = parsePositiveDecimal(b.path("points"));
                if (!VALID_KINDS.contains(kind) || !seenKinds.add(kind) || count <= 0 || count > 500 || points == null) {
                    continue;
                }
                List<Integer> min = new ArrayList<>(List.of(0, 0, 0));
                JsonNode minNode = b.path("minimum");
                if (minNode.isArray() && minNode.size() == 3) {
                    int m0 = Math.max(0, minNode.get(0).asInt(0));
                    int m1 = Math.max(0, minNode.get(1).asInt(0));
                    int m2 = Math.max(0, minNode.get(2).asInt(0));
                    if (m0 + m1 + m2 <= count) min = List.of(m0, m1, m2);
                }
                bands.add(new Blueprint.Band(kind, count, points, min));
                computedTotal = computedTotal.add(points.multiply(BigDecimal.valueOf(count)));
            }
        }
        if (bands.isEmpty()) {
            throw new ModelGateway.Unavailable("AI_INVALID_OUTPUT");
        }

        // 强制忽略模型可能尝试注入的题号/题库白名单外字段，仅接受本课程合法知识点配额
        List<Blueprint.Quota> quotas = new ArrayList<>();
        Set<Long> seenPoints = new HashSet<>();
        JsonNode quotasNode = root.path("quotas");
        if (quotasNode.isArray()) {
            for (JsonNode q : quotasNode) {
                long pid = q.path("pointId").asLong(-1);
                if (!allowedPoints.containsKey(pid)) {
                    if (pid > 0) warnings.add("已忽略不属于当前课程的知识点编号 #" + pid);
                    continue;
                }
                if (!seenPoints.add(pid)) continue;
                String qBasis = q.path("basis").asString("SCORE").trim().toUpperCase(Locale.ROOT);
                if (!"COUNT".equals(qBasis) && !"SCORE".equals(qBasis)) qBasis = "SCORE";
                BigDecimal minVal = parsePositiveDecimal(q.path("minimum"));
                if (minVal == null) continue;
                if ("COUNT".equals(qBasis)) minVal = BigDecimal.valueOf(Math.max(1, minVal.intValue()));
                quotas.add(new Blueprint.Quota(pid, qBasis, minVal));
            }
        }

        Blueprint rule = new Blueprint(computedTotal, bands, basis, ratios, quotas, List.of(), List.of(), 0, List.of());

        // 库存预检（不替代确定性求解器的多标签可行性校验）
        int totalRequested = bands.stream().mapToInt(Blueprint.Band::count).sum();
        if (stock.count() < totalRequested) {
            warnings.add("当前课程已审核库存共 " + stock.count() + " 题，少于蓝图总题量 " + totalRequested + " 题");
        }
        for (var band : bands) {
            Map<String, Integer> byLevel = stock.breakdown().getOrDefault(band.kind(), Map.of());
            int avail = byLevel.values().stream().mapToInt(Integer::intValue).sum();
            if (avail < band.count()) {
                warnings.add(Blueprint.NAMES.getOrDefault(band.kind(), band.kind()) + "库存仅 " + avail
                        + " 题，不足蓝图要求 " + band.count() + " 题");
            }
        }
        for (var q : quotas) {
            int tagStock = stock.tags().getOrDefault(q.pointId(), 0);
            if (tagStock == 0) {
                warnings.add("知识点“" + allowedPoints.get(q.pointId()) + "”暂无已审核题目");
            }
        }

        boolean avoidLast = root.path("avoidLast").asBoolean(false);
        boolean useGenetic = preferGenetic || root.path("preferGenetic").asBoolean(false) || avoidLast;
        var optimization = new Quality.Optimization(
                useGenetic ? Quality.Method.GENETIC : Quality.Method.RULE,
                List.of(),
                List.of(),
                List.of(45, 25, 15, 10, 5),
                avoidLast,
                24, 40, 8);

        return new Proposal(title, minutes, rule, optimization, ambiguities, assumptions, warnings, stock, model, traceId);
    }

    private static BigDecimal parsePositiveDecimal(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        try {
            BigDecimal v = new BigDecimal(node.asString().trim());
            if (v.signum() <= 0 || v.scale() > 2 || v.compareTo(BigDecimal.valueOf(10000)) > 0) return null;
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<String> readStrings(JsonNode node) {
        var out = new ArrayList<String>();
        if (node != null && node.isArray()) {
            for (JsonNode n : node) {
                String s = n.asString("").trim();
                if (!s.isBlank() && s.length() <= 300) out.add(s);
            }
        }
        return out;
    }
}
