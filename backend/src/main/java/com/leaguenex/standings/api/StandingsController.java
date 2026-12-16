package com.leaguenex.standings.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.standings.application.StandingsService;
import com.leaguenex.standings.dto.StandingsDtos.RecalculateResponse;
import com.leaguenex.standings.dto.StandingsDtos.StandingRowResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/standings")
@Tag(name = "Standings", description = "Competition standings, ruleset-driven recalculation, and historical snapshots")
public class StandingsController {

    private final StandingsService standingsService;

    public StandingsController(StandingsService standingsService) {
        this.standingsService = standingsService;
    }

    @GetMapping
    @Operation(summary = "List standings", description = "Publicly accessible standings filtered by competitionId, stageId, or groupId")
    public ApiResponse<List<StandingRowResponse>> list(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) UUID stageId,
            @RequestParam(required = false) UUID groupId
    ) {
        return ApiResponse.ok(standingsService.listStandings(competitionId, stageId, groupId));
    }

    @GetMapping("/{competitionId}")
    @Operation(summary = "Get competition standings", description = "Returns ordered standings for a competition (cached in Redis)")
    public ApiResponse<List<StandingRowResponse>> getByCompetition(@PathVariable UUID competitionId) {
        return ApiResponse.ok(standingsService.getByCompetition(competitionId));
    }

    @PostMapping("/{competitionId}/recalculate")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Recalculate competition standings", description = "Rebuilds standings from verified match results using the competition's sport ruleset (supports Idempotency-Key)")
    public ApiResponse<RecalculateResponse> recalculate(
            Authentication auth,
            @PathVariable UUID competitionId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok("Standings recalculated", standingsService.recalculate(auth, competitionId, idempotencyKey));
    }

    @GetMapping("/{competitionId}/history")
    @PreAuthorize("hasAuthority('RESULT_VERIFY')")
    @Operation(summary = "Get historical standings", description = "Rebuilds standings as-of a given verified_at cutoff timestamp")
    public ApiResponse<List<StandingRowResponse>> history(
            Authentication auth,
            @PathVariable UUID competitionId,
            @RequestParam(required = false) Instant asOf
    ) {
        return ApiResponse.ok(standingsService.getHistory(auth, competitionId, asOf));
    }
}
