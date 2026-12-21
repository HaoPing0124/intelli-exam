package cn.intelliexam.grading;

import cn.intelliexam.common.*;
import cn.intelliexam.examination.ExamAccess;
import cn.intelliexam.examination.Outbox;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GradeService {
    private final Db db;
    private final Json json;
    private final ExamAccess access;
    private final Outbox outbox;
    public GradeService(Db db,Json json,ExamAccess access,Outbox outbox){
        this.db=db;this.json=json;this.access=access;this.outbox=outbox;
    }

    /** 消费者调用。考试、资格、作答顺序固定，重复消息或过时评分版本直接退出。 */
    @Transactional
    public void grade(long attemptId,int version){
        var ref=db.one("select exam_id,candidate_id from exam_attempt where id=?",attemptId);
        access.shared(ref.id("examId"));
        db.one("select id from exam_candidate where id=? for update",ref.id("candidateId"));
        var attempt=db.one("select * from exam_attempt where id=? for update",attemptId);
        if(attempt.num("gradeVersion")!=version||!"SUBMITTED".equals(attempt.str("status")))return;
        var items=db.list("""
            select q.id,q.paper_question_id,v.kind,v.correct_json,v.partial_credit,p.points,a.selected_json,a.free_text
            from attempt_question q join paper_question p on p.id=q.paper_question_id
            join question_version v on v.id=p.question_version_id
            left join exam_answer a on a.item_id=q.id
            where q.attempt_id=? order by q.sort_no
            """,attemptId);
        if(items.isEmpty())throw Problem.conflict("交卷缺少题目，请核对个人卷");
        var rows=new ArrayList<Object[]>();
        for(var r:items){
            boolean manual="SHORT".equals(r.str("kind"));
            var value=manual?null:Marking.score(r.str("kind"),r.decimal("points"),json.strings(r.str("correctJson")),
                r.yes("partialCredit"),json.strings(Objects.toString(r.get("selectedJson"),"[]")),r.str("freeText"));
            rows.add(new Object[]{r.id(),attemptId,r.id("paperQuestionId"),value,manual?"PENDING":"GRADED"});
        }
        db.batch("insert into grading_record(item_id,attempt_id,paper_question_id,score,status) values(?,?,?,?,?)",rows);
        total(attempt);
    }

    /** 在持有作答锁时重算，不在人工题尚未签认时生成看似完整的总分。 */
    void total(Row attempt){
        long id=attempt.id();
        var sum=db.one("""
            select count(*) n,count(g.score) marked,sum(g.score) total from attempt_question q
            left join grading_record g on g.item_id=q.id where q.attempt_id=?
            """,id);
        boolean complete=sum.num("n")>0&&sum.num("n")==sum.num("marked");
        String status=complete?"GRADED":"MANUAL";
        db.update("update exam_attempt set status=? where id=?",status,id);
        db.update("update exam_candidate set status=? where id=? and attempts_used=?",status,
            attempt.id("candidateId"),attempt.num("attemptNo"));
        if(!complete)return;
        db.update("""
            insert into exam_score(attempt_id,candidate_id,exam_id,user_id,total) values(?,?,?,?,?) as incoming
            on duplicate key update total=incoming.total,version=exam_score.version+1,graded_at=utc_timestamp(3)
            """,id,attempt.id("candidateId"),attempt.id("examId"),attempt.id("userId"),sum.decimal("total"));
        int version=db.one("select version from exam_score where attempt_id=?",id).num("version");
        db.update("insert into exam_score_history(attempt_id,version,total) values(?,?,?)",id,version,sum.decimal("total"));
        db.update("update exam_attempt set grade_version=? where id=?",version,id);
        outbox.append("grade.completed.v1",id,version);
    }
}
