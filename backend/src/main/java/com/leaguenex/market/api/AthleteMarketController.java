package com.leaguenex.market.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.market.application.AthleteMarketService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/athlete-market")
@Tag(name = "Athlete Market Intelligence", description = "Career timeline, valuation, contract alerts, transfer eligibility, negotiations, and agents")
public class AthleteMarketController {

    private final AthleteMarketService service;

    public AthleteMarketController(AthleteMarketService service) {
        this.service = service;
    }

    @GetMapping("/athletes/{id}/career-timeline")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCareerTimeline(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getCareerTimeline(id)));
    }

    @GetMapping("/athletes/{id}/valuation")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getValuation(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getExplainableValuation(id)));
    }

    @GetMapping("/athletes/{id}/contract-expiry-alerts")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getContractAlerts(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getContractExpiryAlerts(id)));
    }

    @GetMapping("/athletes/{id}/salary-comparison")
    @PreAuthorize("hasAuthority('ATHLETE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSalaryComparison(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getSalaryComparison(id)));
    }

    @PostMapping("/contract-proposals")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createProposal(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createContractProposal(auth, body)));
    }

    @GetMapping("/contract-proposals/{id}")
    @PreAuthorize("hasAuthority('ATHLETE_READ') or hasAuthority('CLUB_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getProposal(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getContractProposal(id)));
    }

    @PostMapping("/transfer-eligibility/check")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkEligibility(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.checkTransferEligibility(body)));
    }

    @PostMapping("/transfer-negotiations")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createNegotiation(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createNegotiation(auth, body)));
    }

    @GetMapping("/transfer-negotiations/{id}")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNegotiation(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getNegotiation(id)));
    }

    @PostMapping("/transfer-negotiations/{id}/offers")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitOffer(
            Authentication auth, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitOffer(auth, id, body)));
    }

    @GetMapping("/athletes/{id}/demand-analytics")
    @PreAuthorize("hasAuthority('ATHLETE_READ') or hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDemandAnalytics(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getDemandAnalytics(id)));
    }

    @PostMapping("/agents")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerAgent(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.registerAgent(body)));
    }

    @GetMapping("/agents/{id}/athletes")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAgentAthletes(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(service.listAgentAthletes(id)));
    }
}
