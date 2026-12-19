package com.leaguenex.sportsops.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SportsOpsService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public SportsOpsService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    // ==================== 1. TACTICAL FORMATION & STRATEGY PLANNER ====================

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFormationTemplates() {
        return jdbcTemplate.queryForList("SELECT * FROM tactical_formation_templates ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createFormationTemplate(String name, String formation, String layoutJson) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO tactical_formation_templates (id, name, formation, layout_json, created_by) VALUES (?, ?, ?, ?::jsonb, ?)",
                id, name, formation, layoutJson != null ? layoutJson : "[]", currentUserId());
        return Map.of("id", id, "name", name, "formation", formation);
    }

    @Transactional
    public Map<String, Object> createStrategy(UUID teamId, UUID matchId, UUID templateId, String title, String instructions, String positionsJson) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("COACH")) {
            throw new ForbiddenException("Only COACH or SUPER_ADMIN can create tactical strategies");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO tactical_strategies (id, team_id, match_id, template_id, title, instructions, positions_json, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                """, id, teamId, matchId, templateId, title, instructions, positionsJson != null ? positionsJson : "[]", currentUserId());
        return Map.of("id", id, "title", title);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStrategies() {
        return jdbcTemplate.queryForList("SELECT * FROM tactical_strategies ORDER BY updated_at DESC LIMIT 50");
    }

    // ==================== 2. REFEREE AVAILABILITY & ASSIGNMENT ====================

    @Transactional
    public Map<String, Object> addRefereeAvailability(LocalDate date, LocalTime start, LocalTime end, boolean available, String notes) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO referee_availability_slots (id, referee_id, slot_date, start_time, end_time, is_available, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, currentUserId(), date, start, end, available, notes);
        return Map.of("id", id, "slotDate", date, "isAvailable", available);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMyAvailability() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM referee_availability_slots WHERE referee_id = ? ORDER BY slot_date DESC LIMIT 50",
                currentUserId());
    }

    @Transactional
    public Map<String, Object> assignReferee(UUID fixtureId, UUID refereeId, String roleType, BigDecimal feeAmount) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only LEAGUE_ADMIN or SUPER_ADMIN can assign referees");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO referee_assignments_v2 (id, fixture_id, referee_id, role_type, status, fee_amount)
                VALUES (?, ?, ?, ?, 'PENDING', ?)
                ON CONFLICT (fixture_id, referee_id) DO UPDATE SET role_type = EXCLUDED.role_type, fee_amount = EXCLUDED.fee_amount
                """, id, fixtureId, refereeId, roleType != null ? roleType : "MAIN_REFEREE", feeAmount != null ? feeAmount : BigDecimal.ZERO);
        return Map.of("id", id, "fixtureId", fixtureId, "refereeId", refereeId, "status", "PENDING");
    }

    @Transactional
    public Map<String, Object> respondToAssignment(UUID assignmentId, String status) {
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("ACCEPTED", "REJECTED").contains(norm)) {
            throw new BadRequestException("Invalid assignment response: " + status);
        }
        int updated = jdbcTemplate.update(
                "UPDATE referee_assignments_v2 SET status = ? WHERE id = ? AND referee_id = ?",
                norm, assignmentId, currentUserId());
        if (updated == 0) throw new NotFoundException("Assignment not found for current referee");
        return Map.of("id", assignmentId, "status", norm);
    }

    // ==================== 3. SPORTS ACADEMY & TALENT DEVELOPMENT ====================

    @Transactional
    public Map<String, Object> createAcademy(UUID clubId, String name, String city) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO sports_academies (id, club_id, name, city) VALUES (?, ?, ?, ?)", id, clubId, name, city);
        return Map.of("id", id, "name", name);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAcademies() {
        return jdbcTemplate.queryForList("SELECT * FROM sports_academies ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createDevelopmentPlan(UUID academyId, UUID athleteId, String goalTitle) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO academy_development_plans (id, academy_id, athlete_id, coach_id, goal_title) VALUES (?, ?, ?, ?, ?)",
                id, academyId, athleteId, currentUserId(), goalTitle);
        return Map.of("id", id, "athleteId", athleteId, "goalTitle", goalTitle);
    }

    // ==================== 4. MEDICAL & REHABILITATION WORKFLOW ====================

    @Transactional
    public Map<String, Object> createRehabPlan(UUID athleteId, String diagnosis, String severity) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only authorized medical/club administrators can record medical diagnoses");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO medical_rehab_plans (id, athlete_id, diagnosis, severity, created_by)
                VALUES (?, ?, ?, ?, ?)
                """, id, athleteId, diagnosis, severity != null ? severity.toUpperCase() : "MODERATE", currentUserId());
        return Map.of("id", id, "athleteId", athleteId, "clearanceStatus", "RESTRICTED");
    }

    @Transactional
    public Map<String, Object> approveReturnToPlay(UUID planId, String clearanceStatus) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only authorized medical/club administrators can approve return-to-play");
        }
        String norm = clearanceStatus == null ? "" : clearanceStatus.trim().toUpperCase();
        if (!Set.of("CLEARED", "REJECTED").contains(norm)) {
            throw new BadRequestException("Invalid clearance status: " + clearanceStatus);
        }
        jdbcTemplate.update(
                "UPDATE medical_rehab_plans SET clearance_status = ?, approved_by = ?, updated_at = NOW() WHERE id = ?",
                norm, currentUserId(), planId);
        return Map.of("id", planId, "clearanceStatus", norm);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAthleteClearances(UUID athleteId) {
        if (scopedAccessService.hasRole("COACH")) {
            return jdbcTemplate.queryForList(
                    "SELECT id, athlete_id, severity, recovery_progress_pct, clearance_status, updated_at FROM medical_rehab_plans WHERE athlete_id = ?",
                    athleteId);
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM medical_rehab_plans WHERE athlete_id = ? ORDER BY created_at DESC",
                athleteId);
    }
}
