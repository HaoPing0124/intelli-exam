package cn.intelliexam.delivery;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/operations/events")
public class DeliveryAdmin {
    private final Db db;
    private final Audit audit;
    public DeliveryAdmin(Db db,Audit audit){this.db=db;this.audit=audit;}

    @GetMapping
    Api<Row> list(@RequestParam(defaultValue="DEAD") String status,@RequestParam(defaultValue="1") int page,
                  @RequestParam(defaultValue="20") int size){
        Actor.require("exam.operate");
        Problem.require(Set.of("DEAD","PENDING","SENDING","SENT").contains(status),"未知投递状态");
        var items=db.page("""
            select o.event_id,o.aggregate_id,o.version,o.topic,o.occurred_at,o.trace_id,o.status,o.tries,o.next_at,
                   o.sent_at,o.last_error,p.processed_at
            from outbox_event o left join processed_event p on p.event_id=o.event_id
            where o.status=? order by o.occurred_at desc,o.event_id
            """,page,size,status);
        var summary=db.list("select status,count(*) n from outbox_event group by status");
        return Api.ok(new Row().with("summary",summary).with("events",items)
            .with("overdue",db.count("select count(*) from exam_attempt where status='IN_PROGRESS' and deadline_at<=utc_timestamp(3)"))
            .with("ungraded",db.count("select count(*) from exam_attempt where status='SUBMITTED'")));
    }
    public record Replay(String reason){}
    @PostMapping("/{id}/replay")
    @Transactional
    public Api<Void> replay(@PathVariable String id,@RequestBody Replay body){
        Actor.require("exam.operate");
        Problem.require(body.reason()!=null&&!body.reason().isBlank()&&body.reason().length()<=300,"请填写重放原因");
        var event=db.one("select topic,status from outbox_event where event_id=? for update",id);
        if(!"DEAD".equals(event.str("status"))||db.count("select count(*) from processed_event where event_id=?",id)>0)
            throw Problem.conflict("只能重放尚未处理的死信");
        if(!Set.of("attempt.submitted.v1","grade.completed.v1").contains(event.str("topic")))
            throw Problem.conflict("请先在模型任务中核实供应商调用结果");
        db.update("update outbox_event set status='PENDING',next_at=utc_timestamp(3),tries=0,lease_id=null where event_id=?",id);
        audit.record("OUTBOX_REPLAY",id,body.reason());
        return Api.done();
    }
}
