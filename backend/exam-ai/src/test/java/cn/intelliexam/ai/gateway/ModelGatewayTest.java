package cn.intelliexam.ai.gateway;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.*;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.intelliexam.ai.gateway.GatewayProperties.*;
import static cn.intelliexam.ai.gateway.ModelGateway.*;
import static org.assertj.core.api.Assertions.*;

class ModelGatewayTest {
    private static final Request REQUEST = new Request(3, null, Data.INSTRUCTION, "paper.nl", "v1",
            "请返回 JSON", "创建一份 100 分试卷");
    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer server;
    private HttpServer backupServer;
    private SpringModelGateway gateway;
    private volatile String body;
    private volatile String path;
    private volatile long delayMs;
    private volatile String response = """
            {"id":"chatcmpl-1","object":"chat.completion","created":1700000000,"model":"demo",
             "choices":[{"index":0,"message":{"role":"assistant","content":"{}"},"finish_reason":"stop"}],
             "usage":{"prompt_tokens":11,"completion_tokens":2,"total_tokens":13}}
            """;
    private volatile int status = 200;

    private static class Ledger extends GatewayLedger {
        Tokens tokens;
        String failure;
        int reserveCount;
        int finishCount;

        Ledger() { super(null, null); }
        @Override public Ticket reserve(Request request, String trace, Provider p, Capability mode) {
            reserveCount++;
            return null;
        }
        @Override public void finish(Ticket t, Provider p, Tokens tokens, long elapsed, String failure) {
            finishCount++;
            this.tokens = tokens;
            this.failure = failure;
        }
    }

    private final Ledger ledger = new Ledger();

    @BeforeEach void start() throws Exception {
        delayMs = 0;
        status = 200;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            path = exchange.getRequestURI().getPath();
            if (delayMs > 0) {
                try { Thread.sleep(delayMs); } catch (InterruptedException ignored) {}
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", response.startsWith("data:") ?
                    "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        // Spring AI 客户端首次加载也计入预算。非超时用例避免在低配 CI 中先触发超时。
        configure(10000);
    }

    private void configure(int timeoutMs) {
        if (gateway != null) gateway.shutdown();
        Provider provider = new Provider("test", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                null, "demo", EnumSet.allOf(Capability.class), Set.of(Data.INSTRUCTION), "cn-standard",
                "v1", BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, timeoutMs, 1, 256);
        gateway = new SpringModelGateway(new GatewayProperties(BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.ONE, 60, 20, 10, List.of(provider)), ledger, new SimpleMeterRegistry());
    }

    @AfterEach void stop() {
        if (server != null) server.stop(0);
        if (backupServer != null) backupServer.stop(0);
        if (gateway != null) gateway.shutdown();
    }

    @Test void structuredAndUsage() {
        assertThat(gateway.structured(REQUEST).text()).isEqualTo("{}");
        assertThat(path).isEqualTo("/v1/chat/completions");
        assertThat(JsonMapper.builder().build().readTree(body).at("/response_format/type").asString())
                .isEqualTo("json_object");
        assertThat(ledger.tokens).isEqualTo(new GatewayLedger.Tokens(11, 2));
        assertThat(gateway.providerStatuses()).hasSize(1);
        assertThat(gateway.providerStatuses().getFirst().circuitState()).isEqualTo("CLOSED");
    }

    @Test void rejectsUnauthorizedDataLocally() {
        assertThat(gateway.route(Data.ANONYMOUS_ANSWER).available()).isFalse();
        assertThat(gateway.embedRoute(Data.ANONYMOUS_ANSWER).available()).isFalse();
        assertThatThrownBy(() -> gateway.structured(new Request(3, 1L, Data.ANONYMOUS_ANSWER, "grade", "v1",
                "system", "private"))).isInstanceOf(Unavailable.class).hasMessage("AI_NOT_CONFIGURED");
        assertThat(calls.get()).isZero();
    }

    @Test void zeroKeyDegradesCleanlyWithoutStartupFailure() {
        var empty = new SpringModelGateway(new GatewayProperties(BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.ONE, 60, 20, 10, List.of()), ledger, new SimpleMeterRegistry());
        try {
            assertThat(empty.route(Data.INSTRUCTION).available()).isFalse();
            assertThat(empty.providerStatuses()).isEmpty();
            assertThatThrownBy(() -> empty.structured(REQUEST))
                    .isInstanceOf(Unavailable.class).hasMessage("AI_NOT_CONFIGURED");
        } finally {
            empty.shutdown();
        }
    }

    @Test void onlyOfficialDeepSeekStructuredRequestsUseProviderSpecificOptions() {
        String endpoint = "https://api.deepseek.com/v1";
        assertThat(SpringAiClient.deepSeekJson(endpoint, "deepseek-flash", Capability.STRUCTURED)).isTrue();
        assertThat(SpringAiClient.deepSeekJson(endpoint, "deepseek-v4-pro", Capability.CHAT)).isFalse();
        assertThat(SpringAiClient.deepSeekJson(endpoint, "custom", Capability.STRUCTURED)).isFalse();
        assertThat(SpringAiClient.deepSeekJson("https://example.org/", "deepseek-flash", Capability.STRUCTURED)).isFalse();
    }

    @Test void noRetryOrProviderTextOnAuthFailure() {
        status = 401;
        response = "{\"error\":{\"message\":\"sensitive-key-info\"}}";
        assertThatThrownBy(() -> gateway.structured(REQUEST)).isInstanceOf(Unavailable.class).hasMessage("AI_AUTH");
        assertThat(calls.get()).isOne();
        assertThat(ledger.tokens).isNull();
    }

    @Test void rejectsMalformedJsonOutputWithoutRetry() {
        response = """
                {"id":"chatcmpl-2","object":"chat.completion","created":1700000000,"model":"demo",
                 "choices":[{"index":0,"message":{"role":"assistant","content":"not-json-at-all"},"finish_reason":"stop"}],
                 "usage":{"prompt_tokens":10,"completion_tokens":4,"total_tokens":14}}
                """;
        assertThatThrownBy(() -> gateway.structured(REQUEST))
                .isInstanceOf(Unavailable.class).hasMessage("AI_INVALID_OUTPUT");
        assertThat(calls.get()).isOne();
        assertThat(ledger.tokens).isEqualTo(new GatewayLedger.Tokens(10, 4));
    }

    @Test void timeoutOpensCircuitAfterThreeFailures() {
        configure(1500);
        delayMs = 2000;
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> gateway.structured(REQUEST))
                    .isInstanceOf(Unavailable.class).hasMessage("AI_TIMEOUT");
        }
        assertThat(gateway.providerStatuses().getFirst().circuitState()).isEqualTo("OPEN");
        int before = calls.get();
        assertThatThrownBy(() -> gateway.structured(REQUEST))
                .isInstanceOf(Unavailable.class).hasMessage("AI_CIRCUIT_OPEN");
        assertThat(calls.get()).isEqualTo(before);
    }

    @Test void policyEquivalentFailoverOn503() throws Exception {
        backupServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger backupCalls = new AtomicInteger();
        backupServer.createContext("/", exchange -> {
            backupCalls.incrementAndGet();
            byte[] bytes = """
                    {"id":"chatcmpl-b","object":"chat.completion","created":1700000000,"model":"backup",
                     "choices":[{"index":0,"message":{"role":"assistant","content":"{\\"ok\\":true}"},"finish_reason":"stop"}],
                     "usage":{"prompt_tokens":8,"completion_tokens":3,"total_tokens":11}}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        backupServer.start();
        status = 503;
        response = "{\"error\":{\"message\":\"overloaded\"}}";

        Provider p1 = new Provider("p1", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                null, "primary", EnumSet.of(Capability.STRUCTURED), Set.of(Data.INSTRUCTION), "cn-standard",
                "v1", BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, 10000, 1, 256);
        Provider p2 = new Provider("p2", "http://127.0.0.1:" + backupServer.getAddress().getPort() + "/v1",
                null, "backup", EnumSet.of(Capability.STRUCTURED), Set.of(Data.INSTRUCTION), "cn-standard",
                "v1", BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, 10000, 1, 256);
        var multi = new SpringModelGateway(new GatewayProperties(BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.ONE, 60, 20, 10, List.of(p1, p2)), ledger, new SimpleMeterRegistry());
        try {
            var reply = multi.structured(REQUEST);
            assertThat(reply.text()).isEqualTo("{\"ok\":true}");
            assertThat(reply.model()).isEqualTo("backup");
            assertThat(backupCalls.get()).isOne();
        } finally {
            multi.shutdown();
        }
    }

    @Test void embedding() {
        response = """
                {"object":"list","model":"demo","data":[{"object":"embedding","index":0,"embedding":[0.25,0.5]}],
                 "usage":{"prompt_tokens":5,"total_tokens":5}}
                """;
        var vec = gateway.embed(REQUEST);
        assertThat(vec.values()).containsExactly(0.25, 0.5);
        assertThat(vec.model()).startsWith("demo@");
        assertThat(gateway.embedRoute(Data.INSTRUCTION).available()).isTrue();
        assertThat(path).isEqualTo("/v1/embeddings");
        assertThat(ledger.tokens).isEqualTo(new GatewayLedger.Tokens(5, 0));
    }

    @Test void stream() {
        response = """
                data: {"id":"c1","object":"chat.completion.chunk","created":1700000000,"model":"demo","choices":[{"index":0,"delta":{"role":"assistant","content":"draft"},"finish_reason":null}]}

                data: {"id":"c1","object":"chat.completion.chunk","created":1700000000,"model":"demo","choices":[{"index":0,"delta":{},"finish_reason":"stop"}]}

                data: {"id":"c1","object":"chat.completion.chunk","created":1700000000,"model":"demo","choices":[],"usage":{"prompt_tokens":11,"completion_tokens":2,"total_tokens":13}}

                data: [DONE]

                """;
        var draft = new StringBuilder();
        assertThat(gateway.chat(REQUEST, draft::append).text()).isEqualTo("draft");
        assertThat(draft.toString()).isEqualTo("draft");
        assertThat(ledger.tokens).isEqualTo(new GatewayLedger.Tokens(11, 2));
    }

    @Test void circuitBreakerTransitions() {
        var c = new Circuit();
        long t0 = 1_000_000_000L;
        assertThat(c.state(t0)).isEqualTo("CLOSED");
        for (int i = 0; i < 3; i++) {
            assertThat(c.acquire(t0)).isTrue();
            c.complete(t0, true);
        }
        assertThat(c.state(t0 + 1)).isEqualTo("OPEN");
        assertThat(c.acquire(t0 + 1)).isFalse();
        long after = t0 + TimeUnit.SECONDS.toNanos(31);
        assertThat(c.state(after)).isEqualTo("HALF_OPEN");
        assertThat(c.acquire(after)).isTrue();
        assertThat(c.acquire(after)).isFalse(); // single probe only
        c.complete(after, false);
        assertThat(c.state(after)).isEqualTo("CLOSED");
    }

    @Test void aiErrorsMapsStatusCodesSafely() {
        var handler = new AiErrors();
        assertThat(handler.handle(new Unavailable("AI_NOT_CONFIGURED")).getStatusCode().value()).isEqualTo(503);
        assertThat(handler.handle(new Unavailable("AI_RATE_LIMIT")).getStatusCode().value()).isEqualTo(429);
        assertThat(handler.handle(new Unavailable("AI_BUDGET")).getStatusCode().value()).isEqualTo(429);
        assertThat(handler.handle(new Unavailable("AI_INVALID_REQUEST")).getStatusCode().value()).isEqualTo(400);
    }
}
