package com.leaguenex.discipline.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.discipline.application.DisciplinaryService;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseResponse;
import com.leaguenex.discipline.dto.DisciplinaryDtos.RefereeReportRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Referee Reports", description = "Official match reports and disciplinary case escalation")
public class RefereeReportController {

    private final DisciplinaryService disciplinaryService;

    public RefereeReportController(DisciplinaryService disciplinaryService) {
        this.disciplinaryService = disciplinaryService;
    }

    @GetMapping("/matches/{matchId}/referee-reports")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "List match referee reports", description = "Lists official referee reports submitted for a match")
    public ApiResponse<List<Map<String, Object>>> listByMatch(Authentication auth, @PathVariable UUID matchId) {
        return ApiResponse.ok(disciplinaryService.listRefereeReports(auth, matchId));
    }

    @PostMapping("/matches/{matchId}/referee-reports")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATCH_OPERATE')")
    @Operation(summary = "Submit referee report", description = "Submits a referee report for a match (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> create(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RefereeReportRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.createRefereeReport(auth, matchId, req, idempotencyKey));
    }

    @GetMapping("/referee-reports/{reportId}")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Get referee report", description = "Retrieves a referee match report by ID")
    public ApiResponse<Map<String, Object>> get(Authentication auth, @PathVariable UUID reportId) {
        return ApiResponse.ok(disciplinaryService.getRefereeReport(auth, reportId));
    }

    @PostMapping("/referee-reports/{reportId}/create-case")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Create disciplinary case from report", description = "Spawns a disciplinary case and links it to the referee report")
    public ApiResponse<CaseResponse> createCaseFromReport(
            Authentication auth,
            @PathVariable UUID reportId,
            @Valid @RequestBody CaseRequest req
    ) {
        return ApiResponse.ok("Disciplinary case created from report", disciplinaryService.createCaseFromReport(auth, reportId, req));
    }
}
