package com.leaguenex.expansion.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.expansion.application.ExpansionService;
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
@RequestMapping("/api/v1/expansions")
@Tag(name = "Expansions", description = "Sport-specific scoring, ticketing, Razorpay verification, athlete health, official availability, sponsors, scouting, and venue facilities")
public class ExpansionController {

    private final ExpansionService expansionService;

    public ExpansionController(ExpansionService expansionService) {
        this.expansionService = expansionService;
    }

    @GetMapping("/matches/{matchId}/cricket-innings")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCricketInnings(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listCricketInnings(matchId)));
    }

    @PostMapping("/matches/{matchId}/cricket-innings")
    @PreAuthorize("hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upsertCricketInnings(
            @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.upsertCricketInnings(matchId, body)));
    }

    @GetMapping("/matches/{matchId}/basketball-periods")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBasketballPeriods(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listBasketballPeriods(matchId)));
    }

    @PostMapping("/matches/{matchId}/basketball-periods")
    @PreAuthorize("hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upsertBasketballPeriod(
            @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.upsertBasketballPeriod(matchId, body)));
    }

    @GetMapping("/matches/{matchId}/ticket-categories")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTicketCategories(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listTicketCategories(matchId)));
    }

    @PostMapping("/matches/{matchId}/ticket-categories")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTicketCategory(
            @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.createTicketCategory(matchId, body)));
    }

    @PostMapping("/matches/{matchId}/ticket-orders")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookTickets(
            Authentication auth, @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.bookTickets(auth, matchId, body)));
    }

    @PostMapping("/ticket-orders/{orderId}/payment/verify")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyTicketPayment(
            Authentication auth, @PathVariable UUID orderId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.verifyTicketPayment(auth, orderId, body)));
    }

    @PostMapping("/tickets/{qrCode}/check-in")
    @PreAuthorize("hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkInTicket(
            Authentication auth, @PathVariable String qrCode, @RequestBody(required = false) Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.checkInTicket(auth, qrCode, body)));
    }

    @GetMapping("/athletes/{athleteId}/injuries")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listInjuries(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listInjuries(athleteId)));
    }

    @PostMapping("/athletes/{athleteId}/injuries")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordInjury(
            @PathVariable UUID athleteId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.recordInjury(athleteId, body)));
    }

    @GetMapping("/officials/availability")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMyAvailability(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listMyAvailability(auth)));
    }

    @PostMapping("/officials/availability")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addMyAvailability(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.addMyAvailability(auth, body)));
    }

    @GetMapping("/sponsors")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSponsors() {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listSponsors()));
    }

    @PostMapping("/sponsors")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSponsor(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.createSponsor(auth, body)));
    }

    @GetMapping("/scouting-reports")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listScoutingReports() {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listScoutingReports()));
    }

    @PostMapping("/scouting-reports")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createScoutingReport(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.createScoutingReport(auth, body)));
    }

    @GetMapping("/venues/{venueId}/facilities")
    @PreAuthorize("hasAuthority('VENUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVenueFacilities(@PathVariable UUID venueId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listVenueFacilities(venueId)));
    }

    @PostMapping("/venues/{venueId}/facilities")
    @PreAuthorize("hasAuthority('VENUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVenueFacility(
            @PathVariable UUID venueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(expansionService.createVenueFacility(venueId, body)));
    }

    @GetMapping("/ml/model-runs")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMlModelRuns() {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.listMlModelRuns()));
    }

    @GetMapping("/ml/matches/{matchId}/predictions")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMatchPredictions(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.getMatchPredictions(matchId)));
    }

    @GetMapping("/ml/athletes/{athleteId}/predictions")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAthletePredictions(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(expansionService.getAthletePredictions(athleteId)));
    }
}
