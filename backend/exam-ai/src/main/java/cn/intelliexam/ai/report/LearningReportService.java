package cn.intelliexam.ai.report;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.ai.gateway.ModelGateway.Data;
import cn.intelliexam.ai.gateway.ModelGateway.Request;
import cn.intelliexam.ai.report.MetricRenderer.Finding;
import cn.intelliexam.ai.report.MetricRenderer.Metric;
import cn.intelliexam.ai.report.MetricRenderer.RenderedReport;
import cn.intelliexam.analysis.StatisticsService;
import cn.intelliexam.common.Db;
import cn.intelliexam.common.Json;
import cn.intelliexam.common.Problem;
import cn.intelliexam.common.Row;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * R12 AI 学情分析报告服务：
 * - 教师端与学生端严格分权、分缓存、分数据边界；
 * - 严禁向模型发送学生完整作答原文或敏感个人信息，仅发送脱敏汇总指标 ID 与名称（Data.STATISTICS）；
 * - 所有展示数值通过 MetricRenderer 由后端权威统计表渲染；
 * - 样本不足时显式标注，答案未公开前不泄露答案或解析；
 * - 模型不可用时抛出可控错误，前端保留既有统计图表不受影响。
 */
@Service
public class LearningReportService {
    static final String TEMPLATE_VERSION = "r12-v1";
    static final int MIN_TEACHER_SAMPLE = 5;
    static final int MIN_STUDENT_EXAMS = 1;
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final Db db;
    private final Json json;
    private final StatisticsService statistics;
    private final ModelGateway gateway;

    public LearningReportService(Db db, Json json, StatisticsService statistics, ModelGateway gateway) {
        this.db = db;
        this.json = json;
        this.statistics = statistics;
        this.gateway = gateway;
    }

    public record AiDraft(
            String headline,
            String overview,
            List<Finding> findings,
            List<String> recommendations) {}

    public Row status() {
        var route = gateway.route(Data.STATISTICS);
        return new Row()
                .with("available", route.available())
                .with("model", route.model() == null ? "" : route.model())
                .with("configDigest", route.configDigest() == null ? "" : route.configDigest());
    }

    /** 教师端单场考试 AI 学情报告。 */
    public Row teacherReport(long examId, boolean refresh) {
        Actor.require("score.analyze");
        Map<String, Object> stats = statistics.report(examId);
        long courseId = Long.parseLong(String.valueOf(stats.get("courseId")));
        long actorId = Actor.userId();

        Map<String, Metric> catalog = buildTeacherMetrics(stats);
        int participants = intOf(mapOf(stats.get("summary")).get("participants"));
        boolean insufficient = participants < MIN_TEACHER_SAMPLE;
        String statsVersion = "v" + stats.getOrDefault("resultsVersion", 0) + "-" + digest(json.write(catalog));

        return generateOrLoad("TEACHER", actorId, courseId, examId, statsVersion, insufficient, catalog,
                "教师端考试学情分析",
                String.valueOf(stats.getOrDefault("title", "考试")),
                refresh);
    }

    /** 学生端个人课程 AI 学情报告（仅基于本人已公布成绩与个人错题统计，遵守答案公开窗口）。 */
    public Row studentReport(long courseId, boolean refresh) {
        Actor.require("ai.study");
        long actorId = Actor.userId();
        boolean enrolled = db.find("""
                select 1 from course_class b join class_member m on b.class_id=m.class_id
                where b.course_id=? and m.user_id=? limit 1
                """, courseId, actorId).isPresent();
        if (!enrolled) {
            throw Problem.denied();
        }
        String courseName = db.find("select name from course where id=?", courseId)
                .map(r -> r.str("name")).orElse("课程");

        List<Row> scores = db.list("""
                select e.id as exam_id, e.title, e.full_score, e.pass_score, e.results_version,
                       e.answers_at, f.total
                from final_score f
                join exam e on e.id=f.exam_id
                where e.course_id=? and f.user_id=? and e.results_at is not null
                order by e.ends_at desc, e.id desc
                """, courseId, actorId);

        List<Row> wrongSummary = db.list("""
                select count(*) as total_wrong,
                       coalesce(sum(case when mastered=1 then 1 else 0 end), 0) as mastered_wrong
                from wrong_question
                where course_id=? and user_id=?
                """, courseId, actorId);

        List<Row> weakPoints = db.list("""
                select k.point_id, k.point_path, count(*) as wrong_count
                from wrong_question w
                join question_knowledge k on k.question_version_id=w.question_version_id
                where w.course_id=? and w.user_id=? and w.mastered=0
                group by k.point_id, k.point_path
                order by wrong_count desc, k.point_id asc
                limit 5
                """, courseId, actorId);

        Map<String, Metric> catalog = buildStudentMetrics(scores, wrongSummary, weakPoints);
        boolean insufficient = scores.size() < MIN_STUDENT_EXAMS;
        String statsVersion = "s" + scores.size() + "-" + digest(json.write(catalog));

        return generateOrLoad("STUDENT", actorId, courseId, 0L, statsVersion, insufficient, catalog,
                "学生端个人学习诊断（严格不涉及答案原文，仅提供知识点巩固建议）",
                courseName,
                refresh);
    }

    private Row generateOrLoad(
            String scope,
            long actorId,
            long courseId,
            long examId,
            String statsVersion,
            boolean insufficient,
            Map<String, Metric> catalog,
            String roleHint,
            String subjectTitle,
            boolean refresh) {
        var route = gateway.route(Data.STATISTICS);
        if (!route.available()) {
            throw Problem.unavailable("AI 学情报告服务暂未配置可用模型，请先参考上方统计图表");
        }

        if (!refresh) {
            var cached = db.find("""
                    select metrics_json, payload_json, insufficient_sample, trace_id, created_at
                    from ai_report
                    where scope=? and actor_id=? and course_id=? and exam_id=?
                      and stats_version=? and model=? and template_version=? and config_digest=?
                    """, scope, actorId, courseId, examId, statsVersion, route.model(), TEMPLATE_VERSION, route.configDigest());
            if (cached.isPresent()) {
                Row r = cached.get();
                return new Row()
                        .with("cached", true)
                        .with("scope", scope)
                        .with("insufficientSample", r.num("insufficientSample") == 1)
                        .with("model", route.model())
                        .with("templateVersion", TEMPLATE_VERSION)
                        .with("traceId", r.str("traceId"))
                        .with("createdAt", r.time("createdAt"))
                        .with("metrics", json.object(r.str("metricsJson")))
                        .with("report", json.object(r.str("payloadJson")));
            }
        }

        String system = """
                你是智考云（IntelliExam）的教研与学情分析助手。当前任务：%s。
                【严格约束】：
                1. 你只能基于下方 <METRICS_JSON> 中的指标 ID 进行分析，严禁自行编造或推算未给出的数字。
                2. 引用任何具体数值时，必须使用双大括号占位符 {{metric_id}}（例如“平均分为 {{mean_score}}”），后端会自动填入权威数值。
                3. 每个 finding 的 metricIds 只能填写 <METRICS_JSON> 中存在的 key。
                4. 若 insufficientSample 为 true，必须在 overview 中明确提示“当前样本量不足，结论仅供参考”。
                5. 只返回严格 JSON 对象，包含字段：headline(string), overview(string), findings([{title, detail, metricIds}]), recommendations([string])。
                """.formatted(roleHint);

        String user = """
                分析对象：%s
                insufficientSample：%s
                <METRICS_JSON>
                %s
                </METRICS_JSON>
                """.formatted(subjectTitle, insufficient, json.write(catalog));

        var reply = gateway.structured(new Request(
                actorId, courseId, Data.STATISTICS, "learning_report_" + scope.toLowerCase(),
                TEMPLATE_VERSION, system, user));

        AiDraft draft = parseDraft(reply.text());
        RenderedReport rendered = MetricRenderer.render(
                draft == null ? subjectTitle + "学情分析" : draft.headline(),
                draft == null ? "" : draft.overview(),
                draft == null ? List.of() : draft.findings(),
                draft == null ? List.of() : draft.recommendations(),
                catalog);

        String metricsJson = json.write(catalog);
        String payloadJson = json.write(rendered);
        String traceId = reply.traceId();

        db.update("""
                insert into ai_report
                  (scope, actor_id, course_id, exam_id, stats_version, model, template_version, config_digest,
                   insufficient_sample, metrics_json, payload_json, trace_id)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                on duplicate key update
                  insufficient_sample=values(insufficient_sample),
                  metrics_json=values(metrics_json),
                  payload_json=values(payload_json),
                  trace_id=values(trace_id),
                  created_at=utc_timestamp(3)
                """, scope, actorId, courseId, examId, statsVersion, route.model(),
                TEMPLATE_VERSION, route.configDigest(), insufficient ? 1 : 0, metricsJson, payloadJson, traceId);

        return new Row()
                .with("cached", false)
                .with("scope", scope)
                .with("insufficientSample", insufficient)
                .with("model", reply.model())
                .with("templateVersion", TEMPLATE_VERSION)
                .with("traceId", traceId)
                .with("metrics", catalog)
                .with("report", rendered);
    }

    private static AiDraft parseDraft(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String cleaned = raw.trim();
        if (cleaned.startsWith("```")) {
            int nl = cleaned.indexOf('\n');
            if (nl > 0) cleaned = cleaned.substring(nl + 1);
            if (cleaned.endsWith("```")) cleaned = cleaned.substring(0, cleaned.length() - 3);
            cleaned = cleaned.trim();
        }
        try {
            return MAPPER.readValue(cleaned, AiDraft.class);
        } catch (Exception e) {
            throw Problem.unavailable("AI 学情报告输出格式异常，请稍后重试");
        }
    }

    static Map<String, Metric> buildTeacherMetrics(Map<String, Object> stats) {
        Map<String, Metric> map = new LinkedHashMap<>();
        Map<String, Object> summary = mapOf(stats.get("summary"));
        put(map, "full_score", "试卷满分", str(stats.get("fullScore")), "分");
        put(map, "pass_score", "及格线", str(stats.get("passScore")), "分");
        put(map, "eligible_count", "应考人数", str(summary.get("eligible")), "人");
        put(map, "participants_count", "有效参考人数", str(summary.get("participants")), "人");
        put(map, "absent_count", "缺考人数", str(summary.get("absent")), "人");
        put(map, "mean_score", "平均分", str(summary.get("mean")), "分");
        put(map, "median_score", "中位数", str(summary.get("median")), "分");
        put(map, "std_dev", "标准差", str(summary.get("standardDeviation")), "");
        put(map, "pass_rate", "及格率", pctStr(summary.get("passRate")), "%");
        put(map, "excellent_rate", "优秀率", pctStr(summary.get("excellentRate")), "%");
        put(map, "max_score", "最高分", str(summary.get("maximum")), "分");
        put(map, "min_score", "最低分", str(summary.get("minimum")), "分");

        List<Map<String, Object>> knowledge = listOfMaps(stats.get("knowledge"));
        knowledge.sort(Comparator.comparingDouble(m -> dbl(m.get("rate"))));
        int idx = 1;
        for (var k : knowledge) {
            if (idx > 5) break;
            put(map, "weak_point_" + idx, "薄弱知识点-" + str(k.get("label")), pctStr(k.get("rate")), "%");
            idx++;
        }
        List<Map<String, Object>> kinds = listOfMaps(stats.get("kinds"));
        for (var k : kinds) {
            String id = str(k.get("id")).toLowerCase();
            if (!id.isBlank()) {
                put(map, "kind_rate_" + id, "题型得分率-" + id, pctStr(k.get("rate")), "%");
            }
        }
        return map;
    }

    static Map<String, Metric> buildStudentMetrics(List<Row> scores, List<Row> wrongSummary, List<Row> weakPoints) {
        Map<String, Metric> map = new LinkedHashMap<>();
        put(map, "published_exam_count", "已公布成绩考试数", String.valueOf(scores.size()), "场");
        if (!scores.isEmpty()) {
            BigDecimal sumRate = BigDecimal.ZERO;
            int passed = 0;
            BigDecimal bestRate = BigDecimal.ZERO;
            BigDecimal latestRate = BigDecimal.ZERO;
            for (int i = 0; i < scores.size(); i++) {
                Row s = scores.get(i);
                BigDecimal total = s.decimal("total");
                BigDecimal full = s.decimal("fullScore");
                BigDecimal pass = s.decimal("passScore");
                BigDecimal rate = full.signum() > 0
                        ? total.multiply(BigDecimal.valueOf(100)).divide(full, 1, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO;
                sumRate = sumRate.add(rate);
                if (total.compareTo(pass) >= 0) passed++;
                if (rate.compareTo(bestRate) > 0) bestRate = rate;
                if (i == 0) latestRate = rate;
            }
            BigDecimal avgRate = sumRate.divide(BigDecimal.valueOf(scores.size()), 1, RoundingMode.HALF_UP);
            put(map, "student_avg_rate", "个人平均得分率", avgRate.toPlainString(), "%");
            put(map, "student_latest_rate", "最近一场得分率", latestRate.toPlainString(), "%");
            put(map, "student_best_rate", "最高单场得分率", bestRate.toPlainString(), "%");
            put(map, "student_passed_count", "及格场次", String.valueOf(passed), "场");
        }
        if (!wrongSummary.isEmpty()) {
            Row w = wrongSummary.get(0);
            put(map, "wrong_total", "累计错题数", str(w.get("totalWrong")), "道");
            put(map, "wrong_mastered", "已掌握错题数", str(w.get("masteredWrong")), "道");
        }
        int idx = 1;
        for (Row wp : weakPoints) {
            put(map, "student_weak_point_" + idx, "高频错题知识点-" + wp.str("pointPath"), str(wp.get("wrongCount")), "道");
            idx++;
        }
        return map;
    }

    private static void put(Map<String, Metric> map, String id, String label, String value, String unit) {
        if (value == null || value.isBlank() || "null".equals(value)) return;
        map.put(id, new Metric(id, label, value, unit));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapOf(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> listOfMaps(Object o) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (o instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
            }
        }
        return out;
    }

    private static int intOf(Object o) {
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return 0; }
    }

    private static double dbl(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0.0; }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static String pctStr(Object o) {
        if (o == null) return "";
        double v = dbl(o);
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String digest(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", hash[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
