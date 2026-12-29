package com.leaguenex.infrastructure.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.leaguenex.infrastructure.redis.cache.CacheKeyGenerator;
import com.leaguenex.infrastructure.redis.cache.lock.DistributedCacheLock;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import com.leaguenex.infrastructure.redis.ratelimit.RedisRateLimiter;
import com.leaguenex.infrastructure.redis.ratelimit.RedisRateLimiter.RateLimitDecision;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisRateLimiterAndLockTest {

    @Test
    @SuppressWarnings("unchecked")
    void localFallbackEnforcesLimitWhenRedisUnavailable() {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        RedisProperties props = new RedisProperties();
        props.setEnabled(false);
        props.getRateLimit().setEnabled(true);
        RedisRateLimiter limiter = new RedisRateLimiter(provider, new CacheKeyGenerator(props), props, mock(RedisMetrics.class));

        RateLimitDecision first = limiter.check("api", "ip:127.0.0.1", 2, 60, true);
        RateLimitDecision second = limiter.check("api", "ip:127.0.0.1", 2, 60, true);
        RateLimitDecision third = limiter.check("api", "ip:127.0.0.1", 2, 60, true);

        assertThat(first.allowed()).isTrue();
        assertThat(first.remaining()).isEqualTo(1);
        assertThat(second.allowed()).isTrue();
        assertThat(second.remaining()).isEqualTo(0);
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfterSeconds()).isGreaterThanOrEqualTo(1L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void distributedLockHandlesNullTokenAndShutdownSafely() {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        DistributedCacheLock lock = new DistributedCacheLock(provider, mock(RedisMetrics.class));

        assertThat(lock.release("lock:test", null)).isFalse();
        lock.shutdown();
    }
}
