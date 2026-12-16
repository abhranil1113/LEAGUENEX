package com.leaguenex.registration.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RegistrationDtos {

    private RegistrationDtos() {}

    public record CreateRegistrationRequest(
            @NotNull UUID competitionId,
            @NotNull UUID teamId,
            @NotNull UUID athleteId,
            @Min(0) @Max(999) Integer jerseyNumber
    ) {}

    public record UpdateJerseyRequest(
            @NotNull @Min(0) @Max(999) Integer jerseyNumber
    ) {}

    public record RejectRegistrationRequest(@NotBlank String reason) {}

    public record RequestChangesRequest(@NotBlank String comments) {}

    public record BulkApproveRequest(@NotEmpty List<UUID> registrationIds) {}

    public record RegistrationResponse(
            UUID id,
            UUID competitionId,
            UUID teamId,
            UUID athleteId,
            Integer jerseyNumber,
            String status,
            UUID submittedBy,
            UUID reviewedBy,
            Instant submittedAt,
            Instant reviewedAt,
            String reviewNote
    ) {}

    public record RegistrationApprovalResponse(
            UUID id,
            UUID registrationId,
            String action,
            UUID actionBy,
            String comments,
            Instant createdAt
    ) {}

    public record BulkApproveFailure(UUID registrationId, String reason) {}

    public record BulkApproveResponse(
            List<RegistrationResponse> approved,
            List<BulkApproveFailure> failed
    ) {}
}
