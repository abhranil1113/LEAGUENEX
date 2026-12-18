package com.leaguenex.communication.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.websocket.WebSocketEvents.UserNotificationEvent;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.notification.domain.Notification;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CoachChatService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final SimpMessagingTemplate messagingTemplate;

    public CoachChatService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            NotificationRepository notificationRepository,
            ApplicationEventPublisher eventPublisher,
            SimpMessagingTemplate messagingTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
        this.messagingTemplate = messagingTemplate;
    }

    // ── Coach Announcements & Targeted Notifications ────────────────────────

    @Transactional
    public Map<String, Object> createAnnouncement(Authentication auth, Map<String, Object> body) {
        UUID coachId = scopedAccessService.currentUserId(auth);
        UUID teamId = UUID.fromString(String.valueOf(body.get("teamId")));
        requireTeamCoachOrAdmin(auth, teamId, coachId);

        String title = String.valueOf(body.get("title"));
        String message = String.valueOf(body.get("message"));
        String category = String.valueOf(body.getOrDefault("category", "TEAM_ANNOUNCEMENT")).toUpperCase();
        String priority = String.valueOf(body.getOrDefault("priority", "NORMAL")).toUpperCase();

        @SuppressWarnings("unchecked")
        List<String> targetAthleteIds = (List<String>) body.get("athleteIds");
        String scope = (targetAthleteIds != null && !targetAthleteIds.isEmpty()) ? "INDIVIDUAL" : "TEAM";

        Set<UUID> recipientUserIds = new LinkedHashSet<>();
        if ("INDIVIDUAL".equals(scope)) {
            for (String aidStr : targetAthleteIds) {
                UUID aid = UUID.fromString(aidStr);
                List<UUID> users = jdbcTemplate.queryForList(
                        """
                        SELECT a.user_id FROM team_roster tr
                        JOIN athletes a ON a.id = tr.athlete_id
                        WHERE tr.team_id = ? AND tr.athlete_id = ? AND a.user_id IS NOT NULL
                        """,
                        UUID.class, teamId, aid);
                if (users.isEmpty()) {
                    throw new UnauthorizedOperationException("Target athlete " + aid + " is not in your authorized team");
                }
                recipientUserIds.addAll(users);
            }
        } else {
            recipientUserIds.addAll(jdbcTemplate.queryForList(
                    "SELECT a.user_id FROM team_roster tr JOIN athletes a ON a.id = tr.athlete_id WHERE tr.team_id = ? AND a.user_id IS NOT NULL",
                    UUID.class, teamId));
        }

        Map<String, Object> ann = jdbcTemplate.queryForMap(
                "INSERT INTO coach_announcements (team_id, coach_user_id, title, message, category, priority, target_scope) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING *",
                teamId, coachId, title, message, category, priority, scope);

        for (UUID uid : recipientUserIds) {
            Notification saved = notificationRepository.save(Notification.builder()
                    .userId(uid)
                    .notificationType(category)
                    .title(title)
                    .message(message)
                    .payload("{\"teamId\":\"" + teamId + "\",\"priority\":\"" + priority + "\"}")
                    .build());
            eventPublisher.publishEvent(new UserNotificationEvent(uid, saved.getId(), category, title, message));
        }
        return Map.of("announcement", ann, "notifiedCount", recipientUserIds.size());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAnnouncements(Authentication auth, UUID teamId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (teamId != null) {
            return jdbcTemplate.queryForList(
                    "SELECT * FROM coach_announcements WHERE team_id = ? ORDER BY created_at DESC LIMIT 50", teamId);
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM coach_announcements WHERE coach_user_id = ? ORDER BY created_at DESC LIMIT 50", userId);
    }

    // ── Private Group Chat & Retention ──────────────────────────────────────

    @Transactional
    public Map<String, Object> createGroup(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID teamId = body.get("teamId") != null ? UUID.fromString(String.valueOf(body.get("teamId"))) : null;
        UUID clubId = body.get("clubId") != null ? UUID.fromString(String.valueOf(body.get("clubId"))) : null;
        if (teamId != null) requireTeamCoachOrAdmin(auth, teamId, userId);

        Integer retentionDays = parseRetentionDays(body.get("retentionDays"));
        Map<String, Object> group = jdbcTemplate.queryForMap(
                "INSERT INTO chat_groups (team_id, club_id, name, description, image_url, retention_days, created_by) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING *",
                teamId, clubId, String.valueOf(body.get("name")), body.get("description"), body.get("imageUrl"),
                retentionDays, userId);
        UUID groupId = (UUID) group.get("id");

        jdbcTemplate.update(
                "INSERT INTO chat_group_members (group_id, user_id, member_role) VALUES (?, ?, 'ADMIN')",
                groupId, userId);
        return group;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMyGroups(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                """
                SELECT cg.*, cgm.member_role
                FROM chat_groups cg
                JOIN chat_group_members cgm ON cgm.group_id = cg.id
                WHERE cgm.user_id = ?
                ORDER BY cg.updated_at DESC
                """,
                userId);
    }

    @Transactional
    public Map<String, Object> addGroupMember(Authentication auth, UUID groupId, UUID targetUserId, String role) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        requireGroupAdmin(groupId, actorId);
        return jdbcTemplate.queryForMap(
                "INSERT INTO chat_group_members (group_id, user_id, member_role) VALUES (?, ?, ?) ON CONFLICT (group_id, user_id) DO UPDATE SET member_role = EXCLUDED.member_role RETURNING *",
                groupId, targetUserId, role != null ? role.toUpperCase() : "MEMBER");
    }

    @Transactional
    public void removeGroupMember(Authentication auth, UUID groupId, UUID targetUserId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        requireGroupAdmin(groupId, actorId);
        jdbcTemplate.update("DELETE FROM chat_group_members WHERE group_id = ? AND user_id = ?", groupId, targetUserId);
    }

    @Transactional
    public Map<String, Object> updateRetentionPolicy(Authentication auth, UUID groupId, Integer retentionDays) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        requireGroupAdmin(groupId, actorId);
        Integer validated = parseRetentionDays(retentionDays);
        return jdbcTemplate.queryForMap(
                "UPDATE chat_groups SET retention_days = ?, updated_at = now() WHERE id = ? RETURNING *",
                validated, groupId);
    }

    @Transactional
    public Map<String, Object> sendMessage(Authentication auth, UUID groupId, String content) {
        UUID senderId = scopedAccessService.currentUserId(auth);
        requireGroupMember(groupId, senderId);
        if (content == null || content.isBlank()) {
            throw new BusinessRuleException("Message content cannot be empty");
        }

        Integer retentionDays = jdbcTemplate.queryForObject(
                "SELECT retention_days FROM chat_groups WHERE id = ?", Integer.class, groupId);
        Timestamp expiresAt = retentionDays != null
                ? Timestamp.from(Instant.now().plus(retentionDays, ChronoUnit.DAYS)) : null;

        Map<String, Object> msg = jdbcTemplate.queryForMap(
                "INSERT INTO chat_messages (group_id, sender_user_id, content, expires_at) VALUES (?, ?, ?, ?) RETURNING *",
                groupId, senderId, content.trim(), expiresAt);
        jdbcTemplate.update("UPDATE chat_groups SET updated_at = now() WHERE id = ?", groupId);

        try {
            messagingTemplate.convertAndSend("/topic/chat/" + groupId, msg);
        } catch (Exception ignored) {
        }
        return msg;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMessages(Authentication auth, UUID groupId, int page, int size) {
        UUID userId = scopedAccessService.currentUserId(auth);
        requireGroupMember(groupId, userId);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page, 0) * safeSize;
        return jdbcTemplate.queryForList(
                """
                SELECT cm.*, u.first_name, u.last_name
                FROM chat_messages cm
                JOIN users u ON u.id = cm.sender_user_id
                WHERE cm.group_id = ? AND cm.deleted_at IS NULL
                  AND (cm.expires_at IS NULL OR cm.expires_at > now())
                ORDER BY cm.created_at DESC
                LIMIT ? OFFSET ?
                """,
                groupId, safeSize, offset);
    }

    @Transactional
    public void deleteMessage(Authentication auth, UUID messageId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT group_id, sender_user_id FROM chat_messages WHERE id = ?", messageId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Message not found");
        UUID groupId = (UUID) rows.get(0).get("group_id");
        UUID senderId = (UUID) rows.get(0).get("sender_user_id");
        if (!senderId.equals(userId)) {
            requireGroupAdmin(groupId, userId);
        }
        jdbcTemplate.update("UPDATE chat_messages SET deleted_at = now() WHERE id = ?", messageId);
    }

    /**
     * Scheduled retention cleanup using the existing Spring Scheduling infrastructure.
     */
    @Scheduled(fixedDelayString = "${leaguenex.chat.cleanup-interval-ms:3600000}")
    @Transactional
    public int purgeExpiredMessages() {
        return jdbcTemplate.update(
                "UPDATE chat_messages SET deleted_at = now() WHERE expires_at IS NOT NULL AND expires_at <= now() AND deleted_at IS NULL");
    }

    private void requireTeamCoachOrAdmin(Authentication auth, UUID teamId, UUID userId) {
        if (scopedAccessService.isSuperAdmin(userId)) return;
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM team_memberships WHERE team_id = ? AND user_id = ? AND status = 'ACTIVE'",
                Long.class, teamId, userId);
        if (count != null && count > 0) return;
        throw new UnauthorizedOperationException("You are not authorized for this team");
    }

    private void requireGroupMember(UUID groupId, UUID userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_group_members WHERE group_id = ? AND user_id = ?",
                Long.class, groupId, userId);
        if (count == null || count == 0) {
            throw new UnauthorizedOperationException("Access denied: you are not a member of this private group");
        }
    }

    private void requireGroupAdmin(UUID groupId, UUID userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_group_members WHERE group_id = ? AND user_id = ? AND member_role = 'ADMIN'",
                Long.class, groupId, userId);
        if (count == null || count == 0) {
            throw new UnauthorizedOperationException("Only group administrators can perform this action");
        }
    }

    private Integer parseRetentionDays(Object raw) {
        if (raw == null || String.valueOf(raw).isBlank()) return null;
        int days = ((Number) raw).intValue();
        if (days != 5 && days != 10) {
            throw new BusinessRuleException("Retention policy must be 5 days, 10 days, or null (permanent)");
        }
        return days;
    }
}
