package com.leaguenex.registration.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.registration.application.RegistrationService;
import com.leaguenex.registration.dto.RegistrationDtos.BulkApproveRequest;
import com.leaguenex.registration.dto.RegistrationDtos.BulkApproveResponse;
import com.leaguenex.registration.dto.RegistrationDtos.CreateRegistrationRequest;
import com.leaguenex.registration.dto.RegistrationDtos.RegistrationApprovalResponse;
import com.leaguenex.registration.dto.RegistrationDtos.RegistrationResponse;
import com.leaguenex.registration.dto.RegistrationDtos.RejectRegistrationRequest;
import com.leaguenex.registration.dto.RegistrationDtos.RequestChangesRequest;
import com.leaguenex.registration.dto.RegistrationDtos.UpdateJerseyRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/registrations")
@Tag(name = "Registrations", description = "Athlete competition registration lifecycle, approvals, and audit history")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "List registrations", description = "Paginated, scoped list of athlete registrations filtered by competition, team, athlete, and status")
    public ApiResponse<PageResponse<RegistrationResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) UUID athleteId,
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(registrationService.list(auth, competitionId, teamId, athleteId, status, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Submit registration", description = "Submits a new athlete registration for a competition team (supports Idempotency-Key)")
    public ApiResponse<RegistrationResponse> create(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateRegistrationRequest req
    ) {
        return ApiResponse.ok("Registration submitted", registrationService.create(auth, req, idempotencyKey));
    }

    @GetMapping("/{registrationId}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get registration details", description = "Retrieves a single athlete registration if the user has scoped access")
    public ApiResponse<RegistrationResponse> get(Authentication auth, @PathVariable UUID registrationId) {
        return ApiResponse.ok(registrationService.get(auth, registrationId));
    }

    @PatchMapping("/{registrationId}/jersey-number")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Update jersey number", description = "Updates jersey number while enforcing per-team uniqueness for approved registrations")
    public ApiResponse<RegistrationResponse> updateJerseyNumber(
            Authentication auth,
            @PathVariable UUID registrationId,
            @Valid @RequestBody UpdateJerseyRequest req
    ) {
        return ApiResponse.ok(registrationService.updateJerseyNumber(auth, registrationId, req.jerseyNumber()));
    }

    @PostMapping("/{registrationId}/approve")
    @PreAuthorize("hasAuthority('REGISTRATION_REVIEW')")
    @Operation(summary = "Approve registration", description = "Transitions a PENDING registration to APPROVED and records approval history")
    public ApiResponse<RegistrationResponse> approve(
            Authentication auth,
            @PathVariable UUID registrationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok(registrationService.approve(auth, registrationId, idempotencyKey));
    }

    @PostMapping("/{registrationId}/reject")
    @PreAuthorize("hasAuthority('REGISTRATION_REVIEW')")
    @Operation(summary = "Reject registration", description = "Transitions a PENDING registration to REJECTED with a required reason")
    public ApiResponse<RegistrationResponse> reject(
            Authentication auth,
            @PathVariable UUID registrationId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RejectRegistrationRequest req
    ) {
        return ApiResponse.ok(registrationService.reject(auth, registrationId, req.reason(), idempotencyKey));
    }

    @PostMapping("/{registrationId}/request-changes")
    @PreAuthorize("hasAuthority('REGISTRATION_REVIEW')")
    @Operation(summary = "Request registration changes", description = "Keeps status PENDING and records a CHANGES_REQUESTED audit entry")
    public ApiResponse<RegistrationResponse> requestChanges(
            Authentication auth,
            @PathVariable UUID registrationId,
            @Valid @RequestBody RequestChangesRequest req
    ) {
        return ApiResponse.ok(registrationService.requestChanges(auth, registrationId, req.comments()));
    }

    @PostMapping("/{registrationId}/withdraw")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Withdraw registration", description = "Withdraws a PENDING or APPROVED registration")
    public ApiResponse<RegistrationResponse> withdraw(Authentication auth, @PathVariable UUID registrationId) {
        return ApiResponse.ok(registrationService.withdraw(auth, registrationId));
    }

    @GetMapping("/{registrationId}/history")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get registration history", description = "Returns chronological approval/review actions from registration_approvals")
    public ApiResponse<List<RegistrationApprovalResponse>> history(
            Authentication auth,
            @PathVariable UUID registrationId
    ) {
        return ApiResponse.ok(registrationService.getHistory(auth, registrationId));
    }

    @PostMapping("/bulk-approve")
    @PreAuthorize("hasAuthority('REGISTRATION_REVIEW')")
    @Operation(summary = "Bulk approve registrations", description = "Attempts approval of multiple registrations and returns a partial-success summary")
    public ApiResponse<BulkApproveResponse> bulkApprove(
            Authentication auth,
            @Valid @RequestBody BulkApproveRequest req
    ) {
        return ApiResponse.ok(registrationService.bulkApprove(auth, req.registrationIds()));
    }
}
