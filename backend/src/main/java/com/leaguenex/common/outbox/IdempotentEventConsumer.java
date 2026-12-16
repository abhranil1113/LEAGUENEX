package com.leaguenex.common.outbox;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent Kafka consumer backed by processed_events deduplication and dead_letter_events fallback.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.kafka.consumer.enabled", havingValue = "true", matchIfMissing = true)
public class IdempotentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(IdempotentEventConsumer.class);
    private static final String CONSUMER_NAME = "leaguenex-domain-consumer";

    private final JdbcTemplate jdbcTemplate;

    public IdempotentEventConsumer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @KafkaListener(
            topicPattern = "leaguenex\\.events\\..*",
            groupId = "${spring.kafka.consumer.group-id:leaguenex-group}",
            autoStartup = "${leaguenex.kafka.consumer.auto-startup:false}"
    )
    @Transactional
    public void onMessage(ConsumerRecord<String, String> record) {
        UUID eventId = extractEventId(record);
        if (eventId == null) {
            recordDeadLetter(null, record, "Missing or invalid event_id header");
            return;
        }

        int inserted = jdbcTemplate.update(
                "INSERT INTO processed_events (consumer_name, event_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                CONSUMER_NAME, eventId
        );
        if (inserted == 0) {
            log.debug("Skipping duplicate eventId={} for consumer={}", eventId, CONSUMER_NAME);
            return;
        }

        try {
            log.info("Processed domain event topic={} eventId={} key={}", record.topic(), eventId, record.key());
        } catch (Exception ex) {
            recordDeadLetter(eventId, record, ex.getMessage());
            throw ex;
        }
    }

    private UUID extractEventId(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader("event_id");
        if (header == null || header.value() == null) {
            return null;
        }
        try {
            return UUID.fromString(new String(header.value(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void recordDeadLetter(UUID eventId, ConsumerRecord<String, String> record, String reason) {
        String payload = record.value() != null && !record.value().isBlank() ? record.value() : "{}";
        jdbcTemplate.update(
                """
                INSERT INTO dead_letter_events (
                    original_event_id, topic, partition, "offset", message_key, payload, consumer_name, failure_reason
                )
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                """,
                eventId, record.topic(), record.partition(), record.offset(),
                record.key(), payload, CONSUMER_NAME,
                reason != null ? reason : "Unknown consumer error"
        );
    }
}
