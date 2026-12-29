package com.leaguenex.club.api;

import com.leaguenex.club.application.ClubOperationsExtensionService;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/clubs/{clubId}/operations")
@Tag(name = "Advanced Club Management", description = "Club staff directory, compliance documents, and financial summary")
public class ClubOperationsExtensionController {

    private final ClubOperationsExtensionService service;

    public ClubOperationsExtensionController(ClubOperationsExtensionService service) {
        this.service = service;
    }

    @PostMapping("/staff")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createStaff(
            @PathVariable UUID clubId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createStaffProfile(clubId, body)));
    }

    @GetMapping("/staff")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listStaff(@PathVariable UUID clubId) {
        return ApiResponse.ok(service.listStaffProfiles(clubId));
    }

    @PostMapping("/compliance-documents")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitDocument(
            @PathVariable UUID clubId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitComplianceDocument(clubId, body)));
    }

    @GetMapping("/compliance-documents")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listDocuments(@PathVariable UUID clubId) {
        return ApiResponse.ok(service.listComplianceDocuments(clubId));
    }

    @PatchMapping("/compliance-documents/{documentId}/review")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> reviewDocument(
            @PathVariable UUID clubId, @PathVariable UUID documentId, @RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.reviewComplianceDocument(documentId, body.get("status"), body.get("remarks")));
    }

    @GetMapping("/financial-summary")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN')")
    public ApiResponse<Map<String, Object>> getFinancialSummary(@PathVariable UUID clubId) {
        return ApiResponse.ok(service.getClubFinancialSummary(clubId));
    }
}
