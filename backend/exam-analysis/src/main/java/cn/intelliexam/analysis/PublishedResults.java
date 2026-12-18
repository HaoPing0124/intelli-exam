package cn.intelliexam.analysis;

import cn.intelliexam.common.Db;
import cn.intelliexam.grading.ResultsPublished;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 与成绩发布同一事务。按最终有效作答汇总，重评只增加来源版本，旧版保留用于追溯。 */
@Service
public class PublishedResults {
    private final Db db;
    public PublishedResults(Db db){this.db=db;}

    private static final String LOSS="""
        select s.user_id,p.question_version_id,e.course_id,g.item_id,g.score,p.points
        from final_score s join exam e on e.id=s.exam_id
        join grading_record g on g.attempt_id=s.attempt_id
        join paper_question p on g.paper_question_id=p.id
        where s.exam_id=? and g.score<p.points
        """;

    @EventListener
    @Transactional(propagation=Propagation.MANDATORY)
    public void publish(ResultsPublished event){
        long id=event.examId();
        int version=event.version();
        db.update("""
            insert into exam_statistics(exam_id,results_version) values(?,?)
            on duplicate key update content_json=null,computed_at=null,generation=generation+1
            """,id,version);
        // 一份笔记跨场次保留。再次失分时重新纳入复习，单场勘误不会清除掌握标记和复习进度。
        db.update("""
            insert into wrong_question(user_id,question_version_id,course_id,last_exam_id,due_at)
            select s.user_id,s.question_version_id,s.course_id,?,utc_timestamp(3) from (
            """+LOSS+"""
            ) s order by s.user_id,s.question_version_id
            on duplicate key update
              mastered=if(last_exam_id<>?,0,mastered),
              review_stage=if(last_exam_id<>?,0,review_stage),
              due_at=if(last_exam_id<>?,utc_timestamp(3),due_at),
              version=version+1,last_exam_id=?
            """,id,id,id,id,id,id);
        db.update("""
            insert into wrong_source(wrong_id,exam_id,results_version,item_id,score,points)
            select w.id,?,?,s.item_id,s.score,s.points from (
            """+LOSS+"""
            ) s join wrong_question w on w.user_id=s.user_id and w.question_version_id=s.question_version_id
            on duplicate key update item_id=s.item_id,score=s.score,points=s.points
            """,id,version,id);
    }
}
