package cn.intelliexam.analysis;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

class ReviewScheduleTest {

    @Test
    void advancesThroughStagesAndResetsOnMiss() {
        Instant t0 = Instant.parse("2026-12-19T00:00:00Z");

        var s1 = ReviewSchedule.after(0, true, t0);
        assertEquals(1, s1.stage());
        assertEquals(t0.plus(1, ChronoUnit.DAYS), s1.dueAt());

        var s2 = ReviewSchedule.after(1, true, t0);
        assertEquals(2, s2.stage());
        assertEquals(t0.plus(3, ChronoUnit.DAYS), s2.dueAt());

        var s3 = ReviewSchedule.after(2, true, t0);
        assertEquals(3, s3.stage());
        assertEquals(t0.plus(7, ChronoUnit.DAYS), s3.dueAt());

        var s4 = ReviewSchedule.after(3, true, t0);
        assertEquals(4, s4.stage());
        assertEquals(t0.plus(15, ChronoUnit.DAYS), s4.dueAt());

        var capped = ReviewSchedule.after(4, true, t0);
        assertEquals(4, capped.stage());
        assertEquals(t0.plus(15, ChronoUnit.DAYS), capped.dueAt());

        var reset = ReviewSchedule.after(3, false, t0);
        assertEquals(0, reset.stage());
        assertEquals(t0.plus(1, ChronoUnit.DAYS), reset.dueAt());
    }
}
