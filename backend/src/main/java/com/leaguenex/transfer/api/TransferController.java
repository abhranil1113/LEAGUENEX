package com.leaguenex.transfer.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.transfer.application.TransferService;
import com.leaguenex.transfer.dto.TransferDtos.CreateTransferRequest;
import com.leaguenex.transfer.dto.TransferDtos.RejectTransferRequest;
import com.leaguenex.transfer.dto.TransferDtos.TransferApprovalResponse;
import com.leaguenex.transfer.dto.TransferDtos.TransferHistoryResponse;
import com.leaguenex.transfer.dto.TransferDtos.TransferResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
@Tag(name = "Transfers", description = "Player transfer state machine, approvals, completion, and history")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "List transfers", description = "Paginated, scoped list of player transfers with status, athlete, team, sport, and window filters")
    public ApiResponse<PageResponse<TransferResponse>> list(
            Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID athleteId,
            @RequestParam(required = false) UUID fromTeamId,
            @RequestParam(required = false) UUID toTeamId,
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) UUID windowId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(transferService.list(auth, status, athleteId, fromTeamId, toTeamId, sportId, windowId, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Create transfer request", description = "Creates a transfer in REQUESTED status after validating sport parity, active transfer uniqueness, and transfer window")
    public ApiResponse<TransferResponse> create(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest req
    ) {
        return ApiResponse.ok("Transfer requested", transferService.create(auth, req, idempotencyKey));
    }

    @GetMapping("/{transferId}")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get transfer details", description = "Retrieves a player transfer if the user has access to source or destination team")
    public ApiResponse<TransferResponse> get(Authentication auth, @PathVariable UUID transferId) {
        return ApiResponse.ok(transferService.get(auth, transferId));
    }

    @PostMapping("/{transferId}/submit")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Submit transfer for review", description = "Transitions REQUESTED -> UNDER_REVIEW")
    public ApiResponse<TransferResponse> submit(
            Authentication auth,
            @PathVariable UUID transferId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok(transferService.submit(auth, transferId, idempotencyKey));
    }

    @PostMapping("/{transferId}/approve")
    @PreAuthorize("hasAuthority('TRANSFER_REVIEW')")
    @Operation(summary = "Approve transfer", description = "Transitions UNDER_REVIEW -> APPROVED")
    public ApiResponse<TransferResponse> approve(
            Authentication auth,
            @PathVariable UUID transferId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok(transferService.approve(auth, transferId, idempotencyKey));
    }

    @PostMapping("/{transferId}/reject")
    @PreAuthorize("hasAuthority('TRANSFER_REVIEW')")
    @Operation(summary = "Reject transfer", description = "Transitions UNDER_REVIEW -> REJECTED with a required reason")
    public ApiResponse<TransferResponse> reject(
            Authentication auth,
            @PathVariable UUID transferId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RejectTransferRequest req
    ) {
        return ApiResponse.ok(transferService.reject(auth, transferId, req.reason(), idempotencyKey));
    }

    @PostMapping("/{transferId}/complete")
    @PreAuthorize("hasAuthority('TRANSFER_REVIEW')")
    @Operation(summary = "Complete transfer", description = "Transitions APPROVED -> COMPLETED, closes source contract, opens destination contract, and withdraws source registrations")
    public ApiResponse<TransferResponse> complete(
            Authentication auth,
            @PathVariable UUID transferId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ApiResponse.ok(transferService.complete(auth, transferId, idempotencyKey));
    }

    @PostMapping("/{transferId}/cancel")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Cancel transfer", description = "Cancels a REQUESTED, UNDER_REVIEW, or APPROVED transfer")
    public ApiResponse<TransferResponse> cancel(Authentication auth, @PathVariable UUID transferId) {
        return ApiResponse.ok(transferService.cancel(auth, transferId));
    }

    @GetMapping("/{transferId}/history")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get transfer history", description = "Returns system state-transition ledger from transfer_history")
    public ApiResponse<List<TransferHistoryResponse>> history(
            Authentication auth,
            @PathVariable UUID transferId
    ) {
        return ApiResponse.ok(transferService.getHistory(auth, transferId));
    }

    @GetMapping("/{transferId}/approvals")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get transfer approvals", description = "Returns human review actions from transfer_approvals")
    public ApiResponse<List<TransferApprovalResponse>> approvals(
            Authentication auth,
            @PathVariable UUID transferId
    ) {
        return ApiResponse.ok(transferService.getApprovals(auth, transferId));
    }
}
