package com.leaguenex.infrastructure.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.infrastructure.kafka.config.KafkaProperties;
import com.leaguenex.infrastructure.kafka.event.EventEnvelope;
import com.leaguenex.infrastructure.kafka.health.KafkaHealthIndicator;
import com.leaguenex.infrastructure.kafka.metrics.KafkaMetrics;
import com.leaguenex.infrastructure.kafka.producer.KafkaEventPublisher;
import com.leaguenex.infrastructure.kafka.topic.KafkaTopicRegistry;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Status;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;

class KafkaInfrastructureTest {

    @Test
    @SuppressWarnings("unchecked")
    void disabledKafkaDoesNotPublishAndReportsUp() throws Exception {
        KafkaProperties props = new KafkaProperties();
        props.setEnabled(false);

        KafkaMetrics metrics = new KafkaMetrics(mock(ObjectProvider.class));
        KafkaEventPublisher publisher = new KafkaEventPublisher(
                mock(ObjectProvider.class), props, metrics, new ObjectMapper());

        EventEnvelope envelope = EventEnvelope.of(
                "MatchCompletedEvent", "MATCH", "match-1", "match-1", "corr-1", Map.of("homeScore", 2));
        assertNotNull(envelope.eventId());
        assertEquals("1.0", envelope.eventVersion());
        assertFalse(publisher.publish(KafkaTopicRegistry.MATCH_EVENTS, envelope).get());

        KafkaHealthIndicator health = new KafkaHealthIndicator(props, mock(ObjectProvider.class));
        assertEquals(Status.UP, health.health().getStatus());
        assertEquals("DISABLED", health.health().getDetails().get("kafka"));
    }

    @Test
    void topicRegistryResolvesAggregatesAndDlq() {
        assertEquals(KafkaTopicRegistry.LEAGUE_EVENTS, KafkaTopicRegistry.resolveTopic("LEAGUE"));
        assertEquals(KafkaTopicRegistry.MATCH_EVENTS, KafkaTopicRegistry.resolveTopic("MATCH"));
        assertEquals(KafkaTopicRegistry.NOTIFICATION_EVENTS, KafkaTopicRegistry.resolveTopic("NOTIFICATION"));
        assertEquals("leaguenex.match.events.dlq", KafkaTopicRegistry.dlqTopic(KafkaTopicRegistry.MATCH_EVENTS));
    }
}
