package com.leaguenex.optimization.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.optimization.application.FixtureOptimizationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/scheduling/optimization")
@Tag(name = "Fixture Optimization", description = "CSP / Simulated Annealing tournament schedule optimizer")
public class FixtureOptimizationController {

    private final FixtureOptimizationService service;

    public FixtureOptimizationController(FixtureOptimizationService service) {
        this.service = service;
    }

    @PostMapping("/jobs")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createJob(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createOptimizationJob(auth, body)));
    }

    @GetMapping("/jobs")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listJobs(
            Authentication auth,
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.ok(service.listJobs(auth, competitionId, status)));
    }

    @GetMapping("/jobs/{jobId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getJob(Authentication auth, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getJob(auth, jobId)));
    }

    @GetMapping("/jobs/{jobId}/results")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getJobResults(
            Authentication auth,
            @PathVariable UUID jobId,
            @RequestParam(defaultValue = "1") int alternativeIndex) {
        return ResponseEntity.ok(ApiResponse.ok(service.getJobResults(auth, jobId, alternativeIndex)));
    }

    @GetMapping("/jobs/{jobId}/score")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getJobScore(
            Authentication auth, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getJobScores(auth, jobId)));
    }

    @PostMapping("/jobs/{jobId}/approve")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveJob(
            Authentication auth,
            @PathVariable UUID jobId,
            @RequestBody(required = false) Map<String, Object> body) {
        Integer alt = body != null && body.get("alternativeIndex") != null
                ? ((Number) body.get("alternativeIndex")).intValue() : 1;
        return ResponseEntity.ok(ApiResponse.ok(service.approveJob(auth, jobId, alt)));
    }

    @PostMapping("/jobs/{jobId}/reject")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectJob(
            Authentication auth,
            @PathVariable UUID jobId,
            @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.rejectJob(auth, jobId, body != null ? body.get("reason") : null)));
    }

    @DeleteMapping("/jobs/{jobId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Void>> deleteJob(Authentication auth, @PathVariable UUID jobId) {
        service.cancelOrDeleteJob(auth, jobId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/simulate")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> simulate(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.simulateAdHoc(auth, body)));
    }

    @GetMapping("/conflicts")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listConflicts(
            Authentication auth, @RequestParam(required = false) UUID competitionId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listConflicts(auth, competitionId)));
    }

    @GetMapping("/alternatives/{jobId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAlternatives(
            Authentication auth, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listAlternatives(auth, jobId)));
    }
}
