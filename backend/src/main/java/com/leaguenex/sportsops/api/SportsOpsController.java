package com.leaguenex.sportsops.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.sportsops.application.SportsOpsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Sports Operations (Modules 1-4)", description = "Tactical planner, referee availability/assignments, sports academy, and medical rehab")
public class SportsOpsController {

    private final SportsOpsService service;

    public SportsOpsController(SportsOpsService service) {
        this.service = service;
    }

    @GetMapping("/tactics/templates")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTemplates() {
        return ResponseEntity.ok(ApiResponse.ok(service.listFormationTemplates()));
    }

    @PostMapping("/tactics/templates")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTemplate(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createFormationTemplate(body.get("name"), body.get("formation"), body.get("layoutJson"))));
    }

    @GetMapping("/tactics/strategies")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listStrategies() {
        return ResponseEntity.ok(ApiResponse.ok(service.listStrategies()));
    }

    @PostMapping("/tactics/strategies")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createStrategy(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createStrategy(
                body.get("teamId") != null ? UUID.fromString(body.get("teamId")) : null,
                body.get("matchId") != null ? UUID.fromString(body.get("matchId")) : null,
                body.get("templateId") != null ? UUID.fromString(body.get("templateId")) : null,
                body.get("title"), body.get("instructions"), body.get("positionsJson"))));
    }

    @PostMapping("/referees/availability")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','REFEREE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addAvailability(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.addRefereeAvailability(
                LocalDate.parse(String.valueOf(body.get("slotDate"))),
                LocalTime.parse(String.valueOf(body.get("startTime"))),
                LocalTime.parse(String.valueOf(body.get("endTime"))),
                Boolean.parseBoolean(String.valueOf(body.getOrDefault("isAvailable", true))),
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null)));
    }

    @GetMapping("/referees/availability/me")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','REFEREE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myAvailability() {
        return ResponseEntity.ok(ApiResponse.ok(service.listMyAvailability()));
    }

    @PostMapping("/referees/assignments")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignReferee(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.assignReferee(
                UUID.fromString(String.valueOf(body.get("fixtureId"))),
                UUID.fromString(String.valueOf(body.get("refereeId"))),
                body.get("roleType") != null ? String.valueOf(body.get("roleType")) : "MAIN_REFEREE",
                body.get("feeAmount") != null ? new BigDecimal(String.valueOf(body.get("feeAmount"))) : BigDecimal.ZERO)));
    }

    @PatchMapping("/referees/assignments/{assignmentId}/respond")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','REFEREE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> respondAssignment(
            @PathVariable UUID assignmentId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.respondToAssignment(assignmentId, body.get("status"))));
    }

    @PostMapping("/academy/academies")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAcademy(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createAcademy(
                body.get("clubId") != null ? UUID.fromString(body.get("clubId")) : null,
                body.get("name"), body.get("city"))));
    }

    @GetMapping("/academy/academies")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAcademies() {
        return ResponseEntity.ok(ApiResponse.ok(service.listAcademies()));
    }

    @PostMapping("/academy/development-plans")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createDevPlan(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createDevelopmentPlan(
                UUID.fromString(body.get("academyId")),
                UUID.fromString(body.get("athleteId")),
                body.get("goalTitle"))));
    }

    @PostMapping("/medical/rehab-plans")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createRehab(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createRehabPlan(
                UUID.fromString(body.get("athleteId")), body.get("diagnosis"), body.get("severity"))));
    }

    @PatchMapping("/medical/rehab-plans/{planId}/clearance")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveClearance(
            @PathVariable UUID planId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.approveReturnToPlay(planId, body.get("clearanceStatus"))));
    }

    @GetMapping("/medical/athletes/{athleteId}/clearances")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH','ATHLETE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listClearances(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listAthleteClearances(athleteId)));
    }

    @PutMapping("/tactics/strategies/{strategyId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateStrategy(
            @PathVariable UUID strategyId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateStrategy(
                strategyId, body.get("title"), body.get("instructions"), body.get("positionsJson"), body.get("setPiecesJson"))));
    }

    @DeleteMapping("/tactics/strategies/{strategyId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteStrategy(@PathVariable UUID strategyId) {
        service.deleteStrategy(strategyId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("deleted", true)));
    }

    @PostMapping("/tactics/strategies/{strategyId}/share")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> shareStrategy(
            @PathVariable UUID strategyId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.shareStrategy(strategyId, UUID.fromString(body.get("targetUserId")))));
    }

    @GetMapping("/tactics/strategies/shared-with-me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> sharedWithMe() {
        return ResponseEntity.ok(ApiResponse.ok(service.listStrategiesSharedWithMe()));
    }

    @DeleteMapping("/referees/availability/{slotId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','REFEREE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteAvailability(@PathVariable UUID slotId) {
        service.deleteRefereeAvailability(slotId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("deleted", true)));
    }

    @PostMapping("/referees/assignments/{assignmentId}/rate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rateAssignment(
            @PathVariable UUID assignmentId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.rateRefereeAssignment(
                assignmentId, Integer.parseInt(String.valueOf(body.get("rating"))),
                body.get("comments") != null ? String.valueOf(body.get("comments")) : null)));
    }

    @GetMapping("/referees/payments/me")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','REFEREE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myRefereePayments() {
        return ResponseEntity.ok(ApiResponse.ok(service.listMyRefereePayments()));
    }

    @PostMapping("/academy/age-groups")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAgeGroup(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createAgeGroup(
                UUID.fromString(String.valueOf(body.get("academyId"))),
                String.valueOf(body.get("name")),
                Integer.parseInt(String.valueOf(body.get("minAge"))),
                Integer.parseInt(String.valueOf(body.get("maxAge"))))));
    }

    @PatchMapping("/academy/development-plans/{planId}/progress")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN','COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateDevProgress(
            @PathVariable UUID planId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateDevelopmentProgress(
                planId, Integer.parseInt(String.valueOf(body.get("progressPct"))),
                body.get("status") != null ? String.valueOf(body.get("status")) : null)));
    }

    @PatchMapping("/medical/rehab-plans/{planId}/progress")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRehabProgress(
            @PathVariable UUID planId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateRehabProgress(
                planId, Integer.parseInt(String.valueOf(body.get("recoveryProgressPct"))))));
    }
}
