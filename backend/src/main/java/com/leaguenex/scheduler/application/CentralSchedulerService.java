package com.leaguenex.scheduler.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CentralSchedulerService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public CentralSchedulerService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    public record ReminderEventRequest(
            String eventType,
            String aggregateType,
            UUID aggregateId,
            UUID organizationId,
            Instant eventStartAt,
            Collection<UUID> recipientUserIds,
            Map<String, Object> payload) {}

    @Transactional
    public int scheduleEventReminders(ReminderEventRequest request) {
        if (request == null || request.aggregateId() == null || request.eventStartAt() == null) {
            return 0;
        }
        if (request.recipientUserIds() == null || request.recipientUserIds().isEmpty()) {
            return 0;
        }
        int version = currentScheduleVersion(request.eventType(), request.aggregateType(), request.aggregateId());
        return insertRemindersForVersion(request, version);
    }

    @Transactional
    public int rescheduleEventReminders(ReminderEventRequest request) {
        if (request == null || request.aggregateId() == null || request.eventStartAt() == null) {
            return 0;
        }
        cancelEventReminders(request.eventType(), request.aggregateType(), request.aggregateId(), "Event rescheduled");
        int nextVersion = currentScheduleVersion(request.eventType(), request.aggregateType(), request.aggregateId()) + 1;
        return insertRemindersForVersion(request, nextVersion);
    }

    /**
     * Idempotent reconciliation scoped by job_type:
     * - If recipients became empty, cancels PENDING jobs for this job_type.
     * - If event_start_at changed, reschedules this job_type at schedule_version + 1.
     * - Otherwise cancels PENDING jobs for removed recipients, preserves existing PENDING/COMPLETED jobs,
     *   and inserts missing reminders for newly added recipients.
     */
    @Transactional
    public int reconcileEventReminders(ReminderEventRequest request) {
        if (request == null || request.aggregateId() == null || request.eventStartAt() == null) {
            return 0;
        }
        Set<UUID> targetRecipients = new LinkedHashSet<>();
        if (request.recipientUserIds() != null) {
            for (UUID uid : request.recipientUserIds()) {
                if (uid != null) targetRecipients.add(uid);
            }
        }
        if (targetRecipients.isEmpty()) {
            cancelEventReminders(request.eventType(), request.aggregateType(), request.aggregateId(), "No active recipients");
            return 0;
        }

        List<Timestamp> existingStarts = jdbcTemplate.queryForList(
                "SELECT DISTINCT event_start_at FROM scheduled_jobs WHERE job_type = ? AND aggregate_type = ? AND aggregate_id = ? AND status = 'PENDING'",
                Timestamp.class, request.eventType(), request.aggregateType(), request.aggregateId());
        if (!existingStarts.isEmpty()) {
            Instant existingStart = existingStarts.get(0).toInstant();
            if (Math.abs(existingStart.getEpochSecond() - request.eventStartAt().getEpochSecond()) > 5) {
                return rescheduleEventReminders(request);
            }
            cancelRemovedRecipients(request.eventType(), request.aggregateType(), request.aggregateId(), targetRecipients);
            int version = currentScheduleVersion(request.eventType(), request.aggregateType(), request.aggregateId());
            return insertRemindersForVersion(request, version);
        }
        return scheduleEventReminders(request);
    }

    @Transactional
    public int cancelEventReminders(String aggregateType, UUID aggregateId, String reason) {
        return jdbcTemplate.update(
                """
                UPDATE scheduled_jobs
                SET status = 'CANCELLED',
                    last_error = COALESCE(?, last_error),
                    updated_at = now()
                WHERE aggregate_type = ? AND aggregate_id = ? AND status = 'PENDING'
                """,
                reason, aggregateType, aggregateId);
    }

    @Transactional
    public int cancelEventReminders(String jobType, String aggregateType, UUID aggregateId, String reason) {
        return jdbcTemplate.update(
                """
                UPDATE scheduled_jobs
                SET status = 'CANCELLED',
                    last_error = COALESCE(?, last_error),
                    updated_at = now()
                WHERE job_type = ? AND aggregate_type = ? AND aggregate_id = ? AND status = 'PENDING'
                """,
                reason, jobType, aggregateType, aggregateId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSummary(Authentication auth, UUID organizationId) {
        List<UUID> scopedOrgs = resolveAllowedOrganizations(auth, organizationId);
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendOrgScopeFilter(where, params, scopedOrgs);
        List<Map<String, Object>> counts = jdbcTemplate.queryForList(
                "SELECT status, COUNT(*) AS cnt FROM scheduled_jobs" + where + " GROUP BY status", params.toArray());
        Map<String, Long> byStatus = new LinkedHashMap<>();
        long total = 0;
        for (Map<String, Object> row : counts) {
            long c = ((Number) row.get("cnt")).longValue();
            byStatus.put(String.valueOf(row.get("status")), c);
            total += c;
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", total);
        summary.put("pending", byStatus.getOrDefault("PENDING", 0L));
        summary.put("processing", byStatus.getOrDefault("PROCESSING", 0L));
        summary.put("completed", byStatus.getOrDefault("COMPLETED", 0L));
        summary.put("failed", byStatus.getOrDefault("FAILED", 0L));
        summary.put("cancelled", byStatus.getOrDefault("CANCELLED", 0L));
        return summary;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listJobs(
            Authentication auth, String jobType, String status, UUID organizationId, int page, int size) {
        List<UUID> scopedOrgs = resolveAllowedOrganizations(auth, organizationId);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page, 0) * safeSize;
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendOrgScopeFilter(where, params, scopedOrgs);
        if (jobType != null && !jobType.isBlank()) {
            where.append(" AND job_type = ?");
            params.add(jobType.toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            params.add(status.toUpperCase());
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM scheduled_jobs" + where, Long.class, params.toArray());
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(offset);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM scheduled_jobs" + where + " ORDER BY scheduled_at DESC LIMIT ? OFFSET ?",
                queryParams.toArray());
        return Map.of("items", rows, "page", Math.max(page, 0), "size", safeSize,
                "total", total != null ? total : 0L);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getJobDetails(Authentication auth, UUID jobId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM scheduled_jobs WHERE id = ?", jobId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Scheduled job not found");
        Map<String, Object> job = rows.get(0);
        authorizeJobRead(auth, job);
        List<Map<String, Object>> executions = jdbcTemplate.queryForList(
                "SELECT * FROM scheduled_job_executions WHERE job_id = ? ORDER BY started_at DESC", jobId);
        return Map.of("job", job, "executions", executions);
    }

    @Transactional
    public Map<String, Object> retryJob(Authentication auth, UUID jobId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> existing = jdbcTemplate.queryForList("SELECT * FROM scheduled_jobs WHERE id = ?", jobId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Scheduled job not found");
        authorizeJobManage(auth, existing.get(0));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE scheduled_jobs
                SET status = 'PENDING',
                    next_retry_at = now(),
                    claimed_at = NULL,
                    lease_until = NULL,
                    last_error = NULL,
                    updated_at = now()
                WHERE id = ? AND status IN ('FAILED', 'CANCELLED')
                RETURNING *
                """,
                jobId);
        if (rows.isEmpty()) {
            throw new BusinessRuleException("Job not in FAILED/CANCELLED state");
        }
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'SCHEDULER_JOB_RETRY', 'SCHEDULED_JOB', ?, ?)",
                actorId, jobId, existing.get(0).get("organization_id"));
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> cancelJob(Authentication auth, UUID jobId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> existing = jdbcTemplate.queryForList("SELECT * FROM scheduled_jobs WHERE id = ?", jobId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Scheduled job not found");
        authorizeJobManage(auth, existing.get(0));

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE scheduled_jobs
                SET status = 'CANCELLED',
                    updated_at = now()
                WHERE id = ? AND status = 'PENDING'
                RETURNING *
                """,
                jobId);
        if (rows.isEmpty()) {
            throw new BusinessRuleException("Job not in PENDING state");
        }
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'SCHEDULER_JOB_CANCEL', 'SCHEDULED_JOB', ?, ?)",
                actorId, jobId, existing.get(0).get("organization_id"));
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listReminderRules(Authentication auth, String eventType, UUID organizationId) {
        List<UUID> scopedOrgs = resolveAllowedOrganizations(auth, organizationId);
        if (scopedOrgs == null) {
            if (eventType != null && !eventType.isBlank()) {
                return jdbcTemplate.queryForList(
                        "SELECT * FROM reminder_rules WHERE event_type = ? ORDER BY offset_minutes DESC",
                        eventType.toUpperCase());
            }
            return jdbcTemplate.queryForList("SELECT * FROM reminder_rules ORDER BY event_type, offset_minutes DESC");
        }
        String placeholders = String.join(",", Collections.nCopies(scopedOrgs.size(), "?"));
        List<Object> params = new ArrayList<>(scopedOrgs);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM reminder_rules WHERE (organization_id IS NULL OR organization_id IN (" + placeholders + "))");
        if (eventType != null && !eventType.isBlank()) {
            sql.append(" AND event_type = ?");
            params.add(eventType.toUpperCase());
        }
        sql.append(" ORDER BY event_type, offset_minutes DESC");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> createReminderRule(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID orgId = body.get("organizationId") != null ? UUID.fromString(String.valueOf(body.get("organizationId"))) : null;
        if (orgId != null) {
            scopedAccessService.requireOrganizationAccess(auth, orgId);
        } else if (!scopedAccessService.isSuperAdmin(userId)) {
            throw new UnauthorizedOperationException("Only Super Admin can create global reminder rules");
        }
        String eventType = String.valueOf(body.get("eventType")).toUpperCase();
        int offsetMinutes = ((Number) body.get("offsetMinutes")).intValue();
        if (offsetMinutes < 0) throw new BusinessRuleException("offsetMinutes must be >= 0");
        String label = String.valueOf(body.getOrDefault("reminderLabel", offsetMinutes + " minutes"));
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO reminder_rules (organization_id, event_type, offset_minutes, reminder_label, enabled) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId, eventType, offsetMinutes, label, !Boolean.FALSE.equals(body.get("enabled")));
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'REMINDER_RULE_CREATED', 'REMINDER_RULE', ?, ?)",
                userId, row.get("id"), orgId);
        return row;
    }

    @Transactional
    public Map<String, Object> updateReminderRule(Authentication auth, UUID ruleId, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT organization_id FROM reminder_rules WHERE id = ?", ruleId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Reminder rule not found");
        UUID orgId = (UUID) existing.get(0).get("organization_id");
        if (orgId != null) {
            scopedAccessService.requireOrganizationAccess(auth, orgId);
        } else if (!scopedAccessService.isSuperAdmin(userId)) {
            throw new UnauthorizedOperationException("Only Super Admin can modify global reminder rules");
        }

        Integer offset = body.get("offsetMinutes") != null ? ((Number) body.get("offsetMinutes")).intValue() : null;
        if (offset != null && offset < 0) throw new BusinessRuleException("offsetMinutes must be >= 0");
        Boolean enabled = body.get("enabled") != null ? Boolean.valueOf(String.valueOf(body.get("enabled"))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE reminder_rules
                SET offset_minutes = COALESCE(?, offset_minutes),
                    reminder_label = COALESCE(?, reminder_label),
                    enabled = COALESCE(?, enabled),
                    updated_at = now()
                WHERE id = ? RETURNING *
                """,
                offset, body.get("reminderLabel"), enabled, ruleId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'REMINDER_RULE_UPDATED', 'REMINDER_RULE', ?, ?)",
                userId, ruleId, orgId);
        return row;
    }

    @Transactional
    public void deleteReminderRule(Authentication auth, UUID ruleId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT organization_id FROM reminder_rules WHERE id = ?", ruleId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Reminder rule not found");
        UUID orgId = (UUID) existing.get(0).get("organization_id");
        if (orgId != null) {
            scopedAccessService.requireOrganizationAccess(auth, orgId);
        } else if (!scopedAccessService.isSuperAdmin(userId)) {
            throw new UnauthorizedOperationException("Only Super Admin can delete global reminder rules");
        }
        jdbcTemplate.update("DELETE FROM reminder_rules WHERE id = ?", ruleId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'REMINDER_RULE_DELETED', 'REMINDER_RULE', ?, ?)",
                userId, ruleId, orgId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTemplates() {
        return jdbcTemplate.queryForList("SELECT * FROM notification_templates ORDER BY event_type");
    }

    @Transactional
    public Map<String, Object> updateTemplate(Authentication auth, UUID templateId, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (!scopedAccessService.isSuperAdmin(userId)) {
            throw new UnauthorizedOperationException("Only Super Admin can update notification templates");
        }
        Boolean active = body.get("active") != null ? Boolean.valueOf(String.valueOf(body.get("active"))) : null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE notification_templates
                SET title_template = COALESCE(?, title_template),
                    body_template = COALESCE(?, body_template),
                    deep_link_template = COALESCE(?, deep_link_template),
                    active = COALESCE(?, active),
                    updated_at = now()
                WHERE id = ? RETURNING *
                """,
                body.get("titleTemplate"), body.get("bodyTemplate"), body.get("deepLinkTemplate"), active, templateId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Notification template not found");
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, 'NOTIFICATION_TEMPLATE_UPDATED', 'NOTIFICATION_TEMPLATE', ?)",
                userId, templateId);
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyUpcomingReminders(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                """
                SELECT id, job_type, aggregate_type, aggregate_id, scheduled_at, event_start_at,
                       reminder_offset_minutes, reminder_label, payload, status
                FROM scheduled_jobs
                WHERE recipient_user_id = ? AND status IN ('PENDING', 'PROCESSING')
                ORDER BY scheduled_at ASC
                LIMIT 50
                """,
                userId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyUpcomingSchedule(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT ON (aggregate_type, aggregate_id)
                       aggregate_type, aggregate_id, event_start_at, payload, job_type
                FROM scheduled_jobs
                WHERE recipient_user_id = ? AND status IN ('PENDING', 'PROCESSING') AND event_start_at >= now() - interval '2 hours'
                ORDER BY aggregate_type, aggregate_id, event_start_at ASC
                LIMIT 50
                """,
                userId);
    }

    private void cancelRemovedRecipients(
            String jobType, String aggregateType, UUID aggregateId, Set<UUID> activeRecipients) {
        String placeholders = String.join(",", Collections.nCopies(activeRecipients.size(), "?"));
        List<Object> params = new ArrayList<>();
        params.add(jobType);
        params.add(aggregateType);
        params.add(aggregateId);
        params.addAll(activeRecipients);
        jdbcTemplate.update(
                "UPDATE scheduled_jobs SET status = 'CANCELLED', last_error = 'Recipient removed', updated_at = now() "
                        + "WHERE job_type = ? AND aggregate_type = ? AND aggregate_id = ? AND status = 'PENDING' "
                        + "AND recipient_user_id IS NOT NULL AND recipient_user_id NOT IN (" + placeholders + ")",
                params.toArray());
    }

    private int currentScheduleVersion(String jobType, String aggregateType, UUID aggregateId) {
        Integer v = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(schedule_version), 1) FROM scheduled_jobs WHERE job_type = ? AND aggregate_type = ? AND aggregate_id = ?",
                Integer.class, jobType, aggregateType, aggregateId);
        return v != null ? v : 1;
    }

    private int insertRemindersForVersion(ReminderEventRequest req, int version) {
        List<Map<String, Object>> rules = loadEffectiveRules(req.eventType(), req.organizationId());
        if (rules.isEmpty()) return 0;

        String payloadJson = toJson(req.payload());
        Instant now = Instant.now();
        int created = 0;

        for (UUID recipientId : req.recipientUserIds()) {
            if (recipientId == null) continue;
            for (Map<String, Object> rule : rules) {
                int offsetMinutes = ((Number) rule.get("offset_minutes")).intValue();
                String label = String.valueOf(rule.get("reminder_label"));
                Instant fireAt = req.eventStartAt().minus(offsetMinutes, ChronoUnit.MINUTES);
                if (fireAt.isBefore(now.minus(5, ChronoUnit.MINUTES))) {
                    continue;
                }
                String idemKey = req.eventType() + ":" + req.aggregateId() + ":" + recipientId
                        + ":" + offsetMinutes + ":v" + version;
                int inserted = jdbcTemplate.update(
                        """
                        INSERT INTO scheduled_jobs (
                            job_type, aggregate_type, aggregate_id, organization_id, recipient_user_id,
                            scheduled_at, event_start_at, schedule_version, reminder_offset_minutes,
                            reminder_label, payload, status, idempotency_key
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, 'PENDING', ?)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        """,
                        req.eventType(), req.aggregateType(), req.aggregateId(), req.organizationId(),
                        recipientId, Timestamp.from(fireAt), Timestamp.from(req.eventStartAt()),
                        version, offsetMinutes, label, payloadJson, idemKey);
                created += inserted;
            }
        }
        return created;
    }

    private List<Map<String, Object>> loadEffectiveRules(String eventType, UUID orgId) {
        if (orgId != null) {
            List<Map<String, Object>> orgRules = jdbcTemplate.queryForList(
                    "SELECT offset_minutes, reminder_label FROM reminder_rules WHERE organization_id = ? AND event_type = ? AND enabled = true ORDER BY offset_minutes DESC",
                    orgId, eventType);
            if (!orgRules.isEmpty()) return orgRules;
        }
        return jdbcTemplate.queryForList(
                "SELECT offset_minutes, reminder_label FROM reminder_rules WHERE organization_id IS NULL AND event_type = ? AND enabled = true ORDER BY offset_minutes DESC",
                eventType);
    }

    private List<UUID> resolveAllowedOrganizations(Authentication auth, UUID requestedOrgId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) {
            return requestedOrgId != null ? List.of(requestedOrgId) : null;
        }
        if (requestedOrgId != null) {
            scopedAccessService.requireOrganizationAccess(auth, requestedOrgId);
            return List.of(requestedOrgId);
        }
        Set<UUID> orgIds = new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT organization_id FROM organization_memberships
                WHERE user_id = ? AND membership_status = 'ACTIVE'
                UNION
                SELECT organization_id FROM user_role_assignments
                WHERE user_id = ? AND organization_id IS NOT NULL AND (expires_at IS NULL OR expires_at > now())
                """,
                UUID.class, userId, userId));
        if (orgIds.isEmpty()) {
            throw new UnauthorizedOperationException("No authorized organization access");
        }
        return new ArrayList<>(orgIds);
    }

    private void appendOrgScopeFilter(StringBuilder where, List<Object> params, List<UUID> scopedOrgs) {
        if (scopedOrgs == null) return;
        String placeholders = String.join(",", Collections.nCopies(scopedOrgs.size(), "?"));
        where.append(" AND organization_id IN (").append(placeholders).append(")");
        params.addAll(scopedOrgs);
    }

    private void authorizeJobRead(Authentication auth, Map<String, Object> job) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) return;
        UUID recipientId = (UUID) job.get("recipient_user_id");
        if (userId.equals(recipientId)) return;
        UUID orgId = (UUID) job.get("organization_id");
        if (orgId != null) {
            scopedAccessService.requireOrganizationAccess(auth, orgId);
            return;
        }
        throw new UnauthorizedOperationException("Access denied to scheduled job");
    }

    private void authorizeJobManage(Authentication auth, Map<String, Object> job) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) return;
        UUID orgId = (UUID) job.get("organization_id");
        if (orgId != null) {
            scopedAccessService.requireOrganizationAccess(auth, orgId);
            return;
        }
        throw new UnauthorizedOperationException("Only Super Admin can manage global jobs");
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload != null ? payload : Map.of());
        } catch (Exception ex) {
            return "{}";
        }
    }
}
