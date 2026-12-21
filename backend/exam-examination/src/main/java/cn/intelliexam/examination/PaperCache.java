package cn.intelliexam.examination;

import cn.intelliexam.common.Problem;
import cn.intelliexam.examination.StudentSheet.Sheet;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.LongFunction;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import static cn.intelliexam.examination.PaperCacheSettings.Mode.*;

@Component
@EnableConfigurationProperties(PaperCacheSettings.class)
class PaperCache {
    private static final JsonMapper JSON=JsonMapper.builder()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private record Entry(Sheet sheet,int weight){}
    private final Cache<Long,Entry> local;
    private final Cache<Long,Boolean> missing=Caffeine.newBuilder().maximumSize(1024)
        .expireAfterWrite(Duration.ofSeconds(3)).build();
    private final ConcurrentMap<Long,CompletableFuture<Sheet>> pending=new ConcurrentHashMap<>();
    private final Semaphore loads;
    private final PaperCacheSettings settings;
    private final PaperRedis redis;
    private final MeterRegistry meters;

    PaperCache(PaperCacheSettings settings,PaperRedis redis,MeterRegistry meters){
        this.settings=settings;
        this.redis=redis;
        this.meters=meters;
        loads=new Semaphore(settings.maxLoads());
        local=Caffeine.newBuilder().maximumWeight(settings.maxBytes()).expireAfterWrite(settings.localTtl())
            .weigher((Long id,Entry entry)->entry.weight()).build();
    }

    void count(String tier,String result){
        meters.counter("ie.paper.cache","tier",tier,"result",result).increment();
    }

    Sheet read(long id,long remaining,boolean warm,LongFunction<Sheet> source){
        Problem.require(id>0,"试卷版本无效");
        if(settings.mode()==OFF)return origin(id,source);
        if(missing.getIfPresent(id)!=null){
            count("local","negative");
            throw Problem.missing();
        }
        if(!warm&&settings.mode()==TWO_LEVEL){
            var hit=local.getIfPresent(id);
            count("local",hit==null?"miss":"hit");
            if(hit!=null)return hit.sheet();
        }
        // 不在 Map 锁内执行网络 I/O。跟随请求有独立等待上限，超时不会取消发起者。
        var mine=new CompletableFuture<Sheet>();
        var current=pending.putIfAbsent(id,mine);
        try{
            if(current!=null){
                count("local","joined");
                return current.get(settings.waitTimeout().toMillis(),TimeUnit.MILLISECONDS);
            }
            // 上个请求可能恰好在 putIfAbsent 之前完成。
            var hit=warm?null:local.getIfPresent(id);
            var sheet=hit==null?resolve(id,remaining,source):hit.sheet();
            mine.complete(sheet);
            return sheet;
        }catch(ExecutionException ex){
            if(ex.getCause() instanceof RuntimeException cause)throw cause;
            throw new IllegalStateException(ex.getCause());
        }catch(TimeoutException ex){
            throw busy();
        }catch(InterruptedException ex){
            Thread.currentThread().interrupt();
            var error=busy();
            mine.completeExceptionally(error);
            throw error;
        }catch(RuntimeException|Error ex){
            mine.completeExceptionally(ex);
            throw ex;
        }finally{
            if(current==null)pending.remove(id,mine);
        }
    }

    private Sheet resolve(long id,long remaining,LongFunction<Sheet> source) throws InterruptedException{
        long until=System.nanoTime()+settings.waitTimeout().toNanos();
        String lease=id+":"+UUID.randomUUID();
        boolean held=false;
        try{
            try{
                var hit=lookup(id,remaining,true);
                if(hit!=null)return hit;
                while(!(held=redis.acquire(id,lease,settings.maxLoads()))){
                    if(System.nanoTime()>=until)throw busy();
                    Thread.sleep(ThreadLocalRandom.current().nextInt(10,26));
                    hit=lookup(id,remaining,false);
                    if(hit!=null)return hit;
                    if(System.nanoTime()>=until)throw busy();
                }
                hit=lookup(id,remaining,false);
                if(hit!=null)return hit;
            }catch(DataAccessException unavailable){
                count("redis","error");
                // 只捕获 Redis 操作。SQL 失败不能被当成缓存故障再次回源。
            }
            if(!loads.tryAcquire(Math.max(0,until-System.nanoTime()),TimeUnit.NANOSECONDS))throw busy();
            Sheet sheet;
            try{
                sheet=origin(id,source);
            }catch(Problem ex){
                if(ex.status()==404)missing.put(id,true);
                throw ex;
            }finally{
                loads.release();
            }
            String value=JSON.writeValueAsString(sheet);
            remember(id,sheet,value);
            if(held)try{
                redis.put(id,value,remaining);
            }catch(DataAccessException unavailable){count("redis","error");}
            return sheet;
        }finally{
            if(held)try{
                redis.release(lease);
            }catch(DataAccessException unavailable){count("redis","error");}
        }
    }

    private Sheet origin(long id,LongFunction<Sheet> source){
        count("origin","load");
        try{return source.apply(id);}
        catch(RuntimeException ex){count("origin","error");throw ex;}
    }

    private Sheet lookup(long id,long remaining,boolean first){
        String value=redis.get(id,remaining);
        if(value!=null){
            try{
                Sheet sheet=JSON.readValue(value,Sheet.class);
                if(sheet!=null&&String.valueOf(id).equals(sheet.versionId())&&!sheet.items().isEmpty()){
                    remember(id,sheet,value);
                    count("redis",first?"hit":"recheck");
                    return sheet;
                }
            }catch(JacksonException invalid){
                // 不记录原值和异常正文，避免将不可信的 Redis 内容写入日志。
            }
            if(first)count("redis","invalid");
        }
        if(first)count("redis","miss");
        return null;
    }

    private void remember(long id,Sheet sheet,String value){
        if(settings.mode()==TWO_LEVEL)
            local.put(id,new Entry(sheet,value.getBytes(StandardCharsets.UTF_8).length));
    }

    private Problem busy(){
        count("origin","timeout");
        return Problem.unavailable("试卷加载繁忙，请稍后重试");
    }

    void evict(long id){
        local.invalidate(id);
        missing.invalidate(id);
    }

    void invalidate(long id){
        if(settings.mode()==OFF)return;
        evict(id);
        try{redis.invalidate(id);}
        catch(DataAccessException ex){count("redis","error");}
    }
}
