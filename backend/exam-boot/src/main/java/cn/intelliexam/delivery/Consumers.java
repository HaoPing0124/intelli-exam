package cn.intelliexam.delivery;

import cn.intelliexam.common.*;
import cn.intelliexam.grading.GradeService;
import cn.intelliexam.analysis.AnalysisEvents;
import com.rabbitmq.client.Channel;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class Consumers {
    private static final Logger log=LoggerFactory.getLogger(Consumers.class);
    private final Db db;
    private final Json json;
    private final GradeService grading;
    private final AnalysisEvents analysis;
    private final EventRelay relay;
    private final TransactionTemplate tx;

    public Consumers(Db db,Json json,GradeService grading,AnalysisEvents analysis,EventRelay relay,TransactionTemplate tx){
        this.db=db;this.json=json;this.grading=grading;this.analysis=analysis;this.relay=relay;this.tx=tx;
    }
    @RabbitListener(queues="ie.grade",concurrency="${ie.delivery.grading-workers:2}",ackMode="MANUAL")
    public void grade(Message message,Channel channel)throws IOException{handle(message,channel,"ie.grade");}

    @RabbitListener(queues="ie.stats",concurrency="${ie.delivery.stats-workers:1}",ackMode="MANUAL")
    public void stats(Message message,Channel channel)throws IOException{handle(message,channel,"ie.stats");}

    private void handle(Message message,Channel channel,String consumer)throws IOException{
        long tag=message.getMessageProperties().getDeliveryTag();
        EventRelay.Envelope event;
        try{
            event=json.read(new String(message.getBody(),StandardCharsets.UTF_8),EventRelay.Envelope.class);
            if(event==null||event.eventId()==null||!event.eventId().equals(message.getMessageProperties().getMessageId()))
                throw Problem.bad("事件标识不匹配");
        }catch(RuntimeException bad){channel.basicReject(tag,false);return;}
        try{
            tx.executeWithoutResult(s->{
                var row=db.one("select * from outbox_event where event_id=? for update",event.eventId());
                if(!consumer.equals(Queues.TOPICS.get(row.str("topic")))||!row.str("aggregateId").equals(event.aggregateId())
                    ||row.num("version")!=event.version())throw Problem.bad("消息与事件不符");
                if("DEAD".equals(row.str("status")))return;
                try(var scope=MDC.putCloseable("ieTrace",row.str("traceId"))){
                    if(db.count("select count(*) from processed_event where consumer=? and event_id=?",consumer,event.eventId())>0)return;
                    long id=row.id("aggregateId");
                    db.update("insert into processed_event(consumer,event_id,aggregate_id,version) values(?,?,?,?)",
                        consumer,event.eventId(),id,event.version());
                    if(consumer.equals("ie.grade"))grading.grade(id,event.version());
                    else analysis.completed(id,event.version());
                }
            });
        }catch(RuntimeException ex){
            log.warn("消费失败，事件 {}，类型 {}",event.eventId(),ex.getClass().getSimpleName());
            try{
                var row=db.find("select tries from outbox_event where event_id=?",event.eventId());
                if(row.isEmpty()||ex instanceof Problem p&&p.status()==400||
                    relay.fail(event.eventId(),null,row.get().num("tries"),ex.getClass().getSimpleName())){
                    channel.basicReject(tag,false);return;
                }
            }catch(RuntimeException unavailable){channel.basicNack(tag,false,true);return;}
        }
        // 成功分支在事务提交以后确认。失败分支在重试任务已持久化后确认。
        channel.basicAck(tag,false);
    }
}
