package com.leaguenex.registration.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.registration.application.ContractService;
import com.leaguenex.registration.dto.ContractDtos.ContractDocumentResponse;
import com.leaguenex.registration.dto.ContractDtos.ContractResponse;
import com.leaguenex.registration.dto.ContractDtos.CreateContractRequest;
import com.leaguenex.registration.dto.ContractDtos.TerminateContractRequest;
import com.leaguenex.registration.dto.ContractDtos.UpdateContractRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/contracts")
@Tag(name = "Contracts", description = "Player contract lifecycle, activation, termination, and document management")
public class ContractController {

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "List contracts", description = "Paginated, scoped list of player contracts filtered by athlete, team, and status")
    public ApiResponse<PageResponse<ContractResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID athleteId,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(contractService.list(auth, athleteId, teamId, status, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Create contract", description = "Creates a player contract in DRAFT status (supports Idempotency-Key)")
    public ApiResponse<ContractResponse> create(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateContractRequest req
    ) {
        return ApiResponse.ok("Contract created", contractService.create(auth, req, idempotencyKey));
    }

    @GetMapping("/{contractId}")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get contract details", description = "Retrieves a player contract if the user has scoped access")
    public ApiResponse<ContractResponse> get(Authentication auth, @PathVariable UUID contractId) {
        return ApiResponse.ok(contractService.get(auth, contractId));
    }

    @PutMapping("/{contractId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update draft contract", description = "Updates a contract while in DRAFT status")
    public ApiResponse<ContractResponse> update(
            Authentication auth,
            @PathVariable UUID contractId,
            @Valid @RequestBody UpdateContractRequest req
    ) {
        return ApiResponse.ok(contractService.update(auth, contractId, req));
    }

    @PatchMapping("/{contractId}/activate")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Activate contract", description = "Transitions a DRAFT contract to ACTIVE while preventing overlapping active contracts")
    public ApiResponse<ContractResponse> activate(Authentication auth, @PathVariable UUID contractId) {
        return ApiResponse.ok(contractService.activate(auth, contractId));
    }

    @PatchMapping("/{contractId}/terminate")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Terminate contract", description = "Transitions an ACTIVE contract to TERMINATED and records an audit log")
    public ApiResponse<ContractResponse> terminate(
            Authentication auth,
            @PathVariable UUID contractId,
            @Valid @RequestBody TerminateContractRequest req
    ) {
        return ApiResponse.ok(contractService.terminate(auth, contractId, req.reason()));
    }

    @PostMapping(value = "/{contractId}/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Upload contract document", description = "Uploads a contract document to storage and links it via file_uploads")
    public ApiResponse<ContractDocumentResponse> uploadDocument(
            Authentication auth,
            @PathVariable UUID contractId,
            @RequestParam("file") MultipartFile file
    ) {
        return ApiResponse.ok(contractService.uploadDocument(auth, contractId, file));
    }

    @GetMapping("/{contractId}/document")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get contract document metadata", description = "Retrieves metadata for the document attached to a contract")
    public ApiResponse<ContractDocumentResponse> getDocument(
            Authentication auth,
            @PathVariable UUID contractId
    ) {
        return ApiResponse.ok(contractService.getDocument(auth, contractId));
    }
}
