package com.leaguenex.fixture.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.fixture.application.FixtureService;
import com.leaguenex.fixture.dto.FixtureDtos.AssignOfficialRequest;
import com.leaguenex.fixture.dto.FixtureDtos.CancelRequest;
import com.leaguenex.fixture.dto.FixtureDtos.CheckConflictsRequest;
import com.leaguenex.fixture.dto.FixtureDtos.ConflictCheckResponse;
import com.leaguenex.fixture.dto.FixtureDtos.CreateFixtureRequest;
import com.leaguenex.fixture.dto.FixtureDtos.FixtureOfficialResponse;
import com.leaguenex.fixture.dto.FixtureDtos.FixtureResponse;
import com.leaguenex.fixture.dto.FixtureDtos.GenerateFixturesRequest;
import com.leaguenex.fixture.dto.FixtureDtos.PostponeRequest;
import com.leaguenex.fixture.dto.FixtureDtos.RescheduleRequest;
import com.leaguenex.fixture.dto.FixtureDtos.ScheduleRequest;
import com.leaguenex.fixture.dto.FixtureDtos.UpdateFixtureRequest;
import com.leaguenex.fixture.dto.FixtureDtos.UpdateOfficialStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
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
@RequestMapping("/api/v1/fixtures")
@Tag(name = "Fixtures", description = "Fixture scheduling, generation, conflict detection, and official assignments")
public class FixtureController {

    private final FixtureService fixtureService;

    public FixtureController(FixtureService fixtureService) {
        this.fixtureService = fixtureService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List fixtures", description = "Paginated, scoped list of fixtures filtered by competition, stage, group, team, venue, status, and time window")
    public ApiResponse<PageResponse<FixtureResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) UUID stageId,
            @RequestParam(required = false) UUID groupId,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) UUID venueId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(fixtureService.list(auth, competitionId, stageId, groupId, teamId, venueId, status, from, to, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Create fixture", description = "Creates a fixture after validating team eligibility and venue/team conflicts (supports Idempotency-Key)")
    public ApiResponse<FixtureResponse> create(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateFixtureRequest req
    ) {
        return ApiResponse.ok("Fixture created", fixtureService.create(auth, req, idempotencyKey));
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Generate fixtures", description = "Generates DRAFT fixtures for a competition using ROUND_ROBIN, KNOCKOUT, or GROUP_AND_KNOCKOUT")
    public ApiResponse<List<FixtureResponse>> generate(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody GenerateFixturesRequest req
    ) {
        return ApiResponse.ok("Fixtures generated", fixtureService.generate(auth, req, idempotencyKey));
    }

    @GetMapping("/{fixtureId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get fixture details", description = "Retrieves a fixture if the user has scoped access")
    public ApiResponse<FixtureResponse> get(Authentication auth, @PathVariable UUID fixtureId) {
        return ApiResponse.ok(fixtureService.get(auth, fixtureId));
    }

    @PutMapping("/{fixtureId}")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Update fixture", description = "Updates a DRAFT or SCHEDULED fixture")
    public ApiResponse<FixtureResponse> update(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @Valid @RequestBody UpdateFixtureRequest req
    ) {
        return ApiResponse.ok(fixtureService.update(auth, fixtureId, req));
    }

    @PatchMapping("/{fixtureId}/schedule")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Schedule fixture", description = "Assigns venue and time slot while checking venue availability and team conflicts")
    public ApiResponse<FixtureResponse> schedule(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @Valid @RequestBody ScheduleRequest req
    ) {
        return ApiResponse.ok(fixtureService.schedule(auth, fixtureId, req));
    }

    @PatchMapping("/{fixtureId}/confirm")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Confirm fixture", description = "Confirms a DRAFT or SCHEDULED fixture after conflict verification")
    public ApiResponse<FixtureResponse> confirm(Authentication auth, @PathVariable UUID fixtureId) {
        return ApiResponse.ok(fixtureService.confirm(auth, fixtureId));
    }

    @PatchMapping("/{fixtureId}/postpone")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Postpone fixture", description = "Marks a SCHEDULED or CONFIRMED fixture as POSTPONED")
    public ApiResponse<FixtureResponse> postpone(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @Valid @RequestBody PostponeRequest req
    ) {
        return ApiResponse.ok(fixtureService.postpone(auth, fixtureId, req.reason()));
    }

    @PatchMapping("/{fixtureId}/cancel")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Cancel fixture", description = "Cancels a fixture with a reason")
    public ApiResponse<FixtureResponse> cancel(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @Valid @RequestBody CancelRequest req
    ) {
        return ApiResponse.ok(fixtureService.cancel(auth, fixtureId, req.reason()));
    }

    @PostMapping("/{fixtureId}/reschedule")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Reschedule fixture", description = "Moves a fixture to a new venue/time slot with conflict checks and audit logging")
    public ApiResponse<FixtureResponse> reschedule(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RescheduleRequest req
    ) {
        return ApiResponse.ok(fixtureService.reschedule(auth, fixtureId, req, idempotencyKey));
    }

    @GetMapping("/{fixtureId}/officials")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List fixture officials", description = "Lists officials assigned to a fixture")
    public ApiResponse<List<FixtureOfficialResponse>> listOfficials(
            Authentication auth,
            @PathVariable UUID fixtureId
    ) {
        return ApiResponse.ok(fixtureService.listOfficials(auth, fixtureId));
    }

    @PostMapping("/{fixtureId}/officials")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Assign official", description = "Assigns a match official to a fixture while preventing overlapping assignments")
    public ApiResponse<FixtureOfficialResponse> assignOfficial(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @Valid @RequestBody AssignOfficialRequest req
    ) {
        return ApiResponse.ok(fixtureService.assignOfficial(auth, fixtureId, req));
    }

    @PatchMapping("/{fixtureId}/officials/{assignmentId}")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Update official assignment status", description = "Updates official assignmentStatus (ASSIGNED, ACCEPTED, DECLINED, REPLACED)")
    public ApiResponse<FixtureOfficialResponse> updateOfficialStatus(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @PathVariable UUID assignmentId,
            @Valid @RequestBody UpdateOfficialStatusRequest req
    ) {
        return ApiResponse.ok(fixtureService.updateOfficialStatus(auth, fixtureId, assignmentId, req.assignmentStatus()));
    }

    @DeleteMapping("/{fixtureId}/officials/{assignmentId}")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Remove fixture official", description = "Removes an official assignment from a fixture")
    public ApiResponse<Void> removeOfficial(
            Authentication auth,
            @PathVariable UUID fixtureId,
            @PathVariable UUID assignmentId
    ) {
        fixtureService.removeOfficial(auth, fixtureId, assignmentId);
        return ApiResponse.okMessage("Official assignment removed");
    }

    @PostMapping("/check-conflicts")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Check venue scheduling conflicts", description = "Checks for overlapping fixtures and blocked/maintenance venue availability")
    public ApiResponse<ConflictCheckResponse> checkConflicts(@Valid @RequestBody CheckConflictsRequest req) {
        return ApiResponse.ok(fixtureService.checkConflicts(req));
    }
}
