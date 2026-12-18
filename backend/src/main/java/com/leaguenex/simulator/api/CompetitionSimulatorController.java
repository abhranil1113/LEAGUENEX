package com.leaguenex.simulator.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.simulator.application.CompetitionSimulatorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/competition-simulator")
@Tag(name = "What-If Competition Simulator", description = "Isolated hypothetical standings simulation and qualification outlook")
public class CompetitionSimulatorController {

    private final CompetitionSimulatorService service;

    public CompetitionSimulatorController(CompetitionSimulatorService service) {
        this.service = service;
    }

    @PostMapping("/scenarios")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createScenario(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createScenario(auth, body)));
    }

    @GetMapping("/scenarios")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listScenarios(
            @RequestParam(required = false) UUID competitionId,
            @RequestParam(required = false) UUID seasonId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listScenarios(competitionId, seasonId)));
    }

    @GetMapping("/scenarios/{id}")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getScenario(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getScenario(id)));
    }

    @PostMapping("/scenarios/{id}/simulate")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> simulate(
            Authentication auth, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.runSimulation(auth, id)));
    }

    @GetMapping("/scenarios/{id}/comparison")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> comparison(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getComparison(id)));
    }

    @GetMapping("/competitions/{id}/qualification")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> qualification(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getQualificationOutlook(id)));
    }

    @DeleteMapping("/scenarios/{id}")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Void>> deleteScenario(@PathVariable UUID id) {
        service.deleteScenario(id);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/scenarios/{id}/clone")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cloneScenario(
            Authentication auth, @PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.cloneScenario(auth, id)));
    }
}
