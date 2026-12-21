package cn.intelliexam.analysis;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static cn.intelliexam.analysis.Metrics.*;
import static java.math.BigDecimal.valueOf;
import static org.junit.jupiter.api.Assertions.*;

class MetricsTest {
    private static Student student(long n){return new Student(valueOf(n),false,n*10);}
    private static Student absent(){return new Student(null,true,0);}
    private static Summary report(Student... data){return summary(List.of(data),valueOf(100),valueOf(60));}
    private static void check(String expected,BigDecimal actual){assertEquals(0,new BigDecimal(expected).compareTo(actual));}

    @Test void baseline(){
        var s=report(student(80),student(50),absent());
        assertEquals(3,s.eligible());assertEquals(2,s.participants());assertEquals(1,s.absent());
        assertEquals(0,s.pending());assertEquals(1,s.passed());assertEquals(0,s.excellent());
        check("80",s.maximum());check("50",s.minimum());
        check("65",s.mean());check("65",s.median());check("15",s.standardDeviation());
        check("50",s.passRate());check("0",s.excellentRate());assertEquals(650L,s.meanSeconds());
        assertEquals(List.of(1,0,0,1,0),s.distribution());
    }
    @Test void distinguishEmptyAndZero(){
        for(var s:List.of(report(),report(absent(),absent()),report(new Student(null,false,0)))){
            assertNull(s.passRate());assertNull(s.mean());assertNull(s.minimum());assertNull(s.meanSeconds());
            assertNull(s.standardDeviation());assertEquals(0,groupSize(s));
        }
        assertEquals(1,report(new Student(null,false,0)).pending());
        var zero=report(student(0));
        check("0",zero.passRate());check("0",zero.mean());check("0",zero.standardDeviation());
    }
    @Test void exactBucketThresholds(){
        var s=report(student(0),student(60),student(70),student(80),student(90),student(100),student(59));
        assertEquals(5,s.passed());assertEquals(2,s.excellent());check("70",s.median());
        assertEquals(List.of(2,1,1,1,2),s.distribution());
        var t=summary(List.of(new Student(new BigDecimal("119.99"),false,0),student(120),student(180)),valueOf(200),valueOf(120));
        assertEquals(List.of(1,1,0,0,1),t.distribution());
        check("66.67",t.passRate());check("33.33",t.excellentRate());
    }
    @Test void weightedPointRates(){
        var rate=new Bucket();
        rate.add(valueOf(3),valueOf(2),2);
        rate.add(valueOf(1),valueOf(10),2);
        var p=rate.rate("1","多线程");
        assertEquals(2,p.questions());check("4",p.earned());check("24",p.possible());check("16.67",p.rate());
        assertNull(new Bucket().rate("2","变量").rate());
    }
    @Test void discriminationAndTies(){
        assertEquals(0,groupSize(report(student(40),student(40))));
        assertEquals(1,groupSize(report(student(60),student(90))));
        assertEquals(27,groupSize(summary(java.util.stream.LongStream.range(0,100).mapToObj(MetricsTest::student).toList(),valueOf(100),valueOf(60))));
        assertNull(discrimination(valueOf(0),valueOf(0),0,valueOf(1)));
        check("-0.5",discrimination(valueOf(2),valueOf(4),2,valueOf(2)));
        check("0.3333",discrimination(valueOf(5),valueOf(3),2,valueOf(3)));
    }
    @Test void rejectInvalidScores(){
        assertThrows(IllegalArgumentException.class,()->report(student(-1)));
        assertThrows(IllegalArgumentException.class,()->report(student(101)));
        assertThrows(IllegalArgumentException.class,()->summary(List.of(),BigDecimal.ZERO,valueOf(60)));
        assertThrows(IllegalArgumentException.class,()->summary(List.of(),valueOf(100),valueOf(-1)));
        assertThrows(IllegalArgumentException.class,()->summary(List.of(),valueOf(60),valueOf(61)));
    }
    @Test void reviewIntervals(){
        var now=Instant.parse("2026-01-01T00:00:00Z");
        int stage=0;
        for(int days:new int[]{1,3,7,15,15}){
            var next=ReviewSchedule.after(stage,true,now);
            assertEquals(now.plus(days,ChronoUnit.DAYS),next.dueAt());
            stage=next.stage();
        }
        assertEquals(new ReviewSchedule(0,now.plus(1,ChronoUnit.DAYS)),ReviewSchedule.after(stage,false,now));
    }
}
