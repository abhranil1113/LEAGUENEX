package com.leaguenex.notification.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Claims due notification_delivery rows using dedicated lease fields (claimed_at, lease_until)
 * without holding DB locks during external provider calls, records delivery attempt history,
 * and applies exponential backoff with jitter for transient failures.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.notifications.worker.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationDeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryWorker.class);

    public interface PushNotificationProvider {
        DeliveryOutcome sendPush(UUID userId, String title, String message, String idempotencyKey);
    }

    public interface SmsNotificationProvider {
        DeliveryOutcome sendSms(UUID userId, String title, String message, String idempotencyKey);
    }

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ObjectProvider<PushNotificationProvider> pushProvider;
    private final ObjectProvider<SmsNotificationProvider> smsProvider;
    private final TransactionTemplate transactionTemplate;
    private final boolean mailEnabled;
    private final String mailFrom;

    public NotificationDeliveryWorker(
            JdbcTemplate jdbcTemplate,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ObjectProvider<PushNotificationProvider> pushProvider,
            ObjectProvider<SmsNotificationProvider> smsProvider,
            PlatformTransactionManager transactionManager,
            @Value("${leaguenex.mail.enabled:false}") boolean mailEnabled,
            @Value("${leaguenex.mail.from:noreply@leaguenex.local}") String mailFrom) {
        this.jdbcTemplate = jdbcTemplate;
        this.mailSenderProvider = mailSenderProvider;
        this.pushProvider = pushProvider;
        this.smsProvider = smsProvider;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
    }

    @Scheduled(fixedDelayString = "${leaguenex.notifications.worker.poll-interval-ms:10000}")
    public int processPendingDeliveries() {
        List<Map<String, Object>> claimed = transactionTemplate.execute(status -> {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    """
                    SELECT nd.id, nd.channel, nd.attempt_count, nd.max_attempts, nd.correlation_id, nd.idempotency_key,
                           n.user_id, n.title, n.message, u.email
                    FROM notification_delivery nd
                    JOIN notifications n ON n.id = nd.notification_id
                    JOIN users u ON u.id = n.user_id
                    WHERE nd.status = 'PENDING'
                      AND (nd.next_retry_at IS NULL OR nd.next_retry_at <= now())
                      AND (nd.lease_until IS NULL OR nd.lease_until < now())
                    ORDER BY nd.created_at ASC
                    LIMIT 50
                    FOR UPDATE OF nd SKIP LOCKED
                    """);
            for (Map<String, Object> row : rows) {
                jdbcTemplate.update(
                        "UPDATE notification_delivery SET claimed_at = now(), lease_until = now() + interval '60 seconds' WHERE id = ?",
                        row.get("id"));
            }
            return rows;
        });

        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        int processed = 0;
        for (Map<String, Object> row : claimed) {
            UUID deliveryId = (UUID) row.get("id");
            UUID userId = (UUID) row.get("user_id");
            String channel = (String) row.get("channel");
            int attempt = row.get("attempt_count") != null ? ((Number) row.get("attempt_count")).intValue() + 1 : 1;
            int maxAttempts = row.get("max_attempts") != null ? ((Number) row.get("max_attempts")).intValue() : 5;
            String correlationId = row.get("correlation_id") != null
                    ? String.valueOf(row.get("correlation_id")) : UUID.randomUUID().toString();
            String idemKey = row.get("idempotency_key") != null
                    ? String.valueOf(row.get("idempotency_key")) : deliveryId.toString();

            DeliveryOutcome outcome = deliverViaChannel(
                    channel, userId, (String) row.get("email"),
                    (String) row.get("title"), (String) row.get("message"), idemKey);

            transactionTemplate.executeWithoutResult(status -> {
                if (outcome.sent()) {
                    jdbcTemplate.update(
                            """
                            UPDATE notification_delivery
                            SET status = 'SENT',
                                provider = ?,
                                provider_message_id = ?,
                                attempt_count = ?,
                                attempt_number = ?,
                                sent_at = now(),
                                claimed_at = NULL,
                                lease_until = NULL,
                                next_retry_at = NULL,
                                correlation_id = ?,
                                error_message = NULL
                            WHERE id = ?
                            """,
                            outcome.provider(), outcome.providerMessageId(), attempt, attempt, correlationId, deliveryId);
                    recordAttempt(deliveryId, attempt, channel, outcome.provider(), "SENT", null, correlationId);
                } else {
                    boolean exhausted = !outcome.retryable() || attempt >= maxAttempts;
                    long backoffSec = Math.min(3600L, (15L * (1L << Math.min(attempt, 8)))
                            + ThreadLocalRandom.current().nextLong(1, 15));
                    Instant nextRetry = Instant.now().plusSeconds(backoffSec);

                    log.debug("Notification deliveryId={} attempt={} correlationId={} status={} error={}",
                            deliveryId, attempt, correlationId, exhausted ? "FAILED" : "RETRY_PENDING", outcome.error());

                    jdbcTemplate.update(
                            """
                            UPDATE notification_delivery
                            SET status = ?,
                                provider = ?,
                                attempt_count = ?,
                                attempt_number = ?,
                                next_retry_at = ?,
                                claimed_at = NULL,
                                lease_until = NULL,
                                correlation_id = ?,
                                error_message = ?
                            WHERE id = ?
                            """,
                            exhausted ? "FAILED" : "PENDING",
                            outcome.provider(),
                            attempt,
                            attempt,
                            exhausted ? null : Timestamp.from(nextRetry),
                            correlationId,
                            outcome.error(),
                            deliveryId);
                    recordAttempt(deliveryId, attempt, channel, outcome.provider(), "FAILED", outcome.error(), correlationId);
                }
            });
            processed++;
        }
        return processed;
    }

    private void recordAttempt(
            UUID deliveryId, int attempt, String channel, String provider,
            String status, String error, String correlationId) {
        jdbcTemplate.update(
                """
                INSERT INTO notification_delivery_attempts (delivery_id, attempt_number, channel, provider, status, error_message, correlation_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                deliveryId, attempt, channel, provider, status, error, correlationId);
    }

    private DeliveryOutcome deliverViaChannel(
            String channel, UUID userId, String email, String title, String message, String idemKey) {
        if (channel == null) {
            return DeliveryOutcome.permanentFailure("NONE", "Missing delivery channel");
        }
        return switch (channel) {
            case "EMAIL" -> deliverEmail(email, title, message);
            case "PUSH" -> {
                PushNotificationProvider provider = pushProvider.getIfAvailable();
                yield provider != null
                        ? provider.sendPush(userId, title, message, idemKey)
                        : DeliveryOutcome.permanentFailure("PUSH_UNCONFIGURED", "External PUSH provider not configured");
            }
            case "SMS" -> {
                SmsNotificationProvider provider = smsProvider.getIfAvailable();
                yield provider != null
                        ? provider.sendSms(userId, title, message, idemKey)
                        : DeliveryOutcome.permanentFailure("SMS_UNCONFIGURED", "External SMS provider not configured");
            }
            case "WEBHOOK" -> DeliveryOutcome.permanentFailure("WEBHOOK_UNCONFIGURED", "External WEBHOOK provider not configured");
            default -> DeliveryOutcome.permanentFailure("UNSUPPORTED", "Unsupported delivery channel: " + channel);
        };
    }

    private DeliveryOutcome deliverEmail(String email, String title, String message) {
        JavaMailSender sender = mailEnabled ? mailSenderProvider.getIfAvailable() : null;
        if (sender == null) {
            return DeliveryOutcome.permanentFailure("SMTP", "SMTP provider not configured (leaguenex.mail.enabled=false)");
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailFrom);
            msg.setTo(email);
            msg.setSubject(title);
            msg.setText(message);
            sender.send(msg);
            return DeliveryOutcome.sent("SMTP", null);
        } catch (Exception ex) {
            return DeliveryOutcome.retryableFailure("SMTP", ex.getMessage());
        }
    }

    public record DeliveryOutcome(
            boolean sent,
            boolean retryable,
            String provider,
            String providerMessageId,
            String error) {
        public static DeliveryOutcome sent(String provider, String providerMessageId) {
            return new DeliveryOutcome(true, false, provider, providerMessageId, null);
        }

        public static DeliveryOutcome retryableFailure(String provider, String error) {
            return new DeliveryOutcome(false, true, provider, null, error);
        }

        public static DeliveryOutcome permanentFailure(String provider, String error) {
            return new DeliveryOutcome(false, false, provider, null, error);
        }
    }
}
