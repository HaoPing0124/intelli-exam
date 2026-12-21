package cn.intelliexam.security;

import cn.intelliexam.common.Api;
import cn.intelliexam.common.Problem;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;

@Configuration
public class SecurityConfig {
    static void error(HttpServletResponse response, Problem problem, JsonMapper json) throws IOException {
        response.setStatus(problem.status());
        response.setContentType("application/json;charset=UTF-8");
        response.getOutputStream().write(json.writeValueAsBytes(Api.error(problem)));
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, JsonMapper json, Sessions sessions,
            @Value("${ie.allowed-origins}") List<String> origins) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "Authorization", "Idempotency-Key", "X-Device-Id", "X-File-Ticket", "X-Attempt-Generation"));
        cors.setExposedHeaders(List.of("X-Trace-Id", "Content-Disposition"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);

        // 不使用浏览器自动携带的登录 Cookie。写接口必须显式提交 Bearer 令牌。
        return http.csrf(c -> c.disable())
            .cors(c -> c.configurationSource(source))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(c -> c.disable())
            .addFilterBefore(new BearerFilter(sessions, json),
                org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class)
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/v1/live").permitAll() // 握手拦截器原子消费 30 秒有效的一次性票据。
                .requestMatchers("/api/v1/auth/login", "/api/v1/auth/refresh").permitAll()
                .requestMatchers("/api/v1/health", "/v3/api-docs/**", "/swagger-ui/**",
                    "/swagger-ui.html", "/actuator/health/**", "/actuator/prometheus").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((r, s, ex) -> error(s, Problem.unauthenticated(), json))
                .accessDeniedHandler((r, s, ex) -> error(s, Problem.denied(), json)))
            .build();
    }
}
