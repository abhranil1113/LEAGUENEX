package com.leaguenex.discipline.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class DisciplinaryDtos {

    private DisciplinaryDtos() {}

    public record CaseRequest(
            UUID competitionId,
            UUID matchId,
            @NotBlank String subjectType,
            UUID athleteId,
            UUID teamId,
            UUID clubId,
            @NotBlank @Size(max = 180) String title,
            @NotBlank String description,
            Instant incidentAt
    ) {}

    public record CaseStatusRequest(@NotBlank String status) {}
    public record AssignCaseRequest(@NotNull UUID assignedTo) {}

    public record CaseResponse(
            UUID id,
            UUID competitionId,
            UUID matchId,
            String subjectType,
            UUID athleteId,
            UUID teamId,
            UUID clubId,
            String title,
            String description,
            Instant incidentAt,
            String status,
            UUID reportedBy,
            UUID assignedTo,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record ActionRequest(
            @NotBlank String actionType,
            @NotBlank String description,
            @Min(1) Integer suspensionMatches,
            @DecimalMin("0.01") BigDecimal fineAmount,
            @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be 3 uppercase ISO-4217 letters") String currency,
            LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    public record ServeSuspensionRequest(
            @NotNull UUID matchId,
            @NotNull UUID athleteId
    ) {}

    public record AppealRequest(
            UUID actionId,
            @NotBlank String grounds
    ) {}

    public record AppealDecisionRequest(
            @NotBlank String status,
            @NotBlank String decision
    ) {}

    public record RefereeReportRequest(
            String reportType,
            @NotBlank String summary,
            String incidents
    ) {}
}
