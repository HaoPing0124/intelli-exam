package cn.intelliexam.ai.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import java.io.IOException;
import java.util.Map;

import static cn.intelliexam.ai.gateway.ModelGateway.Data.*;
import static org.assertj.core.api.Assertions.assertThat;

/** 直接绑定交付的 YAML，隔离运行机器的环境变量。这里不构造 HTTP 客户端。 */
class DeepSeekConfigTest {
    private GatewayProperties.Provider bind(String file, Map<String, Object> values) throws IOException {
        var env = new StandardEnvironment();
        var sources = env.getPropertySources();
        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        sources.addFirst(new MapPropertySource("test", values));
        new YamlPropertySourceLoader().load(file, new FileSystemResource("../../deploy/" + file))
                .forEach(sources::addLast);
        var properties = Binder.get(env).bind("ie.ai", GatewayProperties.class).get();
        assertThat(properties.providers()).hasSize(1);
        return properties.providers().getFirst();
    }

    @Test void deploymentRequiresExplicitAnswerPermission() throws IOException {
        String file = "ai-provider.example.yml";
        assertThat(bind(file, Map.of()).configured()).isFalse();
        var ordinary = bind(file, Map.of("AI_API_KEY", "unit-test"));
        assertThat(ordinary.configured()).isTrue();
        assertThat(ordinary.baseUrl()).isEqualTo("https://api.deepseek.com");
        assertThat(ordinary.model()).isEqualTo("deepseek-flash");
        assertThat(ordinary.allowed()).containsExactlyInAnyOrder(INSTRUCTION, MATERIAL, STATISTICS);
        var optIn = bind(file, Map.of("AI_API_KEY", "unit-test",
                "AI_ALLOWED_DATA", "INSTRUCTION,ANONYMOUS_ANSWER"));
        assertThat(optIn.allowed()).containsExactlyInAnyOrder(INSTRUCTION, ANONYMOUS_ANSWER);
        assertThat(optIn.fingerprint()).isNotEqualTo(ordinary.fingerprint());
    }

    @Test void syntheticProfileCannotUseRegularKeyOrChangeEndpoint() throws IOException {
        String file = "deepseek-smoke.yml";
        assertThat(bind(file, Map.of("AI_API_KEY", "unit-test")).configured()).isFalse();
        var test = bind(file, Map.of("IE_SMOKE_DEEPSEEK_KEY", "unit-test",
                "AI_BASE_URL", "http://localhost:1234", "AI_ALLOWED_DATA", "MATERIAL"));
        assertThat(test.configured()).isTrue();
        assertThat(test.baseUrl()).isEqualTo("https://api.deepseek.com");
        assertThat(test.dailyBudget()).isEqualByComparingTo("1");
        assertThat(test.allowed()).containsExactlyInAnyOrder(INSTRUCTION, ANONYMOUS_ANSWER);
    }
}
