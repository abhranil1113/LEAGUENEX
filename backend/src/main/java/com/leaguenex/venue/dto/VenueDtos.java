package com.leaguenex.venue.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class VenueDtos {

    private VenueDtos() {}

    public record VenueRequest(
            UUID organizationId,
            @NotBlank @Size(max = 180) String name,
            @Size(max = 40) String venueType,
            @Size(max = 200) String addressLine1,
            @Size(max = 200) String addressLine2,
            @Size(max = 100) String city,
            @Size(max = 100) String region,
            @Size(max = 30) String postalCode,
            @Pattern(regexp = "^[A-Z]{2}$", message = "countryCode must be 2 uppercase ISO-2 letters") String countryCode,
            @Size(max = 80) String timezone,
            @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
            @Min(0) Integer capacity
    ) {}

    public record StatusRequest(@NotBlank String status) {}

    public record VenueResponse(
            UUID id,
            UUID organizationId,
            String name,
            String venueType,
            String addressLine1,
            String addressLine2,
            String city,
            String region,
            String postalCode,
            String countryCode,
            String timezone,
            BigDecimal latitude,
            BigDecimal longitude,
            Integer capacity,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record AvailabilityRequest(
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            String availabilityStatus,
            @Size(max = 255) String reason
    ) {}

    public record AvailabilityResponse(
            UUID id,
            UUID venueId,
            Instant startsAt,
            Instant endsAt,
            String availabilityStatus,
            String reason,
            Instant createdAt
    ) {}
}
