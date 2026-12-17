package com.leaguenex.infrastructure.redis.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.redis.cache.lock.DistributedCacheLock;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.connection.RedisAvailabilityService;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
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
    private final ConcurrentHashMap<String, CompletableFuture<Optional<?>>> inFlightLoads = new ConcurrentHashMap<>();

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

        // Coalesce concurrent in-JVM misses on the same key to prevent DB stampede
        CompletableFuture<Optional<?>> created = new CompletableFuture<>();
        CompletableFuture<Optional<?>> existing = inFlightLoads.putIfAbsent(key, created);
        if (existing != null) {
            try {
                @SuppressWarnings("unchecked")
                Optional<T> joined = (Optional<T>) existing.join();
                return joined;
            } catch (Exception ex) {
                return dbLoader.get();
            }
        }

        try {
            String lockKey = keyGenerator.lockKey(key);
            String token = cacheLock.tryAcquire(lockKey, Duration.ofSeconds(properties.getCache().getLockTtlSeconds()));
            if (token != null) {
                try {
                    Optional<T> loaded = dbLoader.get();
                    metrics.recordRefresh();
                    writeToRedis(template, key, loaded, baseTtl);
                    created.complete(loaded);
                    return loaded;
                } finally {
                    cacheLock.release(lockKey, token);
                }
            }

            // Another instance holds the distributed lock; bounded retry loop before falling back to DB.
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    Thread.sleep(Math.max(10L, properties.getCache().getLockWaitMs()));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
                Optional<Optional<T>> retried = readFromRedis(template, key, type);
                if (retried.isPresent()) {
                    metrics.recordHit();
                    created.complete(retried.get());
                    return retried.get();
                }
            }
            Optional<T> fallback = dbLoader.get();
            created.complete(fallback);
            return fallback;
        } catch (Throwable t) {
            created.completeExceptionally(t);
            throw t;
        } finally {
            inFlightLoads.remove(key, created);
        }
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
        try (Cursor<String> cursor = template.scan(
                ScanOptions.scanOptions().match(properties.getKeyPrefix() + "cache:" + namespace + ":*").count(200).build())) {
            List<String> batch = new ArrayList<>();
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= 200) {
                    template.delete(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                template.delete(batch);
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
