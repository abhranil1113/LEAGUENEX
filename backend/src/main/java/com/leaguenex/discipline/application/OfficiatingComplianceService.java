package com.leaguenex.discipline.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfficiatingComplianceService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public OfficiatingComplianceService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private void requireLeagueScope(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) return;
        if (!scopedAccessService.hasRole("LEAGUE_ADMIN") || !scopedAccessService.authorizedLeagueIds().contains(leagueId)) {
            throw new ForbiddenException("Access denied to this league's officiating compliance");
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> recommendRefereesForMatch(Authentication auth, UUID leagueId, UUID matchId) {
        requireLeagueScope(auth, leagueId);
        List<Map<String, Object>> matchClubs = jdbcTemplate.queryForList(
                """
                SELECT ht.club_id AS home_club_id, at.club_id AS away_club_id
                FROM matches m
                JOIN fixtures f ON f.id = m.fixture_id
                JOIN teams ht ON ht.id = f.home_team_id
                JOIN teams at ON at.id = f.away_team_id
                WHERE m.id = ?
                """, matchId);
        UUID homeClub = matchClubs.isEmpty() ? null : (UUID) matchClubs.get(0).get("home_club_id");
        UUID awayClub = matchClubs.isEmpty() ? null : (UUID) matchClubs.get(0).get("away_club_id");

        List<Map<String, Object>> candidates = jdbcTemplate.queryForList(
                """
                SELECT DISTINCT u.id AS referee_user_id, u.first_name, u.last_name
                FROM users u
                JOIN user_role_assignments ura ON ura.user_id = u.id
                JOIN roles r ON r.id = ura.role_id
                WHERE r.code = 'REFEREE' AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                LIMIT 50
                """);

        List<Map<String, Object>> ranked = new ArrayList<>();
        for (Map<String, Object> c : candidates) {
            UUID refId = (UUID) c.get("referee_user_id");
            Integer conflicts = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM referee_conflict_declarations
                    WHERE league_id = ? AND referee_user_id = ? AND review_status <> 'REJECTED'
                      AND (club_id = ? OR club_id = ?)
                    """, Integer.class, leagueId, refId, homeClub, awayClub);
            boolean hasConflict = conflicts != null && conflicts > 0;
            int score = hasConflict ? 0 : 100;
            ranked.add(Map.of(
                    "refereeUserId", refId,
                    "name", c.get("first_name") + " " + c.get("last_name"),
                    "score", score,
                    "eligible", !hasConflict,
                    "explanation", hasConflict ? "Blocked: declared club conflict of interest" : "Eligible: no declared club conflict"
            ));
        }
        ranked.sort((a, b) -> Integer.compare((int) b.get("score"), (int) a.get("score")));
        return ranked;
    }

    @Transactional
    public Map<String, Object> declareConflict(Authentication auth, UUID leagueId, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String desc = String.valueOf(body.getOrDefault("description", "")).trim();
        if (desc.isEmpty()) throw new BadRequestException("Conflict description is required");
        UUID clubId = body.get("clubId") != null ? UUID.fromString(String.valueOf(body.get("clubId"))) : null;
        UUID refId = body.get("refereeUserId") != null ? UUID.fromString(String.valueOf(body.get("refereeUserId"))) : userId;
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO referee_conflict_declarations (id, league_id, referee_user_id, club_id, conflict_type, description, severity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, leagueId, refId, clubId,
                String.valueOf(body.getOrDefault("conflictType", "CLUB_AFFILIATION")).toUpperCase(),
                desc, String.valueOf(body.getOrDefault("severity", "HIGH")).toUpperCase());
        return Map.of("id", id, "refereeUserId", refId, "reviewStatus", "PENDING");
    }

    @Transactional
    public Map<String, Object> setAppealDeadlineRule(Authentication auth, UUID leagueId, UUID competitionId, int appealWindowDays, int reminderHoursBefore) {
        requireLeagueScope(auth, leagueId);
        if (appealWindowDays < 1 || appealWindowDays > 90) {
            throw new BadRequestException("appealWindowDays must be between 1 and 90");
        }
        jdbcTemplate.update(
                """
                INSERT INTO appeal_deadline_rules (id, competition_id, appeal_window_days, reminder_hours_before)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (competition_id) DO UPDATE SET appeal_window_days = EXCLUDED.appeal_window_days, reminder_hours_before = EXCLUDED.reminder_hours_before
                """, UUID.randomUUID(), competitionId, appealWindowDays, reminderHoursBefore);
        return Map.of("competitionId", competitionId, "appealWindowDays", appealWindowDays, "reminderHoursBefore", reminderHoursBefore);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listConflicts(Authentication auth, UUID leagueId) {
        requireLeagueScope(auth, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM referee_conflict_declarations WHERE league_id = ? ORDER BY created_at DESC", leagueId);
    }

    @Transactional
    public Map<String, Object> reviewConflict(Authentication auth, UUID leagueId, UUID conflictId, String status, String remarks) {
        requireLeagueScope(auth, leagueId);
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("APPROVED", "REJECTED").contains(norm)) {
            throw new BadRequestException("Review status must be APPROVED or REJECTED");
        }
        jdbcTemplate.update(
                "UPDATE referee_conflict_declarations SET review_status = ?, resolution_remarks = ?, reviewed_by = ? WHERE id = ? AND league_id = ?",
                norm, remarks, scopedAccessService.currentUserId(auth), conflictId, leagueId);
        return Map.of("id", conflictId, "reviewStatus", norm);
    }
}
