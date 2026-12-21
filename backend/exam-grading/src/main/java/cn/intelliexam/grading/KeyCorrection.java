package cn.intelliexam.grading;

import cn.intelliexam.common.*;
import cn.intelliexam.examination.ExamAccess;
import cn.intelliexam.security.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.intelliexam.common.Problem.require;

/** 更正锁定考试，只覆盖本场的评分依据。预览和确认重算相同输入，签名绑定用户和全部受影响行版本。 */
@Service
public class KeyCorrection {
    public record Input(List<String> correct,Boolean partialCredit,String reason,String previewHash){}
    private final Db db;
    private final Json json;
    private final ExamAccess access;
    private final Audit audit;
    private final ResultsWorkflow workflow;
    public KeyCorrection(Db db,Json json,ExamAccess access,Audit audit,ResultsWorkflow workflow){
        this.db=db;this.json=json;this.access=access;this.audit=audit;this.workflow=workflow;
    }
    private List<String> validate(Row key,Input form){
        String kind=key.str("kind");
        require(!"SHORT".equals(kind),"简答题请逐份核对并修改教师评分");
        require(form.correct()!=null&&!form.correct().isEmpty()&&form.correct().size()<=20&&form.correct().stream()
            .allMatch(s->s!=null&&!s.isBlank()&&s.length()<=300),"答案无效，请检查数量和长度");
        require(form.reason()!=null&&!form.reason().isBlank()&&form.reason().length()<=500,"须填写 1 至 500 字更正原因");
        require(!Boolean.TRUE.equals(form.partialCredit())||"MULTIPLE".equals(kind),"只允许多选题启用按比例给分");
        if("FILL".equals(kind)){
            require(form.correct().size()==json.strings(key.str("correctJson")).size(),"不能更改原卷空格数量");
            return form.correct().stream().map(String::strip).toList();
        }
        var options=db.list("select option_id from question_option where question_version_id=? order by sort_no",
            key.id("questionVersionId")).stream().map(r->r.str("optionId")).filter(form.correct()::contains).toList();
        require(options.size()==form.correct().size(),"选项重复或不属于本题");
        require("MULTIPLE".equals(kind)?options.size()>=2:options.size()==1,"请检查正确项数");
        return options;
    }

    private record Change(long item,long attempt,int version,BigDecimal before,BigDecimal after){}
    @Transactional
    public Row process(long examId,long paperQuestionId,Input input,boolean preview){
        var e=access.teacher(examId,"grading.manage",true);
        ResultsWorkflow.editable(e);
        if(!Set.of("READY","PUBLISHED").contains(e.str("status")))
            throw Problem.conflict("全卷完成评分后才能更正标准答案");
        var k=db.one("""
            select k.question_version_id,k.correct_json,k.correction_id,k.partial_credit,v.kind,p.points
            from exam_key k join question_version v on v.id=k.question_version_id
            join paper_question p on p.id=k.paper_question_id where k.exam_id=? and k.paper_question_id=?
            """,examId,paperQuestionId);
        var correct=validate(k,input);
        boolean partial=Boolean.TRUE.equals(input.partialCredit());
        var previous=json.strings(k.str("correctJson"));
        boolean same="FILL".equals(k.str("kind"))?previous.equals(correct):new HashSet<>(previous).equals(new HashSet<>(correct));
        require(!same||partial!=k.yes("partialCredit"),"更正内容未变化");
        var rows=db.list("""
            select g.item_id,g.attempt_id,g.version,g.score,g.status,s.total,a.selected_json,a.free_text
            from exam_score s join grading_record g on g.attempt_id=s.attempt_id
            left join exam_answer a on a.item_id=g.item_id
            where s.exam_id=? and g.paper_question_id=? order by g.item_id
            """,examId,paperQuestionId);
        var changes=new ArrayList<Change>();
        int raised=0,lowered=0,crossed=0;
        for(var r:rows){
            var score=Marking.score(k.str("kind"),k.decimal("points"),correct,partial,
                json.strings(Objects.toString(r.get("selectedJson"),"[]")),r.str("freeText"));
            int direction=score.compareTo(r.decimal("score"));
            if(direction==0)continue;
            if(direction>0)raised++;else lowered++;
            var before=r.decimal("total");
            var after=before.subtract(r.decimal("score")).add(score);
            if((before.compareTo(e.decimal("passScore"))>=0)!=(after.compareTo(e.decimal("passScore"))>=0))crossed++;
            changes.add(new Change(r.id("itemId"),r.id("attemptId"),r.num("version"),r.decimal("score"),score));
        }
        String hash=Crypto.digest(json.write(List.of(Actor.userId(),examId,paperQuestionId,e.str("resultsVersion"),
            e.str("status"),previous,correct,partial,input.reason(),changes)));
        var result=new Row().with("attempts",rows.size()).with("affected",changes.size()).with("raised",raised)
            .with("lowered",lowered).with("passChanged",crossed).with("previewHash",hash)
            .with("published",ResultsWorkflow.published(e));
        if(preview)return result;
        if(!hash.equals(input.previewHash()))throw Problem.conflict("请重新核对更正依据与影响人数");
        long operator=Actor.userId();
        long correction=db.insert("""
            insert into exam_key_correction(exam_id,paper_question_id,previous_json,correct_json,partial_credit,reason,
                affected_count,preview_hash,created_by) values(?,?,?,?,?,?,?,?,?)
            """,examId,paperQuestionId,k.str("correctJson"),json.write(correct),partial,input.reason(),changes.size(),hash,operator);
        if(!changes.isEmpty())apply(changes,correction,input.reason(),operator);
        audit.record("EXAM_KEY_CORRECTION",correction,"考试 "+examId+"，卷题 "+paperQuestionId+"，影响 "+changes.size()+" 份，"+input.reason());
        workflow.revised(e);
        return result.with("correctionId",String.valueOf(correction));
    }

    private void apply(List<Change> changes,long correction,String reason,long uid){
        db.batch("""
            insert into grading_history(item_id,version,old_score,new_score,reason,comment_text,graded_by,correction_id)
            values(?,?,?,?,?,'',?,?)
            """,changes.stream().map(c->new Object[]{c.item(),c.version()+1,c.before(),c.after(),reason,uid,correction}).toList());
        db.update("""
            update grading_record g join grading_history h on h.item_id=g.item_id set g.score=h.new_score,g.version=h.version,
                g.graded_by=h.graded_by where h.correction_id=?
            """,correction);
        db.update("""
            update exam_score s join grading_record g on g.attempt_id=s.attempt_id join grading_history h on h.item_id=g.item_id
            set s.total=s.total+h.new_score-h.old_score,s.version=s.version+1,s.graded_at=utc_timestamp(3)
            where h.correction_id=?
            """,correction);
        db.update("""
            update exam_attempt a join exam_score s on s.attempt_id=a.id join grading_record g on g.attempt_id=s.attempt_id
            join grading_history h on h.item_id=g.item_id set a.grade_version=s.version where h.correction_id=?
            """,correction);
        db.update("""
            insert into exam_score_history(attempt_id,version,total)
            select s.attempt_id,s.version,s.total from exam_score s join grading_record g on g.attempt_id=s.attempt_id
            join grading_history h on h.item_id=g.item_id where h.correction_id=?
            """,correction);
        db.update("""
            insert into outbox_event(event_id,aggregate_id,version,topic,occurred_at,trace_id,next_at)
            select uuid(),s.attempt_id,s.version,'grade.completed.v1',utc_timestamp(3),?,utc_timestamp(3)
            from exam_score s join grading_record g on g.attempt_id=s.attempt_id
            join grading_history h on h.item_id=g.item_id where h.correction_id=?
            """,TraceFilter.id(),correction);
    }
}
