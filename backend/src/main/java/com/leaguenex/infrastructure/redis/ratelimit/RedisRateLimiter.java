package com.leaguenex.infrastructure.redis.ratelimit;

import com.leaguenex.infrastructure.redis.cache.CacheKeyGenerator;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Atomic Lua-backed distributed rate limiter with conservative local fallback for auth endpoints.
 */
@Service
public class RedisRateLimiter {

    private static final DefaultRedisScript<List> COUNTER_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1]) "
                    + "if current == 1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end "
                    + "local ttl = redis.call('TTL', KEYS[1]) "
                    + "return {current, ttl}",
            List.class
    );

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final CacheKeyGenerator keyGenerator;
    private final RedisProperties properties;
    private final RedisMetrics metrics;
    private final ConcurrentHashMap<String, LocalWindow> localFallback = new ConcurrentHashMap<>();

    public RedisRateLimiter(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            CacheKeyGenerator keyGenerator,
            RedisProperties properties,
            RedisMetrics metrics
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.keyGenerator = keyGenerator;
        this.properties = properties;
        this.metrics = metrics;
    }

    public RateLimitDecision check(String policy, String identity, int limit, int windowSeconds, boolean conservativeFallback) {
        if (!properties.getRateLimit().isEnabled()) {
            return new RateLimitDecision(true, limit, 0);
        }
        String key = keyGenerator.rateLimitKey(policy, identity);
        StringRedisTemplate template = properties.isEnabled() ? redisTemplateProvider.getIfAvailable() : null;
        if (template != null) {
            try {
                List<?> result = template.execute(
                        COUNTER_SCRIPT,
                        Collections.singletonList(key),
                        String.valueOf(windowSeconds)
                );
                if (result != null && result.size() >= 2) {
                    long count = ((Number) result.get(0)).longValue();
                    long ttl = Math.max(1L, ((Number) result.get(1)).longValue());
                    if (count <= limit) {
                        metrics.recordRateLimitAllowed();
                        return new RateLimitDecision(true, Math.max(0, limit - (int) count), 0);
                    }
                    metrics.recordRateLimitBlocked();
                    return new RateLimitDecision(false, 0, ttl);
                }
            } catch (Exception ex) {
                // Fall through to local fallback policy
            }
        }

        if (!conservativeFallback) {
            return new RateLimitDecision(true, limit, 0);
        }

        long nowSec = System.currentTimeMillis() / 1000L;
        if (localFallback.size() > 10_000) {
            localFallback.entrySet().removeIf(e -> e.getValue().expiresAtSec <= nowSec);
        }
        LocalWindow window = localFallback.compute(key, (k, existing) -> {
            if (existing == null || existing.expiresAtSec <= nowSec) {
                return new LocalWindow(nowSec + windowSeconds);
            }
            return existing;
        });
        int count = window.count.incrementAndGet();
        if (count <= limit) {
            return new RateLimitDecision(true, Math.max(0, limit - count), 0);
        }
        return new RateLimitDecision(false, 0, Math.max(1L, window.expiresAtSec - nowSec));
    }

    public record RateLimitDecision(boolean allowed, int remaining, long retryAfterSeconds) {}

    private static final class LocalWindow {
        final long expiresAtSec;
        final AtomicInteger count = new AtomicInteger(0);

        LocalWindow(long expiresAtSec) {
            this.expiresAtSec = expiresAtSec;
        }
    }
}
