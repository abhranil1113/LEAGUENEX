package com.leaguenex.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.outbox.IdempotentEventConsumer;
import com.leaguenex.common.outbox.OutboxPublisherWorker;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxAndConsumerTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private OutboxPublisherWorker publisherWorker;
    private IdempotentEventConsumer consumer;

    @BeforeEach
    void setUp() {
        publisherWorker = new OutboxPublisherWorker(jdbcTemplate, kafkaTemplate, "leaguenex.events.");
        consumer = new IdempotentEventConsumer(jdbcTemplate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishPendingBatchPublishesAndMarksPublished() {
        UUID eventId = UUID.randomUUID();
        UUID aggId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(anyString(), anyInt(), anyInt())).thenReturn(List.of(
                Map.of(
                        "id", eventId,
                        "aggregate_type", "MATCH",
                        "aggregate_id", aggId,
                        "event_type", "MatchResultVerifiedEvent",
                        "event_version", 1,
                        "payload", "{\"matchId\":\"" + aggId + "\"}",
                        "attempts", 0
                )
        ));
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));

        int published = publisherWorker.publishPendingBatch();

        assertThat(published).isEqualTo(1);
        verify(jdbcTemplate).update(
                eq("UPDATE outbox_events SET status = 'PUBLISHED', published_at = now(), last_error = NULL WHERE id = ?"),
                eq(eventId)
        );
    }

    @Test
    void consumerSkipsDuplicateProcessedEvent() {
        UUID eventId = UUID.randomUUID();
        ConsumerRecord<String, String> record = new ConsumerRecord<>("leaguenex.events.match", 0, 1L, "k", "{}");
        record.headers().add("event_id", eventId.toString().getBytes(StandardCharsets.UTF_8));
        when(jdbcTemplate.update(anyString(), eq("leaguenex-domain-consumer"), eq(eventId))).thenReturn(0);

        consumer.onMessage(record);

        verify(jdbcTemplate, never()).update(
                org.mockito.ArgumentMatchers.contains("dead_letter_events"),
                any(), any(), any(), any(), any(), any(), any(), any()
        );
    }
}
