package com.leaguenex.club.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class ClubDtos {

    private ClubDtos() {}

    // ── Clubs ────────────────────────────────────────────────────
    public record CreateClubRequest(
            @NotNull UUID organizationId,
            @NotBlank @Size(max = 180) String name,
            @NotBlank @Size(max = 140) String slug,
            @Size(max = 40) String shortName,
            @Min(1800) @Max(2200) Short foundedYear,
            @Pattern(regexp = "^[A-Z]{2}$", message = "countryCode must be 2 uppercase ISO-2 letters") String countryCode
    ) {}

    public record UpdateClubRequest(
            @NotBlank @Size(max = 180) String name,
            @NotBlank @Size(max = 140) String slug,
            @Size(max = 40) String shortName,
            @Min(1800) @Max(2200) Short foundedYear,
            @Pattern(regexp = "^[A-Z]{2}$", message = "countryCode must be 2 uppercase ISO-2 letters") String countryCode
    ) {}

    public record StatusRequest(@NotBlank String status) {}

    public record ClubMemberRequest(
            @NotNull UUID userId,
            String membershipType,
            String status
    ) {}

    public record ClubMemberUpdateRequest(
            String membershipType,
            String status
    ) {}

    public record ClubResponse(
            UUID id,
            UUID organizationId,
            String name,
            String slug,
            String shortName,
            Short foundedYear,
            String countryCode,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record ClubStatisticsResponse(
            UUID clubId,
            long teamCount,
            long activeTeamCount,
            long activeMemberCount,
            long activeContractCount
    ) {}

    // ── Teams ────────────────────────────────────────────────────
    public record CreateTeamRequest(
            @NotNull UUID sportId,
            @NotBlank @Size(max = 140) String name,
            @Size(max = 30) String ageCategory,
            String genderCategory
    ) {}

    public record UpdateTeamRequest(
            @NotBlank @Size(max = 140) String name,
            @Size(max = 30) String ageCategory,
            String genderCategory
    ) {}

    public record TeamMemberRequest(
            @NotNull UUID userId,
            @NotBlank String membershipType,
            String status
    ) {}

    public record TeamMemberUpdateRequest(
            @NotBlank String membershipType,
            @NotBlank String status
    ) {}

    public record TeamResponse(
            UUID id,
            UUID clubId,
            UUID sportId,
            String name,
            String ageCategory,
            String genderCategory,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record TeamRosterEntryResponse(
            UUID athleteId,
            String firstName,
            String lastName,
            String displayName,
            UUID competitionId,
            Integer jerseyNumber,
            String registrationStatus,
            String contractNumber,
            String contractStatus
    ) {}

    public record TeamStatisticsResponse(
            UUID teamId,
            long activeStaffCount,
            long activeRosterCount,
            long activeContractCount,
            long competitionEntryCount
    ) {}
}
