package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.platform.application.BatchTwoThreePlatformService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Operations Expansion", description = "Academy, Training & Fitness, Equipment, Travel, Volunteers, Referee Evaluations, and Fantasy Leagues")
public class OperationsExpansionController {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final BatchTwoThreePlatformService batchService;

    public OperationsExpansionController(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            BatchTwoThreePlatformService batchService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.batchService = batchService;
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

    @PutMapping("/academy/programs/{programId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateAcademyProgram(
            @PathVariable UUID programId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.updateAcademyProgram(programId, body)));
    }

    @PatchMapping("/academy/programs/{programId}/archive")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> archiveAcademyProgram(@PathVariable UUID programId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.archiveAcademyProgram(programId)));
    }

    @GetMapping("/academy/programs/{programId}/coaches")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAcademyCoaches(@PathVariable UUID programId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.listAcademyCoaches(programId)));
    }

    @DeleteMapping("/academy/programs/{programId}/coaches/{userId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Void>> removeAcademyCoach(
            @PathVariable UUID programId, @PathVariable UUID userId) {
        batchService.removeAcademyCoach(programId, userId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PatchMapping("/academy/enrollments/{enrollmentId}/status")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> transitionEnrollmentStatus(
            @PathVariable UUID enrollmentId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(
                batchService.transitionEnrollmentStatus(enrollmentId, body.get("status"))));
    }

    @PostMapping("/academy/enrollments/{enrollmentId}/evaluations")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createEnrollmentEvaluation(
            Authentication auth, @PathVariable UUID enrollmentId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchService.createEnrollmentEvaluation(auth, enrollmentId, body)));
    }

    @GetMapping("/academy/enrollments/{enrollmentId}/evaluations")
    @PreAuthorize("hasAuthority('ATHLETE_READ') or hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listEnrollmentEvaluations(
            @PathVariable UUID enrollmentId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.listEnrollmentEvaluations(enrollmentId)));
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

    @PutMapping("/training/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateTrainingSession(
            @PathVariable UUID sessionId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.updateTrainingSession(sessionId, body)));
    }

    @PatchMapping("/training/sessions/{sessionId}/cancel")
    @PreAuthorize("hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelTrainingSession(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.cancelTrainingSession(sessionId)));
    }

    @PostMapping("/training/athletes/{athleteId}/workload")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('ATHLETE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordWorkload(
            Authentication auth, @PathVariable UUID athleteId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchService.recordWorkload(auth, athleteId, body)));
    }

    @GetMapping("/training/athletes/{athleteId}/workload")
    @PreAuthorize("hasAuthority('TEAM_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAthleteWorkloads(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getAthleteWorkloads(athleteId)));
    }

    @GetMapping("/training/athletes/{athleteId}/readiness")
    @PreAuthorize("hasAuthority('TEAM_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAthleteReadiness(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.calculateAthleteReadiness(athleteId)));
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

    @GetMapping("/equipment/items/low-stock")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listLowStockEquipment(
            @RequestParam(defaultValue = "5") int threshold) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.listLowStockEquipment(threshold)));
    }

    @PostMapping("/equipment/assignments")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignEquipment(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(batchService.assignEquipmentWithStock(body)));
    }

    @PatchMapping("/equipment/assignments/{id}/return")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> returnEquipment(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.returnEquipmentWithStock(id)));
    }

    @PatchMapping("/equipment/maintenance/{maintenanceId}/complete")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeMaintenance(@PathVariable UUID maintenanceId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.completeMaintenance(maintenanceId)));
    }

    @PatchMapping("/equipment/items/{itemId}/retire")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> retireEquipmentItem(@PathVariable UUID itemId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.retireEquipmentItem(itemId)));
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

    @GetMapping("/travel/plans/{planId}/cost")
    @PreAuthorize("hasAuthority('TEAM_READ') or hasAuthority('CLUB_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getTravelCost(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getTravelCost(planId)));
    }

    @PutMapping("/travel/plans/{planId}")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateTravelPlan(
            @PathVariable UUID planId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.updateTravelPlan(planId, body)));
    }

    @PatchMapping("/travel/plans/{planId}/status")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateTravelPlanStatus(
            @PathVariable UUID planId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.updateTravelPlanStatus(planId, body.get("status"))));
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
        String status = String.valueOf(body.getOrDefault("attendanceStatus", "CHECKED_IN")).toUpperCase();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE volunteer_assignments SET attendance_status = ?, checked_in_at = CASE WHEN ? = 'CHECKED_IN' THEN COALESCE(checked_in_at, now()) ELSE checked_in_at END WHERE shift_id = ? AND volunteer_id = ? RETURNING *",
                status, status, shiftId, UUID.fromString(String.valueOf(body.get("volunteerId"))));
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PatchMapping("/volunteers/shifts/{shiftId}/check-out")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> volunteerCheckOut(
            @PathVariable UUID shiftId, @RequestBody Map<String, Object> body) {
        UUID volunteerId = UUID.fromString(String.valueOf(body.get("volunteerId")));
        BigDecimal explicitHours = body.get("hoursWorked") != null
                ? new BigDecimal(String.valueOf(body.get("hoursWorked"))) : null;
        return ResponseEntity.ok(ApiResponse.ok(batchService.checkOutVolunteerShift(shiftId, volunteerId, explicitHours)));
    }

    @DeleteMapping("/volunteers/shifts/{shiftId}/assign/{volunteerId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> removeVolunteerShiftAssignment(
            @PathVariable UUID shiftId, @PathVariable UUID volunteerId) {
        batchService.removeVolunteerShiftAssignment(shiftId, volunteerId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/volunteers/{volunteerId}/hours")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getVolunteerHours(@PathVariable UUID volunteerId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getVolunteerHours(volunteerId)));
    }

    @PatchMapping("/volunteers/{volunteerId}/status")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateVolunteerStatus(
            @PathVariable UUID volunteerId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.updateVolunteerStatus(volunteerId, body.get("status"))));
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

    @GetMapping("/referees/{refereeId}/trend")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getRefereeTrend(@PathVariable UUID refereeId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getRefereeTrend(refereeId)));
    }

    @PutMapping("/referees/evaluations/{evaluationId}")
    @PreAuthorize("hasAuthority('MATCH_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRefereeEvaluation(
            @PathVariable UUID evaluationId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.updateRefereeEvaluation(evaluationId, body)));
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

    @GetMapping("/fantasy/teams/{teamId}/squad")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFantasySquad(@PathVariable UUID teamId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getFantasySquad(teamId)));
    }

    @PostMapping("/fantasy/teams/{teamId}/players")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addFantasyPlayer(
            Authentication auth, @PathVariable UUID teamId, @RequestBody Map<String, Object> body) {
        UUID athleteId = UUID.fromString(String.valueOf(body.get("athleteId")));
        BigDecimal price = body.get("purchasePrice") != null
                ? new BigDecimal(String.valueOf(body.get("purchasePrice"))) : BigDecimal.TEN;
        boolean captain = Boolean.TRUE.equals(body.get("isCaptain"));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchService.addFantasyPlayer(auth, teamId, athleteId, price, captain)));
    }

    @DeleteMapping("/fantasy/teams/{teamId}/players/{athleteId}")
    public ResponseEntity<ApiResponse<Void>> removeFantasyPlayer(
            Authentication auth, @PathVariable UUID teamId, @PathVariable UUID athleteId) {
        batchService.removeFantasyPlayer(auth, teamId, athleteId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PatchMapping("/fantasy/teams/{teamId}/captain/{athleteId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setFantasyCaptain(
            Authentication auth, @PathVariable UUID teamId, @PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.setFantasyCaptain(auth, teamId, athleteId)));
    }

    @PostMapping("/fantasy/leagues/{leagueId}/score-match/{matchId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> scoreFantasyMatch(
            @PathVariable UUID leagueId, @PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.scoreFantasyLeagueMatch(leagueId, matchId)));
    }
}
