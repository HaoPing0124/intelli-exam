package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.UUID;

@Service
public class Outbox {
    private final Db db;
    public Outbox(Db db){this.db=db;}
    /** 必须加入业务事务，杜绝业务提交但事件未入库。消息只含业务引用。 */
    @Transactional(propagation=Propagation.MANDATORY)
    public String append(String topic,long aggregate,int version){
        String event=UUID.randomUUID().toString();
        db.update("""
            insert into outbox_event(event_id,aggregate_id,version,topic,occurred_at,trace_id,next_at)
            values(?,?,?,?,utc_timestamp(3),?,utc_timestamp(3))
            """,event,aggregate,version,topic,TraceFilter.id());
        return event;
    }
}
