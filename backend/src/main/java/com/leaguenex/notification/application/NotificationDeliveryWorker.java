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
import org.springframework.transaction.annotation.Transactional;

/**
 * Processes pending notification_delivery rows without falsely reporting unconfigured channels as SENT.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.notifications.worker.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationDeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryWorker.class);

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean mailEnabled;
    private final String mailFrom;

    public NotificationDeliveryWorker(
            JdbcTemplate jdbcTemplate,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${leaguenex.mail.enabled:false}") boolean mailEnabled,
            @Value("${leaguenex.mail.from:noreply@leaguenex.local}") String mailFrom
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.mailSenderProvider = mailSenderProvider;
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
    }

    @Scheduled(fixedDelayString = "${leaguenex.notifications.worker.poll-interval-ms:10000}")
    @Transactional
    public int processPendingDeliveries() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT nd.id, nd.channel, n.title, n.message, u.email
                FROM notification_delivery nd
                JOIN notifications n ON n.id = nd.notification_id
                JOIN users u ON u.id = n.user_id
                WHERE nd.status = 'PENDING'
                ORDER BY nd.created_at ASC
                LIMIT 50
                FOR UPDATE OF nd SKIP LOCKED
                """
        );

        int processed = 0;
        for (Map<String, Object> row : rows) {
            UUID deliveryId = (UUID) row.get("id");
            String channel = (String) row.get("channel");
            if ("EMAIL".equals(channel)) {
                JavaMailSender sender = mailEnabled ? mailSenderProvider.getIfAvailable() : null;
                if (sender == null) {
                    markFailed(deliveryId, "SMTP provider not configured (leaguenex.mail.enabled=false)");
                } else {
                    try {
                        SimpleMailMessage msg = new SimpleMailMessage();
                        msg.setFrom(mailFrom);
                        msg.setTo((String) row.get("email"));
                        msg.setSubject((String) row.get("title"));
                        msg.setText((String) row.get("message"));
                        sender.send(msg);
                        jdbcTemplate.update(
                                "UPDATE notification_delivery SET status = 'SENT', provider = 'SMTP', sent_at = now() WHERE id = ?",
                                deliveryId
                        );
                    } catch (Exception ex) {
                        markFailed(deliveryId, ex.getMessage());
                    }
                }
            } else {
                markFailed(deliveryId, "External provider not configured for channel " + channel);
            }
            processed++;
        }
        return processed;
    }

    private void markFailed(UUID deliveryId, String reason) {
        log.debug("Notification deliveryId={} marked FAILED: {}", deliveryId, reason);
        jdbcTemplate.update(
                "UPDATE notification_delivery SET status = 'FAILED', error_message = ? WHERE id = ?",
                reason, deliveryId
        );
    }
}
