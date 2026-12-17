package com.leaguenex.infrastructure.kafka.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record EventEnvelope(
        UUID eventId,
        String eventType,
        String eventVersion,
        Instant occurredAt,
        String aggregateType,
        String aggregateId,
        String partitionKey,
        String correlationId,
        String causationId,
        String producer,
        Map<String, Object> payload
) {
    public static EventEnvelope of(
            String eventType,
            String aggregateType,
            String aggregateId,
            String partitionKey,
            String correlationId,
            Map<String, Object> payload
    ) {
        return new EventEnvelope(
                UUID.randomUUID(),
                eventType,
                "1.0",
                Instant.now(),
                aggregateType,
                aggregateId,
                partitionKey != null ? partitionKey : aggregateId,
                correlationId,
                null,
                "leaguenex-backend",
                payload != null ? payload : Map.of()
        );
    }
}
