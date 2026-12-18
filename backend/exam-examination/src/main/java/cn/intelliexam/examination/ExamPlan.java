package cn.intelliexam.examination;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static cn.intelliexam.common.Problem.require;

/** 空的答案时间表示不开放。成绩时间仅是最早可见时间，正式公布仍需教师操作。 */
public record ExamPlan(long courseId,long paperVersionId,String title,List<Long> classIds,
        Instant startsAt,Instant endsAt,int minutes,Integer lateMinutes,Integer minSubmitMinutes,
        BigDecimal passScore,Integer maxAttempts,String selection,Boolean shuffleQuestions,Boolean shuffleOptions,
        String switchPolicy,Integer switchLimit,Boolean allowForce,Instant scoresAt,Instant answersAt,
        String instructions,Integer policyVersion){
    public ExamPlan{
        title=title==null?"":title.strip();
        instructions=instructions==null?"":instructions.strip();
        maxAttempts=maxAttempts==null?1:maxAttempts;
        if(maxAttempts==1&&selection==null)selection="HIGHEST";
        minSubmitMinutes=minSubmitMinutes==null?0:minSubmitMinutes;
        shuffleQuestions=Boolean.TRUE.equals(shuffleQuestions);
        shuffleOptions=Boolean.TRUE.equals(shuffleOptions);
        switchPolicy=switchPolicy==null?"WARN":switchPolicy;
        if("WARN".equals(switchPolicy))switchLimit=null;
        allowForce=Boolean.TRUE.equals(allowForce);
        startsAt=trim(startsAt);endsAt=trim(endsAt);scoresAt=trim(scoresAt);answersAt=trim(answersAt);
    }
    private static Instant trim(Instant value){return value==null?null:value.truncatedTo(ChronoUnit.MILLIS);}
    public void validate(BigDecimal total){
        require(!title.isEmpty()&&title.length()<=120&&instructions.length()<=2000,"请填写考试名称，须知不超过 2000 字");
        require(startsAt!=null&&endsAt!=null&&startsAt.isBefore(endsAt)&&startsAt.atZone(java.time.ZoneOffset.UTC).getYear()>=2000
            &&endsAt.atZone(java.time.ZoneOffset.UTC).getYear()<=9999,"考试起止时间无效");
        require(minutes>=1&&minutes<=1440,"作答时长需为 1 至 1440 分钟");
        require(lateMinutes==null||lateMinutes>0&&lateMinutes<=1440,"迟到限制需为 1 至 1440 分钟或留空");
        require(minSubmitMinutes>=0&&minSubmitMinutes<minutes&&startsAt.plus(minSubmitMinutes,ChronoUnit.MINUTES).isBefore(endsAt),
            "最短作答时间需小于作答时长与考试窗口");
        require(passScore!=null&&passScore.signum()>=0&&passScore.scale()<=2&&passScore.compareTo(total)<=0,"及格线应在卷面分值内");
        require(maxAttempts>=1&&maxAttempts<=20&&("LAST".equals(selection)||"HIGHEST".equals(selection)),
            "可考 1 至 20 次，多次考试须明确最高分或末次成绩");
        require("WARN".equals(switchPolicy)||"FORCE".equals(switchPolicy)&&switchLimit!=null&&switchLimit>=1&&switchLimit<=100,
            "切屏强制交卷必须明确触发次数");
        require(scoresAt==null||!scoresAt.isBefore(endsAt),"成绩最早开放时间不能早于结束时间");
        require(answersAt==null||!answersAt.isBefore(scoresAt==null?endsAt:scoresAt),"答案开放时间不能早于结束时间及成绩开放时间");
        require(classIds!=null&&!classIds.isEmpty()&&classIds.size()<=500&&classIds.stream().allMatch(x->x!=null&&x>0)
            &&classIds.size()==new HashSet<>(classIds).size(),"请选择不重复的授课班级");
    }
}
