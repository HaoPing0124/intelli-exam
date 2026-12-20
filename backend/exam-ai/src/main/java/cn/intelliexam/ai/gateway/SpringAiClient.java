package cn.intelliexam.ai.gateway;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.openai.*;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import static cn.intelliexam.ai.gateway.GatewayProperties.*;
import static cn.intelliexam.ai.gateway.ModelGateway.*;

final class SpringAiClient {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    // 除禁用 SDK 重试外，还要阻止底层 HTTP 客户端透明重发请求体。
    private static final OpenAiHttpClientBuilderCustomizer HTTP = builder -> builder.interceptor(chain -> {
        var request = chain.request();
        var original = request.body();
        if (original == null) throw new IOException("missing body");
        var body = new RequestBody() {
            @Override public MediaType contentType() { return original.contentType(); }
            @Override public long contentLength() throws IOException { return original.contentLength(); }
            @Override public boolean isOneShot() { return true; }
            @Override public void writeTo(BufferedSink sink) throws IOException { original.writeTo(sink); }
        };
        return chain.proceed(request.newBuilder().method(request.method(), body).build());
    });

    private final OpenAiChatModel chat;
    private final OpenAiEmbeddingModel embedding;
    private final Duration timeout;

    // DeepSeek 的新版模型默认会使用推理预算。结构化提案只需要最终 JSON，且受输出限额约束。
    static boolean deepSeekJson(String baseUrl, String model, Capability capability) {
        return capability == Capability.STRUCTURED
                && "api.deepseek.com".equalsIgnoreCase(URI.create(baseUrl).getHost())
                && ("deepseek-flash".equals(model) || "deepseek-v4-flash".equals(model) || "deepseek-v4-pro".equals(model));
    }

    SpringAiClient(Provider p, Capability capability) {
        timeout = Duration.ofMillis(p.timeoutMs());
        String key = p.apiKey() == null || p.apiKey().isBlank() ? "local" : p.apiKey();
        if (capability == Capability.EMBED) {
            chat = null;
            embedding = OpenAiEmbeddingModel.builder().httpClientBuilderCustomizer(HTTP)
                    .options(OpenAiEmbeddingOptions.builder().baseUrl(p.baseUrl()).apiKey(key).model(p.model())
                            .encodingFormat(OpenAiEmbeddingOptions.EncodingFormat.FLOAT)
                            .timeout(timeout).maxRetries(0).build()).build();
        } else {
            embedding = null;
            var options = OpenAiChatOptions.builder().baseUrl(p.baseUrl()).apiKey(key)
                    .model(p.model()).timeout(timeout).maxRetries(0).maxTokens(p.maxTokens());
            if (deepSeekJson(p.baseUrl(), p.model(), capability))
                options.extraBody(Map.of("thinking", Map.of("type", "disabled")));
            if (capability == Capability.CHAT) options.streamUsage(true);
            else options.responseFormat(OpenAiChatModel.ResponseFormat.builder()
                    .type(OpenAiChatModel.ResponseFormat.Type.JSON_OBJECT).build());
            chat = OpenAiChatModel.builder().httpClientBuilderCustomizer(HTTP).options(options.build()).build();
        }
    }

    static final class Output {
        final StringBuilder content = new StringBuilder();
        GatewayLedger.Tokens tokens;
        double[] vector;
        boolean finished;
        boolean received;

        void usage(Usage usage, boolean embedding) {
            if (usage == null || usage instanceof EmptyUsage) return;
            Integer in = usage.getPromptTokens();
            Integer out = embedding ? Integer.valueOf(0) : usage.getCompletionTokens();
            if (in != null && in > 0 && out != null && out >= 0 && (embedding || out > 0)
                    && usage.getTotalTokens() != null && usage.getTotalTokens() == (long) in + out) {
                tokens = new GatewayLedger.Tokens(in, out);
            }
        }

        void accept(ChatResponse response, Consumer<String> draft) {
            received = true;
            usage(response.getMetadata().getUsage(), false);
            if (response.getResults().isEmpty()) return;
            if (response.getResults().size() != 1) throw new Unavailable("AI_INVALID_OUTPUT");
            var result = response.getResult();
            String finish = result.getMetadata().getFinishReason();
            if (finish != null && !finish.isBlank()) {
                if (!"stop".equalsIgnoreCase(finish)) throw new Unavailable("AI_INCOMPLETE");
                finished = true;
            }
            if (result.getOutput().hasToolCalls()) throw new Unavailable("AI_INVALID_OUTPUT");
            String text = result.getOutput().getText();
            if (text == null || text.isEmpty()) return;
            if (content.length() + text.length() > 524288) throw new Unavailable("AI_OVERSIZE");
            content.append(text);
            if (draft != null) {
                try {
                    draft.accept(text);
                } catch (RuntimeException e) {
                    throw new Unavailable("AI_CANCELLED");
                }
            }
        }
    }

    void call(Request r, Capability capability, Consumer<String> draft, Output output) {
        if (capability == Capability.EMBED) {
            var response = embedding.call(new EmbeddingRequest(List.of(r.input()), null));
            output.received = true;
            output.usage(response.getMetadata().getUsage(), true);
            if (response.getResults().size() != 1) throw new Unavailable("AI_INVALID_VECTOR");
            float[] values = response.getResult().getOutput();
            if (values.length == 0 || values.length > 32768) throw new Unavailable("AI_INVALID_VECTOR");
            double[] vector = new double[values.length];
            boolean nonzero = false;
            for (int i = 0; i < values.length; i++) {
                if (!Float.isFinite(values[i])) throw new Unavailable("AI_INVALID_VECTOR");
                nonzero |= values[i] != 0;
                vector[i] = values[i];
            }
            if (!nonzero) throw new Unavailable("AI_INVALID_VECTOR");
            output.vector = vector;
            return;
        }
        String system = r.system() + (capability == Capability.STRUCTURED ? "\n仅输出一个 JSON 对象。" : "");
        var prompt = new Prompt(new SystemMessage(system), new UserMessage(r.input()));
        if (capability == Capability.CHAT) {
            chat.stream(prompt).doOnNext(response -> output.accept(response, draft)).blockLast(timeout);
        } else {
            output.accept(chat.call(prompt), null);
        }
        if (!output.finished || output.content.toString().isBlank()) throw new Unavailable("AI_INCOMPLETE");
        if (capability == Capability.STRUCTURED) {
            try {
                if (!JSON.readTree(output.content.toString()).isObject()) throw new Unavailable("AI_INVALID_OUTPUT");
            } catch (tools.jackson.core.JacksonException e) {
                throw new Unavailable("AI_INVALID_OUTPUT");
            }
        }
    }
}
