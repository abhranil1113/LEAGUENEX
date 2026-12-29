package com.leaguenex.club.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SquadRosterService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public SquadRosterService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @Transactional
    public Map<String, Object> setSquadRule(UUID competitionId, int minSquadSize, int maxSquadSize) {
        scopedAccessService.requireLeagueOrSuperAdmin();
        if (minSquadSize < 1 || maxSquadSize < minSquadSize) {
            throw new BadRequestException("Invalid squad size bounds: min=" + minSquadSize + ", max=" + maxSquadSize);
        }
        jdbcTemplate.update(
                """
                INSERT INTO competition_squad_rules (id, competition_id, min_squad_size, max_squad_size)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (competition_id) DO UPDATE
                SET min_squad_size = EXCLUDED.min_squad_size, max_squad_size = EXCLUDED.max_squad_size
                """, UUID.randomUUID(), competitionId, minSquadSize, maxSquadSize);
        return Map.of("competitionId", competitionId, "minSquadSize", minSquadSize, "maxSquadSize", maxSquadSize);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> validateTeamSquad(UUID teamId, UUID competitionId) {
        Integer registeredCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM athlete_registrations WHERE team_id = ? AND status = 'APPROVED'",
                Integer.class, teamId);
        int count = registeredCount != null ? registeredCount : 0;
        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "SELECT min_squad_size, max_squad_size FROM competition_squad_rules WHERE competition_id = ?",
                competitionId);
        int min = rules.isEmpty() ? 11 : ((Number) rules.get(0).get("min_squad_size")).intValue();
        int max = rules.isEmpty() ? 30 : ((Number) rules.get(0).get("max_squad_size")).intValue();
        boolean valid = count >= min && count <= max;
        return Map.of("teamId", teamId, "registeredCount", count, "minSquadSize", min, "maxSquadSize", max, "valid", valid);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getExpiringContracts(UUID clubId, int daysAhead) {
        scopedAccessService.requireClubAccess(clubId);
        int safeDays = Math.max(1, Math.min(daysAhead, 365));
        return jdbcTemplate.queryForList(
                """
                SELECT pc.id, pc.athlete_id, pc.team_id, pc.end_date, pc.contract_status
                FROM player_contracts pc
                JOIN teams t ON t.id = pc.team_id
                WHERE t.club_id = ? AND pc.contract_status = 'ACTIVE'
                  AND pc.end_date IS NOT NULL
                  AND pc.end_date <= CURRENT_DATE + (? * INTERVAL '1 day')
                ORDER BY pc.end_date ASC
                """, clubId, safeDays);
    }

    @Transactional
    public Map<String, Object> submitRosterChange(Authentication auth, UUID teamId, UUID athleteId, String changeType, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Reason is required for roster change requests");
        }
        String norm = changeType == null ? "" : changeType.trim().toUpperCase();
        if (!Set.of("ADD", "REMOVE", "POSITION_CHANGE").contains(norm)) {
            throw new BadRequestException("Invalid changeType: " + changeType);
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO roster_change_requests (id, team_id, athlete_id, change_type, reason, requested_by) VALUES (?, ?, ?, ?, ?, ?)",
                id, teamId, athleteId, norm, reason.trim(), scopedAccessService.currentUserId(auth));
        return Map.of("id", id, "teamId", teamId, "athleteId", athleteId, "changeType", norm, "status", "SUBMITTED");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRosterChanges(UUID teamId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM roster_change_requests WHERE team_id = ? ORDER BY created_at DESC", teamId);
    }

    @Transactional
    public Map<String, Object> reviewRosterChange(Authentication auth, UUID requestId, String decision) {
        scopedAccessService.requireLeagueOrSuperAdmin();
        String norm = decision == null ? "" : decision.trim().toUpperCase();
        if (!Set.of("APPROVED", "REJECTED").contains(norm)) {
            throw new BadRequestException("Decision must be APPROVED or REJECTED");
        }
        int updated = jdbcTemplate.update(
                "UPDATE roster_change_requests SET status = ?, reviewed_by = ? WHERE id = ? AND status = 'SUBMITTED'",
                norm, scopedAccessService.currentUserId(auth), requestId);
        if (updated == 0) {
            throw new BadRequestException("Roster change request not found or already reviewed");
        }
        return Map.of("id", requestId, "status", norm);
    }
}
