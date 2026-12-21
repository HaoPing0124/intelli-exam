package cn.intelliexam.examination;

import cn.intelliexam.common.Problem;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static cn.intelliexam.examination.ExamClock.*;

class ExamClockTest {
    private final Instant start=Instant.parse("2026-12-18T01:00:00Z"),end=start.plusSeconds(7200);
    @Test void earlierOfTwoDeadlines(){
        assertEquals(start.plusSeconds(6600),deadline(start.plusSeconds(1200),end,90,0));
        assertEquals(end,deadline(start.plusSeconds(2400),end,90,0));
        assertEquals(end,deadline(start.plusSeconds(1200),end,90,10));
        assertEquals(start.plusSeconds(6900),deadline(start.plusSeconds(1200),end,90,5));
    }
    @Test void boundaries(){
        assertEquals("SCHEDULED",status("SCHEDULED",start,end,start.minusMillis(1)));
        assertEquals("ACTIVE",status("SCHEDULED",start,end,start));
        assertEquals("ENDED",status("ACTIVE",start,end,end));
        assertEquals("CANCELLED",status("CANCELLED",start,end,start));
        assertFalse(expired(end,end.minusMillis(1)));
        assertTrue(expired(end,end));
        assertTrue(expired(end,end.plusMillis(1)));
    }
    @Test void arrivalAndSubmission(){
        assertDoesNotThrow(()->enter("SCHEDULED",start,end,null,start));
        assertDoesNotThrow(()->enter("ACTIVE",start,end,10,start.plusSeconds(599)));
        assertThrows(Problem.class,()->enter("ACTIVE",start,end,10,start.plusSeconds(600)));
        assertThrows(Problem.class,()->enter("SCHEDULED",start,end,null,end));
        assertThrows(Problem.class,()->enter("DRAFT",start,end,null,start));
        assertThrows(Problem.class,()->early(start,1,start.plusSeconds(59)));
        assertDoesNotThrow(()->early(start,1,start.plusSeconds(60)));
    }
}
