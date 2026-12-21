package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.*;
import static cn.intelliexam.examination.AttemptLocks.Locked;
import static cn.intelliexam.common.Problem.require;

@Service
public class Attempts {
    public record Enter(String deviceId,Boolean next,Integer expectedCount){}
    public record Takeover(String deviceId,String password,Integer expectedGeneration){}
    public record Submit(Integer generation,List<AnswerBook.Change> changes){}
    public record Activity(String kind,Integer generation){}
    private final Db db;
    private final TransactionTemplate tx;
    private final ExamAccess access;
    private final AttemptLocks locks;
    private final StudentSheet sheets;
    private final AnswerBook answers;
    private final Submission submission;
    private final Sessions sessions;
    private final Audit audit;
    public Attempts(Db db,TransactionTemplate tx,ExamAccess access,AttemptLocks locks,StudentSheet sheets,
                    AnswerBook answers,Submission submission,Sessions sessions,Audit audit){
        this.db=db;this.tx=tx;this.access=access;this.locks=locks;this.sheets=sheets;this.answers=answers;
        this.submission=submission;this.sessions=sessions;this.audit=audit;
    }
    private String device(String id){
        if(id==null)return Crypto.digest(Actor.current().sid());
        require(id.matches("[A-Za-z0-9_-]{12,100}"),"设备标识无效");
        return Crypto.digest(id);
    }
    private Row info(Locked s){
        var a=s.attempt();
        var e=s.exam();
        var result=new Row().with("id",a.str("id")).with("examId",e.str("id")).with("title",e.str("title"))
            .with("startedAt",a.time("startedAt")).with("deadlineAt",a.time("deadlineAt")).with("attemptNo",a.num("attemptNo"))
            .with("maxAttempts",e.num("maxAttempts")).with("status",a.str("status")).with("serverTime",s.now())
            .with("timezone",e.str("timezone")).with("deadlineVersion",a.num("deadlineVersion"))
            .with("policyVersion",e.num("policyVersion")).with("generation",a.num("generation")).with("writable",s.active()&&s.mine())
            .with("switchCount",a.num("switchCount")).with("switchLimit",e.get("switchLimit")).with("switchPolicy",e.str("switchPolicy"))
            .with("minSubmitMinutes",e.num("minSubmitMinutes"));
        if(!s.active())result.put("receipt",submission.receipt(a.id()));
        return result;
    }

    public Row enter(long examId,Enter body){
        var student=Actor.require("exam.take");
        require(examId>0,"考试编号无效");
        var device=device(body==null?null:body.deviceId());
        var data=db.one("""
            select e.paper_version_id,x.attempts_used,e.status,e.starts_at,e.ends_at,e.late_minutes,
                utc_timestamp(3) as tick,timestampdiff(second,utc_timestamp(3),e.ends_at) as remaining
            from exam_candidate x join exam e on e.id=x.exam_id
            where x.exam_id=? and x.user_id=? and x.enabled=1 and e.status not in ('CANCELLED','DRAFT')
            """,examId,student.uid());
        boolean next=body!=null&&Boolean.TRUE.equals(body.next());
        if(data.num("attemptsUsed")==0)
            ExamClock.enter(data.str("status"),data.time("startsAt"),data.time("endsAt"),(Integer)data.get("lateMinutes"),data.time("tick"));
        // 预取公共卷面，不在行锁期间等待缓存或冷数据。入场时重新检查资格、卷版本、时钟。
        var sheet=data.num("attemptsUsed")==0||next?sheets.read(data.id("paperVersionId"),data.id("remaining")):null;
        return tx.execute(status->{
            var e=access.shared(examId);
            var c=db.one("select * from exam_candidate where exam_id=? and user_id=? and enabled=1 for update",examId,student.uid());
            int n=c.num("attemptsUsed");
            if(n>0){
                var previous=db.one("select * from exam_attempt where candidate_id=? and attempt_no=? for update",c.id(),n);
                Locked s=new Locked(e,c,previous,db.now());
                boolean finished=submission.settle(s);
                if(!finished||!next||!Integer.valueOf(n).equals(body.expectedCount())){
                    if(!finished&&!s.mine()&&Crypto.same(device,previous.str("deviceHash"))&&
                        db.count("select count(*) from auth_session where sid=? and revoked_at is null and expires_at>utc_timestamp(3)",
                            previous.str("leaseSid"))==0)bind(s,device,"RELOGIN");
                    return info(s);
                }
            }
            if(n>=e.num("maxAttempts"))throw Problem.conflict("本场作答机会已用完");
            if(sheet==null||!sheet.versionId().equals(e.str("paperVersionId")))throw Problem.conflict("试卷已变化，请重新进入");
            Instant now=db.now();
            ExamClock.enter(e.str("status"),e.time("startsAt"),e.time("endsAt"),(Integer)e.get("lateMinutes"),now);
            Instant end=ExamClock.deadline(now,e.time("endsAt"),e.num("minutes"),0);
            long id=db.insert("""
                insert into exam_attempt(exam_id,candidate_id,user_id,attempt_no,started_at,deadline_at,lease_sid,device_hash,seen_at)
                values(?,?,?,?,?,?,?,?,?)
                """,examId,c.id(),student.uid(),n+1,now,end,student.sid(),device,now);
            sheets.allocate(id,sheet,e.yes("shuffleQuestions"),e.yes("shuffleOptions"));
            db.update("update exam_candidate set attempts_used=?,status='IN_PROGRESS' where id=?",n+1,c.id());
            var a=db.one("select * from exam_attempt where id=?",id);
            submission.event(a,"ENTER","第 "+(n+1)+" 次入场",now);
            return info(new Locked(e,c,a,now));
        });
    }

    private void bind(Locked state,String hash,String kind){
        var a=state.attempt();
        String sid=Actor.current().sid();
        db.update("update exam_attempt set generation=generation+1,lease_sid=?,device_hash=?,seen_at=? where id=?",
            sid,hash,state.now(),a.id());
        a.with("generation",a.num("generation")+1).with("leaseSid",sid);
        submission.event(a,kind,"更新作答设备代次",state.now());
        audit.record("ATTEMPT_DEVICE",a.id(),"代次 "+a.num("generation"));
    }

    public Row takeover(long id,Takeover input){
        Actor.require("exam.take");
        require(input.password()!=null&&!input.password().isBlank()&&input.deviceId()!=null,"需要二次验证及设备标识");
        String device=device(input.deviceId());
        sessions.verifyPassword(input.password());
        return tx.execute(t->{
            var state=locks.student(id);
            if(submission.settle(state))return info(state);
            if(!Integer.valueOf(state.attempt().num("generation")).equals(input.expectedGeneration()))
                throw Problem.conflict("设备已变化，请刷新后确认");
            bind(state,device,"TAKEOVER");
            return info(state);
        });
    }

    public Row detail(long id){
        Actor.require("exam.take");
        require(id>0,"作答编号无效");
        var ref=db.one("""
            select e.paper_version_id,a.status,timestampdiff(second,utc_timestamp(3),e.ends_at) as remaining
            from exam_attempt a join exam e on e.id=a.exam_id
            where a.id=? and a.user_id=?
            """,id,Actor.userId());
        var sheet="IN_PROGRESS".equals(ref.str("status"))?sheets.read(ref.id("paperVersionId"),ref.id("remaining")):null;
        return tx.execute(t->{
            var state=locks.student(id);
            if(submission.settle(state))return info(state);
            if(sheet==null||!state.exam().str("paperVersionId").equals(sheet.versionId()))throw Problem.conflict("作答已变化");
            return info(state).with("items",sheets.personalized(id,sheet));
        });
    }

    /** 过期时必须先提交超时结算事务，再由控制器向客户端报告冲突。 */
    @Transactional
    public Row save(long id,long item,Integer generation,AnswerBook.Change change){
        var state=locks.student(id);
        state.owner(generation);
        if(submission.settle(state))return info(state);
        return answers.save(state.attempt(),Map.of(item,change),state.now()).getFirst();
    }

    @Transactional
    public Row submit(long id,String key,Submit body){
        AnswerBook.key(key);
        var s=locks.student(id);
        s.owner(body==null?null:body.generation());
        if(!s.active())return submission.receipt(id);
        if(s.expired())return submission.close(s,"TIMEOUT",key);
        ExamClock.early(s.attempt().time("startedAt"),s.exam().num("minSubmitMinutes"),s.now());
        Map<Long,AnswerBook.Change> changes=new LinkedHashMap<>();
        if(body!=null&&body.changes()!=null){
            require(body.changes().size()<=500,"交卷变更超出范围");
            for(var item:body.changes())
                require(item!=null&&item.itemId()!=null&&changes.put(item.itemId(),item)==null,"交卷变更需指定不重复的题号");
        }
        answers.save(s.attempt(),changes,s.now());
        return submission.close(s,"ACTIVE",key);
    }

    private static final Set<String> EVENTS=Set.of("HIDDEN","BLUR","EXIT_FULLSCREEN","TAB_CONFLICT","HEARTBEAT");
    @Transactional
    public Row activity(long id,Activity body){
        require(body.kind()!=null&&EVENTS.contains(body.kind()),"无效的考场活动类型");
        var s=locks.student(id);
        if(submission.settle(s))return info(s);
        if(!s.mine()||!Integer.valueOf(s.attempt().num("generation")).equals(body.generation()))
            return info(s).with("writable",false);
        var a=s.attempt();
        Instant last=a.time("lastSwitchAt");
        boolean count=!body.kind().equals("HEARTBEAT")&&(last==null||!s.now().isBefore(last.plusSeconds(3)));
        if(count){
            int switches=a.num("switchCount")+1;
            db.update("update exam_attempt set seen_at=?,last_switch_at=?,switch_count=? where id=?",s.now(),s.now(),switches,id);
            a.put("switchCount",switches);
            submission.event(a,body.kind(),"客户端上报，仅作异常提示",s.now());
            if("FORCE".equals(s.exam().str("switchPolicy"))&&switches>=s.exam().num("switchLimit"))
                submission.close(s,"FORCED","policy-"+switches);
        }else if(s.now().isAfter(a.time("seenAt").plusSeconds(5)))
            db.update("update exam_attempt set seen_at=? where id=?",s.now(),id);
        return info(s);
    }
}
