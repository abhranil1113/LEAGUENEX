package com.leaguenex.competition.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class CompetitionFormatDtos {

    private CompetitionFormatDtos() {}

    public record CreateCompetitionFormatRequest(
            @NotNull UUID sportId,
            @NotBlank @Size(max = 60) String code,
            @NotBlank @Size(max = 120) String name,
            String description,
            @NotBlank String formatType,
            String formatConfig
    ) {}

    public record UpdateCompetitionFormatRequest(
            @NotBlank @Size(max = 60) String code,
            @NotBlank @Size(max = 120) String name,
            String description,
            @NotBlank String formatType,
            String formatConfig
    ) {}

    public record CompetitionFormatResponse(
            UUID id,
            UUID sportId,
            String code,
            String name,
            String description,
            String formatType,
            String formatConfig,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
