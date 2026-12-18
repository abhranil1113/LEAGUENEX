package com.leaguenex.sponsor.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.sponsor.application.SponsorAdService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Sponsors & Advertisements", description = "League-level advertisement slots (max 3), sponsor packages, and analytics")
public class SponsorAdController {

    private final SponsorAdService service;

    public SponsorAdController(SponsorAdService service) {
        this.service = service;
    }

    @GetMapping("/public/advertisements")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> publicAds(@RequestParam(required = false) UUID leagueId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicActiveAdvertisements(leagueId)));
    }

    @GetMapping("/league-admin/leagues/{leagueId}/advertisements")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAds(@PathVariable UUID leagueId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listLeagueAdvertisements(leagueId)));
    }

    @PostMapping("/league-admin/leagues/{leagueId}/advertisements/upload")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadAd(
            @PathVariable UUID leagueId,
            @RequestParam(required = false) String title,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.ok(service.uploadAdvertisementImage(leagueId, title, file)));
    }

    @PostMapping("/league-admin/leagues/{leagueId}/advertisements")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAd(
            @PathVariable UUID leagueId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createAdvertisement(
                leagueId,
                body.get("title") != null ? String.valueOf(body.get("title")) : null,
                String.valueOf(body.get("imageUrl")),
                body.get("imageMimeType") != null ? String.valueOf(body.get("imageMimeType")) : null,
                body.get("imageSizeBytes") != null ? Long.valueOf(String.valueOf(body.get("imageSizeBytes"))) : null
        )));
    }

    @PatchMapping("/league-admin/advertisements/{adId}")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateAd(
            @PathVariable UUID adId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateAdvertisement(
                adId,
                body.get("title") != null ? String.valueOf(body.get("title")) : null,
                body.get("imageUrl") != null ? String.valueOf(body.get("imageUrl")) : null,
                body.get("isActive") != null ? Boolean.valueOf(String.valueOf(body.get("isActive"))) : null
        )));
    }

    @DeleteMapping("/league-admin/advertisements/{adId}")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteAd(@PathVariable UUID adId) {
        service.deleteAdvertisement(adId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("deleted", true)));
    }

    @GetMapping("/league-admin/leagues/{leagueId}/sponsors")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSponsors(@PathVariable UUID leagueId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listSponsors(leagueId)));
    }

    @PostMapping("/league-admin/leagues/{leagueId}/sponsors")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSponsor(
            @PathVariable UUID leagueId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createSponsor(
                leagueId,
                String.valueOf(body.get("name")),
                body.get("logoUrl") != null ? String.valueOf(body.get("logoUrl")) : null,
                String.valueOf(body.getOrDefault("packageTier", "OFFICIAL_PARTNER")),
                body.get("contractAmount") != null ? new BigDecimal(String.valueOf(body.get("contractAmount"))) : BigDecimal.ZERO,
                LocalDate.parse(String.valueOf(body.get("contractStartDate"))),
                LocalDate.parse(String.valueOf(body.get("contractEndDate"))),
                body.get("renewalNotes") != null ? String.valueOf(body.get("renewalNotes")) : null
        )));
    }

    @GetMapping("/league-admin/leagues/{leagueId}/sponsor-analytics")
    @PreAuthorize("hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> analytics(@PathVariable UUID leagueId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSponsorAndAdAnalytics(leagueId)));
    }
}
