package com.leaguenex.infrastructure.redis.pubsub;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Ephemeral Redis Pub/Sub subscriber container active only when Redis and Pub/Sub are enabled.
 */
@Configuration
@ConditionalOnProperty(name = {"leaguenex.redis.enabled", "leaguenex.redis.pubsub.enabled"}, havingValue = "true")
public class RedisPubSubSubscriber implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisPubSubSubscriber.class);

    private final RedisProperties properties;
    private final RedisMetrics metrics;
    private final ObjectMapper objectMapper;
    private final Map<String, Consumer<Map<String, Object>>> handlers = new ConcurrentHashMap<>();

    public RedisPubSubSubscriber(
            RedisProperties properties,
            RedisMetrics metrics,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
    }

    public void registerHandler(String channel, Consumer<Map<String, Object>> handler) {
        if (channel != null && handler != null) {
            handlers.put(properties.getKeyPrefix() + "pubsub:" + channel, handler);
        }
    }

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(this, new PatternTopic(properties.getKeyPrefix() + "pubsub:*"));
        return container;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
            String body = new String(message.getBody(), StandardCharsets.UTF_8);
            Map<String, Object> parsed = objectMapper.readValue(body, new TypeReference<>() {});
            Consumer<Map<String, Object>> handler = handlers.get(channel);
            if (handler != null) {
                handler.accept(parsed);
            } else {
                log.debug("Received Redis Pub/Sub channel={} eventType={} eventId={}",
                        channel, parsed.get("eventType"), parsed.get("eventId"));
            }
        } catch (Exception ex) {
            metrics.recordPubSubError();
            log.warn("Ignoring malformed Redis Pub/Sub message: {}", ex.getMessage());
        }
    }
}
