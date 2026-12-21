package cn.intelliexam.security;

import cn.intelliexam.common.Problem;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.Base64;

@Component
public class Tokens {
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    public Tokens(@Value("${ie.jwt-secret}") String secret) {
        byte[] bytes = Base64.getDecoder().decode(secret);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET 至少需要 32 个随机字节的 Base64");
        var key = new SecretKeySpec(bytes, "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var validator = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        validator.setJwtValidator(JwtValidators.createDefaultWithIssuer("intelli-exam"));
        decoder = validator;
    }

    public String issue(long user, String sid, Instant now, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(Long.toString(user)).issuer("intelli-exam")
            .issuedAt(now).expiresAt(expiresAt).claim("sid", sid).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
    }

    public Jwt decode(String value) {
        try {
            Jwt jwt = decoder.decode(value);
            if (jwt.getExpiresAt() == null || !Instant.now().isBefore(jwt.getExpiresAt()))
                throw Problem.unauthenticated();
            return jwt;
        } catch (JwtException | IllegalArgumentException e) {
            throw Problem.unauthenticated();
        }
    }
}
