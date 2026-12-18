package com.leaguenex.policy.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.policy.application.PolicyEngineService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/policy-engine")
@Tag(name = "Dynamic Policy Engine", description = "Versioned competition rules, tie-breaker sequences, validation, rollback, and standings explainability")
public class PolicyEngineController {

    private final PolicyEngineService service;

    public PolicyEngineController(PolicyEngineService service) {
        this.service = service;
    }

    @PostMapping("/policies")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPolicy(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createPolicy(auth, body)));
    }

    @GetMapping("/policies/{id}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPolicy(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPolicy(id)));
    }

    @GetMapping("/policies")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPolicies(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) UUID sportId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPolicies(competitionId, sportId)));
    }

    @PostMapping("/policies/{id}/rules")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addRule(
            @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.addRule(id, body)));
    }

    @PutMapping("/policies/{id}/rules/{ruleId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRule(
            @PathVariable UUID id, @PathVariable UUID ruleId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateRule(id, ruleId, body)));
    }

    @PostMapping("/policies/{id}/validate")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validatePolicy(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.validatePolicy(id)));
    }

    @PostMapping("/policies/{id}/versions")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVersion(
            Authentication auth, @PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createVersionSnapshot(auth, id)));
    }

    @GetMapping("/policies/{id}/versions")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVersions(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.listVersions(id)));
    }

    @PostMapping("/policies/{id}/rollback")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rollback(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        int version = ((Number) body.get("versionNumber")).intValue();
        return ResponseEntity.ok(ApiResponse.ok(service.rollbackPolicy(auth, id, version)));
    }

    @PostMapping("/policies/{id}/preview-impact")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> previewImpact(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.previewImpact(id)));
    }

    @GetMapping("/competitions/{id}/explain-standings")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> explainStandings(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.explainStandings(id)));
    }
}
