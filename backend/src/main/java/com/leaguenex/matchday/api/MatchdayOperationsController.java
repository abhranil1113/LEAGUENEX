package com.leaguenex.matchday.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.matchday.application.MatchdayOperationsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/leagues/{leagueId}/matchday-ops")
@Tag(name = "Stadium & Matchday Operations", description = "Security personnel, suspension, allocation, readiness, and incidents")
public class MatchdayOperationsController {

    private final MatchdayOperationsService service;

    public MatchdayOperationsController(MatchdayOperationsService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> getDashboard(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.getDashboardSummary(auth, leagueId));
    }

    @PostMapping("/security-personnel")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPersonnel(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.createSecurityPersonnel(auth, leagueId, body)));
    }

    @GetMapping("/security-personnel")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listPersonnel(
            Authentication auth, @PathVariable UUID leagueId, @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.listSecurityPersonnel(auth, leagueId, status));
    }

    @PatchMapping("/security-personnel/{personnelId}/suspend")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> suspendPersonnel(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID personnelId,
            @RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.suspendSecurityPersonnel(
                auth, leagueId, personnelId, body.get("reason"), body.get("remarks")));
    }

    @PatchMapping("/security-personnel/{personnelId}/reinstate")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> reinstatePersonnel(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID personnelId,
            @RequestBody(required = false) Map<String, String> body) {
        return ApiResponse.ok(service.reinstateSecurityPersonnel(
                auth, leagueId, personnelId, body != null ? body.get("remarks") : null));
    }

    @PostMapping("/security-assignments")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignPersonnel(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.assignSecurityPersonnel(auth, leagueId, body)));
    }

    @GetMapping("/security-personnel/{personnelId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> getPersonnel(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID personnelId) {
        return ApiResponse.ok(service.getSecurityPersonnel(auth, leagueId, personnelId));
    }

    @PatchMapping("/security-personnel/{personnelId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> updatePersonnel(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID personnelId,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(service.updateSecurityPersonnel(auth, leagueId, personnelId, body));
    }

    @GetMapping("/security-personnel/{personnelId}/suspension-history")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> getSuspensionHistory(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID personnelId) {
        return ApiResponse.ok(service.getSuspensionHistory(auth, leagueId, personnelId));
    }

    @GetMapping("/security-personnel/{personnelId}/assignments")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> getAssignmentHistory(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID personnelId) {
        return ApiResponse.ok(service.getAssignmentHistory(auth, leagueId, personnelId));
    }

    @PostMapping("/readiness")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upsertReadiness(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.upsertReadinessItem(auth, leagueId, body)));
    }

    @GetMapping("/readiness")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listReadiness(
            Authentication auth, @PathVariable UUID leagueId, @RequestParam UUID matchId) {
        return ApiResponse.ok(service.listReadinessItems(auth, leagueId, matchId));
    }

    @PostMapping("/incidents")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportIncident(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.reportIncident(auth, leagueId, body)));
    }

    @GetMapping("/incidents")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listIncidents(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.listIncidents(auth, leagueId));
    }

    @PostMapping("/staff-allocations")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> allocateStaff(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.allocateStaff(auth, leagueId, body)));
    }

    @GetMapping("/staff-allocations")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listStaffAllocations(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.listStaffAllocations(auth, leagueId));
    }

    @PostMapping("/facility-inspections")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordFacilityInspection(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.recordFacilityInspection(auth, leagueId, body)));
    }

    @GetMapping("/facility-inspections")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listFacilityInspections(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.listFacilityInspections(auth, leagueId));
    }
}
