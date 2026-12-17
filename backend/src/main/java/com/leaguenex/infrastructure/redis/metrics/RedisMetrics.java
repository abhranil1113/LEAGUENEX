package com.leaguenex.infrastructure.redis.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class RedisMetrics {

    private final Counter cacheHits;
    private final Counter cacheMisses;
    private final Counter cacheErrors;
    private final Counter cacheRefreshes;
    private final Counter lockFailures;
    private final Counter rateLimitAllowed;
    private final Counter rateLimitBlocked;
    private final Counter pubSubErrors;
    private final Counter streamErrors;

    public RedisMetrics(ObjectProvider<MeterRegistry> registryProvider) {
        MeterRegistry registry = registryProvider.getIfAvailable();
        this.cacheHits = registry != null ? registry.counter("leaguenex.redis.cache.hits") : null;
        this.cacheMisses = registry != null ? registry.counter("leaguenex.redis.cache.misses") : null;
        this.cacheErrors = registry != null ? registry.counter("leaguenex.redis.cache.errors") : null;
        this.cacheRefreshes = registry != null ? registry.counter("leaguenex.redis.cache.refreshes") : null;
        this.lockFailures = registry != null ? registry.counter("leaguenex.redis.lock.failures") : null;
        this.rateLimitAllowed = registry != null ? registry.counter("leaguenex.redis.ratelimit.allowed") : null;
        this.rateLimitBlocked = registry != null ? registry.counter("leaguenex.redis.ratelimit.blocked") : null;
        this.pubSubErrors = registry != null ? registry.counter("leaguenex.redis.pubsub.errors") : null;
        this.streamErrors = registry != null ? registry.counter("leaguenex.redis.stream.errors") : null;
    }

    public void recordHit() { if (cacheHits != null) cacheHits.increment(); }
    public void recordMiss() { if (cacheMisses != null) cacheMisses.increment(); }
    public void recordCacheError() { if (cacheErrors != null) cacheErrors.increment(); }
    public void recordRefresh() { if (cacheRefreshes != null) cacheRefreshes.increment(); }
    public void recordLockFailure() { if (lockFailures != null) lockFailures.increment(); }
    public void recordRateLimitAllowed() { if (rateLimitAllowed != null) rateLimitAllowed.increment(); }
    public void recordRateLimitBlocked() { if (rateLimitBlocked != null) rateLimitBlocked.increment(); }
    public void recordPubSubError() { if (pubSubErrors != null) pubSubErrors.increment(); }
    public void recordStreamError() { if (streamErrors != null) streamErrors.increment(); }
}
