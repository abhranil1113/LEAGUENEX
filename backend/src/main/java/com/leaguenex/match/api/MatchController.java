package com.leaguenex.match.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.match.application.MatchService;
import com.leaguenex.match.dto.MatchDtos.CreateMatchEventRequest;
import com.leaguenex.match.dto.MatchDtos.CreateMatchRequest;
import com.leaguenex.match.dto.MatchDtos.MatchDetailResponse;
import com.leaguenex.match.dto.MatchDtos.MatchOfficialRequest;
import com.leaguenex.match.dto.MatchDtos.MatchResponse;
import com.leaguenex.match.dto.MatchDtos.MatchResultRequest;
import com.leaguenex.match.dto.MatchDtos.OptionalReasonRequest;
import com.leaguenex.match.dto.MatchDtos.ReasonRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceAthleteStatsRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceLineupRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceTeamStatsRequest;
import com.leaguenex.match.dto.MatchDtos.UpdateLineupEntryRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/matches")
@Tag(name = "Matches", description = "Match lifecycle, officials, lineups, append-only event ledger, results, and statistics")
public class MatchController {

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List matches", description = "Paginated, scoped list of matches filtered by competition, fixture, status, time range, and team")
    public ApiResponse<PageResponse<MatchResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) UUID fixtureId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) UUID teamId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(matchService.list(auth, competitionId, fixtureId, status, from, to, teamId, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Create match", description = "Creates a match linked to an existing fixture (supports Idempotency-Key)")
    public ApiResponse<MatchResponse> create(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateMatchRequest req
    ) {
        return ApiResponse.ok("Match created", matchService.create(auth, req.fixtureId(), idempotencyKey));
    }

    @GetMapping("/{matchId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get match details", description = "Returns full match view including officials, lineups, events, and result")
    public ApiResponse<MatchDetailResponse> get(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.getDetail(auth, matchId));
    }

    @PatchMapping("/{matchId}/start")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Start match", description = "Transitions match and fixture to IN_PROGRESS")
    public ApiResponse<MatchResponse> start(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.start(auth, matchId));
    }

    @PatchMapping("/{matchId}/halftime")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Halftime", description = "Transitions IN_PROGRESS match to HALFTIME")
    public ApiResponse<MatchResponse> halftime(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.halftime(auth, matchId));
    }

    @PatchMapping("/{matchId}/resume")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Resume match", description = "Transitions HALFTIME or SUSPENDED match to IN_PROGRESS")
    public ApiResponse<MatchResponse> resume(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.resume(auth, matchId));
    }

    @PatchMapping("/{matchId}/suspend")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Suspend match", description = "Suspends an IN_PROGRESS or HALFTIME match")
    public ApiResponse<MatchResponse> suspend(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody ReasonRequest req
    ) {
        return ApiResponse.ok(matchService.suspend(auth, matchId, req.reason()));
    }

    @PatchMapping("/{matchId}/complete")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Complete match", description = "Completes match and updates fixture status to COMPLETED (supports Idempotency-Key)")
    public ApiResponse<MatchResponse> complete(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok(matchService.complete(auth, matchId, idempotencyKey));
    }

    @PatchMapping("/{matchId}/abandon")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Abandon match", description = "Marks match as ABANDONED")
    public ApiResponse<MatchResponse> abandon(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody ReasonRequest req
    ) {
        return ApiResponse.ok(matchService.abandon(auth, matchId, req.reason()));
    }

    @PatchMapping("/{matchId}/void")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Void match", description = "Marks match as VOID with audit trail")
    public ApiResponse<MatchResponse> voidMatch(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestBody(required = false) OptionalReasonRequest req
    ) {
        return ApiResponse.ok(matchService.voidMatch(auth, matchId, req != null ? req.reason() : null));
    }

    // ── Officials ────────────────────────────────────────────────
    @GetMapping("/{matchId}/officials")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List match officials", description = "Lists officials assigned to a match")
    public ApiResponse<List<Map<String, Object>>> listOfficials(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.listOfficials(auth, matchId));
    }

    @PostMapping("/{matchId}/officials")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Add match official", description = "Assigns an official to a match")
    public ApiResponse<Map<String, Object>> addOfficial(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody MatchOfficialRequest req
    ) {
        return ApiResponse.ok(matchService.addOfficial(auth, matchId, req));
    }

    @DeleteMapping("/{matchId}/officials/{officialId}")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Remove match official", description = "Removes an official from a match")
    public ApiResponse<Void> removeOfficial(
            Authentication auth,
            @PathVariable UUID matchId,
            @PathVariable UUID officialId
    ) {
        matchService.removeOfficial(auth, matchId, officialId);
        return ApiResponse.okMessage("Match official removed");
    }

    // ── 14.1 Lineups ─────────────────────────────────────────────
    @GetMapping("/{matchId}/lineups")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get match lineups", description = "Lists lineups for both teams in a match")
    public ApiResponse<List<Map<String, Object>>> listLineups(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.listLineups(auth, matchId));
    }

    @PutMapping("/{matchId}/lineups")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Replace team lineup", description = "Replaces lineup for a team after validating athlete registrations and suspensions")
    public ApiResponse<List<Map<String, Object>>> replaceLineup(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody ReplaceLineupRequest req
    ) {
        return ApiResponse.ok(matchService.replaceLineup(auth, matchId, req));
    }

    @PatchMapping("/{matchId}/lineups/{lineupId}")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Update lineup entry", description = "Updates jersey number, role, or captaincy on a lineup entry")
    public ApiResponse<Map<String, Object>> updateLineupEntry(
            Authentication auth,
            @PathVariable UUID matchId,
            @PathVariable UUID lineupId,
            @Valid @RequestBody UpdateLineupEntryRequest req
    ) {
        return ApiResponse.ok(matchService.updateLineupEntry(auth, matchId, lineupId, req));
    }

    // ── 14.2 Match Events ────────────────────────────────────────
    @GetMapping("/{matchId}/events")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List match events", description = "Returns ordered append-only match event ledger")
    public ApiResponse<List<Map<String, Object>>> listEvents(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) UUID athleteId
    ) {
        return ApiResponse.ok(matchService.listEvents(auth, matchId, eventType, teamId, athleteId, null));
    }

    @PostMapping("/{matchId}/events")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Record match event", description = "Appends a sport-specific event with server-assigned sequence_number (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> recordEvent(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateMatchEventRequest req
    ) {
        return ApiResponse.ok(matchService.recordEvent(auth, matchId, req, idempotencyKey));
    }

    @PostMapping("/{matchId}/events/{eventId}/reverse")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Reverse match event", description = "Marks an append-only event as reversed with reason without deleting")
    public ApiResponse<Map<String, Object>> reverseEvent(
            Authentication auth,
            @PathVariable UUID matchId,
            @PathVariable UUID eventId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ReasonRequest req
    ) {
        return ApiResponse.ok(matchService.reverseEvent(auth, matchId, eventId, req.reason(), idempotencyKey));
    }

    @GetMapping("/{matchId}/events/stream")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Poll match event stream", description = "REST poll fallback returning events after the given sequence number")
    public ApiResponse<List<Map<String, Object>>> streamEvents(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestParam(required = false) Integer afterSequence
    ) {
        return ApiResponse.ok(matchService.listEvents(auth, matchId, null, null, null, afterSequence));
    }

    // ── 14.3 Match Results ───────────────────────────────────────
    @GetMapping("/{matchId}/result")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get match result", description = "Retrieves the submitted or verified match result")
    public ApiResponse<Map<String, Object>> getResult(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.getResult(auth, matchId));
    }

    @PostMapping("/{matchId}/result")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Submit match result", description = "Creates or updates an unverified match result (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> submitResult(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody MatchResultRequest req
    ) {
        return ApiResponse.ok(matchService.submitOrUpdateResult(auth, matchId, req, idempotencyKey, false));
    }

    @PutMapping("/{matchId}/result")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Update unverified match result", description = "Updates a match result while verified_at is NULL")
    public ApiResponse<Map<String, Object>> updateResult(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody MatchResultRequest req
    ) {
        return ApiResponse.ok(matchService.submitOrUpdateResult(auth, matchId, req, null, true));
    }

    @PatchMapping("/{matchId}/result/verify")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Verify match result", description = "Verifies result and writes MatchResultVerifiedEvent to outbox (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> verifyResult(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok(matchService.verifyResult(auth, matchId, idempotencyKey));
    }

    @PatchMapping("/{matchId}/result/unverify")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Unverify match result", description = "Unverifies a result within the 24-hour grace window")
    public ApiResponse<Map<String, Object>> unverifyResult(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.unverifyResult(auth, matchId));
    }

    @GetMapping("/{matchId}/result/reconciliation")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Get result reconciliation status", description = "Returns reconciliation_status and reconciled_at")
    public ApiResponse<Map<String, Object>> getReconciliation(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.getReconciliation(auth, matchId));
    }

    @PostMapping("/{matchId}/result/reconcile")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Reconcile match result", description = "Reconciles match result against the non-reversed event ledger")
    public ApiResponse<Map<String, Object>> reconcileResult(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.reconcileResult(auth, matchId));
    }

    // ── 14.4 Match Statistics ────────────────────────────────────
    @GetMapping("/{matchId}/statistics")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get team match statistics", description = "Lists team-level statistics for a match")
    public ApiResponse<List<Map<String, Object>>> getTeamStatistics(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.getTeamStatistics(auth, matchId));
    }

    @PutMapping("/{matchId}/statistics")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Replace team match statistics", description = "Replaces the team-level statistic set for a match")
    public ApiResponse<List<Map<String, Object>>> replaceTeamStatistics(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody ReplaceTeamStatsRequest req
    ) {
        return ApiResponse.ok(matchService.replaceTeamStatistics(auth, matchId, req));
    }

    @GetMapping("/{matchId}/athlete-statistics")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get athlete match statistics", description = "Lists athlete-level statistics for a match")
    public ApiResponse<List<Map<String, Object>>> getAthleteStatistics(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(matchService.getAthleteStatistics(auth, matchId));
    }

    @PutMapping("/{matchId}/athlete-statistics")
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Replace athlete match statistics", description = "Replaces the statistic set for an athlete in a match")
    public ApiResponse<List<Map<String, Object>>> replaceAthleteStatistics(
            Authentication auth,
            @PathVariable UUID matchId,
            @Valid @RequestBody ReplaceAthleteStatsRequest req
    ) {
        return ApiResponse.ok(matchService.replaceAthleteStatistics(auth, matchId, req));
    }
}
