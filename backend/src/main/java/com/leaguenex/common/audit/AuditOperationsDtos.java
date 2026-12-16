package com.leaguenex.common.audit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuditOperationsDtos {

    private AuditOperationsDtos() {}

    public record AuditLogResponse(
            UUID id,
            UUID actorUserId,
            String action,
            String resourceType,
            UUID resourceId,
            UUID organizationId,
            String beforeState,
            String afterState,
            String ipAddress,
            String userAgent,
            String correlationId,
            Instant createdAt
    ) {}

    public record OutboxEventResponse(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            int eventVersion,
            String payload,
            Instant occurredAt,
            Instant publishedAt,
            String status,
            int attempts,
            Instant nextAttemptAt,
            String lastError
    ) {}

    public record DeadLetterEventResponse(
            UUID id,
            UUID originalEventId,
            String topic,
            Integer partition,
            Long offset,
            String messageKey,
            String payload,
            String headers,
            String consumerName,
            String failureReason,
            int failureCount,
            Instant firstFailedAt,
            Instant lastFailedAt,
            Instant resolvedAt,
            UUID resolvedBy,
            String resolutionNote
    ) {}

    public record ResolveDeadLetterRequest(
            @NotBlank(message = "resolutionNote is required")
            @Size(max = 2000, message = "resolutionNote must not exceed 2000 characters")
            String resolutionNote
    ) {}

    public record ProcessedEventResponse(
            String consumerName,
            UUID eventId,
            Instant processedAt
    ) {}
}
