package com.leaguenex.competition.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class CompetitionDtos {

    private CompetitionDtos() {}

    public record CreateCompetitionRequest(
            @NotNull UUID leagueId,
            @NotNull UUID seasonId,
            @NotBlank @Size(max = 180) String name,
            String competitionType,
            @NotBlank String format,
            UUID rulesetId,
            UUID formatId,
            LocalDate startDate,
            LocalDate endDate,
            String configuration
    ) {}

    public record UpdateCompetitionRequest(
            @NotBlank @Size(max = 180) String name,
            String competitionType,
            @NotBlank String format,
            UUID rulesetId,
            UUID formatId,
            LocalDate startDate,
            LocalDate endDate,
            String configuration
    ) {}

    public record StatusRequest(@NotBlank String status) {}

    public record CompetitionResponse(
            UUID id,
            UUID leagueId,
            UUID seasonId,
            UUID sportId,
            String name,
            String competitionType,
            String format,
            UUID rulesetId,
            UUID formatId,
            String status,
            LocalDate startDate,
            LocalDate endDate,
            String configuration,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record StageRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String stageType,
            @NotNull @Min(1) Integer sequenceNumber,
            String configuration
    ) {}

    public record GroupRequest(
            @NotBlank @Size(max = 100) String name,
            Integer sequenceNumber
    ) {}

    public record EnrollTeamRequest(
            @NotNull UUID teamId,
            UUID groupId,
            @Min(1) Integer seedNumber
    ) {}

    public record SeedRequest(@NotNull @Min(1) Integer seedNumber) {}
    public record GroupAssignRequest(UUID groupId) {}
}
