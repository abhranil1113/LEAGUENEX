package com.leaguenex.expansion.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpansionService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final RazorpayPaymentService razorpayPaymentService;

    public ExpansionService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            RazorpayPaymentService razorpayPaymentService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.razorpayPaymentService = razorpayPaymentService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCricketInnings(UUID matchId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM cricket_innings WHERE match_id = ? ORDER BY innings_number ASC", matchId);
    }

    @Transactional
    public Map<String, Object> upsertCricketInnings(UUID matchId, Map<String, Object> body) {
        UUID battingTeamId = UUID.fromString(String.valueOf(body.get("battingTeamId")));
        int inningsNumber = ((Number) body.get("inningsNumber")).intValue();
        if (inningsNumber < 1 || inningsNumber > 4) {
            throw new BusinessRuleException("Innings number must be between 1 and 4");
        }
        int runs = ((Number) body.getOrDefault("runs", 0)).intValue();
        int wickets = ((Number) body.getOrDefault("wickets", 0)).intValue();
        BigDecimal overs = new BigDecimal(String.valueOf(body.getOrDefault("oversBowled", "0.0")));

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO cricket_innings (match_id, batting_team_id, innings_number, runs, wickets, overs_bowled)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (match_id, innings_number) DO UPDATE
                SET runs = EXCLUDED.runs, wickets = EXCLUDED.wickets, overs_bowled = EXCLUDED.overs_bowled
                RETURNING *
                """,
                matchId, battingTeamId, inningsNumber, runs, wickets, overs
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listBasketballPeriods(UUID matchId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM basketball_period_scores WHERE match_id = ? ORDER BY period_number ASC", matchId);
    }

    @Transactional
    public Map<String, Object> upsertBasketballPeriod(UUID matchId, Map<String, Object> body) {
        int periodNumber = ((Number) body.get("periodNumber")).intValue();
        int homePoints = ((Number) body.getOrDefault("homePoints", 0)).intValue();
        int awayPoints = ((Number) body.getOrDefault("awayPoints", 0)).intValue();
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO basketball_period_scores (match_id, period_number, home_points, away_points)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (match_id, period_number) DO UPDATE
                SET home_points = EXCLUDED.home_points, away_points = EXCLUDED.away_points
                RETURNING *
                """,
                matchId, periodNumber, homePoints, awayPoints
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTicketCategories(UUID matchId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM ticket_categories WHERE match_id = ? ORDER BY price ASC", matchId);
    }

    @Transactional
    public Map<String, Object> createTicketCategory(UUID matchId, Map<String, Object> body) {
        String name = String.valueOf(body.get("name"));
        BigDecimal price = new BigDecimal(String.valueOf(body.get("price")));
        int qty = ((Number) body.get("totalQuantity")).intValue();
        if (qty < 0 || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("Ticket price and quantity must be non-negative");
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO ticket_categories (match_id, name, price, total_quantity, available_quantity)
                VALUES (?, ?, ?, ?, ?)
                RETURNING *
                """,
                matchId, name, price, qty, qty
        );
    }

    @Transactional
    public Map<String, Object> bookTickets(Authentication auth, UUID matchId, Map<String, Object> body) {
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
                "INSERT INTO ticket_orders (user_id, match_id, total_amount, status) VALUES (?, ?, ?, 'PENDING') RETURNING *",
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
        return order;
    }

    @Transactional
    public Map<String, Object> verifyTicketPayment(Authentication auth, UUID orderId, Map<String, Object> body) {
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
        return tx;
    }

    @Transactional
    public Map<String, Object> checkInTicket(Authentication auth, String qrCode, Map<String, Object> body) {
        UUID staffId = scopedAccessService.currentUserId(auth);
        int updated = jdbcTemplate.update(
                "UPDATE tickets SET status = 'CHECKED_IN' WHERE qr_code = ? AND status = 'ISSUED'", qrCode);
        if (updated == 0) {
            throw new BusinessRuleException("Ticket not found or already checked in");
        }
        UUID ticketId = jdbcTemplate.queryForObject(
                "SELECT id FROM tickets WHERE qr_code = ?", UUID.class, qrCode);
        String gate = body != null && body.get("gateName") != null ? String.valueOf(body.get("gateName")) : "MAIN";
        return jdbcTemplate.queryForMap(
                "INSERT INTO ticket_check_ins (ticket_id, checked_in_by, gate_name) VALUES (?, ?, ?) RETURNING *",
                ticketId, staffId, gate
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listInjuries(UUID athleteId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_injuries WHERE athlete_id = ? ORDER BY injured_at DESC", athleteId);
    }

    @Transactional
    public Map<String, Object> recordInjury(UUID athleteId, Map<String, Object> body) {
        return jdbcTemplate.queryForMap(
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
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMyAvailability(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                "SELECT * FROM official_availability WHERE user_id = ? ORDER BY available_from ASC", userId);
    }

    @Transactional
    public Map<String, Object> addMyAvailability(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Instant from = Instant.parse(String.valueOf(body.get("availableFrom")));
        Instant to = Instant.parse(String.valueOf(body.get("availableTo")));
        if (!to.isAfter(from)) {
            throw new BusinessRuleException("availableTo must be after availableFrom");
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO official_availability (user_id, available_from, available_to, notes)
                VALUES (?, ?, ?, ?)
                RETURNING *
                """,
                userId,
                Timestamp.from(from),
                Timestamp.from(to),
                body.get("notes") != null ? String.valueOf(body.get("notes")) : null
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSponsors() {
        return jdbcTemplate.queryForList("SELECT * FROM sponsors ORDER BY created_at DESC");
    }

    @Transactional
    public Map<String, Object> createSponsor(Authentication auth, Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        return jdbcTemplate.queryForMap(
                "INSERT INTO sponsors (organization_id, name, industry, contact_email) VALUES (?, ?, ?, ?) RETURNING *",
                orgId,
                String.valueOf(body.get("name")),
                body.get("industry") != null ? String.valueOf(body.get("industry")) : null,
                body.get("contactEmail") != null ? String.valueOf(body.get("contactEmail")) : null
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listScoutingReports() {
        return jdbcTemplate.queryForList("SELECT * FROM scouting_reports ORDER BY created_at DESC");
    }

    @Transactional
    public Map<String, Object> createScoutingReport(Authentication auth, Map<String, Object> body) {
        UUID scoutId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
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
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listVenueFacilities(UUID venueId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM venue_facilities WHERE venue_id = ? ORDER BY name ASC", venueId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMlModelRuns() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM ml_model_runs ORDER BY trained_at DESC");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMatchPredictions(UUID matchId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM match_predictions WHERE match_id = ? ORDER BY created_at DESC", matchId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAthletePredictions(UUID athleteId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM player_performance_predictions WHERE athlete_id = ? ORDER BY created_at DESC", athleteId);
    }

    @Transactional
    public Map<String, Object> createVenueFacility(UUID venueId, Map<String, Object> body) {
        return jdbcTemplate.queryForMap(
                "INSERT INTO venue_facilities (venue_id, name, facility_type) VALUES (?, ?, ?) RETURNING *",
                venueId,
                String.valueOf(body.get("name")),
                String.valueOf(body.getOrDefault("facilityType", "PITCH"))
        );
    }
}
