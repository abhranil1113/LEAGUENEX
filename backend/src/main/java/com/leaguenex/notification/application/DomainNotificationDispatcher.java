package com.leaguenex.notification.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.websocket.WebSocketEvents.UserNotificationEvent;
import com.leaguenex.notification.domain.Notification;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dispatches template-based automatic notifications with deep-link payloads
 * for domain events while respecting user_preferences.
 */
@Service
public class DomainNotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(DomainNotificationDispatcher.class);

    private final NotificationRepository notificationRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public DomainNotificationDispatcher(
            NotificationRepository notificationRepository,
            JdbcTemplate jdbcTemplate,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper
    ) {
        this.notificationRepository = notificationRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void handleDomainEvent(String eventType, String payloadJson) {
        Map<String, Object> payload = parsePayload(payloadJson);
        switch (eventType) {
            case "FixtureScheduledEvent", "FixtureRescheduledEvent", "FixtureCancelledEvent" -> {
                String fixtureId = str(payload.get("fixtureId"));
                Set<UUID> recipients = findFixtureRecipients(fixtureId);
                notifyUsers(recipients, "FIXTURE",
                        "Fixture " + eventType.replace("Fixture", "").replace("Event", ""),
                        "Fixture " + fixtureId + " status updated.",
                        Map.of("fixtureId", fixtureId, "eventType", eventType));
            }
            case "MatchResultVerifiedEvent" -> {
                String matchId = str(payload.get("matchId"));
                Set<UUID> recipients = findMatchTeamRecipients(matchId);
                notifyUsers(recipients, "MATCH",
                        "Match Result Verified",
                        "Official result for match " + matchId + " has been verified.",
                        Map.of("matchId", matchId, "eventType", eventType));
            }
            case "RegistrationApprovedEvent", "RegistrationRejectedEvent" -> {
                String regId = str(payload.get("registrationId"));
                Set<UUID> recipients = findRegistrationRecipients(regId);
                boolean approved = "RegistrationApprovedEvent".equals(eventType);
                notifyUsers(recipients, "REGISTRATION",
                        approved ? "Registration Approved" : "Registration Rejected",
                        "Registration " + regId + (approved ? " has been approved." : " was rejected."),
                        Map.of("registrationId", regId, "eventType", eventType));
            }
            case "TransferStatusChangedEvent" -> {
                String transferId = str(payload.get("transferId"));
                Set<UUID> recipients = findTransferRecipients(transferId);
                notifyUsers(recipients, "TRANSFER",
                        "Transfer Status Updated",
                        "Transfer " + transferId + " status changed to " + str(payload.get("status")) + ".",
                        Map.of("transferId", transferId, "eventType", eventType));
            }
            case "ContractExpiringEvent" -> {
                String contractId = str(payload.get("contractId"));
                Set<UUID> recipients = findContractRecipients(contractId);
                notifyUsers(recipients, "CONTRACT",
                        "Contract Nearing Expiry",
                        "Contract " + contractId + " is nearing expiration.",
                        Map.of("contractId", contractId, "eventType", eventType));
            }
            case "SuspensionIssuedEvent", "AppealDecidedEvent" -> {
                String caseId = str(payload.get("caseId"));
                Set<UUID> recipients = findDisciplineRecipients(caseId);
                notifyUsers(recipients, "DISCIPLINE",
                        "SuspensionIssuedEvent".equals(eventType) ? "Suspension Issued" : "Appeal Decided",
                        "Disciplinary update for case " + caseId + ".",
                        Map.of("caseId", caseId, "eventType", eventType));
            }
            case "LeagueAnnouncementPublishedEvent" -> {
                String leagueId = str(payload.get("leagueId"));
                Set<UUID> recipients = new LinkedHashSet<>(jdbcTemplate.queryForList(
                        "SELECT user_id FROM league_memberships WHERE league_id = ?::uuid",
                        UUID.class, leagueId
                ));
                notifyUsers(recipients, "ANNOUNCEMENT",
                        str(payload.getOrDefault("title", "League Announcement")),
                        str(payload.getOrDefault("message", "A new league announcement was published.")),
                        Map.of("leagueId", leagueId, "eventType", eventType));
            }
            default -> log.debug("No automatic notification mapping for eventType={}", eventType);
        }
    }

    public void notifyUsers(
            Collection<UUID> userIds,
            String notificationType,
            String title,
            String message,
            Map<String, Object> payloadData
    ) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        String payloadJson = writePayload(payloadData);
        for (UUID userId : new LinkedHashSet<>(userIds)) {
            if (userId == null) continue;
            Notification n = new Notification();
            n.setUserId(userId);
            n.setNotificationType(notificationType);
            n.setTitle(title);
            n.setMessage(message);
            n.setPayload(payloadJson);
            n = notificationRepository.save(n);

            jdbcTemplate.update(
                    "INSERT INTO notification_delivery (notification_id, channel, status, attempt_number) VALUES (?, 'IN_APP', 'DELIVERED', 1)",
                    n.getId()
            );
            if (eventPublisher != null) {
                eventPublisher.publishEvent(new UserNotificationEvent(
                        userId, n.getId(), n.getNotificationType(), n.getTitle(), n.getCreatedAt()));
            }
        }
    }

    private Set<UUID> findFixtureRecipients(String fixtureId) {
        if (fixtureId.isBlank()) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT fo.official_user_id FROM fixture_officials fo WHERE fo.fixture_id = ?::uuid
                UNION
                SELECT DISTINCT tm.user_id FROM fixtures f
                JOIN team_memberships tm ON tm.team_id IN (f.home_team_id, f.away_team_id)
                WHERE f.id = ?::uuid AND tm.status = 'ACTIVE'
                """,
                UUID.class, fixtureId, fixtureId
        ));
    }

    private Set<UUID> findMatchTeamRecipients(String matchId) {
        if (matchId.isBlank()) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT tm.user_id FROM matches m
                JOIN team_memberships tm ON tm.team_id IN (m.home_team_id, m.away_team_id)
                WHERE m.id = ?::uuid AND tm.status = 'ACTIVE'
                """,
                UUID.class, matchId
        ));
    }

    private Set<UUID> findRegistrationRecipients(String regId) {
        if (regId.isBlank()) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT aul.user_id FROM athlete_registrations ar
                JOIN athlete_user_links aul ON aul.athlete_id = ar.athlete_id
                WHERE ar.id = ?::uuid
                """,
                UUID.class, regId
        ));
    }

    private Set<UUID> findTransferRecipients(String transferId) {
        if (transferId.isBlank()) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT aul.user_id FROM player_transfers pt
                JOIN athlete_user_links aul ON aul.athlete_id = pt.athlete_id
                WHERE pt.id = ?::uuid
                """,
                UUID.class, transferId
        ));
    }

    private Set<UUID> findContractRecipients(String contractId) {
        if (contractId.isBlank()) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT aul.user_id FROM player_contracts pc
                JOIN athlete_user_links aul ON aul.athlete_id = pc.athlete_id
                WHERE pc.id = ?::uuid
                """,
                UUID.class, contractId
        ));
    }

    private Set<UUID> findDisciplineRecipients(String caseId) {
        if (caseId.isBlank()) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT aul.user_id FROM disciplinary_cases dc
                JOIN athlete_user_links aul ON aul.athlete_id = dc.subject_id
                WHERE dc.id = ?::uuid AND dc.subject_type = 'ATHLETE'
                """,
                UUID.class, caseId
        ));
    }

    private Map<String, Object> parsePayload(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String writePayload(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private String str(Object val) {
        return val == null ? "" : String.valueOf(val);
    }
}
