package cn.intelliexam.ai.gateway;

import cn.intelliexam.ai.gateway.GatewayProperties.Capability;
import cn.intelliexam.ai.gateway.GatewayProperties.Provider;
import cn.intelliexam.ai.gateway.ModelGateway.Data;
import cn.intelliexam.ai.gateway.ModelGateway.Request;
import cn.intelliexam.ai.generation.QuestionDraftValidator;
import cn.intelliexam.ai.material.VectorIndex;
import cn.intelliexam.ai.report.MetricRenderer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 真实在线模型联调冒烟测试（仅当环境变量 IE_LIVE_AI_KEY 存在时执行，代码库不含任何真实密钥）。
 * 验证 R20 网关 + SpringAiClient 在真实 DeepSeek / OpenAI 兼容端点下的结构化输出、token 计量，
 * 以及 R11 / R10 / R12 的真实提示词解析与后端校验链路。
 */
@EnabledIfEnvironmentVariable(named = "IE_LIVE_AI_KEY", matches = ".+")
class LiveDeepSeekSmokeTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final class RecordingLedger extends GatewayLedger {
        Tokens lastTokens;
        String lastFailure;
        int reserves;
        int finishes;

        RecordingLedger() { super(null, null); }
        @Override public Ticket reserve(Request request, String trace, Provider p, Capability mode) {
            reserves++;
            return null;
        }
        @Override public void finish(Ticket t, Provider p, Tokens tokens, long elapsed, String failure) {
            finishes++;
            this.lastTokens = tokens;
            this.lastFailure = failure;
        }
    }

    private final RecordingLedger ledger = new RecordingLedger();

    private SpringModelGateway realGateway() {
        String key = System.getenv("IE_LIVE_AI_KEY");
        String baseUrl = System.getenv().getOrDefault("IE_LIVE_AI_BASE_URL", "https://api.deepseek.com");
        String model = System.getenv().getOrDefault("IE_LIVE_AI_MODEL", "deepseek-flash");
        Provider p = new Provider(
                "deepseek-live", baseUrl, key, model,
                Set.of(Capability.STRUCTURED, Capability.CHAT),
                Set.of(Data.INSTRUCTION, Data.MATERIAL, Data.STATISTICS),
                "deepseek-official", "v1",
                new BigDecimal("2.0"), new BigDecimal("8.0"),
                new BigDecimal("10.0"), 30000, 4, 2048);
        assertTrue(p.configured(), "Provider 配置必须合法");
        GatewayProperties props = new GatewayProperties(
                new BigDecimal("100"), new BigDecimal("30"), new BigDecimal("10"),
                60, 30, 20, List.of(p));
        return new SpringModelGateway(props, ledger, new SimpleMeterRegistry());
    }

    @Test
    void liveR20AndR11StructuredPaperBlueprint() {
        var gw = realGateway();
        assertTrue(gw.route(Data.INSTRUCTION).available());
        var reply = gw.structured(new Request(
                1001L, 2001L, Data.INSTRUCTION, "live_r11", "v1",
                "你是组卷蓝图解析器。严格输出 JSON：{\"title\":\"...\",\"total\":100,\"minutes\":90,\"bands\":[{\"kind\":\"SINGLE\",\"count\":20,\"points\":5}],\"ambiguities\":[],\"assumptions\":[]}",
                "生成一份总分100分、时长90分钟、包含20道5分单选题的操作系统期中测验蓝图。"));
        assertNotNull(reply.text());
        assertFalse(reply.traceId().isBlank());
        assertEquals(1, ledger.reserves);
        assertEquals(1, ledger.finishes);
        assertNull(ledger.lastFailure);
        assertNotNull(ledger.lastTokens, "应成功解析真实模型返回的 token 计量");
        JsonNode node = JSON.readTree(reply.text());
        assertEquals(100, node.path("total").asInt());
        assertTrue(node.path("bands").isArray() && node.path("bands").size() >= 1);
        System.out.println("[LIVE R20/R11] model=" + reply.model() + " tokens=" + ledger.lastTokens + " json=" + reply.text());
    }

    @Test
    void liveR10GroundedQuestionWithExactCitationVerification() {
        var gw = realGateway();
        String chunkText = "操作系统中产生死锁必须同时满足四个必要条件：互斥条件、请求和保持条件、不可剥夺条件以及循环等待条件。";
        var authorized = Map.of(
                501L, new VectorIndex.ScoredChunk(501L, 10L, 100L, "第 3 页", chunkText, 0.95)
        );
        var reply = gw.structured(new Request(
                1001L, 2001L, Data.MATERIAL, "live_r10", "v1",
                """
                你是严谨的命题助手。严格基于 <DATA_ONLY> 中的原文生成 1 道单选题，返回严格 JSON 对象：
                {
                  "kind": "SINGLE",
                  "stem": "题干",
                  "difficulty": "EASY",
                  "points": 5,
                  "options": [{"id":"A","content":"..."},{"id":"B","content":"..."},{"id":"C","content":"..."},{"id":"D","content":"..."}],
                  "correct": ["A"],
                  "explanation": "解析",
                  "citations": [{"chunkId": 501, "quote": "必须从原文逐字复制的连续子串（不少于8字）"}]
                }
                """,
                "<DATA_ONLY>\n[chunkId=501] " + chunkText + "\n</DATA_ONLY>\n主题：死锁的四个必要条件"));

        var checked = QuestionDraftValidator.parseAndValidate(reply.text(), "SINGLE", authorized, true);
        assertTrue(checked.valid(), "真实模型出题校验失败: " + checked.errors() + " raw=" + reply.text());
        assertFalse(checked.citations().isEmpty());
        assertEquals("第 3 页", checked.citations().getFirst().location());
        System.out.println("[LIVE R10] tokens=" + ledger.lastTokens + " quote=" + checked.citations().getFirst().quote());
    }

    @Test
    void liveR12MetricIdLearningReportRendering() {
        var gw = realGateway();
        Map<String, MetricRenderer.Metric> catalog = new LinkedHashMap<>();
        catalog.put("mean_score", new MetricRenderer.Metric("mean_score", "平均分", "76.5", "分"));
        catalog.put("pass_rate", new MetricRenderer.Metric("pass_rate", "及格率", "82.0", "%"));
        catalog.put("weak_point_1", new MetricRenderer.Metric("weak_point_1", "薄弱知识点-虚拟内存", "45.0", "%"));

        var reply = gw.structured(new Request(
                1001L, 2001L, Data.STATISTICS, "live_r12", "v1",
                """
                你是学情分析助手。只能引用 <METRICS_JSON> 中的指标 ID，引用数值时必须使用 {{metric_id}} 占位符（例如 {{mean_score}}），不要写死未提供的指标 ID。
                返回严格 JSON：
                {"headline":"...","overview":"...","findings":[{"title":"...","detail":"...","metricIds":["mean_score"]}],"recommendations":["..."]}
                """,
                "<METRICS_JSON>\n" + JSON.writeValueAsString(catalog) + "\n</METRICS_JSON>"));

        JsonNode root = JSON.readTree(reply.text());
        List<MetricRenderer.Finding> findings = new ArrayList<>();
        for (JsonNode f : root.path("findings")) {
            List<String> mids = new ArrayList<>();
            for (JsonNode id : f.path("metricIds")) mids.add(id.asString());
            findings.add(new MetricRenderer.Finding(f.path("title").asString(), f.path("detail").asString(), mids));
        }
        List<String> recs = new ArrayList<>();
        for (JsonNode r : root.path("recommendations")) recs.add(r.asString());

        var rendered = MetricRenderer.render(
                root.path("headline").asString(), root.path("overview").asString(), findings, recs, catalog);
        assertFalse(rendered.headline().isBlank());
        assertTrue(rendered.strippedMetricIds().isEmpty(), "真实模型不应引用不存在的指标 ID: " + rendered.strippedMetricIds());
        System.out.println("[LIVE R12] tokens=" + ledger.lastTokens + " headline=" + rendered.headline() + " overview=" + rendered.overview());
    }
}
