package com.leaguenex.competition.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.competition.application.CompetitionService;
import com.leaguenex.competition.dto.CompetitionDtos.CompetitionResponse;
import com.leaguenex.competition.dto.CompetitionDtos.CreateCompetitionRequest;
import com.leaguenex.competition.dto.CompetitionDtos.EnrollTeamRequest;
import com.leaguenex.competition.dto.CompetitionDtos.GroupAssignRequest;
import com.leaguenex.competition.dto.CompetitionDtos.GroupRequest;
import com.leaguenex.competition.dto.CompetitionDtos.SeedRequest;
import com.leaguenex.competition.dto.CompetitionDtos.StageRequest;
import com.leaguenex.competition.dto.CompetitionDtos.StatusRequest;
import com.leaguenex.competition.dto.CompetitionDtos.UpdateCompetitionRequest;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/competitions")
@Tag(name = "Competitions", description = "Competitions, stages, groups, and team enrollment management")
public class CompetitionController {

    private final CompetitionService competitionService;

    public CompetitionController(CompetitionService competitionService) {
        this.competitionService = competitionService;
    }

    // ── 11.1 Core Competition ────────────────────────────────────
    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List competitions", description = "Paginated, scoped list of competitions filtered by league, season, sport, status, and format")
    public ApiResponse<PageResponse<CompetitionResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID leagueId,
            @RequestParam(required = false) UUID seasonId,
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String format,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(competitionService.list(auth, leagueId, seasonId, sportId, status, format, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Create competition", description = "Creates a competition in DRAFT status (supports Idempotency-Key)")
    public ApiResponse<CompetitionResponse> create(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateCompetitionRequest req
    ) {
        return ApiResponse.ok("Competition created", competitionService.create(auth, req, idempotencyKey));
    }

    @GetMapping("/{competitionId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get competition details", description = "Retrieves a competition if the user has scoped league access")
    public ApiResponse<CompetitionResponse> get(Authentication auth, @PathVariable UUID competitionId) {
        return ApiResponse.ok(competitionService.get(auth, competitionId));
    }

    @PutMapping("/{competitionId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Update competition", description = "Updates competition details and ruleset/format linkage")
    public ApiResponse<CompetitionResponse> update(
            Authentication auth,
            @PathVariable UUID competitionId,
            @Valid @RequestBody UpdateCompetitionRequest req
    ) {
        return ApiResponse.ok(competitionService.update(auth, competitionId, req));
    }

    @PatchMapping("/{competitionId}/status")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Update competition status", description = "Transitions competition status along the allowed lifecycle")
    public ApiResponse<CompetitionResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID competitionId,
            @Valid @RequestBody StatusRequest req
    ) {
        return ApiResponse.ok(competitionService.updateStatus(auth, competitionId, req.status()));
    }

    @DeleteMapping("/{competitionId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Delete draft competition", description = "Deletes a competition only if it is in DRAFT status")
    public ApiResponse<Void> delete(Authentication auth, @PathVariable UUID competitionId) {
        competitionService.delete(auth, competitionId);
        return ApiResponse.okMessage("Competition deleted");
    }

    // ── 11.2 Stages ──────────────────────────────────────────────
    @GetMapping("/{competitionId}/stages")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List stages", description = "Lists ordered stages of a competition")
    public ApiResponse<List<Map<String, Object>>> listStages(Authentication auth, @PathVariable UUID competitionId) {
        return ApiResponse.ok(competitionService.listStages(auth, competitionId));
    }

    @PostMapping("/{competitionId}/stages")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Create stage", description = "Adds a stage to a competition")
    public ApiResponse<Map<String, Object>> createStage(
            Authentication auth,
            @PathVariable UUID competitionId,
            @Valid @RequestBody StageRequest req
    ) {
        return ApiResponse.ok(competitionService.createStage(auth, competitionId, req));
    }

    @PutMapping("/{competitionId}/stages/{stageId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Update stage", description = "Updates stage name, type, sequenceNumber, and configuration")
    public ApiResponse<Map<String, Object>> updateStage(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId,
            @Valid @RequestBody StageRequest req
    ) {
        return ApiResponse.ok(competitionService.updateStage(auth, competitionId, stageId, req));
    }

    @PatchMapping("/{competitionId}/stages/{stageId}/status")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Update stage status", description = "Transitions stage status (PENDING -> IN_PROGRESS -> COMPLETED / CANCELLED)")
    public ApiResponse<Map<String, Object>> updateStageStatus(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId,
            @Valid @RequestBody StatusRequest req
    ) {
        return ApiResponse.ok(competitionService.updateStageStatus(auth, competitionId, stageId, req.status()));
    }

    @DeleteMapping("/{competitionId}/stages/{stageId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Delete stage", description = "Deletes a stage from a competition")
    public ApiResponse<Void> deleteStage(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId
    ) {
        competitionService.deleteStage(auth, competitionId, stageId);
        return ApiResponse.okMessage("Stage deleted");
    }

    // ── 11.3 Groups ──────────────────────────────────────────────
    @GetMapping("/{competitionId}/stages/{stageId}/groups")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List stage groups", description = "Lists groups within a competition stage")
    public ApiResponse<List<Map<String, Object>>> listGroups(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId
    ) {
        return ApiResponse.ok(competitionService.listGroups(auth, competitionId, stageId));
    }

    @PostMapping("/{competitionId}/stages/{stageId}/groups")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Create group", description = "Creates a group within a competition stage")
    public ApiResponse<Map<String, Object>> createGroup(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId,
            @Valid @RequestBody GroupRequest req
    ) {
        return ApiResponse.ok(competitionService.createGroup(auth, competitionId, stageId, req));
    }

    @PutMapping("/{competitionId}/stages/{stageId}/groups/{groupId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Update group", description = "Updates a group's name and sequence number")
    public ApiResponse<Map<String, Object>> updateGroup(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId,
            @PathVariable UUID groupId,
            @Valid @RequestBody GroupRequest req
    ) {
        return ApiResponse.ok(competitionService.updateGroup(auth, competitionId, stageId, groupId, req));
    }

    @DeleteMapping("/{competitionId}/stages/{stageId}/groups/{groupId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Delete group", description = "Deletes a group from a competition stage")
    public ApiResponse<Void> deleteGroup(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID stageId,
            @PathVariable UUID groupId
    ) {
        competitionService.deleteGroup(auth, competitionId, stageId, groupId);
        return ApiResponse.okMessage("Group deleted");
    }

    // ── 11.4 Competition Teams ───────────────────────────────────
    @GetMapping("/{competitionId}/teams")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List competition teams", description = "Lists teams enrolled in a competition")
    public ApiResponse<List<Map<String, Object>>> listTeams(Authentication auth, @PathVariable UUID competitionId) {
        return ApiResponse.ok(competitionService.listTeams(auth, competitionId));
    }

    @PostMapping("/{competitionId}/teams")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Enroll team", description = "Enrolls a sport-compatible team in PENDING status (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> enrollTeam(
            Authentication auth,
            @PathVariable UUID competitionId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody EnrollTeamRequest req
    ) {
        return ApiResponse.ok(competitionService.enrollTeam(auth, competitionId, req, idempotencyKey));
    }

    @PatchMapping("/{competitionId}/teams/{teamId}/approve")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Approve competition team", description = "Approves a team and records eligibility_verified_at and eligibility_verified_by")
    public ApiResponse<Map<String, Object>> approveTeam(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID teamId
    ) {
        return ApiResponse.ok(competitionService.approveTeam(auth, competitionId, teamId));
    }

    @PatchMapping("/{competitionId}/teams/{teamId}/reject")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Reject competition team", description = "Sets a team's competition registration_status to REJECTED")
    public ApiResponse<Map<String, Object>> rejectTeam(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID teamId
    ) {
        return ApiResponse.ok(competitionService.rejectTeam(auth, competitionId, teamId));
    }

    @PatchMapping("/{competitionId}/teams/{teamId}/seed")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Update team seed", description = "Updates a team's seed_number in the competition")
    public ApiResponse<Map<String, Object>> updateSeed(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID teamId,
            @Valid @RequestBody SeedRequest req
    ) {
        return ApiResponse.ok(competitionService.updateTeamSeed(auth, competitionId, teamId, req.seedNumber()));
    }

    @PatchMapping("/{competitionId}/teams/{teamId}/group")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Assign team group", description = "Assigns or clears a team's competition group")
    public ApiResponse<Map<String, Object>> assignGroup(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID teamId,
            @RequestBody GroupAssignRequest req
    ) {
        return ApiResponse.ok(competitionService.assignTeamGroup(auth, competitionId, teamId, req.groupId()));
    }

    @DeleteMapping("/{competitionId}/teams/{teamId}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Operation(summary = "Withdraw team", description = "Withdraws a team from the competition by setting registration_status to WITHDRAWN")
    public ApiResponse<Void> withdrawTeam(
            Authentication auth,
            @PathVariable UUID competitionId,
            @PathVariable UUID teamId
    ) {
        competitionService.withdrawTeam(auth, competitionId, teamId);
        return ApiResponse.okMessage("Team withdrawn from competition");
    }
}
