package com.leaguenex.registration.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ContractDtos {

    private ContractDtos() {}

    public record CreateContractRequest(
            @NotNull UUID athleteId,
            @NotNull UUID teamId,
            @NotBlank @Size(max = 80) String contractNumber,
            @NotNull LocalDate startDate,
            LocalDate endDate,
            @DecimalMin("0.00") BigDecimal compensationAmount,
            @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be 3 uppercase ISO-4217 letters") String currency
    ) {}

    public record UpdateContractRequest(
            @NotBlank @Size(max = 80) String contractNumber,
            @NotNull LocalDate startDate,
            LocalDate endDate,
            @DecimalMin("0.00") BigDecimal compensationAmount,
            @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be 3 uppercase ISO-4217 letters") String currency
    ) {}

    public record TerminateContractRequest(@NotBlank String reason) {}

    public record ContractResponse(
            UUID id,
            UUID athleteId,
            UUID teamId,
            String contractNumber,
            LocalDate startDate,
            LocalDate endDate,
            String contractStatus,
            BigDecimal compensationAmount,
            String currency,
            String documentStorageKey,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record ContractDocumentResponse(
            UUID contractId,
            String storageKey,
            String originalFilename,
            String mimeType,
            Long sizeBytes,
            String checksumSha256,
            Instant uploadedAt
    ) {}
}
