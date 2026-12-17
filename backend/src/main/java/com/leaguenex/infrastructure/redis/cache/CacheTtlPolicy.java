package com.leaguenex.infrastructure.redis.cache;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * Applies randomized TTL jitter to prevent synchronized mass expiration (cache avalanche).
 */
@Component
public class CacheTtlPolicy {

    private final RedisProperties properties;

    public CacheTtlPolicy(RedisProperties properties) {
        this.properties = properties;
    }

    public Duration withJitter(Duration baseTtl) {
        long baseSeconds = Math.max(1L, baseTtl.getSeconds());
        int jitterPct = Math.max(0, Math.min(50, properties.getCache().getJitterPercent()));
        if (jitterPct == 0) {
            return Duration.ofSeconds(baseSeconds);
        }
        long maxDelta = Math.max(1L, (baseSeconds * jitterPct) / 100L);
        long offset = ThreadLocalRandom.current().nextLong(-maxDelta, maxDelta + 1);
        return Duration.ofSeconds(Math.max(1L, baseSeconds + offset));
    }

    public Duration defaultTtlWithJitter() {
        return withJitter(Duration.ofSeconds(properties.getCache().getDefaultTtlSeconds()));
    }

    public Duration negativeTtl() {
        return Duration.ofSeconds(Math.max(5L, properties.getCache().getNegativeTtlSeconds()));
    }
}
