package com.leaguenex.analytics.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public AnalyticsService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboard(Authentication auth, Instant from, Instant to) {
        validateDateRange(from, to);
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;

        if (isSuperAdmin) {
            return jdbcTemplate.queryForMap(
                    """
                    SELECT
                        (SELECT COUNT(*) FROM leagues WHERE status <> 'ARCHIVED') AS active_leagues,
                        (SELECT COUNT(*) FROM competitions WHERE status IN ('REGISTRATION_OPEN', 'SCHEDULED', 'IN_PROGRESS')) AS active_competitions,
                        (SELECT COUNT(*) FROM clubs WHERE status = 'ACTIVE') AS active_clubs,
                        (SELECT COUNT(*) FROM athletes WHERE status = 'ACTIVE') AS active_athletes,
                        (SELECT COUNT(*) FROM matches WHERE (?::timestamptz IS NULL OR created_at >= ?) AND (?::timestamptz IS NULL OR created_at <= ?)) AS total_matches,
                        (SELECT COUNT(*) FROM player_transfers WHERE status IN ('REQUESTED', 'UNDER_REVIEW', 'APPROVED')) AS pending_transfers
                    """,
                    fromTs, fromTs, toTs, toTs
            );
        }

        return jdbcTemplate.queryForMap(
                """
                SELECT
                    (SELECT COUNT(DISTINCT l.id) FROM leagues l
                     WHERE l.status <> 'ARCHIVED'
                       AND (EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                         OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE'))) AS active_leagues,
                    (SELECT COUNT(DISTINCT c.id) FROM competitions c JOIN leagues l ON l.id = c.league_id
                     WHERE c.status IN ('REGISTRATION_OPEN', 'SCHEDULED', 'IN_PROGRESS')
                       AND (EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                         OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE'))) AS active_competitions,
                    (SELECT COUNT(DISTINCT cl.id) FROM clubs cl
                     WHERE cl.status = 'ACTIVE'
                       AND (EXISTS (SELECT 1 FROM club_memberships cm WHERE cm.club_id = cl.id AND cm.user_id = ? AND cm.status = 'ACTIVE')
                         OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = cl.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE'))) AS active_clubs,
                    (SELECT COUNT(*) FROM matches m
                     JOIN competitions c ON c.id = m.competition_id JOIN leagues l ON l.id = c.league_id
                     WHERE (?::timestamptz IS NULL OR m.created_at >= ?) AND (?::timestamptz IS NULL OR m.created_at <= ?)
                       AND (EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                         OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE'))) AS total_matches
                """,
                userId, userId, userId, userId, userId, userId,
                fromTs, fromTs, toTs, toTs, userId, userId
        );
    }

    @Cacheable(value = "analytics", key = "'league:' + #leagueId + ':' + #from + ':' + #to")
    @Transactional(readOnly = true)
    public Map<String, Object> getLeagueOverview(Authentication auth, UUID leagueId, Instant from, Instant to) {
        validateDateRange(from, to);
        requireLeagueAccess(auth, leagueId);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;

        return jdbcTemplate.queryForMap(
                """
                SELECT
                    ?::uuid AS league_id,
                    (SELECT COUNT(*) FROM seasons WHERE league_id = ?) AS total_seasons,
                    (SELECT COUNT(*) FROM competitions WHERE league_id = ?) AS total_competitions,
                    (SELECT COUNT(DISTINCT ct.team_id) FROM competition_teams ct JOIN competitions c ON c.id = ct.competition_id
                     WHERE c.league_id = ? AND ct.registration_status = 'APPROVED') AS approved_teams,
                    (SELECT COUNT(*) FROM matches m JOIN competitions c ON c.id = m.competition_id
                     WHERE c.league_id = ? AND (?::timestamptz IS NULL OR m.created_at >= ?) AND (?::timestamptz IS NULL OR m.created_at <= ?)) AS total_matches,
                    (SELECT COUNT(*) FROM matches m JOIN competitions c ON c.id = m.competition_id
                     WHERE c.league_id = ? AND m.result_verified_at IS NOT NULL) AS verified_matches
                """,
                leagueId, leagueId, leagueId, leagueId, leagueId, fromTs, fromTs, toTs, toTs, leagueId
        );
    }

    @Cacheable(value = "analytics", key = "'comp:' + #competitionId + ':' + #from + ':' + #to")
    @Transactional(readOnly = true)
    public Map<String, Object> getCompetitionOverview(Authentication auth, UUID competitionId, Instant from, Instant to) {
        validateDateRange(from, to);
        requireCompetitionAccess(auth, competitionId);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;

        return jdbcTemplate.queryForMap(
                """
                SELECT
                    ?::uuid AS competition_id,
                    (SELECT COUNT(*) FROM competition_teams WHERE competition_id = ? AND registration_status = 'APPROVED') AS approved_teams,
                    (SELECT COUNT(*) FROM fixtures WHERE competition_id = ?) AS total_fixtures,
                    (SELECT COUNT(*) FROM matches WHERE competition_id = ? AND status = 'COMPLETED') AS completed_matches,
                    (SELECT COUNT(*) FROM match_results WHERE competition_id = ? AND verified_at IS NOT NULL
                     AND (?::timestamptz IS NULL OR verified_at >= ?) AND (?::timestamptz IS NULL OR verified_at <= ?)) AS verified_results,
                    (SELECT COALESCE(SUM(home_score + away_score), 0) FROM match_results WHERE competition_id = ? AND verified_at IS NOT NULL) AS total_score,
                    (SELECT COUNT(*) FROM disciplinary_cases WHERE competition_id = ?) AS disciplinary_cases
                """,
                competitionId, competitionId, competitionId, competitionId, competitionId, fromTs, fromTs, toTs, toTs, competitionId, competitionId
        );
    }

    @Cacheable(value = "analytics", key = "'club:' + #clubId + ':' + #from + ':' + #to")
    @Transactional(readOnly = true)
    public Map<String, Object> getClubPerformance(Authentication auth, UUID clubId, Instant from, Instant to) {
        validateDateRange(from, to);
        requireClubAccess(auth, clubId);

        return jdbcTemplate.queryForMap(
                """
                SELECT
                    ?::uuid AS club_id,
                    (SELECT COUNT(*) FROM teams WHERE club_id = ? AND status = 'ACTIVE') AS active_teams,
                    (SELECT COUNT(*) FROM player_contracts pc JOIN teams t ON t.id = pc.team_id
                     WHERE t.club_id = ? AND pc.contract_status = 'ACTIVE') AS active_contracts,
                    (SELECT COALESCE(SUM(cs.played), 0) FROM competition_standings cs JOIN teams t ON t.id = cs.team_id WHERE t.club_id = ?) AS matches_played,
                    (SELECT COALESCE(SUM(cs.won), 0) FROM competition_standings cs JOIN teams t ON t.id = cs.team_id WHERE t.club_id = ?) AS total_wins,
                    (SELECT COALESCE(SUM(cs.drawn), 0) FROM competition_standings cs JOIN teams t ON t.id = cs.team_id WHERE t.club_id = ?) AS total_draws,
                    (SELECT COALESCE(SUM(cs.lost), 0) FROM competition_standings cs JOIN teams t ON t.id = cs.team_id WHERE t.club_id = ?) AS total_losses,
                    (SELECT COALESCE(SUM(cs.points), 0) FROM competition_standings cs JOIN teams t ON t.id = cs.team_id WHERE t.club_id = ?) AS total_points
                """,
                clubId, clubId, clubId, clubId, clubId, clubId, clubId, clubId
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAthletePerformance(Authentication auth, UUID athleteId, Instant from, Instant to) {
        validateDateRange(from, to);
        requireAthleteExists(athleteId);
        scopedAccessService.requireAthleteAccess(auth, athleteId);

        return jdbcTemplate.queryForMap(
                """
                SELECT
                    ?::uuid AS athlete_id,
                    (SELECT COALESCE(SUM(appearances), 0) FROM athlete_competition_statistics WHERE athlete_id = ?) AS total_appearances,
                    (SELECT COUNT(*) FROM athlete_registrations WHERE athlete_id = ? AND status = 'APPROVED') AS approved_registrations,
                    (SELECT COUNT(*) FROM disciplinary_cases WHERE athlete_id = ?) AS disciplinary_cases,
                    (SELECT COUNT(*) FROM suspension_serving WHERE athlete_id = ? AND served = FALSE) AS unserved_suspensions
                """,
                athleteId, athleteId, athleteId, athleteId, athleteId
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTopAthletes(UUID competitionId, String metric, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        String rankingType = metric != null ? metric.trim().toUpperCase() : null;
        return jdbcTemplate.queryForList(
                """
                SELECT ar.competition_id, ar.athlete_id, a.first_name, a.last_name,
                       ar.ranking_type, ar.rank_position, ar.ranking_score
                FROM athlete_rankings ar
                JOIN athletes a ON a.id = ar.athlete_id
                WHERE (?::uuid IS NULL OR ar.competition_id = ?)
                  AND (?::text IS NULL OR ar.ranking_type = ?)
                ORDER BY ar.rank_position ASC, ar.ranking_score DESC NULLS LAST
                LIMIT ?
                """,
                competitionId, competitionId, rankingType, rankingType, safeLimit
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTopTeams(UUID competitionId, String metric, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        if (metric != null && !metric.isBlank()) {
            return jdbcTemplate.queryForList(
                    """
                    SELECT tr.competition_id, tr.team_id, t.name AS team_name,
                           tr.ranking_type, tr.rank_position, tr.ranking_score
                    FROM team_rankings tr
                    JOIN teams t ON t.id = tr.team_id
                    WHERE (?::uuid IS NULL OR tr.competition_id = ?)
                      AND tr.ranking_type = ?
                    ORDER BY tr.rank_position ASC, tr.ranking_score DESC NULLS LAST
                    LIMIT ?
                    """,
                    competitionId, competitionId, metric.trim().toUpperCase(), safeLimit
            );
        }
        return jdbcTemplate.queryForList(
                """
                SELECT cs.competition_id, cs.team_id, t.name AS team_name,
                       cs.played, cs.won, cs.points, cs.score_difference, cs.rank_position
                FROM competition_standings cs
                JOIN teams t ON t.id = cs.team_id
                WHERE (?::uuid IS NULL OR cs.competition_id = ?)
                ORDER BY cs.points DESC, cs.score_difference DESC
                LIMIT ?
                """,
                competitionId, competitionId, safeLimit
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMatchesSummary(UUID competitionId, Instant from, Instant to) {
        validateDateRange(from, to);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;
        return jdbcTemplate.queryForMap(
                """
                SELECT
                    COUNT(*) AS total_matches,
                    COUNT(*) FILTER (WHERE m.status = 'COMPLETED') AS completed_matches,
                    COUNT(*) FILTER (WHERE mr.verified_at IS NOT NULL) AS verified_matches,
                    COALESCE(AVG(mr.home_score + mr.away_score), 0) AS avg_total_score,
                    COALESCE(AVG(ABS(mr.home_score - mr.away_score)), 0) AS avg_margin
                FROM matches m
                LEFT JOIN match_results mr ON mr.match_id = m.id
                WHERE (?::uuid IS NULL OR m.competition_id = ?)
                  AND (?::timestamptz IS NULL OR m.created_at >= ?)
                  AND (?::timestamptz IS NULL OR m.created_at <= ?)
                """,
                competitionId, competitionId, fromTs, fromTs, toTs, toTs
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTransfersSummary(Instant from, Instant to) {
        validateDateRange(from, to);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;
        return jdbcTemplate.queryForMap(
                """
                SELECT
                    COUNT(*) AS total_transfers,
                    COUNT(*) FILTER (WHERE status = 'COMPLETED') AS completed_transfers,
                    COUNT(*) FILTER (WHERE status IN ('REQUESTED', 'UNDER_REVIEW', 'APPROVED')) AS pending_transfers,
                    COUNT(*) FILTER (WHERE status = 'REJECTED') AS rejected_transfers,
                    COALESCE(SUM(transfer_fee) FILTER (WHERE status = 'COMPLETED'), 0) AS completed_transfer_volume
                FROM player_transfers
                WHERE (?::timestamptz IS NULL OR requested_at >= ?)
                  AND (?::timestamptz IS NULL OR requested_at <= ?)
                """,
                fromTs, fromTs, toTs, toTs
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRegistrationsSummary(UUID competitionId, Instant from, Instant to) {
        validateDateRange(from, to);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;
        return jdbcTemplate.queryForMap(
                """
                SELECT
                    COUNT(*) AS total_registrations,
                    COUNT(*) FILTER (WHERE status = 'PENDING') AS pending_count,
                    COUNT(*) FILTER (WHERE status = 'APPROVED') AS approved_count,
                    COUNT(*) FILTER (WHERE status = 'REJECTED') AS rejected_count,
                    COUNT(*) FILTER (WHERE status = 'WITHDRAWN') AS withdrawn_count
                FROM athlete_registrations
                WHERE (?::uuid IS NULL OR competition_id = ?)
                  AND (?::timestamptz IS NULL OR submitted_at >= ?)
                  AND (?::timestamptz IS NULL OR submitted_at <= ?)
                """,
                competitionId, competitionId, fromTs, fromTs, toTs, toTs
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDisciplineSummary(UUID competitionId, Instant from, Instant to) {
        validateDateRange(from, to);
        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;
        return jdbcTemplate.queryForMap(
                """
                SELECT
                    (SELECT COUNT(*) FROM disciplinary_cases
                     WHERE (?::uuid IS NULL OR competition_id = ?)
                       AND (?::timestamptz IS NULL OR created_at >= ?)
                       AND (?::timestamptz IS NULL OR created_at <= ?)) AS total_cases,
                    (SELECT COUNT(*) FROM disciplinary_cases
                     WHERE (?::uuid IS NULL OR competition_id = ?) AND status = 'OPEN') AS open_cases,
                    (SELECT COUNT(*) FROM disciplinary_actions da
                     JOIN disciplinary_cases dc ON dc.id = da.case_id
                     WHERE (?::uuid IS NULL OR dc.competition_id = ?)) AS total_actions,
                    (SELECT COUNT(*) FROM disciplinary_appeals ap
                     JOIN disciplinary_cases dc ON dc.id = ap.case_id
                     WHERE (?::uuid IS NULL OR dc.competition_id = ?)) AS total_appeals
                """,
                competitionId, competitionId, fromTs, fromTs, toTs, toTs,
                competitionId, competitionId, competitionId, competitionId, competitionId, competitionId
        );
    }

    @CacheEvict(value = "analytics", allEntries = true)
    @Transactional
    public Map<String, Object> refreshSnapshots(Authentication auth) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type) VALUES (?, 'ANALYTICS_CACHE_REFRESHED', 'ANALYTICS')",
                actorId
        );
        return Map.of("refreshed", true, "timestamp", Instant.now());
    }

    private void validateDateRange(Instant from, Instant to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new BusinessRuleException("to timestamp must not be before from timestamp");
        }
    }

    private void requireLeagueAccess(Authentication auth, UUID leagueId) {
        List<UUID> orgIds = jdbcTemplate.queryForList("SELECT organization_id FROM leagues WHERE id = ?", UUID.class, leagueId);
        if (orgIds.isEmpty()) throw new ResourceNotFoundException("League not found");
        scopedAccessService.requireLeagueAccess(auth, leagueId, orgIds.getFirst());
    }

    private void requireCompetitionAccess(Authentication auth, UUID competitionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT c.league_id, l.organization_id FROM competitions c JOIN leagues l ON l.id = c.league_id WHERE c.id = ?",
                competitionId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition not found");
        scopedAccessService.requireLeagueAccess(
                auth, (UUID) rows.getFirst().get("league_id"), (UUID) rows.getFirst().get("organization_id"));
    }

    private void requireClubAccess(Authentication auth, UUID clubId) {
        List<UUID> orgIds = jdbcTemplate.queryForList("SELECT organization_id FROM clubs WHERE id = ?", UUID.class, clubId);
        if (orgIds.isEmpty()) throw new ResourceNotFoundException("Club not found");
        scopedAccessService.requireClubAccess(auth, clubId, orgIds.getFirst());
    }

    private void requireAthleteExists(UUID athleteId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM athletes WHERE id = ?", Integer.class, athleteId);
        if (count == null || count == 0) throw new ResourceNotFoundException("Athlete not found");
    }
}
