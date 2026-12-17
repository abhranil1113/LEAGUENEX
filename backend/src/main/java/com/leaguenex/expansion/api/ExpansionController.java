package com.leaguenex.expansion.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.expansion.application.RazorpayPaymentService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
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

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final RazorpayPaymentService razorpayPaymentService;

    public ExpansionController(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            RazorpayPaymentService razorpayPaymentService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.razorpayPaymentService = razorpayPaymentService;
    }

    // ── 1. Sport-Specific Scoring ───────────────────────────────────────────

    @GetMapping("/matches/{matchId}/cricket-innings")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCricketInnings(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM cricket_innings WHERE match_id = ? ORDER BY innings_number ASC", matchId)));
    }

    @PostMapping("/matches/{matchId}/cricket-innings")
    @PreAuthorize("hasAuthority('MATCH_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> upsertCricketInnings(
            @PathVariable UUID matchId,
            @RequestBody Map<String, Object> body
    ) {
        UUID battingTeamId = UUID.fromString(String.valueOf(body.get("battingTeamId")));
        int inningsNumber = ((Number) body.get("inningsNumber")).intValue();
        int runs = ((Number) body.getOrDefault("runs", 0)).intValue();
        int wickets = ((Number) body.getOrDefault("wickets", 0)).intValue();
        BigDecimal overs = new BigDecimal(String.valueOf(body.getOrDefault("oversBowled", "0.0")));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO cricket_innings (match_id, batting_team_id, innings_number, runs, wickets, overs_bowled)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (match_id, innings_number) DO UPDATE
                SET runs = EXCLUDED.runs, wickets = EXCLUDED.wickets, overs_bowled = EXCLUDED.overs_bowled
                RETURNING *
                """,
                matchId, battingTeamId, inningsNumber, runs, wickets, overs
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/matches/{matchId}/basketball-periods")
    @PreAuthorize("hasAuthority('MATCH_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBasketballPeriods(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM basketball_period_scores WHERE match_id = ? ORDER BY period_number ASC", matchId)));
    }

    @PostMapping("/matches/{matchId}/basketball-periods")
    @PreAuthorize("hasAuthority('MATCH_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> upsertBasketballPeriod(
            @PathVariable UUID matchId,
            @RequestBody Map<String, Object> body
    ) {
        int periodNumber = ((Number) body.get("periodNumber")).intValue();
        int homePoints = ((Number) body.getOrDefault("homePoints", 0)).intValue();
        int awayPoints = ((Number) body.getOrDefault("awayPoints", 0)).intValue();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO basketball_period_scores (match_id, period_number, home_points, away_points)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (match_id, period_number) DO UPDATE
                SET home_points = EXCLUDED.home_points, away_points = EXCLUDED.away_points
                RETURNING *
                """,
                matchId, periodNumber, homePoints, awayPoints
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    // ── 2. Ticketing & Payments ─────────────────────────────────────────────

    @GetMapping("/matches/{matchId}/ticket-categories")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTicketCategories(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM ticket_categories WHERE match_id = ? ORDER BY price ASC", matchId)));
    }

    @PostMapping("/matches/{matchId}/ticket-categories")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTicketCategory(
            @PathVariable UUID matchId,
            @RequestBody Map<String, Object> body
    ) {
        String name = String.valueOf(body.get("name"));
        BigDecimal price = new BigDecimal(String.valueOf(body.get("price")));
        int qty = ((Number) body.get("totalQuantity")).intValue();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO ticket_categories (match_id, name, price, total_quantity, available_quantity)
                VALUES (?, ?, ?, ?, ?)
                RETURNING *
                """,
                matchId, name, price, qty, qty
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PostMapping("/matches/{matchId}/ticket-orders")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> bookTickets(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestBody Map<String, Object> body
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID categoryId = UUID.fromString(String.valueOf(body.get("categoryId")));
        int quantity = ((Number) body.get("quantity")).intValue();
        if (quantity <= 0) {
            throw new BusinessRuleException("Quantity must be positive");
        }

        int updated = jdbcTemplate.update(
                "UPDATE ticket_categories SET available_quantity = available_quantity - ? WHERE id = ? AND match_id = ? AND available_quantity >= ?",
                quantity, categoryId, matchId, quantity
        );
        if (updated == 0) {
            throw new BusinessRuleException("Insufficient tickets available for selected category");
        }

        BigDecimal unitPrice = jdbcTemplate.queryForObject(
                "SELECT price FROM ticket_categories WHERE id = ?", BigDecimal.class, categoryId);
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(quantity));

        Map<String, Object> order = jdbcTemplate.queryForMap(
                "INSERT INTO ticket_orders (user_id, match_id, total_amount, status) VALUES (?, ?, ?, 'CONFIRMED') RETURNING *",
                userId, matchId, total
        );
        UUID orderId = (UUID) order.get("id");
        jdbcTemplate.update(
                "INSERT INTO ticket_order_items (order_id, category_id, quantity, unit_price) VALUES (?, ?, ?, ?)",
                orderId, categoryId, quantity, unitPrice
        );
        for (int i = 0; i < quantity; i++) {
            jdbcTemplate.update(
                    "INSERT INTO tickets (order_id, category_id, qr_code) VALUES (?, ?, ?)",
                    orderId, categoryId, "LX-" + UUID.randomUUID()
            );
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(order));
    }

    @PostMapping("/ticket-orders/{orderId}/payment/verify")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyTicketPayment(
            Authentication auth,
            @PathVariable UUID orderId,
            @RequestBody Map<String, Object> body
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String razorpayOrderId = String.valueOf(body.get("razorpayOrderId"));
        String razorpayPaymentId = String.valueOf(body.get("razorpayPaymentId"));
        String razorpaySignature = String.valueOf(body.get("razorpaySignature"));

        razorpayPaymentService.verifySignature(razorpayOrderId, razorpayPaymentId, razorpaySignature);

        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_transactions WHERE provider_reference = ? AND status = 'CAPTURED'",
                Integer.class, razorpayPaymentId);
        if (existing != null && existing > 0) {
            throw new BusinessRuleException("Payment already captured");
        }

        BigDecimal orderAmount = jdbcTemplate.queryForObject(
                "SELECT total_amount FROM ticket_orders WHERE id = ? AND user_id = ?",
                BigDecimal.class, orderId, userId);

        Map<String, Object> tx = jdbcTemplate.queryForMap(
                """
                INSERT INTO payment_transactions (order_id, provider, provider_reference, amount, status)
                VALUES (?, 'RAZORPAY', ?, ?, 'CAPTURED')
                RETURNING *
                """,
                orderId, razorpayPaymentId, orderAmount
        );
        jdbcTemplate.update("UPDATE ticket_orders SET status = 'CONFIRMED' WHERE id = ?", orderId);
        return ResponseEntity.ok(ApiResponse.ok(tx));
    }

    @PostMapping("/tickets/{qrCode}/check-in")
    @PreAuthorize("hasAuthority('MATCH_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkInTicket(
            Authentication auth,
            @PathVariable String qrCode,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        UUID staffId = scopedAccessService.currentUserId(auth);
        int updated = jdbcTemplate.update(
                "UPDATE tickets SET status = 'CHECKED_IN' WHERE qr_code = ? AND status = 'ISSUED'", qrCode);
        if (updated == 0) {
            throw new BusinessRuleException("Ticket not found or already checked in");
        }
        UUID ticketId = jdbcTemplate.queryForObject(
                "SELECT id FROM tickets WHERE qr_code = ?", UUID.class, qrCode);
        String gate = body != null && body.get("gateName") != null ? String.valueOf(body.get("gateName")) : "MAIN";
        Map<String, Object> checkIn = jdbcTemplate.queryForMap(
                "INSERT INTO ticket_check_ins (ticket_id, checked_in_by, gate_name) VALUES (?, ?, ?) RETURNING *",
                ticketId, staffId, gate
        );
        return ResponseEntity.ok(ApiResponse.ok(checkIn));
    }

    // ── 3. Athlete Health, Fitness & Injury Management ──────────────────────

    @GetMapping("/athletes/{athleteId}/injuries")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listInjuries(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM athlete_injuries WHERE athlete_id = ? ORDER BY injured_at DESC", athleteId)));
    }

    @PostMapping("/athletes/{athleteId}/injuries")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordInjury(
            @PathVariable UUID athleteId,
            @RequestBody Map<String, Object> body
    ) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO athlete_injuries (athlete_id, injury_type, severity, injured_at, notes)
                VALUES (?, ?, ?, ?, ?)
                RETURNING *
                """,
                athleteId,
                String.valueOf(body.get("injuryType")),
                String.valueOf(body.getOrDefault("severity", "MODERATE")),
                Date.valueOf(String.valueOf(body.get("injuredAt"))),
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    // ── 4. Referee Availability ─────────────────────────────────────────────

    @GetMapping("/officials/availability")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMyAvailability(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM official_availability WHERE user_id = ? ORDER BY available_from ASC", userId)));
    }

    @PostMapping("/officials/availability")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> addMyAvailability(
            Authentication auth,
            @RequestBody Map<String, Object> body
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO official_availability (user_id, available_from, available_to, notes)
                VALUES (?, ?, ?, ?)
                RETURNING *
                """,
                userId,
                Timestamp.from(Instant.parse(String.valueOf(body.get("availableFrom")))),
                Timestamp.from(Instant.parse(String.valueOf(body.get("availableTo")))),
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    // ── 5. Sponsorships, Scouting & Venue Facilities ────────────────────────

    @GetMapping("/sponsors")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSponsors() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM sponsors ORDER BY created_at DESC")));
    }

    @PostMapping("/sponsors")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSponsor(
            Authentication auth,
            @RequestBody Map<String, Object> body
    ) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO sponsors (organization_id, name, industry, contact_email) VALUES (?, ?, ?, ?) RETURNING *",
                orgId,
                String.valueOf(body.get("name")),
                body.get("industry") != null ? String.valueOf(body.get("industry")) : null,
                body.get("contactEmail") != null ? String.valueOf(body.get("contactEmail")) : null
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/scouting-reports")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listScoutingReports() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM scouting_reports ORDER BY created_at DESC")));
    }

    @PostMapping("/scouting-reports")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createScoutingReport(
            Authentication auth,
            @RequestBody Map<String, Object> body
    ) {
        UUID scoutId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO scouting_reports (athlete_id, scout_user_id, technical_rating, physical_rating, recommendation, notes)
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING *
                """,
                UUID.fromString(String.valueOf(body.get("athleteId"))),
                scoutId,
                ((Number) body.getOrDefault("technicalRating", 7)).intValue(),
                ((Number) body.getOrDefault("physicalRating", 7)).intValue(),
                String.valueOf(body.getOrDefault("recommendation", "MONITOR")),
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/venues/{venueId}/facilities")
    @PreAuthorize("hasAuthority('VENUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVenueFacilities(@PathVariable UUID venueId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM venue_facilities WHERE venue_id = ? ORDER BY name ASC", venueId)));
    }

    @PostMapping("/venues/{venueId}/facilities")
    @PreAuthorize("hasAuthority('VENUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createVenueFacility(
            @PathVariable UUID venueId,
            @RequestBody Map<String, Object> body
    ) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO venue_facilities (venue_id, name, facility_type) VALUES (?, ?, ?) RETURNING *",
                venueId,
                String.valueOf(body.get("name")),
                String.valueOf(body.getOrDefault("facilityType", "PITCH"))
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }
}
