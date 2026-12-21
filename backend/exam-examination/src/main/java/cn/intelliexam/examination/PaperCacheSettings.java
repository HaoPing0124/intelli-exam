package cn.intelliexam.examination;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("ie.paper-cache")
record PaperCacheSettings(@DefaultValue("OFF") Mode mode,
                          @DefaultValue("33554432") long maxBytes,
                          @DefaultValue("90s") Duration localTtl,
                          @DefaultValue("4") int maxLoads,
                          @DefaultValue("500ms") Duration waitTimeout,
                          @DefaultValue("true") boolean warmup){
    enum Mode { OFF, REDIS, TWO_LEVEL }

    PaperCacheSettings{
        if(maxBytes<1||localTtl.toMillis()<1||maxLoads<1||maxLoads>128||waitTimeout.toMillis()<1)
            throw new IllegalArgumentException("请检查 ie.paper-cache 容量、超时及回源并发数（1 至 128）");
    }
}
