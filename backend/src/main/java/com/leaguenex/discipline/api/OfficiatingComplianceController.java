package com.leaguenex.discipline.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.discipline.application.OfficiatingComplianceService;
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
@RequestMapping("/api/v1/leagues/{leagueId}/officiating-compliance")
@Tag(name = "Advanced Officiating & Compliance", description = "Referee recommendations, conflict-of-interest, and appeal deadline rules")
public class OfficiatingComplianceController {

    private final OfficiatingComplianceService service;

    public OfficiatingComplianceController(OfficiatingComplianceService service) {
        this.service = service;
    }

    @GetMapping("/matches/{matchId}/recommendations")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> recommendReferees(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID matchId) {
        return ApiResponse.ok(service.recommendRefereesForMatch(auth, leagueId, matchId));
    }

    @PostMapping("/conflicts")
    public ResponseEntity<ApiResponse<Map<String, Object>>> declareConflict(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.declareConflict(auth, leagueId, body)));
    }

    @GetMapping("/conflicts")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listConflicts(
            Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.listConflicts(auth, leagueId));
    }

    @PatchMapping("/conflicts/{conflictId}/review")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> reviewConflict(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID conflictId,
            @RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.reviewConflict(auth, leagueId, conflictId, body.get("status"), body.get("remarks")));
    }

    @PutMapping("/competitions/{competitionId}/appeal-rule")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> setAppealRule(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID competitionId,
            @RequestParam(defaultValue = "7") int appealWindowDays,
            @RequestParam(defaultValue = "24") int reminderHoursBefore) {
        return ApiResponse.ok(service.setAppealDeadlineRule(auth, leagueId, competitionId, appealWindowDays, reminderHoursBefore));
    }
}
