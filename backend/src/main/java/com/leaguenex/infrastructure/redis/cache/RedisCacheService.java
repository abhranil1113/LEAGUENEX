package com.leaguenex.infrastructure.redis.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.redis.cache.lock.DistributedCacheLock;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.connection.RedisAvailabilityService;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Reusable cache-aside service with PostgreSQL fallback, thundering-herd locking,
 * randomized TTL jitter, and short-lived negative caching.
 */
@Service
public class RedisCacheService {

    private static final String NEGATIVE_SENTINEL = "__LEAGUENEX_NULL__";

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisAvailabilityService availabilityService;
    private final DistributedCacheLock cacheLock;
    private final CacheKeyGenerator keyGenerator;
    private final CacheTtlPolicy ttlPolicy;
    private final RedisProperties properties;
    private final RedisMetrics metrics;
    private final ObjectMapper objectMapper;

    public RedisCacheService(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RedisAvailabilityService availabilityService,
            DistributedCacheLock cacheLock,
            CacheKeyGenerator keyGenerator,
            CacheTtlPolicy ttlPolicy,
            RedisProperties properties,
            RedisMetrics metrics,
            ObjectMapper objectMapper
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.availabilityService = availabilityService;
        this.cacheLock = cacheLock;
        this.keyGenerator = keyGenerator;
        this.ttlPolicy = ttlPolicy;
        this.properties = properties;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
    }

    public <T> Optional<T> getOrLoad(
            String namespace,
            Object id,
            Class<T> type,
            Supplier<Optional<T>> dbLoader
    ) {
        return getOrLoad(namespace, id, type, Duration.ofSeconds(properties.getCache().getDefaultTtlSeconds()), dbLoader);
    }

    public <T> Optional<T> getOrLoad(
            String namespace,
            Object id,
            Class<T> type,
            Duration baseTtl,
            Supplier<Optional<T>> dbLoader
    ) {
        if (!availabilityService.isEnabled()) {
            return dbLoader.get();
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return dbLoader.get();
        }

        String key = keyGenerator.cacheKey(namespace, id);
        Optional<Optional<T>> cached = readFromRedis(template, key, type);
        if (cached.isPresent()) {
            metrics.recordHit();
            return cached.get();
        }
        metrics.recordMiss();

        String lockKey = keyGenerator.lockKey(key);
        String token = cacheLock.tryAcquire(lockKey, Duration.ofSeconds(properties.getCache().getLockTtlSeconds()));
        if (token != null) {
            try {
                Optional<T> loaded = dbLoader.get();
                metrics.recordRefresh();
                writeToRedis(template, key, loaded, baseTtl);
                return loaded;
            } finally {
                cacheLock.release(lockKey, token);
            }
        }

        // Another instance holds the refresh lock; wait briefly then re-check Redis before falling back to DB.
        try {
            Thread.sleep(Math.max(10L, properties.getCache().getLockWaitMs()));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
        Optional<Optional<T>> retried = readFromRedis(template, key, type);
        if (retried.isPresent()) {
            metrics.recordHit();
            return retried.get();
        }
        return dbLoader.get();
    }

    public void evict(String namespace, Object id) {
        if (!availabilityService.isEnabled()) {
            return;
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return;
        }
        try {
            template.delete(keyGenerator.cacheKey(namespace, id));
        } catch (Exception ex) {
            metrics.recordCacheError();
        }
    }

    public void evictNamespace(String namespace) {
        if (!availabilityService.isEnabled()) {
            return;
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return;
        }
        try {
            Set<String> keys = template.keys(properties.getKeyPrefix() + "cache:" + namespace + ":*");
            if (keys != null && !keys.isEmpty()) {
                template.delete(keys);
            }
        } catch (Exception ex) {
            metrics.recordCacheError();
        }
    }

    private <T> Optional<Optional<T>> readFromRedis(StringRedisTemplate template, String key, Class<T> type) {
        try {
            String raw = template.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            if (NEGATIVE_SENTINEL.equals(raw)) {
                return Optional.of(Optional.empty());
            }
            return Optional.of(Optional.of(objectMapper.readValue(raw, type)));
        } catch (Exception ex) {
            metrics.recordCacheError();
            return Optional.empty();
        }
    }

    private <T> void writeToRedis(StringRedisTemplate template, String key, Optional<T> value, Duration baseTtl) {
        try {
            if (value.isEmpty()) {
                template.opsForValue().set(key, NEGATIVE_SENTINEL, ttlPolicy.negativeTtl());
            } else {
                String json = objectMapper.writeValueAsString(value.get());
                template.opsForValue().set(key, json, ttlPolicy.withJitter(baseTtl));
            }
        } catch (Exception ex) {
            metrics.recordCacheError();
        }
    }
}
