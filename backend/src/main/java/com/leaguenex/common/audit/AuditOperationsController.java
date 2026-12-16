package com.leaguenex.common.audit;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.AuditLogResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.DeadLetterEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.OutboxEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.ProcessedEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.ResolveDeadLetterRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
@Tag(name = "Audit & Operations", description = "Immutable audit logs, transactional outbox, dead-letter queue, and processed-event monitoring")
public class AuditOperationsController {

    private final AuditOperationsService auditOperationsService;

    public AuditOperationsController(AuditOperationsService auditOperationsService) {
        this.auditOperationsService = auditOperationsService;
    }

    @GetMapping("/logs")
    @Operation(summary = "List audit logs", description = "Paginated, organization-scoped audit log query with actor, resource, action, and time-range filters")
    public ApiResponse<PageResponse<AuditLogResponse>> listAuditLogs(
            Authentication auth,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) UUID resourceId,
            @RequestParam(required = false) UUID actorUserId,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(auditOperationsService.listAuditLogs(
                auth, resourceType, resourceId, actorUserId, organizationId, action, from, to, page, size));
    }

    @GetMapping("/logs/{logId}")
    @Operation(summary = "Get audit log", description = "Retrieves a single immutable audit log entry with organization-scope enforcement")
    public ApiResponse<AuditLogResponse> getAuditLog(Authentication auth, @PathVariable UUID logId) {
        return ApiResponse.ok(auditOperationsService.getAuditLog(auth, logId));
    }

    @GetMapping("/outbox")
    @Operation(summary = "List outbox events", description = "Paginated operational view of transactional outbox_events")
    public ApiResponse<PageResponse<OutboxEventResponse>> listOutboxEvents(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String aggregateType,
            @RequestParam(required = false) UUID aggregateId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(auditOperationsService.listOutboxEvents(status, aggregateType, aggregateId, page, size));
    }

    @PostMapping("/outbox/{eventId}/replay")
    @Operation(summary = "Replay failed outbox event", description = "Requeues a FAILED outbox event back to PENDING with pessimistic locking and audit logging")
    public ApiResponse<OutboxEventResponse> replayOutboxEvent(Authentication auth, @PathVariable UUID eventId) {
        return ApiResponse.ok(auditOperationsService.replayOutboxEvent(auth, eventId));
    }

    @GetMapping("/dead-letters")
    @Operation(summary = "List dead-letter events", description = "Paginated listing of dead_letter_events with optional resolution, topic, and consumer filters")
    public ApiResponse<PageResponse<DeadLetterEventResponse>> listDeadLetters(
            @RequestParam(required = false) Boolean resolved,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String consumerName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(auditOperationsService.listDeadLetters(resolved, topic, consumerName, page, size));
    }

    @PostMapping("/dead-letters/{eventId}/retry")
    @Operation(summary = "Retry dead-letter event", description = "Requeues an unresolved dead-letter event into outbox_events and marks it resolved to prevent duplicate retries")
    public ApiResponse<DeadLetterEventResponse> retryDeadLetter(Authentication auth, @PathVariable UUID eventId) {
        return ApiResponse.ok(auditOperationsService.retryDeadLetter(auth, eventId));
    }

    @PatchMapping("/dead-letters/{eventId}/resolve")
    @Operation(summary = "Resolve dead-letter event", description = "Marks an unresolved dead-letter event as resolved with a resolution note and audit entry")
    public ApiResponse<DeadLetterEventResponse> resolveDeadLetter(
            Authentication auth,
            @PathVariable UUID eventId,
            @Valid @RequestBody ResolveDeadLetterRequest request
    ) {
        return ApiResponse.ok(auditOperationsService.resolveDeadLetter(auth, eventId, request));
    }

    @GetMapping("/processed-events")
    @Operation(summary = "List processed events", description = "Paginated consumer idempotency inspection over processed_events")
    public ApiResponse<PageResponse<ProcessedEventResponse>> listProcessedEvents(
            @RequestParam(required = false) String consumerName,
            @RequestParam(required = false) UUID eventId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(auditOperationsService.listProcessedEvents(consumerName, eventId, page, size));
    }
}
