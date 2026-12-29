package com.leaguenex.infrastructure.redis.ratelimit;

import com.leaguenex.infrastructure.redis.cache.CacheKeyGenerator;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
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

    private static final DefaultRedisScript<List> SLIDING_WINDOW_SCRIPT = new DefaultRedisScript<>(
            "local key = KEYS[1] "
                    + "local now = tonumber(ARGV[1]) "
                    + "local windowMs = tonumber(ARGV[2]) "
                    + "local limit = tonumber(ARGV[3]) "
                    + "local member = ARGV[4] "
                    + "redis.call('ZREMRANGEBYSCORE', key, 0, now - windowMs) "
                    + "local count = redis.call('ZCARD', key) "
                    + "if count < limit then "
                    + "  redis.call('ZADD', key, now, member) "
                    + "  redis.call('PEXPIRE', key, windowMs) "
                    + "  return {1, limit - count - 1, math.ceil(windowMs / 1000)} "
                    + "else "
                    + "  local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES') "
                    + "  local retrySec = 1 "
                    + "  if oldest[2] then "
                    + "    retrySec = math.max(1, math.ceil((tonumber(oldest[2]) + windowMs - now) / 1000)) "
                    + "  end "
                    + "  return {0, 0, retrySec} "
                    + "end",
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
        long nowMs = System.currentTimeMillis();
        long nowSec = nowMs / 1000L;
        if (!properties.getRateLimit().isEnabled()) {
            return new RateLimitDecision(true, limit, 0, nowSec + windowSeconds);
        }
        String key = keyGenerator.rateLimitKey(policy, identity);
        StringRedisTemplate template = properties.isEnabled() ? redisTemplateProvider.getIfAvailable() : null;
        if (template != null) {
            try {
                long windowMs = Math.max(1L, windowSeconds) * 1000L;
                List<?> result = template.execute(
                        SLIDING_WINDOW_SCRIPT,
                        Collections.singletonList(key),
                        String.valueOf(nowMs),
                        String.valueOf(windowMs),
                        String.valueOf(limit),
                        nowMs + ":" + UUID.randomUUID()
                );
                if (result != null && result.size() >= 3) {
                    boolean allowed = ((Number) result.get(0)).longValue() == 1L;
                    int remaining = Math.max(0, ((Number) result.get(1)).intValue());
                    long retryAfterSec = Math.max(0L, ((Number) result.get(2)).longValue());
                    if (allowed) {
                        metrics.recordRateLimitAllowed();
                        return new RateLimitDecision(true, remaining, 0, nowSec + windowSeconds);
                    }
                    metrics.recordRateLimitBlocked();
                    return new RateLimitDecision(false, 0, Math.max(1L, retryAfterSec), nowSec + Math.max(1L, retryAfterSec));
                }
            } catch (Exception ex) {
                // Fall through to local fallback policy
            }
        }

        if (!conservativeFallback) {
            return new RateLimitDecision(true, limit, 0, nowSec + windowSeconds);
        }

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
            return new RateLimitDecision(true, Math.max(0, limit - count), 0, window.expiresAtSec);
        }
        return new RateLimitDecision(false, 0, Math.max(1L, window.expiresAtSec - nowSec), window.expiresAtSec);
    }

    public record RateLimitDecision(boolean allowed, int remaining, long retryAfterSeconds, long resetEpochSeconds) {}

    private static final class LocalWindow {
        final long expiresAtSec;
        final AtomicInteger count = new AtomicInteger(0);

        LocalWindow(long expiresAtSec) {
            this.expiresAtSec = expiresAtSec;
        }
    }
}
