package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.security.Actor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.Instant;

/** 所有写路径按考试策略、资格、作答固定顺序取锁，减少死锁。 */
@Service
@Transactional(propagation=Propagation.MANDATORY)
public class AttemptLocks {
    public record Locked(Row exam,Row candidate,Row attempt,Instant now){
        public boolean active(){return "IN_PROGRESS".equals(attempt.str("status"));}
        public boolean expired(){return ExamClock.expired(attempt.time("deadlineAt"),now);}
        public boolean mine(){return Actor.current().sid().equals(attempt.str("leaseSid"));}
        public void owner(Integer generation){
            if(!mine()||attempt.num("generation")!=(generation==null?1:generation))
                throw new Problem(409,"ATTEMPT_READ_ONLY","其他设备已接管，当前窗口仅供查看");
        }
    }
    private final Db db;
    private final ExamAccess access;
    public AttemptLocks(Db db,ExamAccess access){this.db=db;this.access=access;}
    public Locked student(long id){
        long user=Actor.require("exam.take").uid();
        var ref=db.one("select exam_id,candidate_id from exam_attempt where id=? and user_id=?",id,user);
        var exam=access.shared(ref.id("examId"));
        var c=db.one("select * from exam_candidate where id=? and user_id=? and enabled=1 for update",ref.id("candidateId"),user);
        var a=db.one("select * from exam_attempt where id=? and candidate_id=? for update",id,c.id());
        return new Locked(exam,c,a,db.now());
    }
    public Locked due(Row task){
        var e=db.find("select * from exam where id=? for share skip locked",task.id("examId"));
        if(e.isEmpty())return null;
        var c=db.find("select * from exam_candidate where id=? for update skip locked",task.id("candidateId"));
        if(c.isEmpty())return null;
        var a=db.find("select * from exam_attempt where id=? and status='IN_PROGRESS' and deadline_version=? for update skip locked",
            task.id(),task.num("deadlineVersion"));
        return a.isEmpty()?null:new Locked(e.get(),c.get(),a.get(),db.now());
    }
}
