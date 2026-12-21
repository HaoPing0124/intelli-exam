package cn.intelliexam.security;

import cn.intelliexam.common.Problem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SecurityCoreTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passwordsEnforcesLengthAndMatchesHash() {
        Passwords pw = new Passwords();
        assertThrows(Problem.class, () -> pw.hash("short123"));
        assertThrows(Problem.class, () -> pw.hash(null));
        assertThrows(Problem.class, () -> pw.hash("a".repeat(73)));

        String encoded = pw.hash("StrongPass#2026");
        assertTrue(pw.matches("StrongPass#2026", encoded));
        assertFalse(pw.matches("WrongPass#2026", encoded));
        assertFalse(pw.matches("short", encoded));
        assertFalse(pw.matches("StrongPass#2026", null));
    }

    @Test
    void tokensIssueDecodeAndRejectExpiredOrShortSecret() {
        String shortSecret = Base64.getEncoder().encodeToString("too-short".getBytes());
        assertThrows(IllegalStateException.class, () -> new Tokens(shortSecret));

        String validSecret = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
        Tokens tokens = new Tokens(validSecret);
        Instant now = Instant.now();
        String jwt = tokens.issue(42L, "sid-abc", now, now.plusSeconds(300));
        var decoded = tokens.decode(jwt);
        assertEquals("42", decoded.getSubject());
        assertEquals("sid-abc", decoded.getClaimAsString("sid"));

        String expired = tokens.issue(42L, "sid-old", now.minusSeconds(600), now.minusSeconds(10));
        assertThrows(Problem.class, () -> tokens.decode(expired));
        assertThrows(Problem.class, () -> tokens.decode("not.a.jwt"));
    }

    @Test
    void actorCurrentAndRequireEnforceAuthenticationAndGrants() {
        assertThrows(Problem.class, Actor::current);

        Actor teacher = new Actor(7L, "s-1", "TEACHER", "TEACHER", Set.of("course.manage", "ai.teach"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(teacher, null, List.of()));

        assertEquals(7L, Actor.userId());
        assertTrue(Actor.current().is("TEACHER"));
        assertFalse(Actor.current().is("ADMIN"));
        assertEquals(teacher, Actor.require("ai.teach"));
        assertThrows(Problem.class, () -> Actor.require("ai.manage"));
    }
}
