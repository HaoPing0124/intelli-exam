package cn.intelliexam.common;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProtocolTest {
    @Test void rejectsOverflowAndOversizedPage() {
        assertEquals(20, Page.offset(2, 20));
        assertThrows(Problem.class, () -> Page.offset(0, 1));
        assertThrows(Problem.class, () -> Page.offset(1, 101));
        assertThrows(Problem.class, () -> Page.offset(Integer.MAX_VALUE, 100));
    }

    @Test void errorCarriesPublicDetailsOnly() {
        Api<Object> body = Api.error(Problem.missing());
        assertNull(body.data());
        assertEquals("NOT_FOUND", body.code());
        assertFalse(body.traceId().isBlank());
    }

    @Test void keepsFullLongId() {
        Row row = new Row().with("id", "9007199254740993");
        assertEquals(9007199254740993L, row.id());
    }
}
