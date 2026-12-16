package com.leaguenex.transfer.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class TransferDtos {

    private TransferDtos() {}

    public record CreateTransferRequest(
            @NotNull UUID athleteId,
            @NotNull UUID fromTeamId,
            @NotNull UUID toTeamId,
            String transferType,
            UUID transferWindowId,
            LocalDate proposedStartDate,
            LocalDate proposedEndDate,
            @DecimalMin("0.00") BigDecimal transferFee,
            @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be 3 uppercase ISO-4217 letters") String currency,
            String notes
    ) {}

    public record RejectTransferRequest(@NotBlank String reason) {}

    public record TransferResponse(
            UUID id,
            UUID athleteId,
            UUID fromTeamId,
            UUID toTeamId,
            UUID sportId,
            UUID transferWindowId,
            String transferType,
            String status,
            UUID requestedBy,
            UUID reviewedBy,
            Instant requestedAt,
            Instant reviewedAt,
            Instant completedAt,
            LocalDate proposedStartDate,
            LocalDate proposedEndDate,
            BigDecimal transferFee,
            String currency,
            String notes
    ) {}

    public record TransferApprovalResponse(
            UUID id,
            UUID transferId,
            String action,
            UUID actionBy,
            String comments,
            Instant createdAt
    ) {}

    public record TransferHistoryResponse(
            UUID id,
            UUID transferId,
            String fromStatus,
            String toStatus,
            String reason,
            UUID changedBy,
            Instant changedAt
    ) {}
}
