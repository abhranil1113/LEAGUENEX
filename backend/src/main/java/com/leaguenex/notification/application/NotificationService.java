package com.leaguenex.notification.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.websocket.WebSocketEvents.UserNotificationEvent;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.notification.domain.Notification;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastRequest;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastResponse;
import com.leaguenex.notification.dto.NotificationDtos.NotificationResponse;
import com.leaguenex.notification.dto.NotificationDtos.UnreadCountResponse;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Set<String> CHANNELS = Set.of("EMAIL", "SMS", "PUSH", "IN_APP", "WEBHOOK");

    private final NotificationRepository notificationRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationService(
            NotificationRepository notificationRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this(notificationRepository, scopedAccessService, jdbcTemplate, null);
    }

    @Autowired
    public NotificationService(
            NotificationRepository notificationRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ApplicationEventPublisher eventPublisher
    ) {
        this.notificationRepository = notificationRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMyNotifications(
            Authentication auth,
            Boolean unread,
            String type,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Specification<Notification> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));
            if (Boolean.TRUE.equals(unread)) {
                predicates.add(cb.isNull(root.get("readAt")));
            } else if (Boolean.FALSE.equals(unread)) {
                predicates.add(cb.isNotNull(root.get("readAt")));
            }
            if (type != null && !type.isBlank()) {
                predicates.add(cb.equal(root.get("notificationType"), type.trim().toUpperCase()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<NotificationResponse> page = notificationRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public NotificationResponse getMyNotification(Authentication auth, UUID notificationId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Notification n = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        return toResponse(n);
    }

    @Transactional
    public NotificationResponse markRead(Authentication auth, UUID notificationId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Notification n = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
            n = notificationRepository.save(n);
        }
        return toResponse(n);
    }

    @Transactional
    public int markAllRead(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return notificationRepository.markAllReadForUser(userId, Instant.now());
    }

    @Transactional
    public void deleteMyNotification(Authentication auth, UUID notificationId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Notification n = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notificationRepository.delete(n);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse countUnread(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return new UnreadCountResponse(notificationRepository.countByUserIdAndReadAtIsNull(userId));
    }

    // ── Admin / Delivery ─────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getDeliveryHistory(UUID notificationId) {
        if (!notificationRepository.existsById(notificationId)) {
            throw new ResourceNotFoundException("Notification not found");
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM notification_delivery WHERE notification_id = ? ORDER BY created_at DESC",
                notificationId
        );
    }

    @Transactional
    public List<Map<String, Object>> resendFailedDeliveries(Authentication auth, UUID notificationId) {
        if (!notificationRepository.existsById(notificationId)) {
            throw new ResourceNotFoundException("Notification not found");
        }
        List<Map<String, Object>> failed = jdbcTemplate.queryForList(
                """
                SELECT channel, attempt_number AS max_attempt
                FROM (
                    SELECT channel, status, attempt_number,
                           ROW_NUMBER() OVER (PARTITION BY channel ORDER BY attempt_number DESC, created_at DESC) AS rn
                    FROM notification_delivery
                    WHERE notification_id = ?
                ) latest
                WHERE rn = 1 AND status IN ('FAILED', 'BOUNCED')
                """,
                notificationId
        );
        if (failed.isEmpty()) {
            throw new BusinessRuleException("No failed delivery channels to retry for this notification");
        }
        List<Map<String, Object>> created = new ArrayList<>();
        for (Map<String, Object> row : failed) {
            String channel = (String) row.get("channel");
            int nextAttempt = ((Number) row.get("max_attempt")).intValue() + 1;
            created.add(jdbcTemplate.queryForMap(
                    """
                    INSERT INTO notification_delivery (notification_id, channel, status, attempt_number)
                    VALUES (?, ?, 'PENDING', ?)
                    RETURNING *
                    """,
                    notificationId, channel, nextAttempt
            ));
        }
        jdbcTemplate.update(
                """
                INSERT INTO outbox_events (aggregate_type, aggregate_id, event_type, payload)
                VALUES ('NOTIFICATION', ?, 'NotificationRetryRequestedEvent', ?::jsonb)
                """,
                notificationId, "{\"notificationId\":\"" + notificationId + "\"}"
        );
        return created;
    }

    @Transactional
    public BroadcastResponse broadcast(Authentication auth, BroadcastRequest req) {
        if (req.organizationId() != null) {
            scopedAccessService.requireOrganizationAccess(auth, req.organizationId());
        }
        Set<UUID> recipients = new LinkedHashSet<>();
        if (req.userIds() != null) {
            if (req.organizationId() != null && !req.userIds().isEmpty()) {
                List<UUID> orgUsers = jdbcTemplate.queryForList(
                        "SELECT user_id FROM organization_memberships WHERE organization_id = ? AND membership_status = 'ACTIVE'",
                        UUID.class, req.organizationId()
                );
                Set<UUID> orgUserSet = Set.copyOf(orgUsers);
                for (UUID uid : req.userIds()) {
                    if (orgUserSet.contains(uid)) {
                        recipients.add(uid);
                    }
                }
            } else {
                recipients.addAll(req.userIds());
            }
        }
        if (req.roleCode() != null && !req.roleCode().isBlank()) {
            recipients.addAll(jdbcTemplate.queryForList(
                    """
                    SELECT DISTINCT ura.user_id
                    FROM user_role_assignments ura
                    JOIN roles r ON r.id = ura.role_id
                    WHERE r.code = ?
                      AND (?::uuid IS NULL OR ura.organization_id = ?)
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                    """,
                    UUID.class, req.roleCode().trim().toUpperCase(), req.organizationId(), req.organizationId()
            ));
        } else if (req.organizationId() != null && recipients.isEmpty()) {
            recipients.addAll(jdbcTemplate.queryForList(
                    "SELECT user_id FROM organization_memberships WHERE organization_id = ? AND membership_status = 'ACTIVE'",
                    UUID.class, req.organizationId()
            ));
        }
        if (recipients.isEmpty()) {
            throw new BusinessRuleException("No target recipients resolved for broadcast");
        }

        List<String> channels = (req.channels() == null || req.channels().isEmpty())
                ? List.of("IN_APP")
                : req.channels().stream().map(c -> c.trim().toUpperCase()).distinct().toList();
        for (String c : channels) {
            if (!CHANNELS.contains(c)) {
                throw new BusinessRuleException("Invalid notification channel: " + c);
            }
        }

        String type = req.notificationType().trim().toUpperCase();
        int deliveriesQueued = 0;
        for (UUID recipientId : recipients) {
            Notification n = new Notification();
            n.setUserId(recipientId);
            n.setNotificationType(type);
            n.setTitle(req.title().trim());
            n.setMessage(req.message().trim());
            n = notificationRepository.save(n);

            Map<String, Boolean> prefs = loadUserNotificationPreferences(recipientId);
            for (String channel : channels) {
                if ("EMAIL".equals(channel) && !prefs.getOrDefault("email", true)) {
                    continue;
                }
                if ("IN_APP".equals(channel) && !prefs.getOrDefault("inApp", true)) {
                    continue;
                }
                String status = "IN_APP".equals(channel) ? "DELIVERED" : "PENDING";
                jdbcTemplate.update(
                        "INSERT INTO notification_delivery (notification_id, channel, status, attempt_number) VALUES (?, ?, ?, 1)",
                        n.getId(), channel, status
                );
                deliveriesQueued++;
            }
            jdbcTemplate.update(
                    """
                    INSERT INTO outbox_events (aggregate_type, aggregate_id, event_type, payload)
                    VALUES ('NOTIFICATION', ?, 'NotificationCreatedEvent', ?::jsonb)
                    """,
                    n.getId(), "{\"notificationId\":\"" + n.getId() + "\",\"userId\":\"" + recipientId + "\"}"
            );
            if (eventPublisher != null && channels.contains("IN_APP")) {
                eventPublisher.publishEvent(new UserNotificationEvent(
                        recipientId, n.getId(), n.getNotificationType(), n.getTitle(), n.getCreatedAt()));
            }
        }
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type) VALUES (?, 'NOTIFICATION_BROADCAST', 'NOTIFICATION')",
                scopedAccessService.currentUserId(auth)
        );
        return new BroadcastResponse(recipients.size(), deliveriesQueued);
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> listPendingDeliveries(Pageable pageable) {
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notification_delivery WHERE status IN ('PENDING', 'FAILED')", Long.class);
        long totalElements = total != null ? total : 0L;
        List<Map<String, Object>> content = jdbcTemplate.queryForList(
                """
                SELECT * FROM notification_delivery
                WHERE status IN ('PENDING', 'FAILED')
                ORDER BY created_at ASC
                LIMIT ? OFFSET ?
                """,
                pageable.getPageSize(), pageable.getOffset()
        );
        return PageResponse.from(new PageImpl<>(content, pageable, totalElements));
    }

    private Map<String, Boolean> loadUserNotificationPreferences(UUID userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT notification_email, notification_in_app FROM user_preferences WHERE user_id = ?",
                userId
        );
        if (rows.isEmpty()) {
            return Map.of("email", true, "inApp", true);
        }
        Map<String, Object> row = rows.get(0);
        boolean email = row.get("notification_email") == null || Boolean.TRUE.equals(row.get("notification_email"));
        boolean inApp = row.get("notification_in_app") == null || Boolean.TRUE.equals(row.get("notification_in_app"));
        return Map.of("email", email, "inApp", inApp);
    }

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(), n.getUserId(), n.getNotificationType(), n.getTitle(),
                n.getMessage(), n.getPayload(), n.getReadAt(), n.getCreatedAt()
        );
    }
}
