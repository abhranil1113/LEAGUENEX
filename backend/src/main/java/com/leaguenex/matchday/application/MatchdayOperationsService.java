package com.leaguenex.matchday.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchdayOperationsService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public MatchdayOperationsService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private void requireLeagueScope(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) {
            return;
        }
        if (!scopedAccessService.hasRole("LEAGUE_ADMIN") || !scopedAccessService.authorizedLeagueIds().contains(leagueId)) {
            throw new ForbiddenException("Access denied to this league's matchday operations");
        }
    }

    private void requireMatchInLeague(UUID matchId, UUID leagueId) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM matches m
                JOIN competitions c ON c.id = m.competition_id
                WHERE m.id = ? AND c.league_id = ?
                """,
                Integer.class, matchId, leagueId);
        if (count == null || count == 0) {
            throw new ForbiddenException("Match does not belong to the authorized league");
        }
    }

    @Transactional
    public Map<String, Object> createSecurityPersonnel(Authentication auth, UUID leagueId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        String code = String.valueOf(body.getOrDefault("personnelCode", "")).trim();
        String fullName = String.valueOf(body.getOrDefault("fullName", "")).trim();
        String mobile = String.valueOf(body.getOrDefault("mobileNumber", "")).trim();
        if (code.isEmpty() || fullName.isEmpty() || mobile.isEmpty()) {
            throw new BadRequestException("personnelCode, fullName, and mobileNumber are required");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                INSERT INTO security_personnel
                (id, league_id, personnel_code, full_name, mobile_number, email, designation, employment_type, agency_name, emergency_contact_name, emergency_contact_number)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, leagueId, code, fullName, mobile, body.get("email"),
                String.valueOf(body.getOrDefault("designation", "SECURITY_GUARD")).toUpperCase(),
                String.valueOf(body.getOrDefault("employmentType", "CONTRACTUAL")).toUpperCase(),
                body.get("agencyName"), body.get("emergencyContactName"), body.get("emergencyContactNumber"));
        return getSecurityPersonnel(auth, leagueId, id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSecurityPersonnel(Authentication auth, UUID leagueId, String status) {
        requireLeagueScope(auth, leagueId);
        if (status != null && !status.isBlank()) {
            return jdbcTemplate.queryForList(
                    "SELECT * FROM security_personnel WHERE league_id = ? AND status = ? ORDER BY created_at DESC",
                    leagueId, status.trim().toUpperCase());
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM security_personnel WHERE league_id = ? ORDER BY created_at DESC",
                leagueId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSecurityPersonnel(Authentication auth, UUID leagueId, UUID personnelId) {
        requireLeagueScope(auth, leagueId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM security_personnel WHERE id = ? AND league_id = ?", personnelId, leagueId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Security personnel not found");
        }
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> suspendSecurityPersonnel(Authentication auth, UUID leagueId, UUID personnelId, String reason, String remarks) {
        requireLeagueScope(auth, leagueId);
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Suspension reason is mandatory");
        }
        List<Map<String, Object>> locked = jdbcTemplate.queryForList(
                "SELECT * FROM security_personnel WHERE id = ? AND league_id = ? FOR UPDATE", personnelId, leagueId);
        if (locked.isEmpty()) {
            throw new NotFoundException("Security personnel not found");
        }
        Map<String, Object> person = locked.get(0);
        if ("SUSPENDED".equals(person.get("status"))) {
            throw new BusinessRuleException("Security personnel is already suspended");
        }
        UUID actorId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "UPDATE security_personnel SET status = 'SUSPENDED', updated_at = now() WHERE id = ? AND league_id = ?",
                personnelId, leagueId);
        jdbcTemplate.update(
                "INSERT INTO security_personnel_suspensions (id, personnel_id, league_id, action, reason, remarks, actor_user_id) VALUES (?, ?, ?, 'SUSPEND', ?, ?, ?)",
                UUID.randomUUID(), personnelId, leagueId, reason.trim(), remarks, actorId);
        int flagged = jdbcTemplate.update(
                "UPDATE matchday_security_assignments SET status = 'REPLACEMENT_REQUIRED' WHERE personnel_id = ? AND league_id = ? AND status = 'ASSIGNED'",
                personnelId, leagueId);
        return Map.of("personnelId", personnelId, "status", "SUSPENDED", "flaggedAssignments", flagged);
    }

    @Transactional
    public Map<String, Object> reinstateSecurityPersonnel(Authentication auth, UUID leagueId, UUID personnelId, String remarks) {
        requireLeagueScope(auth, leagueId);
        Map<String, Object> person = getSecurityPersonnel(auth, leagueId, personnelId);
        if (!"SUSPENDED".equals(person.get("status"))) {
            throw new BusinessRuleException("Only suspended personnel can be reinstated");
        }
        UUID actorId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "UPDATE security_personnel SET status = 'ACTIVE', updated_at = now() WHERE id = ? AND league_id = ?",
                personnelId, leagueId);
        jdbcTemplate.update(
                "INSERT INTO security_personnel_suspensions (id, personnel_id, league_id, action, reason, remarks, actor_user_id) VALUES (?, ?, ?, 'REINSTATE', 'Reinstated by League Admin', ?, ?)",
                UUID.randomUUID(), personnelId, leagueId, remarks, actorId);
        return Map.of("personnelId", personnelId, "status", "ACTIVE");
    }

    @Transactional
    public Map<String, Object> assignSecurityPersonnel(Authentication auth, UUID leagueId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        UUID personnelId = UUID.fromString(String.valueOf(body.get("personnelId")));
        UUID matchId = UUID.fromString(String.valueOf(body.get("matchId")));
        requireMatchInLeague(matchId, leagueId);
        String zoneName = String.valueOf(body.getOrDefault("zoneName", "")).trim();
        if (zoneName.isEmpty()) {
            throw new BadRequestException("zoneName is required");
        }
        List<Map<String, Object>> locked = jdbcTemplate.queryForList(
                "SELECT * FROM security_personnel WHERE id = ? AND league_id = ? FOR UPDATE", personnelId, leagueId);
        if (locked.isEmpty()) {
            throw new NotFoundException("Security personnel not found");
        }
        Map<String, Object> person = locked.get(0);
        if (!"ACTIVE".equals(person.get("status"))) {
            throw new BusinessRuleException("Suspended or inactive security personnel cannot be assigned");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO matchday_security_assignments (id, match_id, league_id, personnel_id, zone_name, status) VALUES (?, ?, ?, ?, ?, 'ASSIGNED')",
                id, matchId, leagueId, personnelId, zoneName);
        return Map.of("id", id, "matchId", matchId, "personnelId", personnelId, "zoneName", zoneName, "status", "ASSIGNED");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardSummary(Authentication auth, UUID leagueId) {
        requireLeagueScope(auth, leagueId);
        Map<String, Object> personnelStats = jdbcTemplate.queryForMap(
                """
                SELECT COUNT(*) AS total_personnel,
                       COUNT(*) FILTER (WHERE status = 'ACTIVE') AS active_personnel,
                       COUNT(*) FILTER (WHERE status = 'SUSPENDED') AS suspended_personnel
                FROM security_personnel WHERE league_id = ?
                """, leagueId);
        Map<String, Object> incidentStats = jdbcTemplate.queryForMap(
                """
                SELECT COUNT(*) AS total_incidents,
                       COUNT(*) FILTER (WHERE severity = 'CRITICAL' AND status <> 'CLOSED') AS open_critical_incidents
                FROM matchday_incidents WHERE league_id = ?
                """, leagueId);
        Map<String, Object> res = new LinkedHashMap<>(personnelStats);
        res.putAll(incidentStats);
        return res;
    }

    @Transactional
    public Map<String, Object> updateSecurityPersonnel(Authentication auth, UUID leagueId, UUID personnelId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        getSecurityPersonnel(auth, leagueId, personnelId);
        jdbcTemplate.update(
                """
                UPDATE security_personnel
                SET full_name = COALESCE(?, full_name),
                    mobile_number = COALESCE(?, mobile_number),
                    email = COALESCE(?, email),
                    designation = COALESCE(?, designation),
                    employment_type = COALESCE(?, employment_type),
                    agency_name = COALESCE(?, agency_name),
                    updated_at = now()
                WHERE id = ? AND league_id = ?
                """,
                body.get("fullName"), body.get("mobileNumber"), body.get("email"),
                body.get("designation") != null ? String.valueOf(body.get("designation")).toUpperCase() : null,
                body.get("employmentType") != null ? String.valueOf(body.get("employmentType")).toUpperCase() : null,
                body.get("agencyName"), personnelId, leagueId);
        return getSecurityPersonnel(auth, leagueId, personnelId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getSuspensionHistory(Authentication auth, UUID leagueId, UUID personnelId) {
        requireLeagueScope(auth, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM security_personnel_suspensions WHERE personnel_id = ? AND league_id = ? ORDER BY created_at DESC",
                personnelId, leagueId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAssignmentHistory(Authentication auth, UUID leagueId, UUID personnelId) {
        requireLeagueScope(auth, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM matchday_security_assignments WHERE personnel_id = ? AND league_id = ? ORDER BY created_at DESC",
                personnelId, leagueId);
    }

    @Transactional
    public Map<String, Object> upsertReadinessItem(Authentication auth, UUID leagueId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        UUID matchId = UUID.fromString(String.valueOf(body.get("matchId")));
        requireMatchInLeague(matchId, leagueId);
        String itemName = String.valueOf(body.getOrDefault("itemName", "")).trim();
        String status = String.valueOf(body.getOrDefault("status", "NOT_STARTED")).toUpperCase();
        if (itemName.isEmpty()) throw new BadRequestException("itemName is required");
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO matchday_readiness_items (id, match_id, league_id, item_name, status, remarks, updated_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, matchId, leagueId, itemName, status, body.get("remarks"), scopedAccessService.currentUserId(auth));
        return Map.of("id", id, "matchId", matchId, "itemName", itemName, "status", status);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listReadinessItems(Authentication auth, UUID leagueId, UUID matchId) {
        requireLeagueScope(auth, leagueId);
        requireMatchInLeague(matchId, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM matchday_readiness_items WHERE league_id = ? AND match_id = ? ORDER BY updated_at DESC",
                leagueId, matchId);
    }

    @Transactional
    public Map<String, Object> reportIncident(Authentication auth, UUID leagueId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        UUID matchId = UUID.fromString(String.valueOf(body.get("matchId")));
        requireMatchInLeague(matchId, leagueId);
        String description = String.valueOf(body.getOrDefault("description", "")).trim();
        if (description.isEmpty()) throw new BadRequestException("Incident description is required");
        String severity = String.valueOf(body.getOrDefault("severity", "MEDIUM")).toUpperCase();
        String category = String.valueOf(body.getOrDefault("category", "SECURITY")).toUpperCase();
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO matchday_incidents (id, match_id, league_id, zone_name, category, severity, description, reported_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, matchId, leagueId, body.get("zoneName"), category, severity, description, scopedAccessService.currentUserId(auth));
        return Map.of("id", id, "matchId", matchId, "severity", severity, "status", "REPORTED");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listIncidents(Authentication auth, UUID leagueId) {
        requireLeagueScope(auth, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM matchday_incidents WHERE league_id = ? ORDER BY created_at DESC LIMIT 100",
                leagueId);
    }

    @Transactional
    public Map<String, Object> allocateStaff(Authentication auth, UUID leagueId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        UUID matchId = UUID.fromString(String.valueOf(body.get("matchId")));
        requireMatchInLeague(matchId, leagueId);
        String staffName = String.valueOf(body.getOrDefault("staffName", "")).trim();
        String zoneName = String.valueOf(body.getOrDefault("zoneName", "")).trim();
        if (staffName.isEmpty() || zoneName.isEmpty()) {
            throw new BadRequestException("staffName and zoneName are required");
        }
        String category = String.valueOf(body.getOrDefault("staffCategory", "USHER")).toUpperCase();
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO matchday_staff_allocations (id, league_id, match_id, staff_name, staff_category, zone_name) VALUES (?, ?, ?, ?, ?, ?)",
                id, leagueId, matchId, staffName, category, zoneName);
        return Map.of("id", id, "matchId", matchId, "staffName", staffName, "staffCategory", category, "status", "ASSIGNED");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStaffAllocations(Authentication auth, UUID leagueId) {
        requireLeagueScope(auth, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM matchday_staff_allocations WHERE league_id = ? ORDER BY created_at DESC LIMIT 100",
                leagueId);
    }

    @Transactional
    public Map<String, Object> recordFacilityInspection(Authentication auth, UUID leagueId, Map<String, Object> body) {
        requireLeagueScope(auth, leagueId);
        String category = String.valueOf(body.getOrDefault("category", "")).trim();
        if (category.isEmpty()) throw new BadRequestException("Inspection category is required");
        String result = String.valueOf(body.getOrDefault("result", "PASS")).toUpperCase();
        String severity = String.valueOf(body.getOrDefault("severity", "LOW")).toUpperCase();
        UUID venueId = body.get("venueId") != null ? UUID.fromString(String.valueOf(body.get("venueId"))) : null;
        UUID matchId = body.get("matchId") != null ? UUID.fromString(String.valueOf(body.get("matchId"))) : null;
        if (matchId != null) requireMatchInLeague(matchId, leagueId);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO facility_inspections (id, league_id, venue_id, match_id, category, result, severity, findings) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, leagueId, venueId, matchId, category, result, severity, body.get("findings"));
        return Map.of("id", id, "category", category, "result", result, "severity", severity);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFacilityInspections(Authentication auth, UUID leagueId) {
        requireLeagueScope(auth, leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM facility_inspections WHERE league_id = ? ORDER BY inspected_at DESC LIMIT 100",
                leagueId);
    }
}
