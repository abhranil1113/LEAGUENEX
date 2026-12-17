package com.leaguenex.infrastructure.redis.stream;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Publishes retained operational/telemetry events to Redis Streams with bounded MAXLEN trimming.
 */
@Service
public class RedisStreamPublisher {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamPublisher.class);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisProperties properties;
    private final RedisMetrics metrics;

    public RedisStreamPublisher(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RedisProperties properties,
            RedisMetrics metrics
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.properties = properties;
        this.metrics = metrics;
    }

    public String publish(String streamName, String eventType, Map<String, String> fields) {
        if (!properties.isEnabled() || !properties.getStream().isEnabled()) {
            return null;
        }
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return null;
        }
        try {
            String key = properties.getKeyPrefix() + "stream:" + streamName;
            Map<String, String> body = new HashMap<>();
            body.put("eventId", UUID.randomUUID().toString());
            body.put("eventType", eventType);
            body.put("timestamp", Instant.now().toString());
            if (fields != null) {
                body.putAll(fields);
            }
            RecordId recordId = template.opsForStream().add(StreamRecords.string(body).withStreamKey(key));
            template.opsForStream().trim(key, properties.getStream().getMaxLen(), true);
            return recordId != null ? recordId.getValue() : null;
        } catch (Exception ex) {
            metrics.recordStreamError();
            log.warn("Redis Stream publish failed for stream {}: {}", streamName, ex.getMessage());
            return null;
        }
    }
}
