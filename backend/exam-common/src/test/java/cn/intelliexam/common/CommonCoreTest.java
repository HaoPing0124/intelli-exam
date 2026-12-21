package cn.intelliexam.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommonCoreTest {

    @Test
    void cryptoTokenDigestAndConstantTimeCompare() {
        String t1 = Crypto.token(24);
        String t2 = Crypto.token(24);
        assertNotEquals(t1, t2);
        assertTrue(t1.length() >= 32);

        String d1 = Crypto.digest("intelli-exam");
        assertEquals(64, d1.length());
        assertEquals(d1, Crypto.digest("intelli-exam".getBytes()));
        assertTrue(Crypto.same("abc", "abc"));
        assertFalse(Crypto.same("abc", "abd"));
    }

    @Test
    void rowAccessorsAndProblemFactoriesWork() {
        Row row = new Row()
                .with("id", 100L)
                .with("name", "操作系统")
                .with("count", 5)
                .with("score", new BigDecimal("88.5"));
        assertEquals(100L, row.id());
        assertEquals("操作系统", row.str("name"));
        assertEquals(5, row.num("count"));
        assertEquals(new BigDecimal("88.5"), row.decimal("score"));

        assertEquals(HttpStatus.BAD_REQUEST.value(), Problem.bad("bad").status());
        assertEquals(HttpStatus.UNAUTHORIZED.value(), Problem.unauthenticated().status());
        assertEquals(HttpStatus.FORBIDDEN.value(), Problem.denied().status());
        assertEquals(HttpStatus.NOT_FOUND.value(), Problem.missing().status());
        assertEquals(HttpStatus.CONFLICT.value(), Problem.conflict("conflict").status());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), Problem.unavailable("down").status());
        assertThrows(Problem.class, () -> Problem.require(false, "must be true"));
        assertDoesNotThrow(() -> Problem.require(true, "ok"));

        Page<String> page = new Page<>(List.of("a", "b"), 2, 1, 20);
        assertEquals(2, page.total());
        assertEquals(2, page.items().size());
    }
}
