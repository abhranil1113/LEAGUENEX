package com.leaguenex.infrastructure.redis.health;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.connection.RedisAvailabilityService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Reports Redis status without marking the entire application DOWN when optional Redis is disabled or in fallback.
 */
@Component("leaguenexRedisHealthIndicator")
@ConditionalOnProperty(name = "leaguenex.redis.health.enabled", havingValue = "true", matchIfMissing = true)
public class RedisHealthIndicator implements HealthIndicator {

    private final RedisProperties properties;
    private final RedisAvailabilityService availabilityService;

    public RedisHealthIndicator(RedisProperties properties, RedisAvailabilityService availabilityService) {
        this.properties = properties;
        this.availabilityService = availabilityService;
    }

    @Override
    public Health health() {
        if (!properties.isEnabled()) {
            return Health.up().withDetail("redis", "DISABLED").build();
        }
        if (availabilityService.isAvailable()) {
            return Health.up().withDetail("redis", "UP").build();
        }
        return Health.up().withDetail("redis", "DOWN_FALLBACK").build();
    }
}
