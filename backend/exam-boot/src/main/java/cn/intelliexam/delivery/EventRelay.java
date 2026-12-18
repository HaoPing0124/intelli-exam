package cn.intelliexam.delivery;

import cn.intelliexam.common.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 先租用一批任务，提交短事务后再等待代理确认，避免网络故障耗尽数据库连接。 */
@Component
public class EventRelay {
    public record Envelope(String eventId,String aggregateId,int version,Instant occurredAt,String traceId){}
    private static final Logger log=LoggerFactory.getLogger(EventRelay.class);
    private final RabbitTemplate broker;
    private final TransactionTemplate tx;
    private final Json json;
    private final Db db;
    private final int limit;
    public EventRelay(RabbitTemplate broker,TransactionTemplate tx,Json json,Db db,@Value("${ie.delivery.max-tries:8}") int limit){
        this.broker=broker;this.tx=tx;this.json=json;this.db=db;this.limit=Math.max(1,limit);
    }
    private List<Row> claim(String lease){
        return tx.execute(status->{
            var items=db.list("""
                select event_id,aggregate_id,version,topic,occurred_at,trace_id,tries from outbox_event
                where status in ('PENDING','SENDING') and next_at<=utc_timestamp(3)
                order by next_at,event_id limit 64 for update skip locked
                """);
            db.batch("""
                update outbox_event set lease_id=?,status='SENDING',tries=tries+1,
                    next_at=timestampadd(second,30,utc_timestamp(3)) where event_id=?
                """,items.stream().map(r->new Object[]{lease,r.str("eventId")}).toList());
            return items;
        });
    }

    @Scheduled(fixedDelayString="${ie.delivery.delay:250}")
    public void send(){
        String lease=UUID.randomUUID().toString();
        var rows=claim(lease);
        if(rows.isEmpty())return;
        Map<String,CorrelationData> pending=new HashMap<>();
        String failure=null;
        for(var r:rows){
            String event=r.str("eventId");
            var ref=new Envelope(event,r.str("aggregateId"),r.num("version"),r.time("occurredAt"),r.str("traceId"));
            var msg=MessageBuilder.withBody(json.write(ref).getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json").setDeliveryMode(MessageDeliveryMode.PERSISTENT).setMessageId(event).build();
            var confirm=new CorrelationData(event+":"+lease);
            try{
                broker.send("ie.events",r.str("topic"),msg,confirm);
                pending.put(event,confirm);
            }catch(RuntimeException ex){failure=ex.getClass().getSimpleName();break;}
        }
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        List<Object[]> sent=new ArrayList<>();
        for(var r:rows){
            String id=r.str("eventId");
            var receipt=pending.get(id);
            String error=failure;
            if(receipt!=null)try{
                var result=receipt.getFuture().get(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS);
                if(result.isAck()&&receipt.getReturned()==null){
                    sent.add(new Object[]{id,lease});
                    continue;
                }
                error=receipt.getReturned()!=null?"UNROUTABLE":"NACK";
            }catch(InterruptedException e){Thread.currentThread().interrupt();return;}
            catch(Exception ex){error=ex.getClass().getSimpleName();}
            fail(id,lease,r.num("tries")+1,error);
        }
        db.batch("""
            update outbox_event set status='SENT',sent_at=utc_timestamp(3),lease_id=null,last_error=null
            where event_id=? and lease_id=? and status='SENDING'
            """,sent);
    }

    /** 消费可能早于发布方收到 ACK；清除租约后，迟到的 ACK 就不能改写重试状态。 */
    boolean fail(String id,String lease,int tries,String reason){
        boolean dead=tries>=limit;
        int seconds=1<<Math.min(tries,8);
        int n=db.update("""
            update outbox_event set status=?,last_error=?,next_at=timestampadd(second,?,utc_timestamp(3)),lease_id=null
            where event_id=? and (lease_id=? or ? is null) and status in ('SENDING','SENT')
            """,dead?"DEAD":"PENDING",reason,seconds,id,lease,lease);
        if(dead&&n==1)log.error("投递达到重试上限，事件 {}，原因 {}",id,reason);
        return dead;
    }

    @Scheduled(fixedDelay=30000)
    public void reconcile(){
        // 仅自动补发幂等的评分和统计，不对调用结果未知的外部模型任务盲目重发。
        for(var r:db.list("""
            select e.event_id,e.tries from outbox_event e left join processed_event p on p.event_id=e.event_id
            where e.status='SENT' and e.sent_at<timestampadd(minute,-3,utc_timestamp(3)) and p.event_id is null
              and e.topic in ('attempt.submitted.v1','grade.completed.v1') limit 50
            """))fail(r.str("eventId"),null,r.num("tries"),"UNCONFIRMED_CONSUMER");
    }
}
