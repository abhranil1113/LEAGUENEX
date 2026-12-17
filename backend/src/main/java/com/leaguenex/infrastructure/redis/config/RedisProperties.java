package com.leaguenex.infrastructure.redis.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "leaguenex.redis")
public class RedisProperties {

    private boolean enabled = false;
    private String keyPrefix = "leaguenex:";
    private Cache cache = new Cache();
    private RateLimit rateLimit = new RateLimit();
    private PubSub pubsub = new PubSub();
    private Stream stream = new Stream();
    private Health health = new Health();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getKeyPrefix() { return keyPrefix; }
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }
    public Cache getCache() { return cache; }
    public void setCache(Cache cache) { this.cache = cache; }
    public RateLimit getRateLimit() { return rateLimit; }
    public void setRateLimit(RateLimit rateLimit) { this.rateLimit = rateLimit; }
    public PubSub getPubsub() { return pubsub; }
    public void setPubsub(PubSub pubsub) { this.pubsub = pubsub; }
    public Stream getStream() { return stream; }
    public void setStream(Stream stream) { this.stream = stream; }
    public Health getHealth() { return health; }
    public void setHealth(Health health) { this.health = health; }

    public static class Cache {
        private long defaultTtlSeconds = 1800;
        private int jitterPercent = 15;
        private long negativeTtlSeconds = 60;
        private long lockTtlSeconds = 10;
        private long lockWaitMs = 150;

        public long getDefaultTtlSeconds() { return defaultTtlSeconds; }
        public void setDefaultTtlSeconds(long defaultTtlSeconds) { this.defaultTtlSeconds = defaultTtlSeconds; }
        public int getJitterPercent() { return jitterPercent; }
        public void setJitterPercent(int jitterPercent) { this.jitterPercent = jitterPercent; }
        public long getNegativeTtlSeconds() { return negativeTtlSeconds; }
        public void setNegativeTtlSeconds(long negativeTtlSeconds) { this.negativeTtlSeconds = negativeTtlSeconds; }
        public long getLockTtlSeconds() { return lockTtlSeconds; }
        public void setLockTtlSeconds(long lockTtlSeconds) { this.lockTtlSeconds = lockTtlSeconds; }
        public long getLockWaitMs() { return lockWaitMs; }
        public void setLockWaitMs(long lockWaitMs) { this.lockWaitMs = lockWaitMs; }
    }

    public static class RateLimit {
        private boolean enabled = true;
        private int authPerMinute = 20;
        private int apiPerMinute = 120;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getAuthPerMinute() { return authPerMinute; }
        public void setAuthPerMinute(int authPerMinute) { this.authPerMinute = authPerMinute; }
        public int getApiPerMinute() { return apiPerMinute; }
        public void setApiPerMinute(int apiPerMinute) { this.apiPerMinute = apiPerMinute; }
    }

    public static class PubSub {
        private boolean enabled = true;
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    public static class Stream {
        private boolean enabled = true;
        private long maxLen = 10000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public long getMaxLen() { return maxLen; }
        public void setMaxLen(long maxLen) { this.maxLen = maxLen; }
    }

    public static class Health {
        private boolean enabled = true;
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }
}
