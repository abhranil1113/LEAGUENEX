package com.leaguenex.infrastructure.redis.pubsub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Ephemeral Redis Pub/Sub publisher for transient real-time coordination messages.
 * Never used for durable business events (which belong in PostgreSQL outbox / Kafka).
 */
@Service
public class RedisPubSubPublisher {

    private static final Logger log = LoggerFactory.getLogger(RedisPubSubPublisher.class);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisProperties properties;
    private final RedisMetrics metrics;
    private final ObjectMapper objectMapper;

    public RedisPubSubPublisher(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RedisProperties properties,
            RedisMetrics metrics,
            ObjectMapper objectMapper
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.properties = properties;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
    }

    public boolean publish(String channel, String eventType, Map<String, Object> metadata) {
        if (!properties.isEnabled() || !properties.getPubsub().isEnabled()) {
            return false;
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return false;
        }
        try {
            String fullChannel = properties.getKeyPrefix() + "pubsub:" + channel;
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventId", UUID.randomUUID().toString(),
                    "eventType", eventType,
                    "timestamp", Instant.now().toString(),
                    "metadata", metadata != null ? metadata : Map.of()
            ));
            template.convertAndSend(fullChannel, payload);
            return true;
        } catch (Exception ex) {
            metrics.recordPubSubError();
            log.warn("Redis Pub/Sub publish failed for channel {}: {}", channel, ex.getMessage());
            return false;
        }
    }
}
