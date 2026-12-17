package com.leaguenex.infrastructure.redis.stream;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Consumer-group reader for retained Redis Streams with XACK after processing and DLQ fallback.
 */
@Component
@ConditionalOnProperty(name = {"leaguenex.redis.enabled", "leaguenex.redis.stream.enabled"}, havingValue = "true")
public class RedisStreamConsumer {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamConsumer.class);
    private static final String GROUP_NAME = "leaguenex-stream-group";
    private static final String CONSUMER_NAME = "leaguenex-worker-1";

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisProperties properties;
    private final RedisMetrics metrics;

    public RedisStreamConsumer(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RedisProperties properties,
            RedisMetrics metrics
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.properties = properties;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelay = 5000)
    public void pollOperationalStream() {
        StringRedisTemplate template = redisTemplateProvider.getIfAvailable();
        if (template == null) {
            return;
        }
        String streamKey = properties.getKeyPrefix() + "stream:ops";
        ensureGroupExists(template, streamKey);
        try {
            List<MapRecord<String, Object, Object>> records = template.opsForStream().read(
                    Consumer.from(GROUP_NAME, CONSUMER_NAME),
                    StreamReadOptions.empty().count(25).block(Duration.ofMillis(100)),
                    StreamOffset.create(streamKey, ReadOffset.lastConsumed())
            );
            if (records == null || records.isEmpty()) {
                return;
            }
            for (MapRecord<String, Object, Object> rec : records) {
                try {
                    log.debug("Processed Redis Stream record id={} eventType={}",
                            rec.getId(), rec.getValue().get("eventType"));
                    template.opsForStream().acknowledge(streamKey, GROUP_NAME, rec.getId());
                } catch (Exception ex) {
                    metrics.recordStreamError();
                    template.opsForStream().add(StreamRecords.mapBacked(rec.getValue()).withStreamKey(streamKey + ":dlq"));
                    template.opsForStream().acknowledge(streamKey, GROUP_NAME, rec.getId());
                }
            }
        } catch (Exception ex) {
            metrics.recordStreamError();
            log.debug("Redis Stream poll skipped: {}", ex.getMessage());
        }
    }

    private void ensureGroupExists(StringRedisTemplate template, String streamKey) {
        try {
            template.opsForStream().createGroup(streamKey, ReadOffset.latest(), GROUP_NAME);
        } catch (Exception ignored) {
            // Group already exists or stream not yet created
        }
    }
}
