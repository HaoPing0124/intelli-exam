package cn.intelliexam.analysis;

import cn.intelliexam.common.Db;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** MQ 处理器负责业务版本去重。每次成绩变化只失效临时统计，查询时再合并重建，避免每条消息全卷扫描。 */
@Service
public class AnalysisEvents {
    private final Db db;
    public AnalysisEvents(Db db){this.db=db;}

    @Transactional(propagation=Propagation.MANDATORY)
    public void completed(long attemptId,int version){
        db.update("""
            insert into exam_statistics(exam_id,results_version,generation)
            select s.exam_id,0,1 from exam_score s where s.attempt_id=? and s.version=?
            on duplicate key update generation=generation+1,computed_at=null,content_json=null
            """,attemptId,version);
    }
}
