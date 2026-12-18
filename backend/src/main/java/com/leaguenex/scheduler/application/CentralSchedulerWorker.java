package com.leaguenex.scheduler.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.websocket.WebSocketEvents.UserNotificationEvent;
import com.leaguenex.notification.domain.Notification;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import com.leaguenex.scheduler.application.NotificationTemplateRenderer.RenderedNotification;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "leaguenex.scheduler.worker.enabled", havingValue = "true", matchIfMissing = true)
public class CentralSchedulerWorker {

    private static final Logger log = LoggerFactory.getLogger(CentralSchedulerWorker.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRenderer templateRenderer;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final boolean mailEnabled;
    private final boolean pushEnabled;
    private final boolean smsEnabled;

    public CentralSchedulerWorker(
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager,
            NotificationRepository notificationRepository,
            NotificationTemplateRenderer templateRenderer,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            @Value("${leaguenex.mail.enabled:false}") boolean mailEnabled,
            @Value("${leaguenex.push.enabled:false}") boolean pushEnabled,
            @Value("${leaguenex.sms.enabled:false}") boolean smsEnabled) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.notificationRepository = notificationRepository;
        this.templateRenderer = templateRenderer;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.mailEnabled = mailEnabled;
        this.pushEnabled = pushEnabled;
        this.smsEnabled = smsEnabled;
    }

    @Scheduled(fixedDelayString = "${leaguenex.scheduler.poll-interval-ms:5000}")
    public int pollAndExecuteDueJobs() {
        // Fail any expired-lease jobs that have already exhausted max_attempts
        transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update(
                """
                UPDATE scheduled_jobs
                SET status = 'FAILED',
                    last_error = COALESCE(last_error, 'Processing lease expired after max attempts'),
                    claimed_at = NULL,
                    lease_until = NULL,
                    updated_at = now()
                WHERE status = 'PROCESSING' AND lease_until < now() AND attempt_count >= max_attempts
                """));

        Timestamp claimToken = Timestamp.from(Instant.now());
        List<Map<String, Object>> claimed = transactionTemplate.execute(status -> {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    """
                    SELECT *
                    FROM scheduled_jobs
                    WHERE attempt_count < max_attempts
                      AND (
                        (status = 'PENDING' AND scheduled_at <= now() AND (next_retry_at IS NULL OR next_retry_at <= now()))
                        OR (status = 'PROCESSING' AND lease_until < now())
                      )
                    ORDER BY scheduled_at ASC
                    LIMIT 50
                    FOR UPDATE SKIP LOCKED
                    """);
            for (Map<String, Object> row : rows) {
                int newAttempt = ((Number) row.get("attempt_count")).intValue() + 1;
                row.put("attempt_count", newAttempt);
                row.put("claimed_at", claimToken);
                jdbcTemplate.update(
                        """
                        UPDATE scheduled_jobs
                        SET status = 'PROCESSING',
                            attempt_count = attempt_count + 1,
                            claimed_at = ?,
                            lease_until = now() + interval '60 seconds',
                            updated_at = now()
                        WHERE id = ?
                        """,
                        claimToken, row.get("id"));
            }
            return rows;
        });

        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        int processed = 0;
        for (Map<String, Object> job : claimed) {
            processClaimedJob(job);
            processed++;
        }
        return processed;
    }

    public boolean renewLease(UUID jobId, Timestamp claimToken, int additionalSeconds) {
        int updated = jdbcTemplate.update(
                """
                UPDATE scheduled_jobs
                SET lease_until = now() + make_interval(secs => ?), updated_at = now()
                WHERE id = ? AND status = 'PROCESSING' AND (?::timestamptz IS NULL OR claimed_at = ?)
                """,
                Math.max(15, additionalSeconds), jobId, claimToken, claimToken);
        return updated > 0;
    }

    private void processClaimedJob(Map<String, Object> job) {
        UUID jobId = (UUID) job.get("id");
        Timestamp claimToken = (Timestamp) job.get("claimed_at");
        String correlationId = UUID.randomUUID().toString();
        String jobType = String.valueOf(job.get("job_type"));
        String aggregateType = String.valueOf(job.get("aggregate_type"));
        UUID aggregateId = (UUID) job.get("aggregate_id");
        UUID recipientId = (UUID) job.get("recipient_user_id");
        int attempt = ((Number) job.get("attempt_count")).intValue();
        int maxAttempts = ((Number) job.get("max_attempts")).intValue();
        Instant eventStartAt = ((Timestamp) job.get("event_start_at")).toInstant();

        if (claimToken != null && !renewLease(jobId, claimToken, 60)) {
            log.warn("Skipping jobId={} because lease was lost or job was reclaimed", jobId);
            return;
        }

        try {
            if (!isAggregateEligible(aggregateType, aggregateId)) {
                cancelClaimedJob(jobId, claimToken, attempt, "Aggregate no longer eligible", correlationId);
                return;
            }
            if (eventStartAt.isBefore(Instant.now().minusSeconds(300))) {
                cancelClaimedJob(jobId, claimToken, attempt, "Event start time has already passed", correlationId);
                return;
            }

            if (recipientId == null) {
                transactionTemplate.executeWithoutResult(status -> markCompleted(jobId, claimToken, attempt, correlationId));
                return;
            }

            Map<String, Object> pref = loadRecipientPreferences(recipientId);
            String timezone = String.valueOf(pref.getOrDefault("timezone", "UTC"));
            if (templateRenderer.isWithinQuietHours(
                    Instant.now(), timezone, (Time) pref.get("quiet_hours_start"), (Time) pref.get("quiet_hours_end"))) {
                Instant deferTo = Instant.now().plusSeconds(900);
                // Do not postpone past event start; cancel if event starts before deferral window
                if (deferTo.isAfter(eventStartAt)) {
                    cancelClaimedJob(jobId, claimToken, attempt, "Suppressed: quiet hours overlap event start", correlationId);
                    return;
                }
                transactionTemplate.executeWithoutResult(status -> {
                    int updated = jdbcTemplate.update(
                            """
                            UPDATE scheduled_jobs
                            SET status = 'PENDING',
                                attempt_count = GREATEST(0, attempt_count - 1),
                                next_retry_at = ?,
                                claimed_at = NULL,
                                lease_until = NULL,
                                updated_at = now()
                            WHERE id = ? AND status = 'PROCESSING' AND (?::timestamptz IS NULL OR claimed_at = ?)
                            """,
                            Timestamp.from(deferTo), jobId, claimToken, claimToken);
                    if (updated > 0) {
                        recordExecution(jobId, attempt, "RETRY_SCHEDULED", "Deferred due to user quiet hours", correlationId);
                    }
                });
                return;
            }
            String reminderLabel = String.valueOf(job.get("reminder_label"));
            Map<String, Object> payload = parsePayload(job.get("payload"));
            String recipientName = String.valueOf(pref.getOrDefault("full_name", "Member"));

            RenderedNotification rendered = renderForJobType(
                    jobType, eventStartAt, timezone, reminderLabel, recipientName, payload);

            boolean inAppEnabled = !Boolean.FALSE.equals(pref.get("notification_in_app"));
            boolean emailPref = !Boolean.FALSE.equals(pref.get("notification_email"));
            boolean pushPref = Boolean.TRUE.equals(pref.get("notification_push"));
            boolean smsPref = Boolean.TRUE.equals(pref.get("notification_sms"));

            transactionTemplate.executeWithoutResult(status -> {
                int completed = markCompleted(jobId, claimToken, attempt, correlationId);
                if (completed == 0) {
                    log.warn("Fence mismatch on completion for jobId={}; skipping notification dispatch", jobId);
                    return;
                }
                if (inAppEnabled || emailPref || pushPref || smsPref) {
                    Notification notification = Notification.builder()
                            .userId(recipientId)
                            .notificationType(jobType)
                            .title(rendered.title())
                            .message(rendered.message())
                            .payload(mergeDeepLink(payload, rendered.deepLink()))
                            .build();
                    Notification saved = notificationRepository.save(notification);

                    if (inAppEnabled) {
                        eventPublisher.publishEvent(new UserNotificationEvent(
                                recipientId, saved.getId(), saved.getNotificationType(),
                                saved.getTitle(), saved.getMessage()));
                    }
                    if (emailPref && mailEnabled) {
                        enqueueDelivery(saved.getId(), "EMAIL", correlationId, jobId);
                    }
                    if (pushPref && pushEnabled) {
                        enqueueDelivery(saved.getId(), "PUSH", correlationId, jobId);
                    }
                    if (smsPref && smsEnabled) {
                        enqueueDelivery(saved.getId(), "SMS", correlationId, jobId);
                    }
                }
            });
        } catch (Exception ex) {
            log.warn("Scheduled job execution failed jobId={} attempt={} correlationId={}: {}",
                    jobId, attempt, correlationId, ex.getMessage());
            handleFailure(jobId, claimToken, attempt, maxAttempts, ex.getMessage(), correlationId);
        }
    }

    private void enqueueDelivery(UUID notificationId, String channel, String correlationId, UUID jobId) {
        String idemKey = jobId + ":" + channel;
        jdbcTemplate.update(
                """
                INSERT INTO notification_delivery (notification_id, channel, status, attempt_number, attempt_count, correlation_id, idempotency_key)
                VALUES (?, ?, 'PENDING', 1, 0, ?, ?)
                """,
                notificationId, channel, correlationId, idemKey);
    }

    private void cancelClaimedJob(UUID jobId, Timestamp claimToken, int attempt, String reason, String correlationId) {
        transactionTemplate.executeWithoutResult(status -> {
            int updated = jdbcTemplate.update(
                    "UPDATE scheduled_jobs SET status = 'CANCELLED', last_error = ?, claimed_at = NULL, lease_until = NULL, updated_at = now() WHERE id = ? AND status = 'PROCESSING' AND (?::timestamptz IS NULL OR claimed_at = ?)",
                    reason, jobId, claimToken, claimToken);
            if (updated > 0) {
                recordExecution(jobId, attempt, "CANCELLED", reason, correlationId);
            }
        });
    }

    private int markCompleted(UUID jobId, Timestamp claimToken, int attempt, String correlationId) {
        int updated = jdbcTemplate.update(
                """
                UPDATE scheduled_jobs
                SET status = 'COMPLETED',
                    claimed_at = NULL,
                    lease_until = NULL,
                    completed_at = now(),
                    updated_at = now()
                WHERE id = ? AND status = 'PROCESSING' AND (?::timestamptz IS NULL OR claimed_at = ?)
                """,
                jobId, claimToken, claimToken);
        if (updated > 0) {
            recordExecution(jobId, attempt, "COMPLETED", null, correlationId);
        }
        return updated;
    }

    private void handleFailure(UUID jobId, Timestamp claimToken, int attempt, int maxAttempts, String error, String correlationId) {
        boolean exhausted = attempt >= maxAttempts;
        long backoffSeconds = Math.min(3600L, (15L * (1L << Math.min(attempt, 8)))
                + ThreadLocalRandom.current().nextLong(1, 15));
        Instant nextRetry = Instant.now().plusSeconds(backoffSeconds);

        transactionTemplate.executeWithoutResult(status -> {
            int updated = jdbcTemplate.update(
                    """
                    UPDATE scheduled_jobs
                    SET status = ?,
                        attempt_count = ?,
                        next_retry_at = ?,
                        claimed_at = NULL,
                        lease_until = NULL,
                        last_error = ?,
                        updated_at = now()
                    WHERE id = ? AND status = 'PROCESSING' AND (?::timestamptz IS NULL OR claimed_at = ?)
                    """,
                    exhausted ? "FAILED" : "PENDING",
                    attempt,
                    exhausted ? null : Timestamp.from(nextRetry),
                    error,
                    jobId, claimToken, claimToken);
            if (updated > 0) {
                recordExecution(jobId, attempt, exhausted ? "FAILED" : "RETRY_SCHEDULED", error, correlationId);
            }
        });
    }

    private void recordExecution(UUID jobId, int attempt, String status, String error, String correlationId) {
        jdbcTemplate.update(
                "INSERT INTO scheduled_job_executions (job_id, attempt_number, status, error_message, correlation_id) VALUES (?, ?, ?, ?, ?)",
                jobId, attempt, status, error, correlationId);
    }

    private RenderedNotification renderForJobType(
            String jobType, Instant eventStartAt, String timezone, String reminderLabel,
            String recipientName, Map<String, Object> payload) {
        List<Map<String, Object>> templates = jdbcTemplate.queryForList(
                "SELECT title_template, body_template, deep_link_template FROM notification_templates WHERE event_type = ? AND active = true",
                jobType);
        if (templates.isEmpty()) {
            return templateRenderer.render(
                    "Upcoming Event Reminder",
                    "{eventTitle} is scheduled for {eventDate} at {eventTime} (in {reminderOffset}).",
                    "/notifications",
                    eventStartAt, timezone, reminderLabel, recipientName, payload);
        }
        Map<String, Object> t = templates.get(0);
        return templateRenderer.render(
                String.valueOf(t.get("title_template")),
                String.valueOf(t.get("body_template")),
                String.valueOf(t.get("deep_link_template")),
                eventStartAt, timezone, reminderLabel, recipientName, payload);
    }

    private Map<String, Object> loadRecipientPreferences(UUID userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT u.first_name || ' ' || u.last_name AS full_name,
                       COALESCE(up.timezone, 'UTC') AS timezone,
                       COALESCE(up.notification_in_app, true) AS notification_in_app,
                       COALESCE(up.notification_email, true) AS notification_email,
                       COALESCE(up.notification_push, false) AS notification_push,
                       COALESCE(up.notification_sms, false) AS notification_sms,
                       up.quiet_hours_start,
                       up.quiet_hours_end
                FROM users u
                LEFT JOIN user_preferences up ON up.user_id = u.id
                WHERE u.id = ?
                """,
                userId);
        return rows.isEmpty() ? Map.of("timezone", "UTC") : rows.get(0);
    }

    public boolean isAggregateEligible(String aggregateType, UUID aggregateId) {
        if (aggregateType == null || aggregateId == null) return true;
        return switch (aggregateType.toUpperCase()) {
            case "FIXTURE" -> checkStatusNotIn("fixtures", aggregateId, List.of("CANCELLED", "COMPLETED", "POSTPONED"));
            case "MATCH" -> checkStatusNotIn("matches", aggregateId, List.of("CANCELLED", "COMPLETED", "ABANDONED"));
            case "TRAINING_SESSION" -> checkStatusNotIn("training_sessions", aggregateId, List.of("CANCELLED", "COMPLETED"));
            case "TRAVEL_PLAN" -> checkStatusNotIn("travel_plans", aggregateId, List.of("CANCELLED", "COMPLETED"));
            case "LIVE_STREAM" -> checkStatusNotIn("live_streams", aggregateId, List.of("ENDED"));
            case "NEWS_ARTICLE" -> checkStatusNotIn("news_articles", aggregateId, List.of("ARCHIVED"));
            case "PLAYER_CONTRACT" -> checkStatusNotIn("player_contracts", aggregateId, List.of("TERMINATED", "EXPIRED", "CANCELLED"));
            default -> true;
        };
    }

    private boolean checkStatusNotIn(String table, UUID id, List<String> excludedStatuses) {
        List<String> rows = jdbcTemplate.queryForList(
                "SELECT status FROM " + table + " WHERE id = ?", String.class, id);
        if (rows.isEmpty()) return false;
        String status = rows.get(0);
        return status == null || !excludedStatuses.contains(status.toUpperCase());
    }

    private Map<String, Object> parsePayload(Object raw) {
        if (raw == null) return Map.of();
        try {
            return objectMapper.readValue(String.valueOf(raw), MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String mergeDeepLink(Map<String, Object> payload, String deepLink) {
        try {
            Map<String, Object> merged = new java.util.LinkedHashMap<>(payload);
            merged.put("deepLink", deepLink);
            return objectMapper.writeValueAsString(merged);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
