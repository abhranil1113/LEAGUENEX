package com.leaguenex.league.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.league.application.LeagueService;
import com.leaguenex.league.dto.LeagueDtos.CreateLeagueRequest;
import com.leaguenex.league.dto.LeagueDtos.LeagueMemberRequest;
import com.leaguenex.league.dto.LeagueDtos.LeagueResponse;
import com.leaguenex.league.dto.LeagueDtos.LeagueStatisticsResponse;
import com.leaguenex.league.dto.LeagueDtos.LeagueStatusRequest;
import com.leaguenex.league.dto.LeagueDtos.UpdateLeagueRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/leagues")
@Tag(name = "Leagues", description = "League lifecycle, memberships, and statistics")
public class LeagueController {

    private final LeagueService leagueService;

    public LeagueController(LeagueService leagueService) {
        this.leagueService = leagueService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List leagues", description = "Paginated, scoped list of leagues filtered by organization, sport, status, and country")
    public ApiResponse<PageResponse<LeagueResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String countryCode,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(leagueService.list(auth, organizationId, sportId, status, countryCode, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Create league", description = "Creates a new league in DRAFT status within an organization")
    public ApiResponse<LeagueResponse> create(Authentication auth, @Valid @RequestBody CreateLeagueRequest req) {
        return ApiResponse.ok("League created", leagueService.create(auth, req));
    }

    @GetMapping("/{leagueId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get league details", description = "Retrieves a single league if the user has scoped access")
    public ApiResponse<LeagueResponse> get(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(leagueService.get(auth, leagueId));
    }

    @PutMapping("/{leagueId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update league", description = "Updates league metadata and validates unique slug within organization")
    public ApiResponse<LeagueResponse> update(
            Authentication auth,
            @PathVariable UUID leagueId,
            @Valid @RequestBody UpdateLeagueRequest req
    ) {
        return ApiResponse.ok(leagueService.update(auth, leagueId, req));
    }

    @PatchMapping("/{leagueId}/status")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update league status", description = "Transitions league status (DRAFT -> ACTIVE -> PAUSED -> COMPLETED -> ARCHIVED)")
    public ApiResponse<LeagueResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID leagueId,
            @Valid @RequestBody LeagueStatusRequest req
    ) {
        return ApiResponse.ok(leagueService.updateStatus(auth, leagueId, req.status()));
    }

    @DeleteMapping("/{leagueId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Archive league", description = "Soft-archives a league by setting its status to ARCHIVED")
    public ApiResponse<Void> archive(Authentication auth, @PathVariable UUID leagueId) {
        leagueService.archive(auth, leagueId);
        return ApiResponse.okMessage("League archived");
    }

    @GetMapping("/{leagueId}/statistics")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Get league statistics", description = "Returns aggregate counts for seasons, competitions, members, announcements, and transfer windows")
    public ApiResponse<LeagueStatisticsResponse> statistics(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(leagueService.getStatistics(auth, leagueId));
    }

    @GetMapping("/{leagueId}/members")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List league members", description = "Lists administrators and staff assigned to the league")
    public ApiResponse<List<Map<String, Object>>> listMembers(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(leagueService.listMembers(auth, leagueId));
    }

    @PostMapping("/{leagueId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Add league member", description = "Assigns a user to a league as administrator, staff, or official")
    public ApiResponse<Map<String, Object>> addMember(
            Authentication auth,
            @PathVariable UUID leagueId,
            @Valid @RequestBody LeagueMemberRequest req
    ) {
        return ApiResponse.ok(leagueService.addMember(auth, leagueId, req));
    }

    @DeleteMapping("/{leagueId}/members/{userId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Remove league member", description = "Removes a user's membership from the league")
    public ApiResponse<Void> removeMember(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID userId
    ) {
        leagueService.removeMember(auth, leagueId, userId);
        return ApiResponse.okMessage("League member removed");
    }
}
