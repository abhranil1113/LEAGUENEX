package com.leaguenex.league.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class LeagueDtos {

    private LeagueDtos() {}

    // ── Leagues ──────────────────────────────────────────────────
    public record CreateLeagueRequest(
            @NotNull UUID organizationId,
            @NotNull UUID sportId,
            @NotBlank @Size(max = 180) String name,
            @NotBlank @Size(max = 140) String slug,
            String description,
            @Pattern(regexp = "^[A-Z]{2}$", message = "countryCode must be 2 uppercase ISO-2 letters") String countryCode
    ) {}

    public record UpdateLeagueRequest(
            @NotBlank @Size(max = 180) String name,
            @NotBlank @Size(max = 140) String slug,
            String description,
            @Pattern(regexp = "^[A-Z]{2}$", message = "countryCode must be 2 uppercase ISO-2 letters") String countryCode
    ) {}

    public record LeagueStatusRequest(@NotBlank String status) {}

    public record LeagueMemberRequest(
            @NotNull UUID userId,
            String memberType,
            String status
    ) {}

    public record LeagueResponse(
            UUID id,
            UUID organizationId,
            UUID sportId,
            String name,
            String slug,
            String description,
            String countryCode,
            String status,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record LeagueStatisticsResponse(
            UUID leagueId,
            long seasonCount,
            long competitionCount,
            long activeMemberCount,
            long publishedAnnouncementCount,
            long activeTransferWindowCount
    ) {}

    // ── Seasons ──────────────────────────────────────────────────
    public record CreateSeasonRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate
    ) {}

    public record UpdateSeasonRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate
    ) {}

    public record SeasonStatusRequest(@NotBlank String status) {}

    public record SeasonResponse(
            UUID id,
            UUID leagueId,
            String name,
            LocalDate startDate,
            LocalDate endDate,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    // ── Announcements ────────────────────────────────────────────
    public record CreateAnnouncementRequest(
            UUID seasonId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank String body,
            String priority,
            Instant expiresAt
    ) {}

    public record UpdateAnnouncementRequest(
            UUID seasonId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank String body,
            String priority,
            Instant expiresAt
    ) {}

    public record AnnouncementResponse(
            UUID id,
            UUID leagueId,
            UUID seasonId,
            String title,
            String body,
            String priority,
            Instant publishedAt,
            Instant expiresAt,
            UUID publishedBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    // ── Transfer Windows ─────────────────────────────────────────
    public record CreateTransferWindowRequest(
            UUID seasonId,
            @NotBlank @Size(max = 120) String name,
            String windowType,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt
    ) {}

    public record UpdateTransferWindowRequest(
            UUID seasonId,
            @NotBlank @Size(max = 120) String name,
            String windowType,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt
    ) {}

    public record TransferWindowResponse(
            UUID id,
            UUID leagueId,
            UUID seasonId,
            String name,
            String windowType,
            Instant startsAt,
            Instant endsAt,
            boolean active,
            Instant createdAt
    ) {}
}
