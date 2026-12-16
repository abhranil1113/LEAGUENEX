package com.leaguenex.league.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.league.application.TransferWindowService;
import com.leaguenex.league.dto.LeagueDtos.CreateTransferWindowRequest;
import com.leaguenex.league.dto.LeagueDtos.TransferWindowResponse;
import com.leaguenex.league.dto.LeagueDtos.UpdateTransferWindowRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/leagues/{leagueId}/transfer-windows")
@Tag(name = "Transfer Windows", description = "League transfer window configuration and activation")
public class TransferWindowController {

    private final TransferWindowService transferWindowService;

    public TransferWindowController(TransferWindowService transferWindowService) {
        this.transferWindowService = transferWindowService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List transfer windows", description = "Lists paginated transfer windows for a league")
    public ApiResponse<PageResponse<TransferWindowResponse>> list(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(transferWindowService.list(auth, leagueId, pageable));
    }

    @GetMapping("/{windowId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get transfer window", description = "Retrieves a single transfer window belonging to the league")
    public ApiResponse<TransferWindowResponse> get(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID windowId
    ) {
        return ApiResponse.ok(transferWindowService.get(auth, leagueId, windowId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Create transfer window", description = "Creates a transfer window with validated timestamps and season linkage")
    public ApiResponse<TransferWindowResponse> create(
            Authentication auth,
            @PathVariable UUID leagueId,
            @Valid @RequestBody CreateTransferWindowRequest req
    ) {
        return ApiResponse.ok("Transfer window created", transferWindowService.create(auth, leagueId, req));
    }

    @PutMapping("/{windowId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update transfer window", description = "Updates a transfer window's name, type, timestamps, and optional season")
    public ApiResponse<TransferWindowResponse> update(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID windowId,
            @Valid @RequestBody UpdateTransferWindowRequest req
    ) {
        return ApiResponse.ok(transferWindowService.update(auth, leagueId, windowId, req));
    }

    @PatchMapping("/{windowId}/activate")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Activate transfer window", description = "Marks a transfer window as active")
    public ApiResponse<TransferWindowResponse> activate(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID windowId
    ) {
        return ApiResponse.ok(transferWindowService.setActive(auth, leagueId, windowId, true));
    }

    @PatchMapping("/{windowId}/deactivate")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Deactivate transfer window", description = "Marks a transfer window as inactive")
    public ApiResponse<TransferWindowResponse> deactivate(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID windowId
    ) {
        return ApiResponse.ok(transferWindowService.setActive(auth, leagueId, windowId, false));
    }
}
