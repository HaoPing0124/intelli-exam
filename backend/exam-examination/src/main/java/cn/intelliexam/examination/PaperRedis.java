package cn.intelliexam.examination;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** 仅负责 Redis 命令。所有脚本只访问一个键，Redis 集群无需跨槽事务。 */
@Component
class PaperRedis {
    static final String CHANNEL="ie:v2:paper:invalidate";
    private static final String LEASES="ie:v2:paper:loads";
    // Redis 时间避免各节点时钟偏差。一个版本最多占一席，所有实例所有版本共用上限。
    // 每个成员使用独立随机后缀，旧持有者不能释放新持有者的席位。
    private static final DefaultRedisScript<Long> ACQUIRE=new DefaultRedisScript<>("""
        local now=tonumber(redis.call('TIME')[1])
        redis.call('ZREMRANGEBYSCORE',KEYS[1],'-inf',now)
        if redis.call('ZCARD',KEYS[1])>=tonumber(ARGV[1]) then return 0 end
        for _,lease in ipairs(redis.call('ZRANGE',KEYS[1],0,-1)) do
            if string.sub(lease,1,string.len(ARGV[2]))==ARGV[2] then return 0 end
        end
        redis.call('ZADD',KEYS[1],now+60,ARGV[3])
        redis.call('EXPIRE',KEYS[1],61)
        return 1
        """,Long.class);
    // 复用同一卷的另一场考试或加时，不能把更长的已有 TTL 缩短。
    private static final DefaultRedisScript<String> GET=new DefaultRedisScript<>("""
        local value=redis.call('GET',KEYS[1])
        if value and redis.call('TTL',KEYS[1])<=tonumber(ARGV[1]) then
            redis.call('EXPIRE',KEYS[1],ARGV[2])
        end
        return value
        """,String.class);

    private final StringRedisTemplate redis;
    PaperRedis(StringRedisTemplate redis){this.redis=redis;}

    static String key(long id){return "ie:v2:paper:"+id+":student:1";}
    static long ttl(long remaining){
        return Math.max(0,remaining)+ThreadLocalRandom.current().nextLong(60,361);
    }

    String get(long id,long remaining){
        return redis.execute(GET,List.of(key(id)),String.valueOf(Math.max(0,remaining)),String.valueOf(ttl(remaining)));
    }
    void put(long id,String value,long remaining){
        redis.opsForValue().set(key(id),value,Duration.ofSeconds(ttl(remaining)));
    }
    boolean acquire(long id,String lease,int max){
        return Long.valueOf(1).equals(redis.execute(ACQUIRE,List.of(LEASES),String.valueOf(max),id+":",lease));
    }
    void release(String lease){redis.opsForZSet().remove(LEASES,lease);}
    void invalidate(long id){
        redis.delete(key(id));
        redis.convertAndSend(CHANNEL,String.valueOf(id));
    }
}
