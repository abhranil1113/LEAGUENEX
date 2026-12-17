package com.leaguenex.infrastructure.redis.stream;

import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Consumer-group reader for retained Redis Streams with configurable consumer identity,
 * pending-entry recovery, handler dispatch, XACK after processing, and DLQ fallback.
 */
@Component
@ConditionalOnProperty(name = {"leaguenex.redis.enabled", "leaguenex.redis.stream.enabled"}, havingValue = "true")
public class RedisStreamConsumer {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamConsumer.class);
    private static final String GROUP_NAME = "leaguenex-stream-group";

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final RedisProperties properties;
    private final RedisMetrics metrics;
    private final String consumerName;
    private final Map<String, Consumer<MapRecord<String, Object, Object>>> handlers = new ConcurrentHashMap<>();

    public RedisStreamConsumer(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RedisProperties properties,
            RedisMetrics metrics,
            @Value("${leaguenex.redis.stream.consumer-name:}") String configuredConsumerName
    ) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.properties = properties;
        this.metrics = metrics;
        this.consumerName = (configuredConsumerName != null && !configuredConsumerName.isBlank())
                ? configuredConsumerName
                : "leaguenex-worker-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public void registerHandler(String eventType, Consumer<MapRecord<String, Object, Object>> handler) {
        if (eventType != null && handler != null) {
            handlers.put(eventType, handler);
        }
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
            // 1. Recover any pending (unacknowledged) messages for this consumer first
            processBatch(template, streamKey, ReadOffset.from("0-0"));
            // 2. Read new messages
            processBatch(template, streamKey, ReadOffset.lastConsumed());
        } catch (Exception ex) {
            metrics.recordStreamError();
            log.debug("Redis Stream poll skipped: {}", ex.getMessage());
        }
    }

    private void processBatch(StringRedisTemplate template, String streamKey, ReadOffset offset) {
        List<MapRecord<String, Object, Object>> records = template.opsForStream().read(
                org.springframework.data.redis.connection.stream.Consumer.from(GROUP_NAME, consumerName),
                StreamReadOptions.empty().count(25).block(Duration.ofMillis(100)),
                StreamOffset.create(streamKey, offset)
        );
        if (records == null || records.isEmpty()) {
            return;
        }
        for (MapRecord<String, Object, Object> rec : records) {
            try {
                Object eventType = rec.getValue().get("eventType");
                Consumer<MapRecord<String, Object, Object>> handler =
                        eventType != null ? handlers.get(String.valueOf(eventType)) : null;
                if (handler != null) {
                    handler.accept(rec);
                    template.opsForStream().acknowledge(streamKey, GROUP_NAME, rec.getId());
                } else {
                    metrics.recordStreamError();
                    log.warn("No handler for Redis Stream record id={} eventType={}; moving to DLQ", rec.getId(), eventType);
                    template.opsForStream().add(StreamRecords.mapBacked(rec.getValue()).withStreamKey(streamKey + ":dlq"));
                    template.opsForStream().acknowledge(streamKey, GROUP_NAME, rec.getId());
                }
            } catch (Exception ex) {
                metrics.recordStreamError();
                template.opsForStream().add(StreamRecords.mapBacked(rec.getValue()).withStreamKey(streamKey + ":dlq"));
                template.opsForStream().acknowledge(streamKey, GROUP_NAME, rec.getId());
            }
        }
    }

    private void ensureGroupExists(StringRedisTemplate template, String streamKey) {
        try {
            template.opsForStream().createGroup(streamKey, ReadOffset.from("0-0"), GROUP_NAME);
        } catch (Exception ignored) {
            // Group already exists or stream not yet created
        }
    }
}
