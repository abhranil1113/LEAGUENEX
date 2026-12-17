package com.leaguenex.infrastructure.kafka.producer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.kafka.config.KafkaProperties;
import com.leaguenex.infrastructure.kafka.event.EventEnvelope;
import com.leaguenex.infrastructure.kafka.metrics.KafkaMetrics;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

/**
 * Reusable asynchronous Kafka producer that respects optional KAFKA_ENABLED=false mode.
 */
@Service
public class KafkaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final KafkaProperties properties;
    private final KafkaMetrics metrics;
    private final ObjectMapper objectMapper;

    public KafkaEventPublisher(
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            KafkaProperties properties,
            KafkaMetrics metrics,
            ObjectMapper objectMapper
    ) {
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.properties = properties;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
    }

    public CompletableFuture<Boolean> publish(String topic, EventEnvelope envelope) {
        if (!properties.isEnabled()) {
            return CompletableFuture.completedFuture(false);
        }
        KafkaTemplate<String, String> template = kafkaTemplateProvider.getIfAvailable();
        if (template == null) {
            return CompletableFuture.completedFuture(false);
        }
        try {
            String json = objectMapper.writeValueAsString(envelope);
            CompletableFuture<SendResult<String, String>> future =
                    template.send(topic, envelope.partitionKey(), json);
            return future.handle((res, ex) -> {
                if (ex != null) {
                    metrics.recordProducerError();
                    log.warn("Kafka publish failed topic={} eventId={} eventType={}: {}",
                            topic, envelope.eventId(), envelope.eventType(), ex.getMessage());
                    return false;
                }
                metrics.recordProducerSent();
                return true;
            });
        } catch (Exception ex) {
            metrics.recordProducerError();
            log.warn("Kafka serialization/send failed topic={} eventId={}: {}",
                    topic, envelope.eventId(), ex.getMessage());
            return CompletableFuture.completedFuture(false);
        }
    }
}
