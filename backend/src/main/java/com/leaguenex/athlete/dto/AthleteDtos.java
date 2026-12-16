package com.leaguenex.athlete.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class AthleteDtos {

    private AthleteDtos() {}

    public record CreateAthleteRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Size(max = 180) String displayName,
            @Past LocalDate dateOfBirth,
            String gender,
            @Pattern(regexp = "^[A-Z]{2}$", message = "nationality must be 2 uppercase ISO-2 letters") String nationality,
            @Email @Size(max = 320) String email,
            @Size(max = 30) String phoneNumber,
            String profileImageUrl
    ) {}

    public record UpdateAthleteRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Size(max = 180) String displayName,
            @Past LocalDate dateOfBirth,
            String gender,
            @Pattern(regexp = "^[A-Z]{2}$", message = "nationality must be 2 uppercase ISO-2 letters") String nationality,
            @Email @Size(max = 320) String email,
            @Size(max = 30) String phoneNumber,
            String profileImageUrl
    ) {}

    public record StatusRequest(@NotBlank String status) {}

    public record AthleteResponse(
            UUID id,
            String firstName,
            String lastName,
            String displayName,
            LocalDate dateOfBirth,
            String gender,
            String nationality,
            String email,
            String phoneNumber,
            String profileImageUrl,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record CreateSportProfileRequest(
            @NotNull UUID sportId,
            @Size(max = 100) String externalRegistrationNumber,
            @Size(max = 80) String primaryPosition,
            @Size(max = 80) String secondaryPosition,
            String dominantSide,
            @DecimalMin("0.01") @DecimalMax("299.99") BigDecimal heightCm,
            @DecimalMin("0.01") @DecimalMax("399.99") BigDecimal weightKg,
            String sportMetadata
    ) {}

    public record UpdateSportProfileRequest(
            @Size(max = 100) String externalRegistrationNumber,
            @Size(max = 80) String primaryPosition,
            @Size(max = 80) String secondaryPosition,
            String dominantSide,
            @DecimalMin("0.01") @DecimalMax("299.99") BigDecimal heightCm,
            @DecimalMin("0.01") @DecimalMax("399.99") BigDecimal weightKg,
            String sportMetadata
    ) {}

    public record VerifyDocumentRequest(
            @NotBlank String decision,
            String rejectionReason
    ) {}

    public record UserLinkRequest(@NotNull UUID userId) {}

    public record UserLinkResponse(UUID athleteId, UUID userId, Instant linkedAt, UUID linkedBy) {}

    public record SelfUpdateAthleteRequest(
            @Size(max = 180) String displayName,
            @Size(max = 30) String phoneNumber,
            String profileImageUrl
    ) {}
}
