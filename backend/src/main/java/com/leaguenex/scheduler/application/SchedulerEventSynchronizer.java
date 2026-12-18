package com.leaguenex.scheduler.application;

import com.leaguenex.scheduler.application.CentralSchedulerService.ReminderEventRequest;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Periodically reconciles and event-synchronizes domain schedules and deadlines
 * into scheduled_jobs: detects timestamp changes, cancels obsolete reminders,
 * suppresses cancelled/completed aggregates, and prevents duplicates.
 */
@Component
@ConditionalOnProperty(name = "leaguenex.scheduler.sync.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulerEventSynchronizer {

    private static final Logger log = LoggerFactory.getLogger(SchedulerEventSynchronizer.class);

    private final JdbcTemplate jdbcTemplate;
    private final CentralSchedulerService schedulerService;
    private final TransactionTemplate transactionTemplate;

    public SchedulerEventSynchronizer(
            JdbcTemplate jdbcTemplate,
            CentralSchedulerService schedulerService,
            PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.schedulerService = schedulerService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${leaguenex.scheduler.sync-interval-ms:300000}")
    public void syncUpcomingDomainDeadlines() {
        runIsolated("CANCEL_OBSOLETE_AGGREGATES", this::cancelObsoleteAggregateReminders);
        runIsolated("FIXTURES", this::syncUpcomingFixtures);
        runIsolated("TRAINING_SESSIONS", this::syncUpcomingTrainingSessions);
        runIsolated("VOLUNTEER_SHIFTS", this::syncVolunteerShifts);
        runIsolated("TRAVEL_DEPARTURES", this::syncTravelDepartures);
        runIsolated("FANTASY_DEADLINES", this::syncFantasyDeadlines);
        runIsolated("REGISTRATION_DEADLINES", this::syncRegistrationDeadlines);
        runIsolated("TRANSFER_WINDOWS", this::syncTransferWindows);
        runIsolated("CONTRACT_EXPIRY", this::syncExpiringContracts);
        runIsolated("EQUIPMENT_MAINTENANCE", this::syncEquipmentMaintenance);
        runIsolated("MEDIA_STREAMS_AND_NEWS", this::syncScheduledNewsAndStreams);
    }

    private void runIsolated(String workflowName, Runnable workflow) {
        try {
            transactionTemplate.executeWithoutResult(status -> workflow.run());
        } catch (Exception ex) {
            log.error("Scheduler sync workflow={} failed: {}", workflowName, ex.getMessage(), ex);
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
        if (rows.isEmpty()) {
            schedulerService.cancelEventReminders("FIXTURE", fixtureId, "Fixture no longer active");
            return;
        }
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
            schedulerService.reconcileEventReminders(matchReq);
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
                schedulerService.reconcileEventReminders(refReq);
            }
        }
    }

    @Transactional
    public void onFixtureCancelled(UUID fixtureId) {
        schedulerService.cancelEventReminders("FIXTURE", fixtureId, "Fixture cancelled");
    }

    private void cancelObsoleteAggregateReminders() {
        jdbcTemplate.update(
                """
                UPDATE scheduled_jobs sj SET status = 'CANCELLED', last_error = 'Source event cancelled or completed', updated_at = now()
                WHERE sj.status = 'PENDING' AND (
                    (sj.aggregate_type = 'FIXTURE' AND EXISTS (SELECT 1 FROM fixtures f WHERE f.id = sj.aggregate_id AND f.status IN ('CANCELLED', 'COMPLETED', 'POSTPONED')))
                    OR (sj.aggregate_type = 'TRAINING_SESSION' AND EXISTS (SELECT 1 FROM training_sessions ts WHERE ts.id = sj.aggregate_id AND ts.status IN ('CANCELLED', 'COMPLETED')))
                    OR (sj.aggregate_type = 'TRAVEL_PLAN' AND EXISTS (SELECT 1 FROM travel_plans tp WHERE tp.id = sj.aggregate_id AND tp.status IN ('CANCELLED', 'COMPLETED')))
                    OR (sj.aggregate_type = 'LIVE_STREAM' AND EXISTS (SELECT 1 FROM live_streams ls WHERE ls.id = sj.aggregate_id AND ls.status = 'ENDED'))
                    OR (sj.aggregate_type = 'NEWS_ARTICLE' AND EXISTS (SELECT 1 FROM news_articles na WHERE na.id = sj.aggregate_id AND na.status IN ('ARCHIVED', 'PUBLISHED')))
                    OR (sj.aggregate_type = 'PLAYER_CONTRACT' AND EXISTS (SELECT 1 FROM player_contracts pc WHERE pc.id = sj.aggregate_id AND pc.status IN ('TERMINATED', 'EXPIRED', 'CANCELLED')))
                    OR (sj.aggregate_type = 'EQUIPMENT_MAINTENANCE' AND EXISTS (SELECT 1 FROM equipment_maintenance em WHERE em.id = sj.aggregate_id AND em.completed = true))
                )
                """);
    }

    private void syncUpcomingFixtures() {
        List<UUID> fixtureIds = jdbcTemplate.queryForList(
                "SELECT id FROM fixtures WHERE scheduled_at BETWEEN now() AND now() + interval '7 days' AND status NOT IN ('CANCELLED', 'COMPLETED', 'POSTPONED') LIMIT 100",
                UUID.class);
        for (UUID id : fixtureIds) {
            try {
                onFixtureScheduled(id, false);
            } catch (Exception ex) {
                log.error("Scheduler sync workflow=FIXTURES failed for fixtureId={}: {}", id, ex.getMessage(), ex);
            }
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
            Set<UUID> recipients = resolveTeamRecipients((UUID) s.get("team_id"), null);
            if (s.get("coach_user_id") != null) recipients.add((UUID) s.get("coach_user_id"));
            schedulerService.reconcileEventReminders(new ReminderEventRequest(
                    "TRAINING_SESSION", "TRAINING_SESSION", sessionId, (UUID) s.get("organization_id"),
                    ((Timestamp) s.get("session_date")).toInstant(), recipients,
                    Map.of("eventTitle", String.valueOf(s.get("title")),
                            "venue", s.get("location") != null ? String.valueOf(s.get("location")) : "Training Ground")));
        }
    }

    private void syncVolunteerShifts() {
        List<Map<String, Object>> shifts = jdbcTemplate.queryForList(
                """
                SELECT vs.id, vs.role_name, vs.starts_at, v.user_id, v.organization_id
                FROM volunteer_shifts vs
                JOIN volunteer_assignments va ON va.shift_id = vs.id
                JOIN volunteers v ON v.id = va.volunteer_id
                WHERE vs.starts_at BETWEEN now() AND now() + interval '7 days'
                  AND v.status = 'ACTIVE'
                  AND va.attendance_status IN ('ASSIGNED', 'CHECKED_IN')
                LIMIT 100
                """);
        for (Map<String, Object> row : shifts) {
            schedulerService.reconcileEventReminders(new ReminderEventRequest(
                    "VOLUNTEER_SHIFT", "VOLUNTEER_SHIFT", (UUID) row.get("id"), (UUID) row.get("organization_id"),
                    ((Timestamp) row.get("starts_at")).toInstant(), Set.of((UUID) row.get("user_id")),
                    Map.of("eventTitle", String.valueOf(row.get("role_name")) + " Shift", "venue", "Match Venue")));
        }
    }

    private void syncTravelDepartures() {
        List<Map<String, Object>> plans = jdbcTemplate.queryForList(
                """
                SELECT tp.id, tp.team_id, tp.destination, tp.departure_at, c.organization_id
                FROM travel_plans tp
                JOIN teams t ON t.id = tp.team_id
                JOIN clubs c ON c.id = t.club_id
                WHERE tp.departure_at BETWEEN now() AND now() + interval '7 days'
                  AND tp.status IN ('PLANNED', 'APPROVED')
                LIMIT 100
                """);
        for (Map<String, Object> tp : plans) {
            Set<UUID> recipients = resolveTeamRecipients((UUID) tp.get("team_id"), null);
            schedulerService.reconcileEventReminders(new ReminderEventRequest(
                    "TRAVEL_DEPARTURE", "TRAVEL_PLAN", (UUID) tp.get("id"), (UUID) tp.get("organization_id"),
                    ((Timestamp) tp.get("departure_at")).toInstant(), recipients,
                    Map.of("eventTitle", "Travel to " + tp.get("destination"),
                            "venue", String.valueOf(tp.get("destination")))));
        }
    }

    private void syncFantasyDeadlines() {
        List<Map<String, Object>> deadlines = jdbcTemplate.queryForList(
                """
                SELECT fl.id AS fantasy_league_id, fl.name AS league_name, l.organization_id,
                       MIN(f.scheduled_at) AS next_kickoff
                FROM fantasy_leagues fl
                JOIN competitions comp ON comp.id = fl.competition_id
                JOIN leagues l ON l.id = comp.league_id
                JOIN fixtures f ON f.competition_id = comp.id
                WHERE f.scheduled_at BETWEEN now() AND now() + interval '7 days'
                  AND f.status NOT IN ('CANCELLED', 'COMPLETED', 'POSTPONED')
                GROUP BY fl.id, fl.name, l.organization_id
                LIMIT 50
                """);
        for (Map<String, Object> row : deadlines) {
            UUID flId = (UUID) row.get("fantasy_league_id");
            Set<UUID> managers = new LinkedHashSet<>(jdbcTemplate.queryForList(
                    "SELECT user_id FROM fantasy_teams WHERE fantasy_league_id = ?", UUID.class, flId));
            if (!managers.isEmpty()) {
                schedulerService.reconcileEventReminders(new ReminderEventRequest(
                        "FANTASY_DEADLINE", "FANTASY_LEAGUE", flId, (UUID) row.get("organization_id"),
                        ((Timestamp) row.get("next_kickoff")).toInstant(), managers,
                        Map.of("eventTitle", String.valueOf(row.get("league_name")), "venue", "Fantasy Hub")));
            }
        }
    }

    private void syncRegistrationDeadlines() {
        List<Map<String, Object>> seasons = jdbcTemplate.queryForList(
                """
                SELECT s.id, s.name, s.end_date, l.organization_id
                FROM seasons s
                JOIN leagues l ON l.id = s.league_id
                WHERE s.status = 'REGISTRATION_OPEN'
                  AND s.end_date BETWEEN current_date AND current_date + interval '10 days'
                LIMIT 50
                """);
        for (Map<String, Object> s : seasons) {
            UUID orgId = (UUID) s.get("organization_id");
            Set<UUID> recipients = resolveOrgUsers(orgId);
            if (!recipients.isEmpty()) {
                Instant deadline = ((java.sql.Date) s.get("end_date")).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
                schedulerService.reconcileEventReminders(new ReminderEventRequest(
                        "REGISTRATION_DEADLINE", "SEASON", (UUID) s.get("id"), orgId,
                        deadline, recipients,
                        Map.of("eventTitle", String.valueOf(s.get("name")), "venue", "Registration Portal")));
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
            Set<UUID> recipients = resolveOrgUsers(orgId);
            if (!recipients.isEmpty()) {
                schedulerService.reconcileEventReminders(new ReminderEventRequest(
                        "TRANSFER_WINDOW_DEADLINE", "TRANSFER_WINDOW", (UUID) tw.get("id"), orgId,
                        ((Timestamp) tw.get("ends_at")).toInstant(), recipients,
                        Map.of("eventTitle", String.valueOf(tw.get("name")), "venue", "Transfers Portal")));
            }
        }
    }

    private void syncExpiringContracts() {
        List<Map<String, Object>> contracts = jdbcTemplate.queryForList(
                """
                SELECT pc.id, pc.end_date, c.organization_id, a.user_id AS athlete_user_id,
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
                Instant endInstant = ((java.sql.Date) pc.get("end_date")).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
                schedulerService.reconcileEventReminders(new ReminderEventRequest(
                        "CONTRACT_EXPIRY", "PLAYER_CONTRACT", (UUID) pc.get("id"), (UUID) pc.get("organization_id"),
                        endInstant, recipients,
                        Map.of("eventTitle", pc.get("athlete_name") + " Contract", "venue", "Club Office")));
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
            Set<UUID> recipients = resolveOrgUsers(orgId);
            if (!recipients.isEmpty()) {
                Instant dueAt = ((java.sql.Date) em.get("scheduled_date")).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
                schedulerService.reconcileEventReminders(new ReminderEventRequest(
                        "EQUIPMENT_MAINTENANCE", "EQUIPMENT_MAINTENANCE", (UUID) em.get("id"), orgId,
                        dueAt, recipients,
                        Map.of("eventTitle", String.valueOf(em.get("name")), "venue", "Equipment Room")));
            }
        }
    }

    private void syncScheduledNewsAndStreams() {
        List<Map<String, Object>> streams = jdbcTemplate.queryForList(
                """
                SELECT ls.id, ls.platform, ls.starts_at, m.home_team_id, m.away_team_id, l.organization_id
                FROM live_streams ls
                JOIN matches m ON m.id = ls.match_id
                JOIN competitions c ON c.id = m.competition_id
                JOIN leagues l ON l.id = c.league_id
                WHERE ls.status = 'SCHEDULED' AND ls.starts_at BETWEEN now() AND now() + interval '7 days'
                LIMIT 50
                """);
        for (Map<String, Object> ls : streams) {
            Set<UUID> recipients = resolveTeamRecipients((UUID) ls.get("home_team_id"), (UUID) ls.get("away_team_id"));
            schedulerService.reconcileEventReminders(new ReminderEventRequest(
                    "MEDIA_STREAM_PUBLISH", "LIVE_STREAM", (UUID) ls.get("id"), (UUID) ls.get("organization_id"),
                    ((Timestamp) ls.get("starts_at")).toInstant(), recipients,
                    Map.of("eventTitle", "Live Stream (" + ls.get("platform") + ")", "venue", String.valueOf(ls.get("platform")))));
        }

        List<Map<String, Object>> news = jdbcTemplate.queryForList(
                """
                SELECT id, organization_id, author_user_id, title, scheduled_publish_at
                FROM news_articles
                WHERE status = 'DRAFT' AND scheduled_publish_at IS NOT NULL
                  AND scheduled_publish_at BETWEEN now() AND now() + interval '7 days'
                LIMIT 50
                """);
        for (Map<String, Object> n : news) {
            schedulerService.reconcileEventReminders(new ReminderEventRequest(
                    "MEDIA_STREAM_PUBLISH", "NEWS_ARTICLE", (UUID) n.get("id"), (UUID) n.get("organization_id"),
                    ((Timestamp) n.get("scheduled_publish_at")).toInstant(), Set.of((UUID) n.get("author_user_id")),
                    Map.of("eventTitle", String.valueOf(n.get("title")), "venue", "Media Desk")));
        }
    }

    private Set<UUID> resolveOrgUsers(UUID orgId) {
        if (orgId == null) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT user_id FROM organization_memberships WHERE organization_id = ? AND membership_status = 'ACTIVE'
                UNION
                SELECT user_id FROM user_role_assignments WHERE organization_id = ? AND (expires_at IS NULL OR expires_at > now())
                """,
                UUID.class, orgId, orgId));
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
