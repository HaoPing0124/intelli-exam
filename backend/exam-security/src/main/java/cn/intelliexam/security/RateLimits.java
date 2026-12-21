package cn.intelliexam.security;

import cn.intelliexam.common.Problem;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class RateLimits {
    private static final DefaultRedisScript<Long> INCR = new DefaultRedisScript<>("""
        local n=redis.call('INCR',KEYS[1])
        if n==1 then redis.call('EXPIRE', KEYS[1],ARGV[1]) end
        return n
        """, Long.class);
    private final StringRedisTemplate redis;
    public RateLimits(StringRedisTemplate redis) { this.redis = redis; }

    public void check(String subject, String action, int max, int seconds) {
        long window = System.currentTimeMillis() / (seconds * 1000L);
        String key = "ie:v2:limit:" + subject + ":" + action + ":" + window;
        try {
            Long n = redis.execute(INCR, List.of(key), String.valueOf(seconds + 1));
            if (n == null || n > max) throw new Problem(429, "RATE_LIMIT", "操作过于频繁，请稍后再试");
        } catch (DataAccessException e) {
            throw Problem.unavailable("限流服务暂不可用");
        }
    }
}
