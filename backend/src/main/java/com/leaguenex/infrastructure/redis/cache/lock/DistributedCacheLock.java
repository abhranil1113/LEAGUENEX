package com.leaguenex.infrastructure.redis.cache.lock;

import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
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

    private static final DefaultRedisScript<Long> RENEW_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('pexpire', KEYS[1], tonumber(ARGV[2])) else return 0 end",
            Long.class
    );

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisMetrics metrics;
    private final ConcurrentHashMap<String, ScheduledFuture<?>> watchdogs = new ConcurrentHashMap<>();
    private volatile boolean shuttingDown = false;
    private final ScheduledExecutorService watchdogExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "redis-lock-watchdog");
        t.setDaemon(true);
        return t;
    });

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
                startWatchdog(template, lockKey, token, ttl);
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
        stopWatchdog(lockKey, token);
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

    private void startWatchdog(StringRedisTemplate template, String lockKey, String token, Duration ttl) {
        if (shuttingDown || watchdogExecutor.isShutdown()) {
            return;
        }
        long ttlMs = Math.max(100L, ttl.toMillis());
        long intervalMs = Math.max(50L, ttlMs / 3L);
        String watchdogKey = lockKey + ":" + token;
        ScheduledFuture<?> future = watchdogExecutor.scheduleAtFixedRate(() -> {
            if (shuttingDown) {
                stopWatchdog(lockKey, token);
                return;
            }
            try {
                Long renewed = template.execute(
                        RENEW_SCRIPT,
                        Collections.singletonList(lockKey),
                        token,
                        String.valueOf(ttlMs)
                );
                if (renewed == null || renewed == 0L) {
                    stopWatchdog(lockKey, token);
                }
            } catch (Exception ex) {
                stopWatchdog(lockKey, token);
            }
        }, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
        watchdogs.put(watchdogKey, future);
    }

    private void stopWatchdog(String lockKey, String token) {
        ScheduledFuture<?> future = watchdogs.remove(lockKey + ":" + token);
        if (future != null) {
            future.cancel(false);
        }
    }

    @PreDestroy
    public void shutdown() {
        shuttingDown = true;
        watchdogs.values().forEach(f -> f.cancel(false));
        watchdogs.clear();
        watchdogExecutor.shutdownNow();
    }
}
