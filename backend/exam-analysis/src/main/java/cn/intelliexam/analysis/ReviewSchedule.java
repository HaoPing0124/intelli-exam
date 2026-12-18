package cn.intelliexam.analysis;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

public record ReviewSchedule(int stage,Instant dueAt) {
    public static ReviewSchedule after(int oldStage,boolean fullCredit,Instant now){
        int next=fullCredit?Math.min(4,oldStage+1):0;
        int days=switch(next){case 2->3;case 3->7;case 4->15;default->1;};
        return new ReviewSchedule(next,now.plus(days,ChronoUnit.DAYS));
    }
}
