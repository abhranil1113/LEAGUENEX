package com.leaguenex.match.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MatchDtos {

    private MatchDtos() {}

    public record CreateMatchRequest(@NotNull UUID fixtureId) {}
    public record ReasonRequest(@NotBlank String reason) {}
    public record OptionalReasonRequest(String reason) {}

    public record MatchOfficialRequest(
            @NotNull UUID officialUserId,
            @NotBlank String officialRole
    ) {}

    public record LineupPlayerEntry(
            @NotNull UUID athleteId,
            @Min(0) @Max(999) Integer jerseyNumber,
            String lineupRole,
            boolean isCaptain
    ) {}

    public record ReplaceLineupRequest(
            @NotNull UUID teamId,
            @NotEmpty @Valid List<LineupPlayerEntry> athletes
    ) {}

    public record UpdateLineupEntryRequest(
            @Min(0) @Max(999) Integer jerseyNumber,
            String lineupRole,
            Boolean isCaptain
    ) {}

    public record CreateMatchEventRequest(
            @NotBlank String eventType,
            String periodLabel,
            @Min(0) Integer elapsedSeconds,
            UUID teamId,
            UUID athleteId,
            UUID relatedAthleteId,
            String eventData
    ) {}

    public record MatchResultRequest(
            @NotNull @DecimalMin("0.000") BigDecimal homeScore,
            @NotNull @DecimalMin("0.000") BigDecimal awayScore,
            @NotBlank String resultType,
            UUID winnerTeamId,
            String resultDetails
    ) {}

    public record StatEntry(
            @NotBlank String statType,
            @NotNull BigDecimal statValue,
            String periodLabel
    ) {}

    public record ReplaceTeamStatsRequest(
            @NotNull UUID teamId,
            @NotEmpty @Valid List<StatEntry> stats
    ) {}

    public record ReplaceAthleteStatsRequest(
            @NotNull UUID athleteId,
            @NotNull UUID teamId,
            @NotEmpty @Valid List<StatEntry> stats
    ) {}

    public record MatchResponse(
            UUID id,
            UUID fixtureId,
            UUID competitionId,
            String status,
            Instant startedAt,
            Instant endedAt,
            Instant resultVerifiedAt,
            UUID resultVerifiedBy,
            String operationsMetadata,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record MatchDetailResponse(
            MatchResponse match,
            List<Map<String, Object>> officials,
            List<Map<String, Object>> lineups,
            List<Map<String, Object>> events,
            Map<String, Object> result
    ) {}
}
