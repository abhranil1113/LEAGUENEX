package com.leaguenex.ticketing.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.ticketing.application.TicketingRazorpayService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ticketing")
@Tag(name = "Ticketing & Razorpay", description = "Stadium seating, dynamic pricing, ticket booking, QR entry, and Razorpay payments")
public class TicketingRazorpayController {

    private final TicketingRazorpayService service;

    public TicketingRazorpayController(TicketingRazorpayService service) {
        this.service = service;
    }

    @PostMapping("/admin/venues/{venueId}/sections")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSection(
            @PathVariable UUID venueId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createSection(
                venueId,
                String.valueOf(body.get("name")),
                String.valueOf(body.get("category")),
                new BigDecimal(String.valueOf(body.get("basePrice"))),
                Integer.parseInt(String.valueOf(body.getOrDefault("rows", 5))),
                Integer.parseInt(String.valueOf(body.getOrDefault("seatsPerRow", 10)))
        )));
    }

    @PutMapping("/admin/matches/{matchId}/pricing")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upsertPricing(
            @PathVariable UUID matchId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.upsertPricingRule(
                matchId,
                String.valueOf(body.get("category")),
                new BigDecimal(String.valueOf(body.get("basePrice"))),
                body.get("multiplier") != null ? new BigDecimal(String.valueOf(body.get("multiplier"))) : BigDecimal.ONE,
                body.get("importanceLevel") != null ? String.valueOf(body.get("importanceLevel")) : "STANDARD"
        )));
    }

    @GetMapping("/matches/{matchId}/seats")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMatchSeats(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getMatchSeatMap(matchId)));
    }

    @PostMapping("/matches/{matchId}/bookings")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBooking(
            @PathVariable UUID matchId,
            @RequestBody Map<String, List<UUID>> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createBookingAndRazorpayOrder(matchId, body.get("seatIds"))));
    }

    @PostMapping("/bookings/{bookingId}/verify-payment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyPayment(
            @PathVariable UUID bookingId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.verifyRazorpayPayment(
                bookingId,
                body.get("razorpayOrderId"),
                body.get("razorpayPaymentId"),
                body.get("razorpaySignature")
        )));
    }

    @PostMapping("/razorpay/webhook")
    public ResponseEntity<ApiResponse<Map<String, Object>>> razorpayWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.handleWebhook(signature, body.toString(), body)));
    }

    @PostMapping("/admin/qr/validate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validateQr(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.validateQrEntry(body.get("qrToken"))));
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelBooking(@PathVariable UUID bookingId) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancelBooking(bookingId)));
    }

    @GetMapping("/me/bookings")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> myBookings() {
        return ResponseEntity.ok(ApiResponse.ok(service.myBookings()));
    }

    @GetMapping("/admin/analytics")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> analytics(@RequestParam(required = false) UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getOccupancyAndPaymentAnalytics(matchId)));
    }
}
