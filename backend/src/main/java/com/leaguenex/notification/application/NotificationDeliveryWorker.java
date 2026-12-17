package com.leaguenex.notification.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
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
 * Claims pending notification_delivery rows in a short transaction, dispatches external
 * channel providers without holding DB row locks, and persists the final delivery status.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.notifications.worker.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationDeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryWorker.class);

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final TransactionTemplate transactionTemplate;
    private final boolean mailEnabled;
    private final String mailFrom;

    public NotificationDeliveryWorker(
            JdbcTemplate jdbcTemplate,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            PlatformTransactionManager transactionManager,
            @Value("${leaguenex.mail.enabled:false}") boolean mailEnabled,
            @Value("${leaguenex.mail.from:noreply@leaguenex.local}") String mailFrom
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.mailSenderProvider = mailSenderProvider;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
    }

    @Scheduled(fixedDelayString = "${leaguenex.notifications.worker.poll-interval-ms:10000}")
    public int processPendingDeliveries() {
        List<Map<String, Object>> claimed = transactionTemplate.execute(status -> {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    """
                    SELECT nd.id, nd.channel, n.title, n.message, u.email
                    FROM notification_delivery nd
                    JOIN notifications n ON n.id = nd.notification_id
                    JOIN users u ON u.id = n.user_id
                    WHERE nd.status = 'PENDING'
                      AND (nd.provider IS NULL OR nd.provider <> 'CLAIMED' OR nd.sent_at < now() - interval '60 seconds')
                    ORDER BY nd.created_at ASC
                    LIMIT 50
                    FOR UPDATE OF nd SKIP LOCKED
                    """
            );
            for (Map<String, Object> row : rows) {
                jdbcTemplate.update(
                        "UPDATE notification_delivery SET provider = 'CLAIMED', sent_at = now() WHERE id = ?",
                        row.get("id")
                );
            }
            return rows;
        });

        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        int processed = 0;
        for (Map<String, Object> row : claimed) {
            UUID deliveryId = (UUID) row.get("id");
            String channel = (String) row.get("channel");
            DeliveryOutcome outcome = deliverViaChannel(
                    channel,
                    (String) row.get("email"),
                    (String) row.get("title"),
                    (String) row.get("message")
            );
            transactionTemplate.executeWithoutResult(status -> {
                if (outcome.sent()) {
                    jdbcTemplate.update(
                            "UPDATE notification_delivery SET status = 'SENT', provider = ?, sent_at = now(), error_message = NULL WHERE id = ?",
                            outcome.provider(), deliveryId
                    );
                } else {
                    log.debug("Notification deliveryId={} marked FAILED: {}", deliveryId, outcome.error());
                    jdbcTemplate.update(
                            "UPDATE notification_delivery SET status = 'FAILED', provider = ?, sent_at = NULL, error_message = ? WHERE id = ?",
                            outcome.provider(), outcome.error(), deliveryId
                    );
                }
            });
            processed++;
        }
        return processed;
    }

    private DeliveryOutcome deliverViaChannel(String channel, String email, String title, String message) {
        if (channel == null) {
            return DeliveryOutcome.failed("NONE", "Missing delivery channel");
        }
        return switch (channel) {
            case "EMAIL" -> deliverEmail(email, title, message);
            case "SMS" -> DeliveryOutcome.failed("SMS_UNCONFIGURED", "External SMS provider not configured");
            case "PUSH" -> DeliveryOutcome.failed("PUSH_UNCONFIGURED", "External PUSH provider not configured");
            case "WEBHOOK" -> DeliveryOutcome.failed("WEBHOOK_UNCONFIGURED", "External WEBHOOK provider not configured");
            default -> DeliveryOutcome.failed("UNSUPPORTED", "Unsupported delivery channel: " + channel);
        };
    }

    private DeliveryOutcome deliverEmail(String email, String title, String message) {
        JavaMailSender sender = mailEnabled ? mailSenderProvider.getIfAvailable() : null;
        if (sender == null) {
            return DeliveryOutcome.failed("SMTP", "SMTP provider not configured (leaguenex.mail.enabled=false)");
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailFrom);
            msg.setTo(email);
            msg.setSubject(title);
            msg.setText(message);
            sender.send(msg);
            return DeliveryOutcome.sent("SMTP");
        } catch (Exception ex) {
            return DeliveryOutcome.failed("SMTP", ex.getMessage());
        }
    }

    private record DeliveryOutcome(boolean sent, String provider, String error) {
        static DeliveryOutcome sent(String provider) {
            return new DeliveryOutcome(true, provider, null);
        }

        static DeliveryOutcome failed(String provider, String error) {
            return new DeliveryOutcome(false, provider, error);
        }
    }
}
