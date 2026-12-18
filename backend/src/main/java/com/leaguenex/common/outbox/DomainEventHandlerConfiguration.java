package com.leaguenex.common.outbox;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.notification.application.DomainNotificationDispatcher;
import com.leaguenex.scheduler.application.SchedulerEventSynchronizer;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * Registers concrete DomainEventHandlers with IdempotentEventConsumer when Kafka is enabled.
 */
@Configuration
@ConditionalOnProperty(name = "leaguenex.kafka.enabled", havingValue = "true")
public class DomainEventHandlerConfiguration {

    private static final List<String> SUPPORTED_EVENTS = List.of(
            "FixtureScheduledEvent",
            "FixtureRescheduledEvent",
            "FixtureCancelledEvent",
            "MatchResultVerifiedEvent",
            "RegistrationApprovedEvent",
            "RegistrationRejectedEvent",
            "TransferStatusChangedEvent",
            "ContractExpiringEvent",
            "SuspensionIssuedEvent",
            "AppealDecidedEvent",
            "LeagueAnnouncementPublishedEvent",
            "NotificationCreatedEvent",
            "NotificationRetryRequestedEvent"
    );

    private final IdempotentEventConsumer consumer;
    private final DomainNotificationDispatcher dispatcher;
    private final SchedulerEventSynchronizer schedulerSynchronizer;
    private final ObjectMapper objectMapper;

    public DomainEventHandlerConfiguration(
            IdempotentEventConsumer consumer,
            DomainNotificationDispatcher dispatcher,
            SchedulerEventSynchronizer schedulerSynchronizer,
            ObjectMapper objectMapper
    ) {
        this.consumer = consumer;
        this.dispatcher = dispatcher;
        this.schedulerSynchronizer = schedulerSynchronizer;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void registerHandlers() {
        for (String eventType : SUPPORTED_EVENTS) {
            consumer.registerHandler(eventType, (eventId, aggregateKey, payloadJson) -> {
                dispatcher.handleDomainEvent(eventType, payloadJson);
                syncFixtureScheduleIfApplicable(eventType, payloadJson);
            });
        }
    }

    private void syncFixtureScheduleIfApplicable(String eventType, String payloadJson) {
        if (!eventType.startsWith("Fixture")) return;
        try {
            JsonNode node = objectMapper.readTree(payloadJson);
            if (!node.hasNonNull("fixtureId")) return;
            UUID fixtureId = UUID.fromString(node.get("fixtureId").asText());
            switch (eventType) {
                case "FixtureScheduledEvent" -> schedulerSynchronizer.onFixtureScheduled(fixtureId, false);
                case "FixtureRescheduledEvent" -> schedulerSynchronizer.onFixtureScheduled(fixtureId, true);
                case "FixtureCancelledEvent" -> schedulerSynchronizer.onFixtureCancelled(fixtureId);
                default -> { }
            }
        } catch (Exception ignored) {
        }
    }
}
