package com.leaguenex.common.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.AuditLogResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.DeadLetterEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.OutboxEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.ProcessedEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.ResolveDeadLetterRequest;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditOperationsService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> VALID_OUTBOX_STATUSES = Set.of("PENDING", "PROCESSING", "PUBLISHED", "FAILED");
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "password_hash", "passwordhash",
            "token", "token_hash", "tokenhash",
            "refresh_token", "refreshtoken", "access_token", "accesstoken",
            "secret", "jwt_secret", "jwtsecret",
            "api_key", "apikey", "authorization", "private_key", "privatekey"
    );

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public AuditOperationsService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listAuditLogs(
            Authentication auth,
            String resourceType,
            UUID resourceId,
            UUID actorUserId,
            UUID organizationId,
            String action,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        validateDateRange(from, to);
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);
        UUID currentUserId = scopedAccessService.currentUserId(auth);
        boolean superAdmin = scopedAccessService.isSuperAdmin(currentUserId);

        if (organizationId != null) {
            scopedAccessService.requireOrganizationAccess(auth, organizationId);
        }

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (!superAdmin && organizationId == null) {
            where.append("""
                    AND organization_id IN (
                        SELECT om.organization_id FROM organization_memberships om
                        WHERE om.user_id = ? AND om.membership_status = 'ACTIVE'
                        UNION
                        SELECT ura.organization_id FROM user_role_assignments ura
                        WHERE ura.user_id = ? AND ura.organization_id IS NOT NULL
                          AND (ura.expires_at IS NULL OR ura.expires_at > now())
                    )
                    """);
            params.add(currentUserId);
            params.add(currentUserId);
        }
        if (resourceType != null && !resourceType.isBlank()) {
            where.append(" AND upper(resource_type) = upper(?) ");
            params.add(resourceType.trim());
        }
        if (resourceId != null) {
            where.append(" AND resource_id = ? ");
            params.add(resourceId);
        }
        if (actorUserId != null) {
            where.append(" AND actor_user_id = ? ");
            params.add(actorUserId);
        }
        if (organizationId != null) {
            where.append(" AND organization_id = ? ");
            params.add(organizationId);
        }
        if (action != null && !action.isBlank()) {
            where.append(" AND upper(action) = upper(?) ");
            params.add(action.trim());
        }
        if (from != null) {
            where.append(" AND created_at >= ? ");
            params.add(Timestamp.from(from));
        }
        if (to != null) {
            where.append(" AND created_at <= ? ");
            params.add(Timestamp.from(to));
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs" + where,
                Long.class,
                params.toArray()
        );
        long totalCount = total != null ? total : 0L;

        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add((long) safePage * safeSize);

        List<AuditLogResponse> rows = jdbcTemplate.query(
                """
                SELECT id, actor_user_id, action, resource_type, resource_id, organization_id,
                       before_state::text AS before_state, after_state::text AS after_state,
                       ip_address::text AS ip_address, user_agent, correlation_id, created_at
                FROM audit_logs
                """ + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapAuditLog(rs),
                queryParams.toArray()
        );

        return PageResponse.from(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), totalCount));
    }

    @Transactional(readOnly = true)
    public AuditLogResponse getAuditLog(Authentication auth, UUID logId) {
        List<AuditLogResponse> rows = jdbcTemplate.query(
                """
                SELECT id, actor_user_id, action, resource_type, resource_id, organization_id,
                       before_state::text AS before_state, after_state::text AS after_state,
                       ip_address::text AS ip_address, user_agent, correlation_id, created_at
                FROM audit_logs
                WHERE id = ?
                """,
                (rs, rowNum) -> mapAuditLog(rs),
                logId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Audit log not found: " + logId);
        }
        AuditLogResponse log = rows.getFirst();
        if (log.organizationId() != null) {
            scopedAccessService.requireOrganizationAccess(auth, log.organizationId());
        } else if (!scopedAccessService.isSuperAdmin(scopedAccessService.currentUserId(auth))) {
            throw new UnauthorizedOperationException("Only platform administrators can view unscoped audit logs");
        }
        return log;
    }

    @Transactional(readOnly = true)
    public PageResponse<OutboxEventResponse> listOutboxEvents(
            String status,
            String aggregateType,
            UUID aggregateId,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (status != null && !status.isBlank()) {
            String normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!VALID_OUTBOX_STATUSES.contains(normalizedStatus)) {
                throw new BusinessRuleException("Invalid outbox status: " + status);
            }
            where.append(" AND status = ? ");
            params.add(normalizedStatus);
        }
        if (aggregateType != null && !aggregateType.isBlank()) {
            where.append(" AND upper(aggregate_type) = upper(?) ");
            params.add(aggregateType.trim());
        }
        if (aggregateId != null) {
            where.append(" AND aggregate_id = ? ");
            params.add(aggregateId);
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events" + where,
                Long.class,
                params.toArray()
        );
        long totalCount = total != null ? total : 0L;

        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add((long) safePage * safeSize);

        List<OutboxEventResponse> rows = jdbcTemplate.query(
                """
                SELECT id, aggregate_type, aggregate_id, event_type, event_version,
                       payload::text AS payload, occurred_at, published_at, status,
                       attempts, next_attempt_at, last_error
                FROM outbox_events
                """ + where + " ORDER BY occurred_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapOutboxEvent(rs),
                queryParams.toArray()
        );

        return PageResponse.from(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), totalCount));
    }

    @Transactional
    public OutboxEventResponse replayOutboxEvent(Authentication auth, UUID eventId) {
        List<OutboxEventResponse> rows = jdbcTemplate.query(
                """
                SELECT id, aggregate_type, aggregate_id, event_type, event_version,
                       payload::text AS payload, occurred_at, published_at, status,
                       attempts, next_attempt_at, last_error
                FROM outbox_events
                WHERE id = ?
                FOR UPDATE
                """,
                (rs, rowNum) -> mapOutboxEvent(rs),
                eventId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Outbox event not found: " + eventId);
        }
        OutboxEventResponse current = rows.getFirst();
        if (!"FAILED".equals(current.status())) {
            throw new BusinessRuleException("Only FAILED outbox events can be replayed; current status: " + current.status());
        }

        jdbcTemplate.update(
                """
                UPDATE outbox_events
                SET status = 'PENDING',
                    next_attempt_at = now(),
                    last_error = NULL
                WHERE id = ?
                """,
                eventId
        );

        UUID actorId = scopedAccessService.currentUserId(auth);
        writeAuditLog(actorId, "OUTBOX_EVENT_REPLAYED", "OUTBOX_EVENT", eventId);

        return jdbcTemplate.queryForObject(
                """
                SELECT id, aggregate_type, aggregate_id, event_type, event_version,
                       payload::text AS payload, occurred_at, published_at, status,
                       attempts, next_attempt_at, last_error
                FROM outbox_events
                WHERE id = ?
                """,
                (rs, rowNum) -> mapOutboxEvent(rs),
                eventId
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<DeadLetterEventResponse> listDeadLetters(
            Boolean resolved,
            String topic,
            String consumerName,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (Boolean.TRUE.equals(resolved)) {
            where.append(" AND resolved_at IS NOT NULL ");
        } else if (Boolean.FALSE.equals(resolved)) {
            where.append(" AND resolved_at IS NULL ");
        }
        if (topic != null && !topic.isBlank()) {
            where.append(" AND topic = ? ");
            params.add(topic.trim());
        }
        if (consumerName != null && !consumerName.isBlank()) {
            where.append(" AND consumer_name = ? ");
            params.add(consumerName.trim());
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dead_letter_events" + where,
                Long.class,
                params.toArray()
        );
        long totalCount = total != null ? total : 0L;

        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add((long) safePage * safeSize);

        List<DeadLetterEventResponse> rows = jdbcTemplate.query(
                """
                SELECT id, original_event_id, topic, partition, "offset", message_key,
                       payload::text AS payload, headers::text AS headers, consumer_name,
                       failure_reason, failure_count, first_failed_at, last_failed_at,
                       resolved_at, resolved_by, resolution_note
                FROM dead_letter_events
                """ + where + " ORDER BY last_failed_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapDeadLetter(rs),
                queryParams.toArray()
        );

        return PageResponse.from(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), totalCount));
    }

    @Transactional
    public DeadLetterEventResponse retryDeadLetter(Authentication auth, UUID eventId) {
        List<DeadLetterEventResponse> rows = jdbcTemplate.query(
                """
                SELECT id, original_event_id, topic, partition, "offset", message_key,
                       payload::text AS payload, headers::text AS headers, consumer_name,
                       failure_reason, failure_count, first_failed_at, last_failed_at,
                       resolved_at, resolved_by, resolution_note
                FROM dead_letter_events
                WHERE id = ?
                FOR UPDATE
                """,
                (rs, rowNum) -> mapDeadLetterRaw(rs),
                eventId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Dead-letter event not found: " + eventId);
        }
        DeadLetterEventResponse current = rows.getFirst();
        if (current.resolvedAt() != null) {
            throw new BusinessRuleException("Dead-letter event is already resolved: " + eventId);
        }

        UUID aggregateId = current.originalEventId() != null ? current.originalEventId() : current.id();
        jdbcTemplate.update(
                """
                INSERT INTO outbox_events (aggregate_type, aggregate_id, event_type, payload, status)
                VALUES ('DEAD_LETTER', ?, ?, ?::jsonb, 'PENDING')
                """,
                aggregateId,
                current.topic(),
                current.payload()
        );

        UUID actorId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                """
                UPDATE dead_letter_events
                SET resolved_at = now(),
                    resolved_by = ?,
                    resolution_note = 'Requeued to outbox for retry'
                WHERE id = ?
                """,
                actorId,
                eventId
        );

        writeAuditLog(actorId, "DEAD_LETTER_RETRIED", "DEAD_LETTER_EVENT", eventId);

        return jdbcTemplate.queryForObject(
                """
                SELECT id, original_event_id, topic, partition, "offset", message_key,
                       payload::text AS payload, headers::text AS headers, consumer_name,
                       failure_reason, failure_count, first_failed_at, last_failed_at,
                       resolved_at, resolved_by, resolution_note
                FROM dead_letter_events
                WHERE id = ?
                """,
                (rs, rowNum) -> mapDeadLetter(rs),
                eventId
        );
    }

    @Transactional
    public DeadLetterEventResponse resolveDeadLetter(
            Authentication auth,
            UUID eventId,
            ResolveDeadLetterRequest req
    ) {
        List<DeadLetterEventResponse> rows = jdbcTemplate.query(
                """
                SELECT id, original_event_id, topic, partition, "offset", message_key,
                       payload::text AS payload, headers::text AS headers, consumer_name,
                       failure_reason, failure_count, first_failed_at, last_failed_at,
                       resolved_at, resolved_by, resolution_note
                FROM dead_letter_events
                WHERE id = ?
                FOR UPDATE
                """,
                (rs, rowNum) -> mapDeadLetter(rs),
                eventId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Dead-letter event not found: " + eventId);
        }
        if (rows.getFirst().resolvedAt() != null) {
            throw new BusinessRuleException("Dead-letter event is already resolved: " + eventId);
        }

        UUID actorId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                """
                UPDATE dead_letter_events
                SET resolved_at = now(),
                    resolved_by = ?,
                    resolution_note = ?
                WHERE id = ?
                """,
                actorId,
                req.resolutionNote().trim(),
                eventId
        );

        writeAuditLog(actorId, "DEAD_LETTER_RESOLVED", "DEAD_LETTER_EVENT", eventId);

        return jdbcTemplate.queryForObject(
                """
                SELECT id, original_event_id, topic, partition, "offset", message_key,
                       payload::text AS payload, headers::text AS headers, consumer_name,
                       failure_reason, failure_count, first_failed_at, last_failed_at,
                       resolved_at, resolved_by, resolution_note
                FROM dead_letter_events
                WHERE id = ?
                """,
                (rs, rowNum) -> mapDeadLetter(rs),
                eventId
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<ProcessedEventResponse> listProcessedEvents(
            String consumerName,
            UUID eventId,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = clampSize(size);

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (consumerName != null && !consumerName.isBlank()) {
            where.append(" AND consumer_name = ? ");
            params.add(consumerName.trim());
        }
        if (eventId != null) {
            where.append(" AND event_id = ? ");
            params.add(eventId);
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM processed_events" + where,
                Long.class,
                params.toArray()
        );
        long totalCount = total != null ? total : 0L;

        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add((long) safePage * safeSize);

        List<ProcessedEventResponse> rows = jdbcTemplate.query(
                """
                SELECT consumer_name, event_id, processed_at
                FROM processed_events
                """ + where + " ORDER BY processed_at DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new ProcessedEventResponse(
                        rs.getString("consumer_name"),
                        rs.getObject("event_id", UUID.class),
                        toInstant(rs.getTimestamp("processed_at"))
                ),
                queryParams.toArray()
        );

        return PageResponse.from(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), totalCount));
    }

    private void writeAuditLog(UUID actorUserId, String action, String resourceType, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, ?, ?)",
                actorUserId,
                action,
                resourceType,
                resourceId
        );
    }

    private AuditLogResponse mapAuditLog(ResultSet rs) throws SQLException {
        return new AuditLogResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_user_id", UUID.class),
                rs.getString("action"),
                rs.getString("resource_type"),
                rs.getObject("resource_id", UUID.class),
                rs.getObject("organization_id", UUID.class),
                redactJson(rs.getString("before_state")),
                redactJson(rs.getString("after_state")),
                rs.getString("ip_address"),
                rs.getString("user_agent"),
                rs.getString("correlation_id"),
                toInstant(rs.getTimestamp("created_at"))
        );
    }

    private OutboxEventResponse mapOutboxEvent(ResultSet rs) throws SQLException {
        return new OutboxEventResponse(
                rs.getObject("id", UUID.class),
                rs.getString("aggregate_type"),
                rs.getObject("aggregate_id", UUID.class),
                rs.getString("event_type"),
                rs.getInt("event_version"),
                redactJson(rs.getString("payload")),
                toInstant(rs.getTimestamp("occurred_at")),
                toInstant(rs.getTimestamp("published_at")),
                rs.getString("status"),
                rs.getInt("attempts"),
                toInstant(rs.getTimestamp("next_attempt_at")),
                rs.getString("last_error")
        );
    }

    private DeadLetterEventResponse mapDeadLetter(ResultSet rs) throws SQLException {
        return mapDeadLetterInternal(rs, true);
    }

    private DeadLetterEventResponse mapDeadLetterRaw(ResultSet rs) throws SQLException {
        return mapDeadLetterInternal(rs, false);
    }

    private DeadLetterEventResponse mapDeadLetterInternal(ResultSet rs, boolean redact) throws SQLException {
        String payload = rs.getString("payload");
        String headers = rs.getString("headers");
        return new DeadLetterEventResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("original_event_id", UUID.class),
                rs.getString("topic"),
                rs.getObject("partition", Integer.class),
                rs.getObject("offset", Long.class),
                rs.getString("message_key"),
                redact ? redactJson(payload) : payload,
                redact ? redactJson(headers) : headers,
                rs.getString("consumer_name"),
                rs.getString("failure_reason"),
                rs.getInt("failure_count"),
                toInstant(rs.getTimestamp("first_failed_at")),
                toInstant(rs.getTimestamp("last_failed_at")),
                toInstant(rs.getTimestamp("resolved_at")),
                rs.getObject("resolved_by", UUID.class),
                rs.getString("resolution_note")
        );
    }

    String redactJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return rawJson;
        }
        try {
            JsonNode tree = objectMapper.readTree(rawJson);
            redactNode(tree);
            return objectMapper.writeValueAsString(tree);
        } catch (Exception ex) {
            return rawJson;
        }
    }

    private void redactNode(JsonNode node) {
        if (node instanceof ObjectNode obj) {
            Iterator<Map.Entry<String, JsonNode>> fields = obj.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (SENSITIVE_KEYS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                    entry.setValue(TextNode.valueOf("[REDACTED]"));
                } else {
                    redactNode(entry.getValue());
                }
            }
        } else if (node instanceof ArrayNode arr) {
            for (JsonNode item : arr) {
                redactNode(item);
            }
        }
    }

    private static void validateDateRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException("'from' timestamp must not be after 'to' timestamp");
        }
    }

    private static int clampSize(int size) {
        if (size <= 0) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }
}
