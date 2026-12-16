package com.leaguenex.league.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.league.application.SeasonService;
import com.leaguenex.league.dto.LeagueDtos.CreateSeasonRequest;
import com.leaguenex.league.dto.LeagueDtos.SeasonResponse;
import com.leaguenex.league.dto.LeagueDtos.SeasonStatusRequest;
import com.leaguenex.league.dto.LeagueDtos.UpdateSeasonRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/leagues/{leagueId}/seasons")
@Tag(name = "Seasons", description = "League season management and status lifecycle")
public class SeasonController {

    private final SeasonService seasonService;

    public SeasonController(SeasonService seasonService) {
        this.seasonService = seasonService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List seasons", description = "Lists paginated seasons belonging to a league")
    public ApiResponse<PageResponse<SeasonResponse>> list(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(seasonService.list(auth, leagueId, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Create season", description = "Creates a new season in PLANNED status for the league")
    public ApiResponse<SeasonResponse> create(
            Authentication auth,
            @PathVariable UUID leagueId,
            @Valid @RequestBody CreateSeasonRequest req
    ) {
        return ApiResponse.ok("Season created", seasonService.create(auth, leagueId, req));
    }

    @GetMapping("/{seasonId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get season details", description = "Retrieves a season ensuring it belongs to the requested league")
    public ApiResponse<SeasonResponse> get(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID seasonId
    ) {
        return ApiResponse.ok(seasonService.get(auth, leagueId, seasonId));
    }

    @PutMapping("/{seasonId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update season", description = "Updates season name and date range")
    public ApiResponse<SeasonResponse> update(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID seasonId,
            @Valid @RequestBody UpdateSeasonRequest req
    ) {
        return ApiResponse.ok(seasonService.update(auth, leagueId, seasonId, req));
    }

    @PatchMapping("/{seasonId}/status")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update season status", description = "Transitions season status (PLANNED -> REGISTRATION_OPEN -> IN_PROGRESS -> COMPLETED / CANCELLED)")
    public ApiResponse<SeasonResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID seasonId,
            @Valid @RequestBody SeasonStatusRequest req
    ) {
        return ApiResponse.ok(seasonService.updateStatus(auth, leagueId, seasonId, req.status()));
    }

    @DeleteMapping("/{seasonId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Cancel season", description = "Cancels a season by transitioning its status to CANCELLED")
    public ApiResponse<SeasonResponse> cancel(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID seasonId
    ) {
        return ApiResponse.ok(seasonService.updateStatus(auth, leagueId, seasonId, "CANCELLED"));
    }
}
