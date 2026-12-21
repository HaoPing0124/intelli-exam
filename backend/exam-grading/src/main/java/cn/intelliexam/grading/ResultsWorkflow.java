package cn.intelliexam.grading;

import cn.intelliexam.common.*;
import cn.intelliexam.examination.ExamAccess;
import cn.intelliexam.security.Audit;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;

@Service
public class ResultsWorkflow {
    private final Db db;
    private final ExamAccess access;
    private final Audit audit;
    private final ApplicationEventPublisher publisher;
    public ResultsWorkflow(Db db,ExamAccess access,Audit audit,ApplicationEventPublisher publisher){
        this.db=db;this.access=access;this.audit=audit;this.publisher=publisher;
    }
    static final Set<String> CLOSED=Set.of("ENDED","GRADING","READY","PUBLISHED","ARCHIVED");
    private static final String UNFINISHED="""
        select 1 from exam_attempt a left join exam_score s on s.attempt_id=a.id
        where a.exam_id=e.id and (a.status<>'GRADED' or s.attempt_id is null)
        """;

    /** 批量状态推进不参与作答事务。正式公布前还会在考试锁内重新核验。 */
    @Scheduled(fixedDelayString="${grading.transition-ms:2000}")
    public void transition(){
        db.update("update exam set status='GRADING' where status='ENDED' order by id limit 100");
        db.update("update exam e set status='READY' where status='GRADING' and not exists ("+
            UNFINISHED+") order by id limit 100");
    }
    static void editable(Row e){
        if(!CLOSED.contains(e.str("status"))||"ARCHIVED".equals(e.str("status")))
            throw Problem.conflict("请在收卷完成后、归档前阅卷");
    }
    static boolean published(Row e){return "PUBLISHED".equals(e.str("status"));}

    @Transactional
    public Row publish(long examId,Integer expected){
        var e=access.teacher(examId,"grading.manage",true);
        editable(e);
        if(published(e)||expected!=null&&expected!=e.num("resultsVersion"))
            throw Problem.conflict("成绩版本已变化，请刷新");
        if(db.count("select count(*) from exam e where e.id=? and exists ("+UNFINISHED+")",examId)>0
            ||db.count("select count(*) from exam_candidate where exam_id=? and enabled=1 and status not in ('GRADED','ABSENT')",examId)>0)
            throw new Problem(409,"GRADING_INCOMPLETE","尚未完成全部有效作答的阅卷或缺考核对");
        return commit(e,false);
    }

    /** 已公布成绩改分后在同一事务刷新成绩版本及衍生数据。 */
    void revised(Row e){
        if(published(e))commit(e,true);
        else db.update("update exam set results_version=results_version+1 where id=?",e.id());
    }
    private Row commit(Row e,boolean correction){
        int version=e.num("resultsVersion")+1;
        db.update("""
            update exam set results_version=?,results_at=coalesce(results_at,utc_timestamp(3)),status='PUBLISHED'
            where id=?
            """,version,e.id());
        publisher.publishEvent(new ResultsPublished(e.id(),version));
        access.notifyAllCandidates(e.id(),correction?"成绩复核完成":"成绩已公布",
            e.str("title")+"，可在考试成绩页按开放时间查看，版本 "+version+"。");
        audit.record(correction?"SCORES_REVISED":"SCORES_PUBLISH",e.id(),"版本 "+version);
        return new Row().with("examId",e.str("id")).with("resultsVersion",version);
    }
    @Transactional
    public void archive(long examId,int expected){
        var e=access.teacher(examId,"grading.manage",true);
        if(!published(e)||e.num("resultsVersion")!=expected)throw Problem.conflict("只能归档已公布且版本一致的考试");
        db.update("update exam set status='ARCHIVED' where id=?",examId);
        audit.record("EXAM_ARCHIVE",examId,"保留成绩与评分历史");
    }
}
