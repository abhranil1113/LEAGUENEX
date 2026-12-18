package com.leaguenex.training.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.training.application.TrainingAttendanceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/training-ops")
@Tag(name = "Training, Holidays & Attendance", description = "Club holidays, training sessions, athlete/coach attendance, 80% threshold, and monthly reports")
public class TrainingAttendanceController {

    private final TrainingAttendanceService service;

    public TrainingAttendanceController(TrainingAttendanceService service) {
        this.service = service;
    }

    @PostMapping("/clubs/{clubId}/holidays")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addHoliday(
            @PathVariable UUID clubId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.addClubHoliday(
                clubId,
                LocalDate.parse(String.valueOf(body.get("holidayDate"))),
                String.valueOf(body.get("title")),
                body.get("reason") != null ? String.valueOf(body.get("reason")) : null,
                Boolean.parseBoolean(String.valueOf(body.getOrDefault("isRecurring", false)))
        )));
    }

    @GetMapping("/clubs/{clubId}/holidays")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH','ATHLETE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listHolidays(@PathVariable UUID clubId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listClubHolidays(clubId)));
    }

    @DeleteMapping("/clubs/{clubId}/holidays/{holidayId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteHoliday(
            @PathVariable UUID clubId,
            @PathVariable UUID holidayId) {
        service.deleteClubHoliday(clubId, holidayId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("deleted", true)));
    }

    @PostMapping("/clubs/{clubId}/sessions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSession(
            @PathVariable UUID clubId,
            @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<String> rawIds = (List<String>) body.get("athleteIds");
        List<UUID> athleteIds = rawIds == null ? List.of() : rawIds.stream().map(UUID::fromString).toList();
        return ResponseEntity.ok(ApiResponse.ok(service.createTrainingSession(
                clubId,
                body.get("teamId") != null ? UUID.fromString(String.valueOf(body.get("teamId"))) : null,
                LocalDate.parse(String.valueOf(body.get("sessionDate"))),
                LocalTime.parse(String.valueOf(body.get("startTime"))),
                LocalTime.parse(String.valueOf(body.get("endTime"))),
                String.valueOf(body.get("trainingType")),
                body.get("description") != null ? String.valueOf(body.get("description")) : null,
                body.get("location") != null ? String.valueOf(body.get("location")) : null,
                athleteIds
        )));
    }

    @PatchMapping("/sessions/{sessionId}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelSession(
            @PathVariable UUID sessionId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancelTrainingSession(sessionId, body.get("reason"))));
    }

    @GetMapping("/clubs/{clubId}/sessions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH','ATHLETE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSessions(@PathVariable UUID clubId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listClubTrainingSessions(clubId)));
    }

    @PostMapping("/sessions/{sessionId}/attendance")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markAthleteAttendance(
            @PathVariable UUID sessionId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.markAthleteAttendance(
                sessionId,
                UUID.fromString(body.get("athleteId")),
                body.get("status"),
                body.get("remarks")
        )));
    }

    @GetMapping("/athletes/{athleteId}/attendance-summary")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH','ATHLETE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> athleteSummary(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getAthleteAttendanceSummary(athleteId)));
    }

    @PostMapping("/clubs/{clubId}/coaches/{coachId}/attendance")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markCoachAttendance(
            @PathVariable UUID clubId,
            @PathVariable UUID coachId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.markCoachAttendance(
                clubId,
                coachId,
                body.get("attendanceDate") != null ? LocalDate.parse(body.get("attendanceDate")) : LocalDate.now(),
                body.get("status"),
                body.get("remarks")
        )));
    }

    @GetMapping("/clubs/{clubId}/coaches/{coachId}/attendance")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> coachAttendanceHistory(
            @PathVariable UUID clubId,
            @PathVariable UUID coachId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getCoachAttendanceHistory(clubId, coachId)));
    }

    @GetMapping("/clubs/{clubId}/monthly-reports")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH','ATHLETE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> monthlyReports(@PathVariable UUID clubId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listMonthlyReports(clubId)));
    }
}
