package com.leaguenex.integrity.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.integrity.application.MatchIntegrityService;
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
@RequestMapping("/api/v1/match-integrity")
@Tag(name = "Match Integrity & VAR", description = "Match incident reporting, independent review workflow, evidence, appeals, and result reconciliation")
public class MatchIntegrityController {

    private final MatchIntegrityService service;

    public MatchIntegrityController(MatchIntegrityService service) {
        this.service = service;
    }

    @PostMapping("/incidents")
    @PreAuthorize("hasAuthority('MATCH_WRITE') or hasAuthority('CLUB_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportIncident(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.reportIncident(auth, body)));
    }

    @GetMapping("/incidents/{id}")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getIncident(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getIncident(id)));
    }

    @GetMapping("/incidents")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<PageResponse<Map<String, Object>>>> listIncidents(
            @RequestParam(required = false) UUID matchId,
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.of(service.listIncidents(matchId, competitionId), page, size)));
    }

    @PostMapping("/reviews")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('MATCH_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> openReview(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.openReview(auth, body)));
    }

    @GetMapping("/reviews/{id}")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getReview(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getReview(id)));
    }

    @GetMapping("/reviews")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<PageResponse<Map<String, Object>>>> listReviews(
            @RequestParam(required = false) UUID matchId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.of(service.listReviews(matchId, status), page, size)));
    }

    @PostMapping("/reviews/{id}/assignments")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignReviewer(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.assignReviewer(auth, id, UUID.fromString(body.get("reviewerUserId")), body.get("role"))));
    }

    @PostMapping("/reviews/{id}/evidence")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('MATCH_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitEvidence(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitEvidence(auth, id, body)));
    }

    @PostMapping("/reviews/{id}/opinions")
    @PreAuthorize("hasAuthority('MATCH_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitOpinion(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitOpinion(auth, id, body)));
    }

    @PostMapping("/reviews/{id}/decision")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordDecision(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.recordDecision(auth, id, body)));
    }

    @GetMapping("/reviews/{id}/history")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getHistory(id)));
    }

    @PostMapping("/appeals")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('ATHLETE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAppeal(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createAppeal(auth, body)));
    }

    @GetMapping("/appeals/{id}")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAppeal(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getAppeal(id)));
    }

    @PostMapping("/reviews/{id}/reconcile-result")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reconcileResult(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.reconcileMatchResult(auth, id, body)));
    }
}
