package com.leaguenex.common.outbox;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional outbox publisher using PostgreSQL FOR UPDATE SKIP LOCKED
 * for safe concurrent worker execution, exponential backoff retries, and DLQ recording.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisherWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherWorker.class);
    private static final int BATCH_SIZE = 50;
    private static final int MAX_ATTEMPTS = 5;

    private final JdbcTemplate jdbcTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topicPrefix;

    public OutboxPublisherWorker(
            JdbcTemplate jdbcTemplate,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${leaguenex.outbox.topic-prefix:leaguenex.events.}") String topicPrefix
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.topicPrefix = topicPrefix;
    }

    @Scheduled(fixedDelayString = "${leaguenex.outbox.poll-interval-ms:5000}")
    @Transactional
    public int publishPendingBatch() {
        List<Map<String, Object>> events = jdbcTemplate.queryForList(
                """
                SELECT id, aggregate_type, aggregate_id, event_type, event_version, payload::text AS payload, attempts
                FROM outbox_events
                WHERE status IN ('PENDING', 'FAILED')
                  AND next_attempt_at <= now()
                  AND attempts < ?
                ORDER BY occurred_at ASC
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """,
                MAX_ATTEMPTS, BATCH_SIZE
        );

        int published = 0;
        for (Map<String, Object> row : events) {
            UUID eventId = (UUID) row.get("id");
            String aggregateType = (String) row.get("aggregate_type");
            UUID aggregateId = (UUID) row.get("aggregate_id");
            String eventType = (String) row.get("event_type");
            int eventVersion = ((Number) row.get("event_version")).intValue();
            String payload = (String) row.get("payload");
            int attempts = ((Number) row.get("attempts")).intValue();

            jdbcTemplate.update("UPDATE outbox_events SET status = 'PROCESSING' WHERE id = ?", eventId);

            String topic = topicPrefix + aggregateType.toLowerCase(Locale.ROOT);
            try {
                ProducerRecord<String, String> record = new ProducerRecord<>(topic, aggregateId.toString(), payload);
                record.headers().add("event_id", eventId.toString().getBytes(StandardCharsets.UTF_8));
                record.headers().add("event_type", eventType.getBytes(StandardCharsets.UTF_8));
                record.headers().add("event_version", String.valueOf(eventVersion).getBytes(StandardCharsets.UTF_8));
                kafkaTemplate.send(record).get();

                jdbcTemplate.update(
                        "UPDATE outbox_events SET status = 'PUBLISHED', published_at = now(), last_error = NULL WHERE id = ?",
                        eventId
                );
                published++;
            } catch (Exception ex) {
                int nextAttempts = attempts + 1;
                long backoffSeconds = Math.min(3600L, 5L * (1L << Math.min(nextAttempts, 10)));
                Instant nextAttempt = Instant.now().plusSeconds(backoffSeconds);
                String errorMsg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();

                jdbcTemplate.update(
                        """
                        UPDATE outbox_events
                        SET status = 'FAILED',
                            attempts = ?,
                            next_attempt_at = ?,
                            last_error = ?
                        WHERE id = ?
                        """,
                        nextAttempts, Timestamp.from(nextAttempt), errorMsg, eventId
                );

                if (nextAttempts >= MAX_ATTEMPTS) {
                    jdbcTemplate.update(
                            """
                            INSERT INTO dead_letter_events (
                                original_event_id, topic, message_key, payload, consumer_name, failure_reason, failure_count
                            )
                            VALUES (?, ?, ?, ?::jsonb, 'outbox-publisher', ?, ?)
                            """,
                            eventId, topic, aggregateId.toString(), payload, errorMsg, nextAttempts
                    );
                }
                log.warn("Outbox publish failed for eventId={} attempt={}: {}", eventId, nextAttempts, errorMsg);
            }
        }
        return published;
    }
}
