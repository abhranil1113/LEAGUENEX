package com.leaguenex.club.api;

import com.leaguenex.club.application.SquadRosterService;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/squad-roster")
@Tag(name = "Advanced Squad & Roster Management", description = "Squad registration limits, contract expiry alerts, and roster change requests")
public class SquadRosterController {

    private final SquadRosterService service;

    public SquadRosterController(SquadRosterService service) {
        this.service = service;
    }

    @PutMapping("/competitions/{competitionId}/rules")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> setSquadRule(
            @PathVariable UUID competitionId,
            @RequestParam(defaultValue = "11") int minSquadSize,
            @RequestParam(defaultValue = "30") int maxSquadSize) {
        return ApiResponse.ok(service.setSquadRule(competitionId, minSquadSize, maxSquadSize));
    }

    @GetMapping("/teams/{teamId}/validate")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN') or hasRole('CLUB_ADMIN') or hasRole('COACH')")
    public ApiResponse<Map<String, Object>> validateTeamSquad(
            @PathVariable UUID teamId, @RequestParam UUID competitionId) {
        return ApiResponse.ok(service.validateTeamSquad(teamId, competitionId));
    }

    @GetMapping("/clubs/{clubId}/expiring-contracts")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> getExpiringContracts(
            @PathVariable UUID clubId, @RequestParam(defaultValue = "30") int daysAhead) {
        return ApiResponse.ok(service.getExpiringContracts(clubId, daysAhead));
    }

    @PostMapping("/teams/{teamId}/changes")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLUB_ADMIN') or hasRole('COACH')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitRosterChange(
            Authentication auth, @PathVariable UUID teamId, @RequestBody Map<String, String> body) {
        UUID athleteId = UUID.fromString(String.valueOf(body.get("athleteId")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.submitRosterChange(auth, teamId, athleteId, body.get("changeType"), body.get("reason"))));
    }

    @GetMapping("/teams/{teamId}/changes")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN') or hasRole('CLUB_ADMIN') or hasRole('COACH')")
    public ApiResponse<List<Map<String, Object>>> listRosterChanges(@PathVariable UUID teamId) {
        return ApiResponse.ok(service.listRosterChanges(teamId));
    }

    @PatchMapping("/changes/{requestId}/review")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> reviewRosterChange(
            Authentication auth, @PathVariable UUID requestId, @RequestParam String decision) {
        return ApiResponse.ok(service.reviewRosterChange(auth, requestId, decision));
    }
}
