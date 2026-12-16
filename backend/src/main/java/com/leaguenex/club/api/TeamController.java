package com.leaguenex.club.api;

import com.leaguenex.club.application.TeamService;
import com.leaguenex.club.dto.ClubDtos.CreateTeamRequest;
import com.leaguenex.club.dto.ClubDtos.StatusRequest;
import com.leaguenex.club.dto.ClubDtos.TeamMemberRequest;
import com.leaguenex.club.dto.ClubDtos.TeamMemberUpdateRequest;
import com.leaguenex.club.dto.ClubDtos.TeamResponse;
import com.leaguenex.club.dto.ClubDtos.TeamRosterEntryResponse;
import com.leaguenex.club.dto.ClubDtos.TeamStatisticsResponse;
import com.leaguenex.club.dto.ClubDtos.UpdateTeamRequest;
import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Teams", description = "Team management, staff memberships, roster, and statistics")
public class TeamController {

    private final TeamService teamService;

    public TeamController(TeamService teamService) {
        this.teamService = teamService;
    }

    @GetMapping("/clubs/{clubId}/teams")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "List club teams", description = "Lists paginated teams belonging to a club")
    public ApiResponse<PageResponse<TeamResponse>> listByClub(
            Authentication auth,
            @PathVariable UUID clubId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(teamService.listByClub(auth, clubId, pageable));
    }

    @PostMapping("/clubs/{clubId}/teams")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Create team", description = "Creates a new team under a club for an active sport")
    public ApiResponse<TeamResponse> create(
            Authentication auth,
            @PathVariable UUID clubId,
            @Valid @RequestBody CreateTeamRequest req
    ) {
        return ApiResponse.ok("Team created", teamService.create(auth, clubId, req));
    }

    @GetMapping("/teams/{teamId}")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get team details", description = "Retrieves a team if the user has scoped access")
    public ApiResponse<TeamResponse> get(Authentication auth, @PathVariable UUID teamId) {
        return ApiResponse.ok(teamService.get(auth, teamId));
    }

    @PutMapping("/teams/{teamId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update team", description = "Updates team name, age category, and gender category")
    public ApiResponse<TeamResponse> update(
            Authentication auth,
            @PathVariable UUID teamId,
            @Valid @RequestBody UpdateTeamRequest req
    ) {
        return ApiResponse.ok(teamService.update(auth, teamId, req));
    }

    @PatchMapping("/teams/{teamId}/status")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update team status", description = "Updates team status (ACTIVE, INACTIVE, SUSPENDED, ARCHIVED)")
    public ApiResponse<TeamResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID teamId,
            @Valid @RequestBody StatusRequest req
    ) {
        return ApiResponse.ok(teamService.updateStatus(auth, teamId, req.status()));
    }

    @GetMapping("/teams/{teamId}/members")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "List team staff members", description = "Lists coaches, managers, analysts, and medical staff for a team")
    public ApiResponse<List<Map<String, Object>>> listMembers(Authentication auth, @PathVariable UUID teamId) {
        return ApiResponse.ok(teamService.listMembers(auth, teamId));
    }

    @PostMapping("/teams/{teamId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Add team member", description = "Assigns a coach, manager, analyst, or medical staff member to a team")
    public ApiResponse<Map<String, Object>> addMember(
            Authentication auth,
            @PathVariable UUID teamId,
            @Valid @RequestBody TeamMemberRequest req
    ) {
        return ApiResponse.ok(teamService.addMember(auth, teamId, req));
    }

    @PatchMapping("/teams/{teamId}/members/{userId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update team member", description = "Updates a team staff member's status for a specific membershipType")
    public ApiResponse<Void> updateMember(
            Authentication auth,
            @PathVariable UUID teamId,
            @PathVariable UUID userId,
            @Valid @RequestBody TeamMemberUpdateRequest req
    ) {
        teamService.updateMember(auth, teamId, userId, req);
        return ApiResponse.okMessage("Team member updated");
    }

    @DeleteMapping("/teams/{teamId}/members/{userId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Remove team member", description = "Removes a staff member from a team")
    public ApiResponse<Void> removeMember(
            Authentication auth,
            @PathVariable UUID teamId,
            @PathVariable UUID userId
    ) {
        teamService.removeMember(auth, teamId, userId);
        return ApiResponse.okMessage("Team member removed");
    }

    @GetMapping("/teams/{teamId}/roster")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get team roster", description = "Derived view of approved athlete registrations and active contracts for the team")
    public ApiResponse<List<TeamRosterEntryResponse>> getRoster(Authentication auth, @PathVariable UUID teamId) {
        return ApiResponse.ok(teamService.getRoster(auth, teamId));
    }

    @GetMapping("/teams/{teamId}/statistics")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Get team statistics", description = "Returns aggregate counts of active staff, roster athletes, active contracts, and competition entries")
    public ApiResponse<TeamStatisticsResponse> getStatistics(Authentication auth, @PathVariable UUID teamId) {
        return ApiResponse.ok(teamService.getStatistics(auth, teamId));
    }
}
