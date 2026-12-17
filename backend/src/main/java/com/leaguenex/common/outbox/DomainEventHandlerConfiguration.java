package com.leaguenex.common.outbox;

import com.leaguenex.notification.application.DomainNotificationDispatcher;
import jakarta.annotation.PostConstruct;
import java.util.List;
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

    public DomainEventHandlerConfiguration(
            IdempotentEventConsumer consumer,
            DomainNotificationDispatcher dispatcher
    ) {
        this.consumer = consumer;
        this.dispatcher = dispatcher;
    }

    @PostConstruct
    public void registerHandlers() {
        for (String eventType : SUPPORTED_EVENTS) {
            consumer.registerHandler(eventType, (eventId, aggregateKey, payloadJson) ->
                    dispatcher.handleDomainEvent(eventType, payloadJson));
        }
    }
}
