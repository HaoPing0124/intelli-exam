package cn.intelliexam.delivery;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.*;
import org.springframework.amqp.core.Queue;

@Configuration
public class Queues {
    public static final Map<String,String> TOPICS=Map.of(
        "attempt.submitted.v1","ie.grade", "grade.completed.v1","ie.stats",
        "rubric.requested.v1","ie.ai.review","report.requested.v1","ie.ai.report");
    @Bean
    Declarables durableRoutes(){
        var exchange=new TopicExchange("ie.events",true,false);
        var dead=new TopicExchange("ie.dead",true,false);
        List<Declarable> declarations=new ArrayList<>(List.of(exchange,dead));
        TOPICS.forEach((key,name)->{
            Queue queue=QueueBuilder.durable(name).deadLetterExchange("ie.dead").deadLetterRoutingKey(key).build();
            Queue failed=QueueBuilder.durable(name+".dead").build();
            declarations.addAll(List.of(queue,failed,BindingBuilder.bind(queue).to(exchange).with(key),
                BindingBuilder.bind(failed).to(dead).with(key)));
        });
        return new Declarables(declarations);
    }
}
