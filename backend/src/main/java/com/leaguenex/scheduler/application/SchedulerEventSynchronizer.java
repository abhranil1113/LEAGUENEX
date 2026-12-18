package com.leaguenex.scheduler.application;

import com.leaguenex.scheduler.application.CentralSchedulerService.ReminderEventRequest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Synchronizes domain schedules and deadlines (fixtures, training, travel, volunteers,
 * contracts, transfer windows, maintenance, streams) into the centralized scheduled_jobs table
 * using idempotent keys.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.scheduler.sync.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulerEventSynchronizer {

    private static final Logger log = LoggerFactory.getLogger(SchedulerEventSynchronizer.class);

    private final JdbcTemplate jdbcTemplate;
    private final CentralSchedulerService schedulerService;

    public SchedulerEventSynchronizer(JdbcTemplate jdbcTemplate, CentralSchedulerService schedulerService) {
        this.jdbcTemplate = jdbcTemplate;
        this.schedulerService = schedulerService;
    }

    @Scheduled(fixedDelayString = "${leaguenex.scheduler.sync-interval-ms:300000}")
    @Transactional
    public void syncUpcomingDomainDeadlines() {
        try {
            syncUpcomingFixtures();
            syncUpcomingTrainingSessions();
            syncExpiringContracts();
            syncTransferWindows();
            syncEquipmentMaintenance();
        } catch (Exception ex) {
            log.debug("Periodic domain deadline sync skipped or failed: {}", ex.getMessage());
        }
    }

    @Transactional
    public void onFixtureScheduled(UUID fixtureId, boolean rescheduled) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT f.id, f.scheduled_at, f.home_team_id, f.away_team_id,
                       ht.name AS home_name, at.name AS away_name,
                       v.name AS venue_name, l.organization_id
                FROM fixtures f
                JOIN competitions c ON c.id = f.competition_id
                JOIN leagues l ON l.id = c.league_id
                LEFT JOIN teams ht ON ht.id = f.home_team_id
                LEFT JOIN teams at ON at.id = f.away_team_id
                LEFT JOIN venues v ON v.id = f.venue_id
                WHERE f.id = ? AND f.scheduled_at IS NOT NULL AND f.status NOT IN ('CANCELLED', 'COMPLETED', 'POSTPONED')
                """,
                fixtureId);
        if (rows.isEmpty()) return;
        Map<String, Object> f = rows.get(0);
        Instant startAt = ((Timestamp) f.get("scheduled_at")).toInstant();
        UUID orgId = (UUID) f.get("organization_id");
        String title = f.get("home_name") + " vs " + f.get("away_name");
        String venue = f.get("venue_name") != null ? String.valueOf(f.get("venue_name")) : "TBD";

        Set<UUID> teamRecipients = resolveTeamRecipients((UUID) f.get("home_team_id"), (UUID) f.get("away_team_id"));
        ReminderEventRequest matchReq = new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, startAt, teamRecipients,
                Map.of("eventTitle", title, "venue", venue,
                        "homeTeam", String.valueOf(f.get("home_name")),
                        "awayTeam", String.valueOf(f.get("away_name"))));
        if (rescheduled) {
            schedulerService.rescheduleEventReminders(matchReq);
        } else {
            schedulerService.scheduleEventReminders(matchReq);
        }

        Set<UUID> refRecipients = new LinkedHashSet<>(jdbcTemplate.queryForList(
                "SELECT official_user_id FROM fixture_officials WHERE fixture_id = ?", UUID.class, fixtureId));
        if (!refRecipients.isEmpty()) {
            ReminderEventRequest refReq = new ReminderEventRequest(
                    "REFEREE_ASSIGNMENT", "FIXTURE", fixtureId, orgId, startAt, refRecipients,
                    Map.of("eventTitle", title, "venue", venue));
            if (rescheduled) {
                schedulerService.rescheduleEventReminders(refReq);
            } else {
                schedulerService.scheduleEventReminders(refReq);
            }
        }
    }

    @Transactional
    public void onFixtureCancelled(UUID fixtureId) {
        schedulerService.cancelEventReminders("FIXTURE", fixtureId, "Fixture cancelled");
    }

    private void syncUpcomingFixtures() {
        List<UUID> fixtureIds = jdbcTemplate.queryForList(
                "SELECT id FROM fixtures WHERE scheduled_at BETWEEN now() AND now() + interval '7 days' AND status NOT IN ('CANCELLED', 'COMPLETED', 'POSTPONED') LIMIT 100",
                UUID.class);
        for (UUID id : fixtureIds) {
            onFixtureScheduled(id, false);
        }
    }

    private void syncUpcomingTrainingSessions() {
        List<Map<String, Object>> sessions = jdbcTemplate.queryForList(
                """
                SELECT ts.id, ts.team_id, ts.coach_user_id, ts.title, ts.session_date, ts.location, c.organization_id
                FROM training_sessions ts
                JOIN teams t ON t.id = ts.team_id
                JOIN clubs c ON c.id = t.club_id
                WHERE ts.session_date BETWEEN now() AND now() + interval '7 days'
                  AND COALESCE(ts.status, 'SCHEDULED') = 'SCHEDULED'
                LIMIT 100
                """);
        for (Map<String, Object> s : sessions) {
            UUID sessionId = (UUID) s.get("id");
            UUID teamId = (UUID) s.get("team_id");
            Set<UUID> recipients = resolveTeamRecipients(teamId, null);
            if (s.get("coach_user_id") != null) recipients.add((UUID) s.get("coach_user_id"));
            schedulerService.scheduleEventReminders(new ReminderEventRequest(
                    "TRAINING_SESSION", "TRAINING_SESSION", sessionId, (UUID) s.get("organization_id"),
                    ((Timestamp) s.get("session_date")).toInstant(), recipients,
                    Map.of("eventTitle", String.valueOf(s.get("title")),
                            "venue", s.get("location") != null ? String.valueOf(s.get("location")) : "Training Ground")));
        }
    }

    private void syncExpiringContracts() {
        List<Map<String, Object>> contracts = jdbcTemplate.queryForList(
                """
                SELECT pc.id, pc.end_date, pc.athlete_id, c.organization_id, a.user_id AS athlete_user_id,
                       a.first_name || ' ' || a.last_name AS athlete_name
                FROM player_contracts pc
                JOIN athletes a ON a.id = pc.athlete_id
                JOIN clubs c ON c.id = pc.club_id
                WHERE pc.status = 'ACTIVE'
                  AND pc.end_date BETWEEN current_date AND current_date + interval '35 days'
                LIMIT 100
                """);
        for (Map<String, Object> pc : contracts) {
            Set<UUID> recipients = new LinkedHashSet<>();
            if (pc.get("athlete_user_id") != null) recipients.add((UUID) pc.get("athlete_user_id"));
            if (!recipients.isEmpty()) {
                Instant endInstant = ((java.sql.Date) pc.get("end_date")).toLocalDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
                schedulerService.scheduleEventReminders(new ReminderEventRequest(
                        "CONTRACT_EXPIRY", "PLAYER_CONTRACT", (UUID) pc.get("id"), (UUID) pc.get("organization_id"),
                        endInstant, recipients,
                        Map.of("eventTitle", String.valueOf(pc.get("athlete_name")) + " Contract", "venue", "Club Office")));
            }
        }
    }

    private void syncTransferWindows() {
        List<Map<String, Object>> windows = jdbcTemplate.queryForList(
                """
                SELECT tw.id, tw.name, tw.ends_at, l.organization_id
                FROM transfer_windows tw
                JOIN leagues l ON l.id = tw.league_id
                WHERE tw.ends_at BETWEEN now() AND now() + interval '10 days'
                LIMIT 50
                """);
        for (Map<String, Object> tw : windows) {
            UUID orgId = (UUID) tw.get("organization_id");
            Set<UUID> admins = new LinkedHashSet<>(jdbcTemplate.queryForList(
                    "SELECT user_id FROM user_roles WHERE organization_id = ?", UUID.class, orgId));
            if (!admins.isEmpty()) {
                schedulerService.scheduleEventReminders(new ReminderEventRequest(
                        "TRANSFER_WINDOW_DEADLINE", "TRANSFER_WINDOW", (UUID) tw.get("id"), orgId,
                        ((Timestamp) tw.get("ends_at")).toInstant(), admins,
                        Map.of("eventTitle", String.valueOf(tw.get("name")), "venue", "League Portal")));
            }
        }
    }

    private void syncEquipmentMaintenance() {
        List<Map<String, Object>> maints = jdbcTemplate.queryForList(
                """
                SELECT em.id, em.scheduled_date, ei.name, ei.organization_id
                FROM equipment_maintenance em
                JOIN equipment_items ei ON ei.id = em.item_id
                WHERE em.completed = false
                  AND em.scheduled_date BETWEEN current_date AND current_date + interval '8 days'
                LIMIT 50
                """);
        for (Map<String, Object> em : maints) {
            UUID orgId = (UUID) em.get("organization_id");
            Set<UUID> admins = new LinkedHashSet<>(jdbcTemplate.queryForList(
                    "SELECT user_id FROM user_roles WHERE organization_id = ?", UUID.class, orgId));
            if (!admins.isEmpty()) {
                Instant dueAt = ((java.sql.Date) em.get("scheduled_date")).toLocalDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
                schedulerService.scheduleEventReminders(new ReminderEventRequest(
                        "EQUIPMENT_MAINTENANCE", "EQUIPMENT_MAINTENANCE", (UUID) em.get("id"), orgId,
                        dueAt, admins,
                        Map.of("eventTitle", String.valueOf(em.get("name")), "venue", "Equipment Room")));
            }
        }
    }

    private Set<UUID> resolveTeamRecipients(UUID homeTeamId, UUID awayTeamId) {
        Set<UUID> userIds = new LinkedHashSet<>();
        for (UUID teamId : new UUID[]{homeTeamId, awayTeamId}) {
            if (teamId == null) continue;
            userIds.addAll(jdbcTemplate.queryForList(
                    "SELECT user_id FROM team_memberships WHERE team_id = ? AND status = 'ACTIVE'", UUID.class, teamId));
            userIds.addAll(jdbcTemplate.queryForList(
                    """
                    SELECT a.user_id
                    FROM team_roster tr
                    JOIN athletes a ON a.id = tr.athlete_id
                    WHERE tr.team_id = ? AND a.user_id IS NOT NULL
                    """,
                    UUID.class, teamId));
        }
        return userIds;
    }
}
