package com.leaguenex.analytics.api;

import com.leaguenex.analytics.application.AnalyticsService;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analytics")
@Tag(name = "Analytics", description = "Scoped KPIs, leaderboards, operational summaries, and cache snapshots")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Dashboard overview", description = "Scoped KPI summary for the current user's organizations and leagues")
    public ApiResponse<Map<String, Object>> dashboard(
            Authentication auth,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getDashboard(auth, from, to));
    }

    @GetMapping("/leagues/{leagueId}/overview")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "League overview KPIs", description = "Aggregated KPIs for a league")
    public ApiResponse<Map<String, Object>> leagueOverview(
            Authentication auth,
            @PathVariable UUID leagueId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getLeagueOverview(auth, leagueId, from, to));
    }

    @GetMapping("/competitions/{competitionId}/overview")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Competition overview KPIs", description = "Aggregated KPIs for a competition")
    public ApiResponse<Map<String, Object>> competitionOverview(
            Authentication auth,
            @PathVariable UUID competitionId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getCompetitionOverview(auth, competitionId, from, to));
    }

    @GetMapping("/clubs/{clubId}/performance")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Club performance KPIs", description = "Aggregated standings and contract KPIs for a club")
    public ApiResponse<Map<String, Object>> clubPerformance(
            Authentication auth,
            @PathVariable UUID clubId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getClubPerformance(auth, clubId, from, to));
    }

    @GetMapping("/athletes/{athleteId}/performance")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Athlete performance KPIs", description = "Aggregated appearances, registrations, and discipline KPIs for an athlete")
    public ApiResponse<Map<String, Object>> athletePerformance(
            Authentication auth,
            @PathVariable UUID athleteId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getAthletePerformance(auth, athleteId, from, to));
    }

    @GetMapping("/athletes/top")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Top athletes leaderboard", description = "Top-ranked athletes filtered by competitionId and metric")
    public ApiResponse<List<Map<String, Object>>> topAthletes(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) String metric,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ApiResponse.ok(analyticsService.getTopAthletes(competitionId, metric, limit));
    }

    @GetMapping("/teams/top")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Top teams leaderboard", description = "Top-ranked teams from team_rankings or competition_standings")
    public ApiResponse<List<Map<String, Object>>> topTeams(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) String metric,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ApiResponse.ok(analyticsService.getTopTeams(competitionId, metric, limit));
    }

    @GetMapping("/matches/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Matches summary", description = "Aggregated match counts, average total score, and average margin")
    public ApiResponse<Map<String, Object>> matchesSummary(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getMatchesSummary(competitionId, from, to));
    }

    @GetMapping("/transfers/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Transfers summary", description = "Aggregated transfer volume, status breakdown, and completed fee totals")
    public ApiResponse<Map<String, Object>> transfersSummary(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getTransfersSummary(from, to));
    }

    @GetMapping("/registrations/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Registrations summary", description = "Aggregated registration counts by status")
    public ApiResponse<Map<String, Object>> registrationsSummary(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getRegistrationsSummary(competitionId, from, to));
    }

    @GetMapping("/discipline/summary")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Discipline summary", description = "Aggregated disciplinary cases, actions, and appeals counts")
    public ApiResponse<Map<String, Object>> disciplineSummary(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(analyticsService.getDisciplineSummary(competitionId, from, to));
    }

    @PostMapping("/snapshots/refresh")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Refresh analytics caches", description = "Evicts cached analytics aggregates and records an audit entry")
    public ApiResponse<Map<String, Object>> refreshSnapshots(Authentication auth) {
        return ApiResponse.ok(analyticsService.refreshSnapshots(auth));
    }
}
