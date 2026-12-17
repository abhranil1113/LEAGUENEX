package com.leaguenex.infrastructure.redis.connection;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Tracks optional Redis availability without crashing startup or flooding logs on outages.
 */
@Service
@EnableConfigurationProperties(RedisProperties.class)
public class RedisAvailabilityService {

    private static final Logger log = LoggerFactory.getLogger(RedisAvailabilityService.class);

    private final RedisProperties properties;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final AtomicBoolean loggedDisabled = new AtomicBoolean(false);
    private final AtomicBoolean lastKnownUp = new AtomicBoolean(true);

    public RedisAvailabilityService(
            RedisProperties properties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider
    ) {
        this.properties = properties;
        this.redisTemplateProvider = redisTemplateProvider;
        if (!properties.isEnabled() && loggedDisabled.compareAndSet(false, true)) {
            log.info("Redis infrastructure is disabled (leaguenex.redis.enabled=false); using PostgreSQL directly.");
        }
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    public boolean isAvailable() {
        if (!properties.isEnabled()) {
            return false;
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null || template.getConnectionFactory() == null) {
            return false;
        }
        try (RedisConnection conn = template.getConnectionFactory().getConnection()) {
            String pong = conn.ping();
            boolean up = "PONG".equalsIgnoreCase(pong);
            if (up && lastKnownUp.compareAndSet(false, true)) {
                log.info("Redis connectivity restored.");
            }
            return up;
        } catch (Exception ex) {
            if (lastKnownUp.compareAndSet(true, false)) {
                log.warn("Redis unavailable ({}); falling back to PostgreSQL.", ex.getMessage());
            }
            return false;
        }
    }
}
