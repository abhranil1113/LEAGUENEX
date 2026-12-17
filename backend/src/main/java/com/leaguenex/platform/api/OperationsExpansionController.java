package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Operations Expansion", description = "Academy, Training & Fitness, Equipment, Travel, Volunteers, Referee Evaluations, and Fantasy Leagues")
public class OperationsExpansionController {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public OperationsExpansionController(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    // ── Youth Academy (/api/v1/academy) ─────────────────────────────────────

    @PostMapping("/academy/programs")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAcademyProgram(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO academy_programs (club_id, name, age_group, curriculum) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("clubId"))),
                String.valueOf(body.get("name")), String.valueOf(body.get("ageGroup")), body.get("curriculum"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/academy/programs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAcademyPrograms() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM academy_programs WHERE active = true ORDER BY created_at DESC")));
    }

    @PostMapping("/academy/enrollments")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('ATHLETE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> enrollAthleteInAcademy(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO academy_enrollments (program_id, athlete_id) VALUES (?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("programId"))),
                UUID.fromString(String.valueOf(body.get("athleteId"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/academy/enrollments/{athleteId}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAthleteEnrollments(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM academy_enrollments WHERE athlete_id = ?", athleteId)));
    }

    @PostMapping("/academy/coaches")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignAcademyCoach(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO academy_coaches (program_id, user_id) VALUES (?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("programId"))),
                UUID.fromString(String.valueOf(body.get("userId"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/academy/programs/{programId}/roster")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAcademyRoster(@PathVariable UUID programId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM academy_enrollments WHERE program_id = ?", programId)));
    }

    // ── Training & Fitness (/api/v1/training, /api/v1/fitness) ──────────────

    @PostMapping("/training/sessions")
    @PreAuthorize("hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTrainingSession(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID coachId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO training_sessions (team_id, coach_user_id, title, session_date, location) VALUES (?, ?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("teamId"))), coachId,
                String.valueOf(body.get("title")),
                Timestamp.from(Instant.parse(String.valueOf(body.get("sessionDate")))), body.get("location"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/training/sessions")
    @PreAuthorize("hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTrainingSessions() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM training_sessions ORDER BY session_date DESC LIMIT 50")));
    }

    @PostMapping("/training/sessions/{sessionId}/attendance")
    @PreAuthorize("hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> markTrainingAttendance(
            @PathVariable UUID sessionId, @RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO training_attendance (session_id, athlete_id, status)
                VALUES (?, ?, ?)
                ON CONFLICT (session_id, athlete_id) DO UPDATE SET status = EXCLUDED.status
                RETURNING *
                """,
                sessionId, UUID.fromString(String.valueOf(body.get("athleteId"))),
                String.valueOf(body.getOrDefault("status", "PRESENT")).toUpperCase());
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @GetMapping("/training/sessions/{sessionId}/attendance")
    @PreAuthorize("hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getTrainingAttendance(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM training_attendance WHERE session_id = ?", sessionId)));
    }

    @PostMapping("/fitness/tests")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE') or hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordFitnessTest(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID recorderId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fitness_tests (athlete_id, recorded_by, test_type, metric_value, unit) VALUES (?, ?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("athleteId"))), recorderId,
                String.valueOf(body.get("testType")), new BigDecimal(String.valueOf(body.get("metricValue"))),
                String.valueOf(body.get("unit")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/fitness/athletes/{athleteId}/history")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFitnessHistory(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM fitness_tests WHERE athlete_id = ? ORDER BY tested_at DESC", athleteId)));
    }

    @GetMapping("/fitness/athletes/{athleteId}/trend")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFitnessTrend(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT test_type, metric_value, unit, tested_at FROM fitness_tests WHERE athlete_id = ? ORDER BY tested_at ASC", athleteId)));
    }

    // ── Equipment (/api/v1/equipment) ───────────────────────────────────────

    @PostMapping("/equipment/items")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> addEquipmentItem(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO equipment_items (organization_id, name, category, quantity) VALUES (?, ?, ?, ?) RETURNING *",
                orgId, String.valueOf(body.get("name")), String.valueOf(body.get("category")),
                ((Number) body.getOrDefault("quantity", 1)).intValue());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/equipment/items")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listEquipmentItems() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM equipment_items ORDER BY created_at DESC")));
    }

    @PostMapping("/equipment/assignments")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignEquipment(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO equipment_assignments (item_id, assigned_to_type, assigned_to_id, quantity) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("itemId"))),
                String.valueOf(body.get("assignedToType")).toUpperCase(),
                UUID.fromString(String.valueOf(body.get("assignedToId"))),
                ((Number) body.getOrDefault("quantity", 1)).intValue());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PatchMapping("/equipment/assignments/{id}/return")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> returnEquipment(@PathVariable UUID id) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE equipment_assignments SET returned_at = now() WHERE id = ? RETURNING *", id);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PostMapping("/equipment/maintenance")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> logEquipmentMaintenance(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO equipment_maintenance (item_id, scheduled_date, notes) VALUES (?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("itemId"))),
                Date.valueOf(String.valueOf(body.get("scheduledDate"))), body.get("notes"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/equipment/maintenance")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listEquipmentMaintenance() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM equipment_maintenance ORDER BY scheduled_date DESC")));
    }

    // ── Travel & Logistics (/api/v1/travel) ─────────────────────────────────

    @PostMapping("/travel/plans")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTravelPlan(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO travel_plans (team_id, destination, departure_at) VALUES (?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("teamId"))),
                String.valueOf(body.get("destination")),
                Timestamp.from(Instant.parse(String.valueOf(body.get("departureAt")))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/travel/plans")
    @PreAuthorize("hasAuthority('TEAM_READ') or hasAuthority('CLUB_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTravelPlans() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM travel_plans ORDER BY departure_at DESC")));
    }

    @PostMapping("/travel/plans/{planId}/accommodation")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookAccommodation(
            @PathVariable UUID planId, @RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO accommodation_bookings (travel_plan_id, hotel_name, check_in, check_out, cost_amount) VALUES (?, ?, ?, ?, ?) RETURNING *",
                planId, String.valueOf(body.get("hotelName")),
                Date.valueOf(String.valueOf(body.get("checkIn"))), Date.valueOf(String.valueOf(body.get("checkOut"))),
                new BigDecimal(String.valueOf(body.getOrDefault("costAmount", "0"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PostMapping("/travel/plans/{planId}/transport")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookTransport(
            @PathVariable UUID planId, @RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO transport_bookings (travel_plan_id, mode, provider, departure_at, cost_amount) VALUES (?, ?, ?, ?, ?) RETURNING *",
                planId, String.valueOf(body.get("mode")), body.get("provider"),
                Timestamp.from(Instant.parse(String.valueOf(body.get("departureAt")))),
                new BigDecimal(String.valueOf(body.getOrDefault("costAmount", "0"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/travel/plans/{planId}/itinerary")
    @PreAuthorize("hasAuthority('TEAM_READ') or hasAuthority('CLUB_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getTravelItinerary(@PathVariable UUID planId) {
        Map<String, Object> plan = jdbcTemplate.queryForMap("SELECT * FROM travel_plans WHERE id = ?", planId);
        List<Map<String, Object>> hotels = jdbcTemplate.queryForList("SELECT * FROM accommodation_bookings WHERE travel_plan_id = ?", planId);
        List<Map<String, Object>> transport = jdbcTemplate.queryForList("SELECT * FROM transport_bookings WHERE travel_plan_id = ?", planId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("plan", plan, "accommodation", hotels, "transport", transport)));
    }

    // ── Volunteers (/api/v1/volunteers) ─────────────────────────────────────

    @PostMapping("/volunteers")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerVolunteer(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO volunteers (organization_id, user_id, skills) VALUES (?, ?, ?) RETURNING *",
                orgId, UUID.fromString(String.valueOf(body.get("userId"))), body.get("skills"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/volunteers")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVolunteers() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM volunteers ORDER BY created_at DESC")));
    }

    @PostMapping("/volunteers/shifts")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVolunteerShift(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO volunteer_shifts (match_id, role_name, starts_at, ends_at) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("matchId"))),
                String.valueOf(body.get("roleName")),
                Timestamp.from(Instant.parse(String.valueOf(body.get("startsAt")))),
                Timestamp.from(Instant.parse(String.valueOf(body.get("endsAt")))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PostMapping("/volunteers/shifts/{shiftId}/assign")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignVolunteerToShift(
            @PathVariable UUID shiftId, @RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO volunteer_assignments (shift_id, volunteer_id) VALUES (?, ?) RETURNING *",
                shiftId, UUID.fromString(String.valueOf(body.get("volunteerId"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PatchMapping("/volunteers/shifts/{shiftId}/check-in")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('MATCH_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> volunteerCheckIn(
            @PathVariable UUID shiftId, @RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE volunteer_assignments SET attendance_status = ? WHERE shift_id = ? AND volunteer_id = ? RETURNING *",
                String.valueOf(body.getOrDefault("attendanceStatus", "CHECKED_IN")).toUpperCase(),
                shiftId, UUID.fromString(String.valueOf(body.get("volunteerId"))));
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    // ── Referee Performance (/api/v1/referees) ──────────────────────────────

    @PostMapping("/referees/{refereeId}/evaluations")
    @PreAuthorize("hasAuthority('MATCH_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitRefereeEvaluation(
            Authentication auth, @PathVariable UUID refereeId, @RequestBody Map<String, Object> body) {
        UUID assessorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO referee_evaluations (match_id, referee_user_id, assessor_user_id, overall_score, feedback) VALUES (?, ?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("matchId"))), refereeId, assessorId,
                new BigDecimal(String.valueOf(body.get("overallScore"))), body.get("feedback"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/referees/{refereeId}/evaluations")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listRefereeEvaluations(@PathVariable UUID refereeId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM referee_evaluations WHERE referee_user_id = ? ORDER BY created_at DESC", refereeId)));
    }

    @GetMapping("/referees/{refereeId}/stats")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRefereeStats(@PathVariable UUID refereeId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS total_evaluations, COALESCE(AVG(overall_score), 0) AS avg_score FROM referee_evaluations WHERE referee_user_id = ?",
                refereeId)));
    }

    @GetMapping("/referees/leaderboard")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getRefereeLeaderboard() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT referee_user_id, COUNT(*) AS matches_evaluated, AVG(overall_score) AS avg_score FROM referee_evaluations GROUP BY referee_user_id ORDER BY avg_score DESC")));
    }

    // ── Fantasy Sports (/api/v1/fantasy) ────────────────────────────────────

    @PostMapping("/fantasy/leagues")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFantasyLeague(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID ownerId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fantasy_leagues (competition_id, owner_user_id, name, visibility) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("competitionId"))), ownerId,
                String.valueOf(body.get("name")), String.valueOf(body.getOrDefault("visibility", "PUBLIC")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PostMapping("/fantasy/leagues/{leagueId}/teams")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> joinFantasyLeague(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fantasy_teams (fantasy_league_id, user_id, name) VALUES (?, ?, ?) RETURNING *",
                leagueId, userId, String.valueOf(body.get("name")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/fantasy/leagues/{leagueId}/leaderboard")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFantasyLeaderboard(@PathVariable UUID leagueId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM fantasy_leaderboards WHERE fantasy_league_id = ? ORDER BY rank_position ASC", leagueId)));
    }
}
