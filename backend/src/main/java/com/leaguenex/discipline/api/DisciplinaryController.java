package com.leaguenex.discipline.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.discipline.application.DisciplinaryService;
import com.leaguenex.discipline.dto.DisciplinaryDtos.ActionRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.AppealDecisionRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.AppealRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.AssignCaseRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseResponse;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseStatusRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.ServeSuspensionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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

@RestController
@RequestMapping("/api/v1/discipline")
@Tag(name = "Discipline", description = "Disciplinary cases, sanctions/actions, suspension serving, and appeals")
public class DisciplinaryController {

    private final DisciplinaryService disciplinaryService;

    public DisciplinaryController(DisciplinaryService disciplinaryService) {
        this.disciplinaryService = disciplinaryService;
    }

    // ── 16.1 Cases ───────────────────────────────────────────────
    @GetMapping("/cases")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "List disciplinary cases", description = "Paginated, scoped list of disciplinary cases")
    public ApiResponse<PageResponse<CaseResponse>> listCases(
            Authentication auth,
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) String subjectType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID athleteId,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) UUID clubId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(disciplinaryService.listCases(auth, competitionId, subjectType, status, athleteId, teamId, clubId, pageable));
    }

    @PostMapping("/cases")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Create disciplinary case", description = "Creates a new disciplinary case (supports Idempotency-Key)")
    public ApiResponse<CaseResponse> createCase(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CaseRequest req
    ) {
        return ApiResponse.ok("Disciplinary case created", disciplinaryService.createCase(auth, req, idempotencyKey));
    }

    @GetMapping("/cases/{caseId}")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Get disciplinary case", description = "Retrieves a disciplinary case by ID")
    public ApiResponse<CaseResponse> getCase(Authentication auth, @PathVariable UUID caseId) {
        return ApiResponse.ok(disciplinaryService.getCase(auth, caseId));
    }

    @PutMapping("/cases/{caseId}")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Update disciplinary case", description = "Updates a disciplinary case")
    public ApiResponse<CaseResponse> updateCase(
            Authentication auth,
            @PathVariable UUID caseId,
            @Valid @RequestBody CaseRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.updateCase(auth, caseId, req));
    }

    @PatchMapping("/cases/{caseId}/status")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Update disciplinary case status", description = "Updates case status")
    public ApiResponse<CaseResponse> updateCaseStatus(
            Authentication auth,
            @PathVariable UUID caseId,
            @Valid @RequestBody CaseStatusRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.updateCaseStatus(auth, caseId, req.status()));
    }

    @PatchMapping("/cases/{caseId}/assign")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Assign disciplinary case", description = "Assigns a case to a reviewer/investigator")
    public ApiResponse<CaseResponse> assignCase(
            Authentication auth,
            @PathVariable UUID caseId,
            @Valid @RequestBody AssignCaseRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.assignCase(auth, caseId, req.assignedTo()));
    }

    // ── 16.2 Actions ─────────────────────────────────────────────
    @GetMapping("/cases/{caseId}/actions")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "List case actions", description = "Lists sanctions/actions issued for a disciplinary case")
    public ApiResponse<List<Map<String, Object>>> listActions(Authentication auth, @PathVariable UUID caseId) {
        return ApiResponse.ok(disciplinaryService.listActions(auth, caseId));
    }

    @PostMapping("/cases/{caseId}/actions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Issue disciplinary action", description = "Issues a warning, fine, suspension, or sanction (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> createAction(
            Authentication auth,
            @PathVariable UUID caseId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ActionRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.createAction(auth, caseId, req, idempotencyKey));
    }

    @PutMapping("/actions/{actionId}")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Update disciplinary action", description = "Updates an existing disciplinary action")
    public ApiResponse<Map<String, Object>> updateAction(
            Authentication auth,
            @PathVariable UUID actionId,
            @Valid @RequestBody ActionRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.updateAction(auth, actionId, req));
    }

    @DeleteMapping("/actions/{actionId}")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Delete disciplinary action", description = "Deletes an action only if no suspension_serving rows exist")
    public ApiResponse<Void> deleteAction(Authentication auth, @PathVariable UUID actionId) {
        disciplinaryService.deleteAction(auth, actionId);
        return ApiResponse.okMessage("Disciplinary action deleted");
    }

    // ── 16.3 Suspension Serving ──────────────────────────────────
    @GetMapping("/actions/{actionId}/suspensions")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Get suspension serving summary", description = "Shows total, served, and remaining suspension matches")
    public ApiResponse<Map<String, Object>> getActionSuspensions(Authentication auth, @PathVariable UUID actionId) {
        return ApiResponse.ok(disciplinaryService.getActionSuspensions(auth, actionId));
    }

    @PostMapping("/actions/{actionId}/suspensions/serve")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Record served suspension match", description = "Marks a match as served under a suspension action")
    public ApiResponse<Map<String, Object>> serveSuspension(
            Authentication auth,
            @PathVariable UUID actionId,
            @Valid @RequestBody ServeSuspensionRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.serveSuspension(auth, actionId, req));
    }

    @GetMapping("/athletes/{athleteId}/active-suspensions")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete active suspensions", description = "Returns unserved suspensions blocking athlete lineup participation")
    public ApiResponse<List<Map<String, Object>>> getActiveSuspensions(
            Authentication auth,
            @PathVariable UUID athleteId
    ) {
        return ApiResponse.ok(disciplinaryService.getActiveSuspensionsForAthlete(auth, athleteId));
    }

    // ── 16.4 Appeals ─────────────────────────────────────────────
    @GetMapping("/cases/{caseId}/appeals")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "List case appeals", description = "Lists appeals submitted for a disciplinary case")
    public ApiResponse<List<Map<String, Object>>> listAppeals(Authentication auth, @PathVariable UUID caseId) {
        return ApiResponse.ok(disciplinaryService.listAppeals(auth, caseId));
    }

    @PostMapping("/cases/{caseId}/appeals")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Submit appeal", description = "Submits an appeal for a disciplinary case (supports Idempotency-Key)")
    public ApiResponse<Map<String, Object>> submitAppeal(
            Authentication auth,
            @PathVariable UUID caseId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody AppealRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.submitAppeal(auth, caseId, req, idempotencyKey));
    }

    @PatchMapping("/appeals/{appealId}/decision")
    @PreAuthorize("hasAuthority('DISCIPLINE_MANAGE')")
    @Operation(summary = "Decide appeal", description = "Records the decision status and outcome for an appeal")
    public ApiResponse<Map<String, Object>> decideAppeal(
            Authentication auth,
            @PathVariable UUID appealId,
            @Valid @RequestBody AppealDecisionRequest req
    ) {
        return ApiResponse.ok(disciplinaryService.decideAppeal(auth, appealId, req));
    }
}
