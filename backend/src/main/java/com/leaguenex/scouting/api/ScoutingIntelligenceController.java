package com.leaguenex.scouting.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.scouting.application.ScoutingIntelligenceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/scouting")
@Tag(name = "AI Scouting Intelligence", description = "Explainable recruitment scoring, shortlists, athlete comparison, and criteria")
public class ScoutingIntelligenceController {

    private final ScoutingIntelligenceService service;

    public ScoutingIntelligenceController(ScoutingIntelligenceService service) {
        this.service = service;
    }

    @PostMapping("/recommendations/generate")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> generateRecommendations(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.generateRecommendations(auth, body)));
    }

    @GetMapping("/recommendations/{id}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRecommendation(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getRecommendation(id)));
    }

    @GetMapping("/recommendations")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listRecommendations(
            @RequestParam(required = false) UUID clubId,
            @RequestParam(required = false) UUID criteriaId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listRecommendations(clubId, criteriaId)));
    }

    @PostMapping("/shortlists")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createShortlist(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createShortlist(auth, body)));
    }

    @GetMapping("/shortlists/{id}")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getShortlist(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getShortlist(id)));
    }

    @PostMapping("/shortlists/{id}/athletes")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addAthleteToShortlist(
            @PathVariable UUID id, @RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.addAthleteToShortlist(id, UUID.fromString(body.get("athleteId")), body.get("notes"))));
    }

    @GetMapping("/athletes/compare")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> compareAthletes(
            @RequestParam List<UUID> athleteIds) {
        return ResponseEntity.ok(ApiResponse.ok(service.compareAthletes(athleteIds)));
    }

    @GetMapping("/athletes/{id}/explanation")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> explainAthlete(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.explainAthlete(id)));
    }

    @PostMapping("/criteria")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createCriteria(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createCriteria(auth, body)));
    }

    @GetMapping("/criteria/{id}")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCriteria(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getCriteria(id)));
    }

    @PutMapping("/criteria/{id}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateCriteria(
            @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateCriteria(id, body)));
    }
}
