package com.leaguenex.commercial.api;

import com.leaguenex.commercial.application.CommercialOpsService;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Commercial & Financial (Modules 5-11)", description = "Subscriptions, ledger, transfer market, venue bookings, shop, sponsorship contracts, and prizes")
public class CommercialOpsController {

    private final CommercialOpsService service;

    public CommercialOpsController(CommercialOpsService service) {
        this.service = service;
    }

    @GetMapping("/billing/plans")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPlans() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPlans()));
    }

    @PostMapping("/billing/plans")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPlan(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createPlan(
                String.valueOf(body.get("name")),
                new BigDecimal(String.valueOf(body.get("monthlyPrice"))),
                Integer.parseInt(String.valueOf(body.getOrDefault("maxTeams", 5))))));
    }

    @PostMapping("/billing/clubs/{clubId}/subscribe")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> subscribe(
            @PathVariable UUID clubId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.subscribeClub(clubId, UUID.fromString(body.get("planId")))));
    }

    @GetMapping("/finance/ledger-entries")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> ledger() {
        return ResponseEntity.ok(ApiResponse.ok(service.listLedger()));
    }

    @PostMapping("/finance/ledger-entries/{entryId}/reconcile")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reconcile(@PathVariable UUID entryId) {
        return ResponseEntity.ok(ApiResponse.ok(service.reconcileEntry(entryId)));
    }

    @GetMapping("/transfers/market/listings")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listListings() {
        return ResponseEntity.ok(ApiResponse.ok(service.listTransferListings()));
    }

    @PostMapping("/transfers/market/listings")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createListing(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createTransferListing(
                UUID.fromString(String.valueOf(body.get("athleteId"))),
                UUID.fromString(String.valueOf(body.get("clubId"))),
                new BigDecimal(String.valueOf(body.getOrDefault("askingFee", 0))))));
    }

    @PostMapping("/transfers/market/listings/{listingId}/offers")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitOffer(
            @PathVariable UUID listingId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.submitTransferOffer(
                listingId,
                UUID.fromString(String.valueOf(body.get("buyingClubId"))),
                new BigDecimal(String.valueOf(body.get("offerAmount"))),
                body.get("message") != null ? String.valueOf(body.get("message")) : null)));
    }

    @PostMapping("/venues/market/{venueId}/book")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookVenue(
            @PathVariable UUID venueId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.bookVenueSlot(
                venueId,
                LocalDate.parse(String.valueOf(body.get("slotDate"))),
                LocalTime.parse(String.valueOf(body.get("startTime"))),
                LocalTime.parse(String.valueOf(body.get("endTime"))),
                body.get("totalFee") != null ? new BigDecimal(String.valueOf(body.get("totalFee"))) : BigDecimal.ZERO)));
    }

    @GetMapping("/venues/market/bookings/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myVenueBookings() {
        return ResponseEntity.ok(ApiResponse.ok(service.myVenueBookings()));
    }

    @GetMapping("/shop/products")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> shopProducts() {
        return ResponseEntity.ok(ApiResponse.ok(service.listShopProducts()));
    }

    @PostMapping("/shop/orders")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> placeOrder(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.placeShopOrder(
                UUID.fromString(String.valueOf(body.get("productId"))),
                Integer.parseInt(String.valueOf(body.getOrDefault("quantity", 1))))));
    }

    @PostMapping("/sponsorship/contracts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createContract(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createSponsorshipContract(
                UUID.fromString(String.valueOf(body.get("leagueId"))),
                String.valueOf(body.get("sponsorName")),
                String.valueOf(body.get("packageTier")),
                new BigDecimal(String.valueOf(body.get("contractValue"))))));
    }

    @GetMapping("/sponsorship/contracts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listContracts(@RequestParam UUID leagueId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listSponsorshipContracts(leagueId)));
    }

    @PostMapping("/prizes/pools")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPrizePool(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createPrizePool(
                UUID.fromString(String.valueOf(body.get("competitionId"))),
                new BigDecimal(String.valueOf(body.get("totalPool"))))));
    }

    @GetMapping("/prizes/pools")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPrizePools(@RequestParam UUID competitionId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPrizePools(competitionId)));
    }

    @GetMapping("/billing/clubs/{clubId}/subscription")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getClubSub(@PathVariable UUID clubId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getClubSubscription(clubId)));
    }

    @PostMapping("/billing/clubs/{clubId}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelClubSub(@PathVariable UUID clubId) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancelClubSubscription(clubId)));
    }

    @PatchMapping("/transfers/market/listings/{listingId}/withdraw")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> withdrawListing(@PathVariable UUID listingId) {
        return ResponseEntity.ok(ApiResponse.ok(service.withdrawTransferListing(listingId)));
    }

    @PatchMapping("/transfers/market/offers/{offerId}/respond")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> respondOffer(
            @PathVariable UUID offerId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.respondTransferOffer(offerId, body.get("status"))));
    }

    @PatchMapping("/venues/market/bookings/{bookingId}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelVenueBooking(@PathVariable UUID bookingId) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancelVenueBooking(bookingId)));
    }

    @PatchMapping("/shop/orders/{orderId}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelShopOrder(@PathVariable UUID orderId) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancelShopOrder(orderId)));
    }

    @PatchMapping("/sponsorship/contracts/{contractId}/activate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> activateContract(@PathVariable UUID contractId) {
        return ResponseEntity.ok(ApiResponse.ok(service.activateSponsorshipContract(contractId)));
    }

    @PostMapping("/prizes/pools/{poolId}/payouts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPayout(
            @PathVariable UUID poolId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createPrizePayout(
                poolId,
                UUID.fromString(String.valueOf(body.get("recipientId"))),
                new BigDecimal(String.valueOf(body.get("amount"))))));
    }

    @PatchMapping("/prizes/payouts/{payoutId}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approvePayout(
            @PathVariable UUID payoutId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.approvePrizePayout(payoutId, body.get("status"))));
    }
}
