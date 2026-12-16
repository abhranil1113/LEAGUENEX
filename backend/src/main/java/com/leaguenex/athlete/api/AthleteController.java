package com.leaguenex.athlete.api;

import com.leaguenex.athlete.application.AthleteService;
import com.leaguenex.athlete.dto.AthleteDtos.AthleteResponse;
import com.leaguenex.athlete.dto.AthleteDtos.CreateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.CreateSportProfileRequest;
import com.leaguenex.athlete.dto.AthleteDtos.StatusRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UpdateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UpdateSportProfileRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UserLinkRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UserLinkResponse;
import com.leaguenex.athlete.dto.AthleteDtos.VerifyDocumentRequest;
import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/athletes")
@Tag(name = "Athletes", description = "Athlete profiles, sport profiles, documents, user links, and derived views")
public class AthleteController {

    private final AthleteService athleteService;

    public AthleteController(AthleteService athleteService) {
        this.athleteService = athleteService;
    }

    // ── 6.1 Core Athlete CRUD ────────────────────────────────────
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Create athlete", description = "Creates a new athlete profile")
    public ApiResponse<AthleteResponse> create(@Valid @RequestBody CreateAthleteRequest req) {
        return ApiResponse.ok("Athlete created", athleteService.create(req));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "List athletes", description = "Paginated, scoped list of athletes with status, sport, team, club, nationality, and name search filters")
    public ApiResponse<PageResponse<AthleteResponse>> list(
            Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID sportId,
            @RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) UUID clubId,
            @RequestParam(required = false) String nationality,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(athleteService.list(auth, status, sportId, teamId, clubId, nationality, q, pageable));
    }

    @GetMapping("/{athleteId}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete details", description = "Retrieves an athlete record if the user has scoped access")
    public ApiResponse<AthleteResponse> get(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.get(auth, athleteId));
    }

    @PutMapping("/{athleteId}")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Update athlete", description = "Updates an athlete's personal details")
    public ApiResponse<AthleteResponse> update(
            Authentication auth,
            @PathVariable UUID athleteId,
            @Valid @RequestBody UpdateAthleteRequest req
    ) {
        return ApiResponse.ok(athleteService.update(auth, athleteId, req));
    }

    @PatchMapping("/{athleteId}/status")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Update athlete status", description = "Updates athlete status (ACTIVE, INACTIVE, SUSPENDED, RETIRED)")
    public ApiResponse<AthleteResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID athleteId,
            @Valid @RequestBody StatusRequest req
    ) {
        return ApiResponse.ok(athleteService.updateStatus(auth, athleteId, req.status()));
    }

    @DeleteMapping("/{athleteId}")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Retire athlete", description = "Soft-archives an athlete by setting status to RETIRED")
    public ApiResponse<Void> retire(Authentication auth, @PathVariable UUID athleteId) {
        athleteService.retire(auth, athleteId);
        return ApiResponse.okMessage("Athlete retired");
    }

    // ── 6.2 Sport Profiles ───────────────────────────────────────
    @GetMapping("/{athleteId}/sport-profiles")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "List athlete sport profiles", description = "Lists all sport-specific profiles for an athlete")
    public ApiResponse<List<Map<String, Object>>> listSportProfiles(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.listSportProfiles(auth, athleteId));
    }

    @PostMapping("/{athleteId}/sport-profiles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Create sport profile", description = "Creates a sport-specific profile for an athlete")
    public ApiResponse<Map<String, Object>> createSportProfile(
            Authentication auth,
            @PathVariable UUID athleteId,
            @Valid @RequestBody CreateSportProfileRequest req
    ) {
        return ApiResponse.ok(athleteService.createSportProfile(auth, athleteId, req));
    }

    @GetMapping("/{athleteId}/sport-profiles/{sportCode}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete sport profile", description = "Retrieves an athlete's profile for a specific sport")
    public ApiResponse<Map<String, Object>> getSportProfile(
            Authentication auth,
            @PathVariable UUID athleteId,
            @PathVariable String sportCode
    ) {
        return ApiResponse.ok(athleteService.getSportProfile(auth, athleteId, sportCode));
    }

    @PutMapping("/{athleteId}/sport-profiles/{sportCode}")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Update athlete sport profile", description = "Updates an athlete's sport-specific profile")
    public ApiResponse<Map<String, Object>> updateSportProfile(
            Authentication auth,
            @PathVariable UUID athleteId,
            @PathVariable String sportCode,
            @Valid @RequestBody UpdateSportProfileRequest req
    ) {
        return ApiResponse.ok(athleteService.updateSportProfile(auth, athleteId, sportCode, req));
    }

    @DeleteMapping("/{athleteId}/sport-profiles/{sportCode}")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Delete athlete sport profile", description = "Removes a sport-specific profile for an athlete")
    public ApiResponse<Void> deleteSportProfile(
            Authentication auth,
            @PathVariable UUID athleteId,
            @PathVariable String sportCode
    ) {
        athleteService.deleteSportProfile(auth, athleteId, sportCode);
        return ApiResponse.okMessage("Sport profile deleted");
    }

    // ── 6.3 Documents ────────────────────────────────────────────
    @GetMapping("/{athleteId}/documents")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "List athlete documents", description = "Lists documents for an athlete with optional verificationStatus and documentType filters")
    public ApiResponse<List<Map<String, Object>>> listDocuments(
            Authentication auth,
            @PathVariable UUID athleteId,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(required = false) String documentType
    ) {
        return ApiResponse.ok(athleteService.listDocuments(auth, athleteId, verificationStatus, documentType));
    }

    @PostMapping(value = "/{athleteId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Upload athlete document", description = "Persists file to storage, records file_uploads metadata, and creates athlete_documents row")
    public ApiResponse<Map<String, Object>> uploadDocument(
            Authentication auth,
            @PathVariable UUID athleteId,
            @RequestParam("file") MultipartFile file,
            @RequestParam("documentType") String documentType,
            @RequestParam(required = false) LocalDate issuedAt,
            @RequestParam(required = false) LocalDate expiresAt
    ) {
        return ApiResponse.ok(athleteService.uploadDocument(auth, athleteId, file, documentType, issuedAt, expiresAt));
    }

    @GetMapping("/{athleteId}/documents/{documentId}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete document", description = "Retrieves document metadata for an athlete")
    public ApiResponse<Map<String, Object>> getDocument(
            Authentication auth,
            @PathVariable UUID athleteId,
            @PathVariable UUID documentId
    ) {
        return ApiResponse.ok(athleteService.getDocument(auth, athleteId, documentId));
    }

    @PatchMapping("/{athleteId}/documents/{documentId}/verify")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Verify or reject athlete document", description = "Sets document verification_status to VERIFIED or REJECTED")
    public ApiResponse<Map<String, Object>> verifyDocument(
            Authentication auth,
            @PathVariable UUID athleteId,
            @PathVariable UUID documentId,
            @Valid @RequestBody VerifyDocumentRequest req
    ) {
        return ApiResponse.ok(athleteService.verifyDocument(auth, athleteId, documentId, req));
    }

    @DeleteMapping("/{athleteId}/documents/{documentId}")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Operation(summary = "Delete athlete document", description = "Deletes document record and writes an audit log entry")
    public ApiResponse<Void> deleteDocument(
            Authentication auth,
            @PathVariable UUID athleteId,
            @PathVariable UUID documentId
    ) {
        athleteService.deleteDocument(auth, athleteId, documentId);
        return ApiResponse.okMessage("Athlete document deleted");
    }

    // ── 6.4 User Link + Derived Views ────────────────────────────
    @GetMapping("/{athleteId}/user-link")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get linked user", description = "Returns the user account linked to this athlete")
    public ApiResponse<UserLinkResponse> getUserLink(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getUserLink(auth, athleteId));
    }

    @PostMapping("/{athleteId}/user-link")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Link user to athlete", description = "Links a platform user account to an athlete record")
    public ApiResponse<UserLinkResponse> linkUser(
            Authentication auth,
            @PathVariable UUID athleteId,
            @Valid @RequestBody UserLinkRequest req
    ) {
        return ApiResponse.ok(athleteService.linkUser(auth, athleteId, req.userId()));
    }

    @DeleteMapping("/{athleteId}/user-link")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Unlink user from athlete", description = "Removes the user account link from an athlete record")
    public ApiResponse<Void> unlinkUser(@PathVariable UUID athleteId) {
        athleteService.unlinkUser(athleteId);
        return ApiResponse.okMessage("User unlinked");
    }

    @GetMapping("/{athleteId}/registrations")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete registrations", description = "Lists registration history across competitions")
    public ApiResponse<List<Map<String, Object>>> getRegistrations(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getRegistrations(auth, athleteId));
    }

    @GetMapping("/{athleteId}/contracts")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete contracts", description = "Lists scoped contracts for an athlete")
    public ApiResponse<List<Map<String, Object>>> getContracts(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getContracts(auth, athleteId));
    }

    @GetMapping("/{athleteId}/transfers")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete transfers", description = "Lists transfer history for an athlete")
    public ApiResponse<List<Map<String, Object>>> getTransfers(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getTransfers(auth, athleteId));
    }

    @GetMapping("/{athleteId}/statistics")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete competition statistics", description = "Lists competition-level statistics for an athlete")
    public ApiResponse<List<Map<String, Object>>> getStatistics(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getStatistics(auth, athleteId));
    }

    @GetMapping("/{athleteId}/statistics/matches")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete match statistics", description = "Lists per-match statistics for an athlete")
    public ApiResponse<List<Map<String, Object>>> getMatchStatistics(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getMatchStatistics(auth, athleteId));
    }

    @GetMapping("/{athleteId}/rankings")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete rankings", description = "Lists rankings for an athlete across competitions")
    public ApiResponse<List<Map<String, Object>>> getRankings(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getRankings(auth, athleteId));
    }

    @GetMapping("/{athleteId}/disciplinary-cases")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete disciplinary cases", description = "Lists disciplinary cases involving an athlete")
    public ApiResponse<List<Map<String, Object>>> getDisciplinaryCases(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getDisciplinaryCases(auth, athleteId));
    }

    @GetMapping("/{athleteId}/suspensions")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    @Operation(summary = "Get athlete suspensions", description = "Lists active and served suspensions for an athlete")
    public ApiResponse<List<Map<String, Object>>> getSuspensions(Authentication auth, @PathVariable UUID athleteId) {
        return ApiResponse.ok(athleteService.getSuspensions(auth, athleteId));
    }
}
