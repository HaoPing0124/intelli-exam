package cn.intelliexam.examination;

import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import static cn.intelliexam.examination.PaperCacheSettings.Mode.*;

@Component
class PaperInvalidation {
    record Changed(long versionId){}

    private final PaperCacheSettings settings;
    private final PaperCache cache;
    private final RedisMessageListenerContainer listener;

    PaperInvalidation(PaperCacheSettings settings,PaperCache cache,
                      @Qualifier("paperListener") RedisMessageListenerContainer listener){
        this.settings=settings;
        this.cache=cache;
        this.listener=listener;
    }

    @Bean
    static RedisMessageListenerContainer paperListener(RedisConnectionFactory factory,PaperCache cache){
        var listener=new RedisMessageListenerContainer();
        listener.setConnectionFactory(factory);
        listener.setAutoStartup(false);
        listener.addMessageListener((message,pattern)->{
            try{
                cache.evict(Long.parseLong(new String(message.getBody(),StandardCharsets.UTF_8)));
            }catch(NumberFormatException ex){cache.count("redis","invalid");}
        },new ChannelTopic(PaperRedis.CHANNEL));
        return listener;
    }

    // 首次订阅失败可在下轮重试，不让可选缓存影响应用启动。
    @Scheduled(fixedDelay=15000)
    void subscribe(){
        if(settings.mode()!=TWO_LEVEL||listener.isRunning())return;
        try{listener.start();}
        catch(RuntimeException ex){cache.count("redis","error");}
    }

    @TransactionalEventListener
    void changed(Changed event){
        cache.invalidate(event.versionId());
    }
}
