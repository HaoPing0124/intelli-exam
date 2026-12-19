package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import cn.intelliexam.course.CourseAccess;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.intelliexam.common.Problem.require;

@Service
public class Proctor {
    private final Db db;
    private final ExamAccess access;
    private final CourseAccess courses;
    private final Audit audit;
    private final Json json;
    private final Submission submission;
    public Proctor(Db db,ExamAccess access,CourseAccess courses,Audit audit,Json json,Submission submission){
        this.db=db;this.access=access;this.courses=courses;this.audit=audit;this.json=json;this.submission=submission;
    }
    public void authorize(Actor actor,long id){
        if(actor.is("TEACHER")&&actor.grants().contains("exam.manage")){
            courses.teacher(db.one("select course_id from exam where id=?",id).id("courseId"),actor,false);
        }else if(actor.is("STUDENT")&&actor.grants().contains("exam.take")){
            db.one("""
                select c.id from exam_candidate c join exam e on c.exam_id=e.id
                where c.exam_id=? and c.user_id=? and c.enabled=1 and e.status not in ('DRAFT','CANCELLED')
                """,id,actor.uid());
        }else throw Problem.denied();
    }
    public Row notices(long id){
        var actor=Actor.current();
        authorize(actor,id);
        var row=db.one("select notice_sequence as sequence,policy_version,utc_timestamp(3) as server_time from exam where id=?",id);
        row.put("items",db.list("""
            select n.sequence_no,n.content,n.event_type,n.policy_version,n.created_at,n.paper_question_id
            from exam_notice n left join exam_attempt a on n.target_attempt_id=a.id
            where n.exam_id=? and n.sequence_no<=? and (n.target_attempt_id is null or a.user_id=? or ?=1)
            order by n.sequence_no desc limit 100
            """,id,row.id("sequence"),actor.uid(),actor.is("TEACHER")));
        return row;
    }
    private static final String JOIN="""
        from exam_candidate c left join exam_attempt a on a.candidate_id=c.id and a.attempt_no=c.attempts_used
        where c.exam_id=? and c.enabled=1
        """;
    private static final String ONLINE="(a.status='IN_PROGRESS' and a.seen_at>timestampadd(second,-45,utc_timestamp(3)))";
    public Row snapshot(long id,String q,int page,int size){
        var e=access.teacher(id,"exam.manage",false);
        var now=db.now();
        var stats=db.one("""
            select count(*) expected,count(a.id) entered,count(if(a.status='IN_PROGRESS',1,null)) working,
             count(a.submitted_at) submitted,count(if(c.status='ABSENT',1,null)) absent,
             count(if(a.switch_count>0,1,null)) flagged,
             count(if(a.status='IN_PROGRESS' and a.deadline_at<=utc_timestamp(3),1,null)) overdue,
             count(if(
            """+ONLINE+",1,null)) online "+JOIN,id);
        var rows=db.page("""
            select c.id,c.display_name,c.account,c.student_no,c.status,c.attempts_used,
              a.id as attempt_id,a.started_at,a.deadline_at,a.submitted_at,a.reason,a.switch_count,
              a.answered_count,a.generation,a.seen_at,if(
            """+ONLINE+",1,0) as online "+JOIN+" and (c.account like ? or c.display_name like ? or c.student_no=?) order by c.id",
            page,size,id,"%"+q+"%","%"+q+"%",q);
        return new Row().with("stats",stats).with("students",rows).with("serverTime",now)
            .with("status",ExamAccess.state(e,now)).with("title",e.str("title")).with("timezone",e.str("timezone"))
            .with("policyVersion",e.get("policyVersion")).with("allowForce",e.yes("allowForce"))
            .with("switchPolicy",e.str("switchPolicy")).with("switchLimit",e.get("switchLimit"))
            .with("endsAt",e.time("endsAt")).with("sequence",e.get("noticeSequence"))
            .with("questions",db.list("""
                select p.id,s.title as section_title,p.sort_no,v.stem from paper_question p
                join paper_section s on p.section_id=s.id join question_version v on v.id=p.question_version_id
                where p.paper_version_id=? order by s.sort_no,p.sort_no
                """,e.id("paperVersionId")));
    }
    public Page<Row> history(long id,long attempt,int page,int size){
        access.teacher(id,"exam.manage",false);
        return db.page("""
            select ev.id,ev.kind,ev.reason,ev.occurred_at,ev.generation from exam_event ev
            join exam_attempt a on a.id=ev.attempt_id where a.exam_id=? and a.id=? order by ev.id desc
            """,page,size,id,attempt);
    }
    private void post(Row exam,String event,String message,Long attempt,Long item){
        long id=exam.id();
        db.update("update exam set notice_sequence=notice_sequence+1 where id=?",id);
        db.update("""
            insert into exam_notice(exam_id,sequence_no,event_type,content,policy_version,target_attempt_id,paper_question_id,created_by)
            select id,notice_sequence,?,?,policy_version,?,?,? from exam where id=?
            """,event,message,attempt,item,Actor.userId(),id);
        audit.record("MONITOR_"+event,id,"公告序号 "+(exam.id("noticeSequence")+1));
    }
    public record Notice(String content,Long paperQuestionId,Integer policyVersion){}
    @Transactional
    public void announce(long id,Notice body){
        var e=access.teacher(id,"exam.manage",true);
        ExamAccess.version(e,body.policyVersion());
        require(body.content()!=null&&!body.content().isBlank()&&body.content().length()<=1000,"请填写 1 到 1000 字的通知正文");
        if(!Set.of("ACTIVE","SCHEDULED").contains(ExamAccess.state(e,db.now())))throw Problem.conflict("场次未发布或已经结束");
        Long item=body.paperQuestionId();
        if(item!=null)db.one("select id from paper_question where paper_version_id=? and id=?",e.id("paperVersionId"),item);
        post(e,item==null?"NOTICE":"CORRECTION",body.content(),null,item);
    }

    public record Force(long attemptId,Integer policyVersion,String reason,Boolean confirmed){}
    @Transactional
    public Row force(long id,Force body){
        var e=access.teacher(id,"exam.manage",true);
        ExamAccess.version(e,body.policyVersion());
        if(!e.yes("allowForce"))throw Problem.denied();
        require(Boolean.TRUE.equals(body.confirmed())&&body.reason()!=null&&!body.reason().isBlank()&&body.reason().length()<=300,
            "须确认指定考生将立即收卷并填写原因");
        var ref=db.one("select candidate_id from exam_attempt where exam_id=? and id=?",id,body.attemptId());
        var c=db.one("select * from exam_candidate where id=? for update",ref.id("candidateId"));
        var a=db.one("select * from exam_attempt where id=? for update",body.attemptId());
        var state=new AttemptLocks.Locked(e,c,a,db.now());
        if(!state.active())throw Problem.conflict("该考生已经交卷");
        if(state.expired())return submission.close(state,"TIMEOUT","deadline-"+a.num("deadlineVersion"));
        var r=submission.close(state,"FORCED","teacher-"+Actor.userId());
        post(e,"FORCED",body.reason(),a.id(),null);
        audit.record("ATTEMPT_FORCE",a.id(),body.reason());
        return r;
    }
    public record Extension(Integer policyVersion,Instant newEnd,Integer minutes,List<Long> attemptIds,
                            String reason,String confirmation,Boolean acceptLimited){}
    private record Delta(String attemptId,Instant oldDeadline,Instant newDeadline,int oldExtra,int newExtra){}
    @Transactional
    public Row extend(long id,Extension plan,boolean apply){
        var e=access.teacher(id,"exam.manage",true);
        ExamAccess.version(e,plan.policyVersion());
        var old=e.time("endsAt");
        var end=plan.newEnd()==null?old:plan.newEnd().truncatedTo(ChronoUnit.MILLIS);
        int added=plan.minutes()==null?0:plan.minutes();
        var ids=plan.attemptIds()==null?List.<Long>of():plan.attemptIds();
        var selected=new TreeSet<Long>();
        require(ids.stream().allMatch(x->x!=null&&x>0&&selected.add(x))&&ids.size()<=10000,"请选择不重复的作答");
        require(added>=0&&added<=1440&&(added>0)==!selected.isEmpty(),"额外时长需要明确分钟数和适用名单");
        require(!end.isBefore(old)&&!end.isAfter(old.plus(7,ChronoUnit.DAYS))&&(end.isAfter(old)||added>0),"每次可延长开放窗口最多七天");
        require(plan.reason()!=null&&!plan.reason().isBlank()&&plan.reason().length()<=300,"须填写延时原因");
        var active=db.list("""
            select id,started_at,deadline_at,extra_minutes from exam_attempt
            where exam_id=? and status='IN_PROGRESS' order by id for update
            """,id);
        var now=db.now();
        if(!Set.of("ACTIVE","SCHEDULED").contains(ExamAccess.state(e,now)))throw Problem.conflict("已结束场次不支持延时");
        List<Delta> changes=new ArrayList<>();
        int limited=0,found=0;
        for(var row:active){
            if(!row.time("deadlineAt").isAfter(now))continue;
            int extra=row.num("extraMinutes");
            boolean applies=selected.contains(row.id());
            if(applies)found++;
            int next=extra+(applies?added:0);
            var newDeadline=ExamClock.deadline(row.time("startedAt"),end,e.num("minutes"),next);
            if(applies&&newDeadline.isBefore(row.time("startedAt").plus((long)e.num("minutes")+next,ChronoUnit.MINUTES)))limited++;
            if(applies||!newDeadline.equals(row.time("deadlineAt")))
                changes.add(new Delta(row.str("id"),row.time("deadlineAt"),newDeadline,extra,next));
        }
        if(found!=selected.size())throw Problem.conflict("所选作答包含已到期、已交卷或不在本场的记录，请刷新");
        String digest=Crypto.digest(json.write(List.of(id,plan.policyVersion(),end,added,selected,plan.reason(),changes,limited)));
        var result=new Row().with("confirmation",digest).with("affected",changes.size()).with("limited",limited)
            .with("oldEnd",old).with("newEnd",end).with("preview",changes.stream().limit(20).toList());
        if(!apply)return result;
        if(!digest.equals(plan.confirmation()))throw Problem.conflict("影响名单或参数已变化，请重新预览");
        require(limited==0||Boolean.TRUE.equals(plan.acceptLimited()),"部分作答将受统一结束时间限制，请明确确认");
        int version=e.num("policyVersion")+1;
        db.update("update exam set ends_at=?,policy_version=? where id=?",end,version,id);
        db.update("""
            insert into exam_extension(exam_id,policy_version,old_end,new_end,minutes_added,affected,limited,scope_json,reason,created_by)
            values(?,?,?,?,?,?,?,?,?,?)
            """,id,version,old,end,added,changes.size(),limited,json.write(selected),plan.reason(),Actor.userId());
        db.batch("""
            insert into attempt_extension(exam_id,policy_version,attempt_id,old_deadline,new_deadline,old_extra,new_extra)
            values(?,?,?,?,?,?,?)
            """,changes.stream().map(d->new Object[]{id,version,d.attemptId(),d.oldDeadline(),d.newDeadline(),d.oldExtra(),d.newExtra()}).toList());
        db.batch("update exam_attempt set deadline_at=?,extra_minutes=?,deadline_version=deadline_version+1 where id=?",
            changes.stream().map(d->new Object[]{d.newDeadline(),d.newExtra(),d.attemptId()}).toList());
        post(e,"EXTENSION","本场时间安排已调整，请核对你的个人倒计时。",null,null);
        audit.record("EXAM_EXTEND",id,"版本 "+version+"，影响 "+changes.size()+"，受限 "+limited+"，"+plan.reason());
        return result.with("policyVersion",version);
    }
}
