package com.leaguenex.common.outbox;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Idempotent Kafka consumer with a typed DomainEventHandler registry, atomic processed_events
 * deduplication, and isolated REQUIRES_NEW dead_letter_events persistence on failure.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.kafka.enabled", havingValue = "true")
public class IdempotentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(IdempotentEventConsumer.class);
    private static final String CONSUMER_NAME = "leaguenex-domain-consumer";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate txTemplate;
    private final TransactionTemplate dlqTxTemplate;
    private final Map<String, DomainEventHandler> handlers = new ConcurrentHashMap<>();

    public IdempotentEventConsumer(
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.dlqTxTemplate = new TransactionTemplate(transactionManager);
        this.dlqTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void registerHandler(String eventType, DomainEventHandler handler) {
        if (eventType != null && handler != null) {
            handlers.put(eventType, handler);
        }
    }

    @KafkaListener(
            topicPattern = "leaguenex\\..*\\.events",
            groupId = "${spring.kafka.consumer.group-id:leaguenex-group}",
            autoStartup = "${leaguenex.kafka.enabled:false}"
    )
    public void onMessage(ConsumerRecord<String, String> record) {
        UUID eventId = extractEventId(record);
        if (eventId == null) {
            recordDeadLetter(null, record, "Missing or invalid event_id header");
            return;
        }

        try {
            txTemplate.executeWithoutResult(status -> {
                int inserted = jdbcTemplate.update(
                        "INSERT INTO processed_events (consumer_name, event_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                        CONSUMER_NAME, eventId
                );
                if (inserted == 0) {
                    log.debug("Skipping duplicate eventId={} for consumer={}", eventId, CONSUMER_NAME);
                    return;
                }
                String eventType = extractHeader(record, "event_type");
                DomainEventHandler handler = eventType != null ? handlers.get(eventType) : null;
                if (handler != null) {
                    handler.handle(eventId, record.key(), record.value());
                } else {
                    log.debug("No registered DomainEventHandler for eventType={} eventId={}", eventType, eventId);
                }
            });
        } catch (Exception ex) {
            recordDeadLetter(eventId, record, ex.getMessage());
            throw ex;
        }
    }

    private UUID extractEventId(ConsumerRecord<String, String> record) {
        String raw = extractHeader(record, "event_id");
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String extractHeader(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        if (header == null || header.value() == null) {
            return null;
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }

    private void recordDeadLetter(UUID eventId, ConsumerRecord<String, String> record, String reason) {
        String payload = record.value() != null && !record.value().isBlank() ? record.value() : "{}";
        dlqTxTemplate.executeWithoutResult(status -> jdbcTemplate.update(
                """
                INSERT INTO dead_letter_events (
                    original_event_id, topic, partition, "offset", message_key, payload, consumer_name, failure_reason
                )
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                """,
                eventId, record.topic(), record.partition(), record.offset(),
                record.key(), payload, CONSUMER_NAME,
                reason != null ? reason : "Unknown consumer error"
        ));
    }

    @FunctionalInterface
    public interface DomainEventHandler {
        void handle(UUID eventId, String aggregateKey, String payloadJson);
    }
}
