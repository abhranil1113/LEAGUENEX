package com.leaguenex.infrastructure.redis.pubsub;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.redis.config.RedisProperties;
import com.leaguenex.infrastructure.redis.metrics.RedisMetrics;
import java.nio.charset.StandardCharsets;
import java.util.Map;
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

    public RedisPubSubSubscriber(
            RedisProperties properties,
            RedisMetrics metrics,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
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
            String body = new String(message.getBody(), StandardCharsets.UTF_8);
            Map<String, Object> parsed = objectMapper.readValue(body, new TypeReference<>() {});
            log.debug("Received Redis Pub/Sub eventType={} eventId={}",
                    parsed.get("eventType"), parsed.get("eventId"));
        } catch (Exception ex) {
            metrics.recordPubSubError();
            log.warn("Ignoring malformed Redis Pub/Sub message: {}", ex.getMessage());
        }
    }
}
