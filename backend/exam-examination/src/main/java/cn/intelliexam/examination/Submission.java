package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static cn.intelliexam.examination.AttemptLocks.Locked;

@Service
public class Submission {
    private final Db db;
    private final Outbox outbox;
    public Submission(Db db,Outbox outbox){this.db=db;this.outbox=outbox;}
    public Row receipt(long id){
        return db.one("select attempt_id,receipt_no,submitted_at,reason,answered_count from submission_receipt where attempt_id=?",id);
    }
    public void event(Row a,String kind,String reason,java.time.Instant now){
        db.update("insert into exam_event(attempt_id,kind,reason,occurred_at,generation) values(?,?,?,?,?)",
            a.id(),kind,reason,now,a.num("generation"));
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public Row close(Locked state,String reason,String key){
        var a=state.attempt();
        if(!state.active())return receipt(a.id());
        var now=state.now();
        if(state.expired())reason="TIMEOUT";
        else if("TIMEOUT".equals(reason))throw Problem.conflict("尚未到达个人截止时间");
        int n=db.update("""
            update exam_attempt set status='SUBMITTED',reason=?,submitted_at=? where id=? and status='IN_PROGRESS' and deadline_version=?
            """,reason,now,a.id(),a.num("deadlineVersion"));
        if(n!=1)throw Problem.conflict("作答或截止版本发生变化");
        db.update("update exam_candidate set status='SUBMITTED' where id=? and attempts_used=?",state.candidate().id(),a.num("attemptNo"));
        db.update("insert into submission_receipt(attempt_id,receipt_no,request_key,submitted_at,reason,answered_count) values(?,?,?,?,?,?)",
            a.id(),UUID.randomUUID().toString(),key,now,reason,a.num("answeredCount"));
        event(a,"SUBMITTED",reason,now);
        outbox.append("attempt.submitted.v1",a.id(),a.num("gradeVersion"));
        a.with("status","SUBMITTED").with("submittedAt",now).with("reason",reason);
        return receipt(a.id());
    }
    public boolean settle(Locked state){
        if(state.active()&&state.expired()){
            close(state,"TIMEOUT","deadline-"+state.attempt().num("deadlineVersion"));
            return true;
        }
        return !state.active();
    }
}
