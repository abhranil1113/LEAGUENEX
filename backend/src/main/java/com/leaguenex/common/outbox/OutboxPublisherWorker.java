package com.leaguenex.common.outbox;

import com.leaguenex.infrastructure.kafka.config.KafkaProperties;
import com.leaguenex.infrastructure.kafka.topic.KafkaTopicRegistry;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Transactional outbox publisher: claims batches with lease expiration (recovering abandoned
 * PROCESSING records), publishes to Kafka outside DB locks, and persists DEAD_LETTER records.
 */
@Component
@ConditionalOnProperty(name = {"leaguenex.kafka.enabled", "leaguenex.kafka.outbox.enabled"}, havingValue = "true")
public class OutboxPublisherWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherWorker.class);
    private static final long LEASE_SECONDS = 60L;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final KafkaProperties kafkaProperties;
    private final TransactionTemplate transactionTemplate;

    public OutboxPublisherWorker(
            JdbcTemplate jdbcTemplate,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            KafkaProperties kafkaProperties,
            PlatformTransactionManager transactionManager
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.kafkaProperties = kafkaProperties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${leaguenex.kafka.outbox.poll-interval-ms:5000}")
    public int publishPendingBatch() {
        KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            return 0;
        }

        int batchSize = Math.max(1, kafkaProperties.getOutbox().getBatchSize());
        int maxAttempts = Math.max(1, kafkaProperties.getOutbox().getMaxAttempts());
        Timestamp leaseUntil = Timestamp.from(Instant.now().plusSeconds(LEASE_SECONDS));

        List<Map<String, Object>> events = transactionTemplate.execute(status -> {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    """
                    SELECT id, aggregate_type, aggregate_id, event_type, event_version, payload::text AS payload, attempts
                    FROM outbox_events
                    WHERE (status IN ('PENDING', 'FAILED') OR (status = 'PROCESSING' AND next_attempt_at <= now()))
                      AND next_attempt_at <= now()
                      AND attempts < ?
                    ORDER BY occurred_at ASC
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED
                    """,
                    maxAttempts, batchSize
            );
            for (Map<String, Object> row : rows) {
                jdbcTemplate.update(
                        "UPDATE outbox_events SET status = 'PROCESSING', next_attempt_at = ? WHERE id = ?",
                        leaseUntil, row.get("id")
                );
            }
            return rows;
        });

        if (events == null || events.isEmpty()) {
            return 0;
        }

        int published = 0;
        for (Map<String, Object> row : events) {
            UUID eventId = (UUID) row.get("id");
            String aggregateType = (String) row.get("aggregate_type");
            UUID aggregateId = (UUID) row.get("aggregate_id");
            String eventType = (String) row.get("event_type");
            int eventVersion = ((Number) row.get("event_version")).intValue();
            String payload = (String) row.get("payload");
            int attempts = ((Number) row.get("attempts")).intValue();

            String topic = KafkaTopicRegistry.resolveTopic(aggregateType);
            try {
                ProducerRecord<String, String> record = new ProducerRecord<>(topic, aggregateId.toString(), payload);
                record.headers().add("event_id", eventId.toString().getBytes(StandardCharsets.UTF_8));
                record.headers().add("event_type", eventType.getBytes(StandardCharsets.UTF_8));
                record.headers().add("event_version", String.valueOf(eventVersion).getBytes(StandardCharsets.UTF_8));
                kafkaTemplate.send(record).get();

                transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update(
                        "UPDATE outbox_events SET status = 'PUBLISHED', published_at = now(), last_error = NULL WHERE id = ?",
                        eventId
                ));
                published++;
            } catch (Exception ex) {
                int nextAttempts = attempts + 1;
                long backoffSeconds = Math.min(300L, (long) Math.pow(2, nextAttempts));
                Timestamp nextAttemptAt = Timestamp.from(Instant.now().plusSeconds(backoffSeconds));
                boolean deadLetter = nextAttempts >= maxAttempts;
                String nextStatus = deadLetter ? "DEAD_LETTER" : "FAILED";
                log.warn("Outbox publish failed eventId={} topic={} attempt={}: {}", eventId, topic, nextAttempts, ex.getMessage());
                transactionTemplate.executeWithoutResult(status -> {
                    jdbcTemplate.update(
                            "UPDATE outbox_events SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?",
                            nextStatus, nextAttempts, nextAttemptAt, ex.getMessage(), eventId
                    );
                    if (deadLetter) {
                        jdbcTemplate.update(
                                """
                                INSERT INTO dead_letter_events (
                                    original_event_id, topic, partition, "offset", message_key, payload, consumer_name, failure_reason
                                )
                                VALUES (?, ?, 0, 0, ?, ?::jsonb, 'outbox-publisher', ?)
                                """,
                                eventId, topic, aggregateId.toString(), payload != null ? payload : "{}", ex.getMessage()
                        );
                    }
                });
            }
        }
        return published;
    }
}
