package com.leaguenex.standings.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.standings.application.StandingsService;
import com.leaguenex.standings.dto.StandingsDtos.AthleteRankingResponse;
import com.leaguenex.standings.dto.StandingsDtos.TeamRankingResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rankings")
@PreAuthorize("hasAuthority('LEAGUE_READ')")
@Tag(name = "Rankings", description = "Athlete and team performance rankings")
public class RankingsController {

    private final StandingsService standingsService;

    public RankingsController(StandingsService standingsService) {
        this.standingsService = standingsService;
    }

    @GetMapping("/athletes")
    @Operation(summary = "List athlete rankings", description = "Paginated athlete rankings filtered by competitionId and rankingType")
    public ApiResponse<PageResponse<AthleteRankingResponse>> listAthleteRankings(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) String rankingType,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(standingsService.listAthleteRankings(competitionId, rankingType, pageable));
    }

    @GetMapping("/athletes/{competitionId}/{rankingType}")
    @Operation(summary = "Get athlete rankings by competition and type", description = "Paginated athlete leaderboard for a specific competition and rankingType")
    public ApiResponse<PageResponse<AthleteRankingResponse>> getAthleteRankings(
            @PathVariable UUID competitionId,
            @PathVariable String rankingType,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(standingsService.listAthleteRankings(competitionId, rankingType, pageable));
    }

    @GetMapping("/teams")
    @Operation(summary = "List team rankings", description = "Paginated team rankings filtered by competitionId and rankingType")
    public ApiResponse<PageResponse<TeamRankingResponse>> listTeamRankings(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) String rankingType,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(standingsService.listTeamRankings(competitionId, rankingType, pageable));
    }

    @GetMapping("/teams/{competitionId}/{rankingType}")
    @Operation(summary = "Get team rankings by competition and type", description = "Paginated team leaderboard for a specific competition and rankingType")
    public ApiResponse<PageResponse<TeamRankingResponse>> getTeamRankings(
            @PathVariable UUID competitionId,
            @PathVariable String rankingType,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(standingsService.listTeamRankings(competitionId, rankingType, pageable));
    }
}
