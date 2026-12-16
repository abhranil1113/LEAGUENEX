package com.leaguenex.competition.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.competition.application.CompetitionFormatService;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CompetitionFormatResponse;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CreateCompetitionFormatRequest;
import com.leaguenex.competition.dto.CompetitionFormatDtos.UpdateCompetitionFormatRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/competition-formats")
@Tag(name = "Competition Formats", description = "Sport-specific competition format templates and rules configuration")
public class CompetitionFormatController {

    private final CompetitionFormatService formatService;

    public CompetitionFormatController(CompetitionFormatService formatService) {
        this.formatService = formatService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List competition formats", description = "Paginated list of competition formats filtered by sportId, formatType, and isActive")
    public ApiResponse<PageResponse<CompetitionFormatResponse>> list(
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) String formatType,
            @RequestParam(required = false) Boolean isActive,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(formatService.list(sportId, formatType, isActive, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Create competition format", description = "Creates a new competition format for an active sport with validated JSON config")
    public ApiResponse<CompetitionFormatResponse> create(
            Authentication auth,
            @Valid @RequestBody CreateCompetitionFormatRequest req
    ) {
        return ApiResponse.ok("Competition format created", formatService.create(auth, req));
    }

    @GetMapping("/{formatId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get competition format", description = "Retrieves a competition format by ID")
    public ApiResponse<CompetitionFormatResponse> get(@PathVariable UUID formatId) {
        return ApiResponse.ok(formatService.get(formatId));
    }

    @PutMapping("/{formatId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update competition format", description = "Updates competition format metadata and configuration while protecting active competitions")
    public ApiResponse<CompetitionFormatResponse> update(
            Authentication auth,
            @PathVariable UUID formatId,
            @Valid @RequestBody UpdateCompetitionFormatRequest req
    ) {
        return ApiResponse.ok(formatService.update(auth, formatId, req));
    }

    @PatchMapping("/{formatId}/deactivate")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Deactivate competition format", description = "Marks a competition format as inactive")
    public ApiResponse<CompetitionFormatResponse> deactivate(Authentication auth, @PathVariable UUID formatId) {
        return ApiResponse.ok(formatService.deactivate(auth, formatId));
    }
}
