package com.leaguenex.health.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.health.application.AthleteHealthService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/health/athletes")
@Tag(name = "Athlete Health & Injury Prevention", description = "Fitness assessments, training load monitoring, injuries, and risk indicators")
public class AthleteHealthController {

    private final AthleteHealthService service;

    public AthleteHealthController(AthleteHealthService service) {
        this.service = service;
    }

    @PostMapping("/{athleteId}/assessments")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordAssessment(
            @PathVariable UUID athleteId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.recordAssessment(
                athleteId,
                body.get("fitnessStatus") != null ? String.valueOf(body.get("fitnessStatus")) : null,
                body.get("availabilityStatus") != null ? String.valueOf(body.get("availabilityStatus")) : null,
                body.get("vo2Max") != null ? new BigDecimal(String.valueOf(body.get("vo2Max"))) : null,
                body.get("restingHr") != null ? Integer.valueOf(String.valueOf(body.get("restingHr"))) : null,
                body.get("bodyFatPct") != null ? new BigDecimal(String.valueOf(body.get("bodyFatPct"))) : null,
                body.get("physioReport") != null ? String.valueOf(body.get("physioReport")) : null,
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null
        )));
    }

    @PostMapping("/{athleteId}/training-loads")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> logTrainingLoad(
            @PathVariable UUID athleteId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.logTrainingLoad(
                athleteId,
                body.get("sessionDate") != null ? LocalDate.parse(String.valueOf(body.get("sessionDate"))) : LocalDate.now(),
                Integer.parseInt(String.valueOf(body.get("durationMinutes"))),
                Integer.parseInt(String.valueOf(body.get("intensityRpe"))),
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null
        )));
    }

    @PostMapping("/{athleteId}/injuries")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordInjury(
            @PathVariable UUID athleteId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.recordInjury(
                athleteId,
                String.valueOf(body.get("category")),
                String.valueOf(body.getOrDefault("severity", "MODERATE")),
                body.get("injuryDate") != null ? LocalDate.parse(String.valueOf(body.get("injuryDate"))) : LocalDate.now(),
                body.get("expectedRecoveryDate") != null ? LocalDate.parse(String.valueOf(body.get("expectedRecoveryDate"))) : null,
                body.get("physioRecommendation") != null ? String.valueOf(body.get("physioRecommendation")) : null
        )));
    }

    @GetMapping("/{athleteId}/dashboard")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH','ATHLETE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getAthleteHealthDashboard(athleteId)));
    }
}
