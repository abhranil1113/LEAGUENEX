package com.leaguenex.infrastructure.redis.cache.lock;

import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Duration;
import java.util.Collections;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Atomic distributed lock using SET NX EX and a Lua ownership-verified release script.
 */
@Component
public class DistributedCacheLock {

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisMetrics metrics;

    public DistributedCacheLock(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RedisMetrics metrics
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.metrics = metrics;
    }

    public String tryAcquire(String lockKey, Duration ttl) {
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return null;
        }
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = template.opsForValue().setIfAbsent(lockKey, token, ttl);
            if (Boolean.TRUE.equals(acquired)) {
                return token;
            }
            metrics.recordLockFailure();
            return null;
        } catch (Exception ex) {
            metrics.recordLockFailure();
            return null;
        }
    }

    public boolean release(String lockKey, String token) {
        if (token == null) {
            return false;
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return false;
        }
        try {
            Long result = template.execute(RELEASE_SCRIPT, Collections.singletonList(lockKey), token);
            return result != null && result > 0L;
        } catch (Exception ex) {
            return false;
        }
    }
}
