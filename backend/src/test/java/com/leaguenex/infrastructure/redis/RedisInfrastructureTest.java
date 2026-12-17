package com.leaguenex.infrastructure.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.redis.cache.CacheKeyGenerator;
import com.leaguenex.infrastructure.redis.cache.CacheTtlPolicy;
import com.leaguenex.infrastructure.redis.cache.RedisCacheService;
import com.leaguenex.infrastructure.redis.cache.lock.DistributedCacheLock;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.connection.RedisAvailabilityService;
import com.leaguenex.infrastructure.redis.health.RedisHealthIndicator;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import com.leaguenex.infrastructure.redis.pubsub.RedisPubSubPublisher;
import com.leaguenex.infrastructure.redis.ratelimit.RedisRateLimiter;
import com.leaguenex.infrastructure.redis.ratelimit.RedisRateLimiter.RateLimitDecision;
import com.leaguenex.infrastructure.redis.stream.RedisStreamPublisher;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Status;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisInfrastructureTest {

    @SuppressWarnings("unchecked")
    private ObjectProvider<StringRedisTemplate> emptyProvider() {
        return mock(ObjectProvider.class);
    }

    @Test
    void disabledRedisFallsBackToDatabaseAndReportsUp() {
        RedisProperties props = new RedisProperties();
        props.setEnabled(false);

        RedisMetrics metrics = new RedisMetrics(mock(ObjectProvider.class));
        RedisAvailabilityService availability = new RedisAvailabilityService(props, emptyProvider());
        CacheKeyGenerator keys = new CacheKeyGenerator(props);
        CacheTtlPolicy ttlPolicy = new CacheTtlPolicy(props);
        DistributedCacheLock lock = new DistributedCacheLock(emptyProvider(), metrics);
        RedisCacheService cache = new RedisCacheService(
                emptyProvider(), availability, lock, keys, ttlPolicy, props, metrics, new ObjectMapper());

        Optional<String> result = cache.getOrLoad("league", "1", String.class, () -> Optional.of("Premier League"));
        assertEquals(Optional.of("Premier League"), result);

        RedisHealthIndicator health = new RedisHealthIndicator(props, availability);
        assertEquals(Status.UP, health.health().getStatus());
        assertEquals("DISABLED", health.health().getDetails().get("redis"));

        RedisPubSubPublisher pubSub = new RedisPubSubPublisher(emptyProvider(), props, metrics, new ObjectMapper());
        assertFalse(pubSub.publish("live", "PING", Map.of()));

        RedisStreamPublisher stream = new RedisStreamPublisher(emptyProvider(), props, metrics);
        assertNull(stream.publish("ops", "EVENT", Map.of("k", "v")));
    }

    @Test
    void ttlPolicyAppliesBoundedJitter() {
        RedisProperties props = new RedisProperties();
        props.getCache().setJitterPercent(20);
        CacheTtlPolicy policy = new CacheTtlPolicy(props);

        Duration jittered = policy.withJitter(Duration.ofSeconds(100));
        assertTrue(jittered.getSeconds() >= 80 && jittered.getSeconds() <= 120);
    }

    @Test
    void rateLimiterEnforcesConservativeAuthFallbackWhenRedisDisabled() {
        RedisProperties props = new RedisProperties();
        props.setEnabled(false);
        RedisMetrics metrics = new RedisMetrics(mock(ObjectProvider.class));
        RedisRateLimiter limiter = new RedisRateLimiter(emptyProvider(), new CacheKeyGenerator(props), props, metrics);

        RateLimitDecision first = limiter.check("auth", "ip:127.0.0.1", 2, 60, true);
        RateLimitDecision second = limiter.check("auth", "ip:127.0.0.1", 2, 60, true);
        RateLimitDecision third = limiter.check("auth", "ip:127.0.0.1", 2, 60, true);

        assertTrue(first.allowed());
        assertTrue(second.allowed());
        assertFalse(third.allowed());
        assertTrue(third.retryAfterSeconds() >= 1);
    }
}
