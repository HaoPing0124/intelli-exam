package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class DeadlineWorker {
    private static final Logger log=LoggerFactory.getLogger(DeadlineWorker.class);
    private final Db db;
    private final TransactionTemplate tx;
    private final AttemptLocks locks;
    private final Submission submission;
    public DeadlineWorker(Db db,TransactionTemplate tx,AttemptLocks locks,Submission submission){
        this.db=db;this.tx=tx;this.locks=locks;this.submission=submission;
    }
    // 索引只找候选任务。每行短事务内跳过已锁记录，重新检查截止版本和锁后时间。
    @Scheduled(fixedDelayString="${exam.sweep-ms:500}")
    public void sweep(){
        for(int i=0;i<8;i++){
            var tasks=db.list("""
                select id,exam_id,candidate_id,deadline_version from exam_attempt
                where status='IN_PROGRESS' and deadline_at<=utc_timestamp(3) order by deadline_at,id limit 80
                """);
            int closed=0;
            for(var task:tasks){
                try{
                    var done=tx.execute(s->{
                        var state=locks.due(task);
                        return state!=null&&submission.settle(state);
                    });
                    if(Boolean.TRUE.equals(done))closed++;
                }catch(RuntimeException ex){log.warn("截止任务等待重试，作答 {}，类型 {}",task.id(),ex.getClass().getSimpleName());}
            }
            if(tasks.size()<80||closed==0)break;
        }
    }

    @Scheduled(fixedDelay=1000)
    public void transition(){
        db.update("update exam set status='ACTIVE' where status='SCHEDULED' and starts_at<=utc_timestamp(3) order by starts_at limit 100");
        var exams=db.list("select id from exam where status='ACTIVE' and ends_at<=utc_timestamp(3) order by ends_at limit 50");
        for(var exam:exams)tx.executeWithoutResult(s->{
            var e=db.find("select ends_at from exam where id=? and status='ACTIVE' for update skip locked",exam.id());
            if(e.isEmpty()||db.now().isBefore(e.get().time("endsAt")))return;
            db.update("update exam_candidate set status='ABSENT' where exam_id=? and enabled=1 and attempts_used=0",exam.id());
            if(db.count("select count(*) from exam_attempt where exam_id=? and status='IN_PROGRESS'",exam.id())==0)
                db.update("update exam set status='ENDED' where id=?",exam.id());
        });
    }
}
