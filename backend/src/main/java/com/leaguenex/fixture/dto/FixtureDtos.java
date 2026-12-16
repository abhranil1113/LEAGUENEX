package com.leaguenex.fixture.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class FixtureDtos {

    private FixtureDtos() {}

    public record CreateFixtureRequest(
            @NotNull UUID competitionId,
            UUID stageId,
            UUID groupId,
            @NotNull UUID homeTeamId,
            @NotNull UUID awayTeamId,
            UUID venueId,
            @Min(1) Integer roundNumber,
            @Min(1) Short legNumber,
            @NotNull Instant scheduledStart,
            @NotNull Instant scheduledEnd,
            String status
    ) {}

    public record UpdateFixtureRequest(
            UUID stageId,
            UUID groupId,
            @NotNull UUID homeTeamId,
            @NotNull UUID awayTeamId,
            UUID venueId,
            @Min(1) Integer roundNumber,
            @Min(1) Short legNumber,
            @NotNull Instant scheduledStart,
            @NotNull Instant scheduledEnd
    ) {}

    public record ScheduleRequest(
            @NotNull Instant scheduledStart,
            @NotNull Instant scheduledEnd,
            UUID venueId
    ) {}

    public record PostponeRequest(
            @NotBlank String reason,
            Instant rescheduleTo
    ) {}

    public record CancelRequest(@NotBlank String reason) {}

    public record RescheduleRequest(
            @NotNull Instant scheduledStart,
            @NotNull Instant scheduledEnd,
            UUID venueId,
            @NotBlank String reason
    ) {}

    public record GenerateFixturesRequest(
            @NotNull UUID competitionId,
            @NotBlank String algorithm,
            Instant startAt,
            @Min(15) Integer matchDurationMinutes,
            @Min(1) Integer intervalHours,
            UUID venueId
    ) {}

    public record AssignOfficialRequest(
            @NotNull UUID officialUserId,
            @NotBlank String officialRole
    ) {}

    public record UpdateOfficialStatusRequest(@NotBlank String assignmentStatus) {}

    public record CheckConflictsRequest(
            @NotNull UUID venueId,
            @NotNull Instant scheduledStart,
            @NotNull Instant scheduledEnd,
            UUID excludeFixtureId
    ) {}

    public record ConflictCheckResponse(
            boolean conflict,
            List<UUID> conflictingFixtureIds,
            boolean blockedByAvailability
    ) {}

    public record FixtureResponse(
            UUID id,
            UUID competitionId,
            UUID stageId,
            UUID groupId,
            UUID homeTeamId,
            UUID awayTeamId,
            UUID venueId,
            Integer roundNumber,
            Short legNumber,
            Instant scheduledStart,
            Instant scheduledEnd,
            String status,
            String rescheduleReason,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record FixtureOfficialResponse(
            UUID id,
            UUID fixtureId,
            UUID officialUserId,
            String officialRole,
            String assignmentStatus,
            Instant assignedAt
    ) {}
}
