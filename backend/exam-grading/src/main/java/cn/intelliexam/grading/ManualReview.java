package cn.intelliexam.grading;

import cn.intelliexam.common.*;
import cn.intelliexam.examination.ExamAccess;
import cn.intelliexam.security.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManualReview {
    public record Input(Integer version,BigDecimal score,String commentText,String reason,String previewHash){}
    private final Db db;
    private final ExamAccess access;
    private final Audit audit;
    private final GradeService grading;
    private final ResultsWorkflow workflow;
    public ManualReview(Db db,ExamAccess access,Audit audit,GradeService grading,ResultsWorkflow workflow){
        this.db=db;this.access=access;this.audit=audit;this.grading=grading;this.workflow=workflow;
    }

    @Transactional
    public Row process(long itemId,Input input,boolean preview){
        Actor.require("grading.manage");
        var ref=db.one("""
            select a.exam_id,a.id,a.candidate_id from grading_record g
            join exam_attempt a on a.id=g.attempt_id where g.item_id=?
            """,itemId);
        var exam=access.teacher(ref.id("examId"),"grading.manage",true);
        ResultsWorkflow.editable(exam);
        db.one("select id from exam_candidate where id=? for update",ref.id("candidateId"));
        var attempt=db.one("select * from exam_attempt where id=? for update",ref.id());
        var g=db.one("""
            select g.score,g.version,g.status,p.points,v.kind from grading_record g
            join paper_question p on p.id=g.paper_question_id join question_version v on v.id=p.question_version_id
            where g.item_id=? for update
            """,itemId);
        Problem.require("SHORT".equals(g.str("kind")),"客观题请通过全卷答案更正统一重评");
        if(!Objects.equals(input.version(),g.num("version")))throw Problem.conflict("该题已由其他教师修改，请重新核对");
        Marking.manual(input.score(),g.decimal("points"));
        String reason=Objects.toString(input.reason(),"").strip();
        String note=Objects.toString(input.commentText(),"").strip();
        boolean revision="GRADED".equals(g.str("status"));
        Problem.require(reason.length()<=500&&note.length()<=1000,"原因不超过 500 字，评语不超过 1000 字");
        Problem.require(!revision||!reason.isBlank(),"修改已签认评分须填写原因");
        if(!revision&&reason.isBlank())reason="首次人工评分";
        var result=new Row().with("itemId",String.valueOf(itemId)).with("version",g.num("version"))
            .with("oldScore",g.get("score")).with("score",input.score()).with("published",ResultsWorkflow.published(exam));
        if(revision){
            var sum=db.find("select total,version from exam_score where attempt_id=?",attempt.id());
            if(sum.isPresent()){
                BigDecimal before=sum.get().decimal("total");
                BigDecimal after=before.subtract(g.decimal("score")).add(input.score());
                BigDecimal pass=exam.decimal("passScore");
                result.with("before",before).with("after",after)
                    .with("passChanged",(before.compareTo(pass)>=0)!=(after.compareTo(pass)>=0));
            }
            String hash=Crypto.digest(String.join("|",String.valueOf(Actor.userId()),String.valueOf(itemId),
                g.str("version"),exam.str("resultsVersion"),exam.str("status"),input.score().stripTrailingZeros().toPlainString(),
                Crypto.digest(reason),Crypto.digest(note)));
            result.with("previewHash",hash);
            if(!preview&&!hash.equals(input.previewHash()))throw Problem.conflict("请重新预览改分影响并确认");
        }
        if(preview)return result;
        long uid=Actor.userId();
        db.update("""
            update grading_record set score=?,status='GRADED',version=version+1,comment_text=?,graded_by=?
            where item_id=?
            """,input.score(),note,uid,itemId);
        db.update("""
            insert into grading_history(item_id,version,old_score,new_score,reason,comment_text,graded_by) values(?,?,?,?,?,?,?)
            """,itemId,g.num("version")+1,g.get("score"),input.score(),reason,note,uid);
        grading.total(attempt);
        audit.record("MANUAL_GRADE",itemId,"分值 "+Objects.toString(g.get("score"),"待评")+" → "+input.score()+"，"+reason);
        workflow.revised(exam);
        return result.with("version",g.num("version")+1);
    }
}
