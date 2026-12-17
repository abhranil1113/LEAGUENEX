package com.leaguenex.common.outbox;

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
 * Transactional outbox publisher: claims batches in a short transaction, publishes to Kafka
 * outside DB locks using KafkaTopicRegistry, and updates status in a separate short transaction.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.kafka.enabled", havingValue = "true")
public class OutboxPublisherWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherWorker.class);
    private static final int BATCH_SIZE = 50;
    private static final int MAX_ATTEMPTS = 5;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final TransactionTemplate transactionTemplate;

    public OutboxPublisherWorker(
            JdbcTemplate jdbcTemplate,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            PlatformTransactionManager transactionManager
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${leaguenex.kafka.outbox.poll-interval-ms:5000}")
    public int publishPendingBatch() {
        KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            return 0;
        }

        List<Map<String, Object>> events = transactionTemplate.execute(status -> {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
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
            for (Map<String, Object> row : rows) {
                jdbcTemplate.update("UPDATE outbox_events SET status = 'PROCESSING' WHERE id = ?", row.get("id"));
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
                String nextStatus = nextAttempts >= MAX_ATTEMPTS ? "DEAD_LETTER" : "FAILED";
                log.warn("Outbox publish failed eventId={} topic={} attempt={}: {}", eventId, topic, nextAttempts, ex.getMessage());
                transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update(
                        "UPDATE outbox_events SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?",
                        nextStatus, nextAttempts, nextAttemptAt, ex.getMessage(), eventId
                ));
            }
        }
        return published;
    }
}
