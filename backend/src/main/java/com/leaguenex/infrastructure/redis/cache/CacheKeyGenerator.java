package com.leaguenex.infrastructure.redis.cache;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import org.springframework.stereotype.Component;

@Component
public class CacheKeyGenerator {

    private final RedisProperties properties;

    public CacheKeyGenerator(RedisProperties properties) {
        this.properties = properties;
    }

    public String cacheKey(String namespace, Object id) {
        return properties.getKeyPrefix() + "cache:" + namespace + ":" + id;
    }

    public String lockKey(String cacheKey) {
        return properties.getKeyPrefix() + "lock:" + cacheKey;
    }

    public String rateLimitKey(String policy, String identity) {
        return properties.getKeyPrefix() + "ratelimit:" + policy + ":" + identity;
    }
}
