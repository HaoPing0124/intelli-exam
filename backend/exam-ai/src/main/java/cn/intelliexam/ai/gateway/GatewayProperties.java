package cn.intelliexam.ai.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@ConfigurationProperties(prefix = "ie.ai")
public record GatewayProperties(
        @DefaultValue("100") BigDecimal dailyBudget,
        @DefaultValue("30") BigDecimal courseDailyBudget,
        @DefaultValue("10") BigDecimal userDailyBudget,
        @DefaultValue("120") int rpm, @DefaultValue("60") int courseRpm, @DefaultValue("20") int userRpm,
        List<Provider> providers) {
    public enum Capability { STRUCTURED, CHAT, EMBED }

    public GatewayProperties {
        providers = providers == null ? List.of() : List.copyOf(providers);
    }

    public record Provider(String id, String baseUrl, String apiKey, String model,
                           Set<Capability> capabilities, Set<ModelGateway.Data> allowed,
                           String policy, String priceVersion, BigDecimal inputPerMillion,
                           BigDecimal outputPerMillion, BigDecimal dailyBudget,
                           @DefaultValue("20000") int timeoutMs, @DefaultValue("4") int concurrency,
                           @DefaultValue("2048") int maxTokens) {
        @Override public String toString() { return "AI provider"; }

        public boolean configured() {
            if (!label(id, 32) || !label(model, 96) || !label(priceVersion, 48)
                    || capabilities == null || capabilities.isEmpty() || allowed == null || allowed.isEmpty()
                    || !price(inputPerMillion) || !price(outputPerMillion) || !price(dailyBudget)
                    || timeoutMs < 100 || timeoutMs > 120000 || concurrency < 1 || concurrency > 64
                    || maxTokens < 1 || maxTokens > 65536 || baseUrl == null) return false;
            try {
                URI url = URI.create(baseUrl);
                if (url.getHost() == null || url.getUserInfo() != null || url.getRawQuery() != null
                        || url.getFragment() != null) return false;
                boolean local = Set.of("127.0.0.1", "localhost", "[::1]").contains(url.getHost());
                return ("https".equals(url.getScheme()) || local && "http".equals(url.getScheme()))
                        && (local || apiKey != null && !apiKey.isBlank());
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }

        public boolean alternative(Provider p) {
            return label(policy, 48) && policy.equals(p.policy) && allowed.equals(p.allowed);
        }

        public BigDecimal cost(int in, int out) {
            return inputPerMillion.multiply(BigDecimal.valueOf(in))
                    .add(outputPerMillion.multiply(BigDecimal.valueOf(out))).movePointLeft(6);
        }

        public String fingerprint() {
            return digest(List.of(id, baseUrl, model, new TreeSet<>(capabilities), new TreeSet<>(allowed),
                    Objects.toString(policy, ""), priceVersion, inputPerMillion, outputPerMillion, dailyBudget,
                    timeoutMs, concurrency, maxTokens).toString());
        }

        private static boolean price(BigDecimal n) {
            return n != null && n.signum() >= 0 && n.scale() <= 6 && n.compareTo(BigDecimal.valueOf(1000000)) <= 0;
        }
    }

    public static boolean label(String text, int max) {
        return text != null && text.length() <= max && text.matches("[a-zA-Z0-9_./:-]+");
    }

    public static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
