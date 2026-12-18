package com.leaguenex.performance.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.performance.application.PerformancePointsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/performance")
@Tag(name = "Athlete Performance Points", description = "Configurable sport scoring policies, verified match performance, immutable points ledger, and leaderboards")
public class PerformancePointsController {

    private final PerformancePointsService service;

    public PerformancePointsController(PerformancePointsService service) {
        this.service = service;
    }

    @PostMapping("/policies")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPolicy(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createPolicy(auth, body)));
    }

    @GetMapping("/policies")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPolicies(
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) UUID competitionId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPolicies(sportId, competitionId)));
    }

    @GetMapping("/policies/{policyId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPolicy(@PathVariable UUID policyId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPolicy(policyId)));
    }

    @PostMapping("/policies/{policyId}/rules")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addRule(
            @PathVariable UUID policyId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.addRule(policyId, body)));
    }

    @PostMapping("/policies/{policyId}/publish")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publishPolicy(
            Authentication auth, @PathVariable UUID policyId) {
        return ResponseEntity.ok(ApiResponse.ok(service.publishPolicy(auth, policyId)));
    }

    @GetMapping("/policies/{policyId}/versions")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVersions(@PathVariable UUID policyId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPolicyVersions(policyId)));
    }

    @GetMapping("/competitions/{competitionId}/active-policy")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getActivePolicy(@PathVariable UUID competitionId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getActivePolicyForCompetition(competitionId)));
    }

    @PostMapping("/matches/{matchId}/submissions")
    @PreAuthorize("hasAuthority('MATCH_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitPerformance(
            Authentication auth, @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitPerformance(auth, matchId, body)));
    }

    @GetMapping("/matches/{matchId}/submissions")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSubmissions(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listMatchSubmissions(matchId)));
    }

    @PostMapping("/submissions/{submissionId}/verify")
    @PreAuthorize("hasAuthority('RESULT_VERIFY') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifySubmission(
            Authentication auth, @PathVariable UUID submissionId) {
        return ResponseEntity.ok(ApiResponse.ok(service.verifySubmission(auth, submissionId)));
    }

    @PostMapping("/submissions/{submissionId}/reject")
    @PreAuthorize("hasAuthority('RESULT_VERIFY') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectSubmission(
            Authentication auth, @PathVariable UUID submissionId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.rejectSubmission(auth, submissionId, body.get("reason"))));
    }

    @PostMapping("/submissions/{submissionId}/reopen")
    @PreAuthorize("hasAuthority('RESULT_VERIFY') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reopenSubmission(
            Authentication auth, @PathVariable UUID submissionId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.reopenSubmission(auth, submissionId, body.get("reason"))));
    }

    @PostMapping("/ledger/manual-adjustment")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> manualAdjustment(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.manualAdjustment(auth, body)));
    }

    @GetMapping("/athletes/{athleteId}/summary")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAthleteSummary(
            Authentication auth, @PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getAthleteSummary(auth, athleteId)));
    }

    @GetMapping("/leaderboards/competitions/{competitionId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getCompetitionLeaderboard(@PathVariable UUID competitionId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getCompetitionLeaderboard(competitionId)));
    }

    @GetMapping("/leaderboards/top")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getTopAthletes(
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) UUID clubId,
            @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getTopAthletes(sportId, clubId, teamId)));
    }

    @PostMapping("/competitions/{competitionId}/recalculate")
    @PreAuthorize("hasAuthority('RESULT_VERIFY') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> recalculateCompetition(@PathVariable UUID competitionId) {
        service.recalculateCompetitionRankings(competitionId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
