package cn.intelliexam.examination;

import cn.intelliexam.common.Problem;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/** UTC 时间范围一律左闭右开。传入值必须是取得相应行锁后读取的数据库时间。 */
public final class ExamClock {
    private ExamClock(){}
    private static final Set<String> LIVE=Set.of("SCHEDULED","ACTIVE");
    public static String status(String stored,Instant start,Instant end,Instant now){
        if(!LIVE.contains(stored))return stored;
        if(now.isBefore(start))return "SCHEDULED";
        return now.isBefore(end)?"ACTIVE":"ENDED";
    }
    public static Instant deadline(Instant start,Instant end,int minutes,int extra){
        var personal=start.plus((long)minutes+extra,ChronoUnit.MINUTES);
        return personal.isBefore(end)?personal:end;
    }
    public static void enter(String state,Instant start,Instant end,Integer late,Instant now){
        if(!"ACTIVE".equals(status(state,start,end,now)))throw Problem.conflict("当前不在考试开放时间");
        if(late!=null&&!now.isBefore(start.plus(late,ChronoUnit.MINUTES)))
            throw new Problem(409,"EXAM_LATE","已经超过允许入场的时间");
    }
    public static boolean expired(Instant deadline,Instant now){return !now.isBefore(deadline);}
    public static void early(Instant started,int minimum,Instant now){
        if(now.isBefore(started.plus(minimum,ChronoUnit.MINUTES)))
            throw new Problem(409,"SUBMIT_TOO_EARLY","尚未达到允许提前交卷的时间");
    }
}
