package com.leaguenex.ticketing.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketingRazorpayService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${RAZORPAY_KEY:${RAZORPAY_KEY_ID:}}")
    private String razorpayKeyId;

    @Value("${RAZORPAY_SECRET:${RAZORPAY_KEY_SECRET:}}")
    private String razorpayKeySecret;

    @Value("${RAZORPAY_WEBHOOK_SECRET:}")
    private String razorpayWebhookSecret;

    public TicketingRazorpayService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    private void requireLeagueAdminOrSuperAdmin() {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only SUPER_ADMIN or LEAGUE_ADMIN can manage stadiums, pricing, or payment analytics");
        }
    }

    // ==================== STADIUM SECTIONS & SEATS ====================

    @Transactional
    public Map<String, Object> createSection(UUID venueId, String name, String category, BigDecimal basePrice, int rows, int seatsPerRow) {
        requireLeagueAdminOrSuperAdmin();
        String cat = category == null ? "REGULAR" : category.trim().toUpperCase();
        if (!Set.of("REGULAR", "PREMIUM", "VIP", "CORPORATE").contains(cat)) {
            throw new BadRequestException("Invalid seat category: " + category);
        }
        UUID sectionId = UUID.randomUUID();
        int totalCap = Math.max(0, rows) * Math.max(0, seatsPerRow);
        jdbcTemplate.update(
                "INSERT INTO stadium_sections (id, venue_id, name, category, base_price, capacity) VALUES (?, ?, ?, ?, ?, ?)",
                sectionId, venueId, name, cat, basePrice, totalCap);

        for (int r = 0; r < rows; r++) {
            String rowLabel = String.valueOf((char) ('A' + (r % 26))) + (r >= 26 ? String.valueOf(r / 26) : "");
            for (int s = 1; s <= seatsPerRow; s++) {
                jdbcTemplate.update(
                        "INSERT INTO stadium_seats (id, section_id, row_label, seat_number, status) VALUES (?, ?, ?, ?, 'AVAILABLE')",
                        UUID.randomUUID(), sectionId, rowLabel, String.valueOf(s));
            }
        }
        return Map.of("sectionId", sectionId, "venueId", venueId, "category", cat, "capacity", totalCap);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMatchSeatMap(UUID matchId) {
        return jdbcTemplate.queryForList("""
                SELECT ss.id AS seat_id, ss.row_label, ss.seat_number,
                       sec.id AS section_id, sec.name AS section_name, sec.category,
                       COALESCE(pr.final_price, sec.base_price) AS price,
                       CASE
                           WHEN ss.status = 'UNAVAILABLE' THEN 'UNAVAILABLE'
                           WHEN tbs.id IS NOT NULL AND tb.booking_status IN ('CONFIRMED', 'PENDING_PAYMENT') THEN
                               CASE WHEN tb.booking_status = 'CONFIRMED' THEN 'BOOKED' ELSE 'RESERVED' END
                           ELSE 'AVAILABLE'
                       END AS availability_status
                FROM matches m
                JOIN stadium_sections sec ON sec.venue_id = m.venue_id
                JOIN stadium_seats ss ON ss.section_id = sec.id
                LEFT JOIN ticket_pricing_rules pr ON pr.match_id = m.id AND pr.category = sec.category
                LEFT JOIN ticket_booking_seats tbs ON tbs.match_id = m.id AND tbs.seat_id = ss.id
                LEFT JOIN ticket_bookings tb ON tb.id = tbs.booking_id AND tb.booking_status IN ('CONFIRMED', 'PENDING_PAYMENT')
                WHERE m.id = ?
                ORDER BY sec.name, ss.row_label, ss.seat_number
                """, matchId);
    }

    @Transactional
    public Map<String, Object> upsertPricingRule(UUID matchId, String category, BigDecimal basePrice, BigDecimal multiplier, String importanceLevel) {
        requireLeagueAdminOrSuperAdmin();
        String cat = category.trim().toUpperCase();
        BigDecimal mult = multiplier != null ? multiplier : BigDecimal.ONE;
        BigDecimal finalPrice = basePrice.multiply(mult);
        jdbcTemplate.update("""
                INSERT INTO ticket_pricing_rules (id, match_id, category, base_price, multiplier, final_price, importance_level, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                ON CONFLICT (match_id, category) DO UPDATE
                SET base_price = EXCLUDED.base_price, multiplier = EXCLUDED.multiplier,
                    final_price = EXCLUDED.final_price, importance_level = EXCLUDED.importance_level, updated_at = NOW()
                """, UUID.randomUUID(), matchId, cat, basePrice, mult, finalPrice, importanceLevel != null ? importanceLevel : "STANDARD");
        return Map.of("matchId", matchId, "category", cat, "finalPrice", finalPrice);
    }

    // ==================== BOOKING & RAZORPAY ORDER ====================

    @Transactional
    public Map<String, Object> createBookingAndRazorpayOrder(UUID matchId, List<UUID> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            throw new BadRequestException("At least one seat must be selected");
        }
        UUID userId = currentUserId();
        UUID bookingId = UUID.randomUUID();
        String bookingRef = "LNX-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<Map<String, Object>> seatDetails = new ArrayList<>();
        for (UUID seatId : seatIds) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                    SELECT ss.id, ss.status, sec.category, COALESCE(pr.final_price, sec.base_price) AS price
                    FROM stadium_seats ss
                    JOIN stadium_sections sec ON sec.id = ss.section_id
                    JOIN matches m ON m.venue_id = sec.venue_id AND m.id = ?
                    LEFT JOIN ticket_pricing_rules pr ON pr.match_id = m.id AND pr.category = sec.category
                    WHERE ss.id = ?
                    """, matchId, seatId);
            if (rows.isEmpty()) {
                throw new NotFoundException("Seat not found for this match: " + seatId);
            }
            Map<String, Object> row = rows.get(0);
            if (!"AVAILABLE".equals(row.get("status"))) {
                throw new BadRequestException("Seat is unavailable: " + seatId);
            }
            BigDecimal price = (BigDecimal) row.get("price");
            totalAmount = totalAmount.add(price);
            seatDetails.add(Map.of("seatId", seatId, "category", row.get("category"), "price", price));
        }

        Instant expiresAt = Instant.now().plus(15, ChronoUnit.MINUTES);
        jdbcTemplate.update(
                "INSERT INTO ticket_bookings (id, booking_reference, match_id, user_id, booking_status, total_amount, currency, expires_at) " +
                        "VALUES (?, ?, ?, ?, 'PENDING_PAYMENT', ?, 'INR', ?)",
                bookingId, bookingRef, matchId, userId, totalAmount, java.sql.Timestamp.from(expiresAt));

        try {
            for (Map<String, Object> sd : seatDetails) {
                jdbcTemplate.update(
                        "INSERT INTO ticket_booking_seats (id, booking_id, match_id, seat_id, category, price) VALUES (?, ?, ?, ?, ?, ?)",
                        UUID.randomUUID(), bookingId, matchId, sd.get("seatId"), sd.get("category"), sd.get("price"));
            }
        } catch (DataIntegrityViolationException ex) {
            throw new BadRequestException("One or more selected seats are already booked or reserved");
        }

        if (razorpayKeyId == null || razorpayKeyId.isBlank() || razorpayKeySecret == null || razorpayKeySecret.isBlank()) {
            throw new BadRequestException("Razorpay credentials (RAZORPAY_KEY / RAZORPAY_SECRET) are not configured");
        }
        long amountPaise = totalAmount.multiply(BigDecimal.valueOf(100)).longValueExact();
        String razorpayOrderId = createRemoteRazorpayOrder(amountPaise, "INR", bookingRef);
        jdbcTemplate.update(
                "INSERT INTO razorpay_payments (id, booking_id, razorpay_order_id, amount, currency, payment_status) " +
                        "VALUES (?, ?, ?, ?, 'INR', 'CREATED')",
                UUID.randomUUID(), bookingId, razorpayOrderId, totalAmount);

        return Map.of(
                "bookingId", bookingId,
                "bookingReference", bookingRef,
                "razorpayOrderId", razorpayOrderId,
                "razorpayKeyId", razorpayKeyId != null ? razorpayKeyId : "",
                "amount", totalAmount,
                "currency", "INR",
                "bookingStatus", "PENDING_PAYMENT"
        );
    }

    @Transactional
    public Map<String, Object> verifyRazorpayPayment(UUID bookingId, String razorpayOrderId, String razorpayPaymentId, String razorpaySignature) {
        UUID userId = currentUserId();
        List<Map<String, Object>> bookings = jdbcTemplate.queryForList(
                "SELECT id, user_id, booking_reference, booking_status, total_amount, qr_token FROM ticket_bookings WHERE id = ?",
                bookingId);
        if (bookings.isEmpty()) {
            throw new NotFoundException("Booking not found");
        }
        Map<String, Object> booking = bookings.get(0);
        if (!userId.equals(booking.get("user_id")) && !scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Cannot verify payment for another user's booking");
        }
        if ("CONFIRMED".equals(booking.get("booking_status"))) {
            return Map.of(
                    "bookingId", bookingId,
                    "bookingReference", booking.get("booking_reference"),
                    "bookingStatus", "CONFIRMED",
                    "qrToken", booking.get("qr_token")
            );
        }

        List<Map<String, Object>> payments = jdbcTemplate.queryForList(
                "SELECT id, razorpay_order_id, amount, payment_status FROM razorpay_payments WHERE booking_id = ? AND razorpay_order_id = ?",
                bookingId, razorpayOrderId);
        if (payments.isEmpty()) {
            throw new BadRequestException("Order ID does not match booking");
        }

        if (razorpayKeySecret == null || razorpayKeySecret.isBlank()) {
            throw new BadRequestException("Razorpay secret is not configured; cannot verify payment signature");
        }
        String expected = hmacSha256Hex(razorpayOrderId + "|" + razorpayPaymentId, razorpayKeySecret);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                (razorpaySignature == null ? "" : razorpaySignature).getBytes(StandardCharsets.UTF_8))) {
            jdbcTemplate.update(
                    "UPDATE razorpay_payments SET payment_status = 'FAILED', updated_at = NOW() WHERE booking_id = ?",
                    bookingId);
            throw new BadRequestException("Invalid Razorpay payment signature");
        }

        String qrToken = "QR-" + UUID.randomUUID();
        Map<String, Object> remotePayment = fetchRemoteRazorpayPayment(razorpayPaymentId);
        String remoteStatus = String.valueOf(remotePayment.getOrDefault("status", ""));
        String remoteOrderId = String.valueOf(remotePayment.getOrDefault("order_id", ""));
        String remoteCurrency = String.valueOf(remotePayment.getOrDefault("currency", ""));
        long remoteAmount = ((Number) remotePayment.getOrDefault("amount", 0)).longValue();
        long expectedPaise = ((BigDecimal) payments.get(0).get("amount")).multiply(BigDecimal.valueOf(100)).longValueExact();
        if (!razorpayOrderId.equals(remoteOrderId)
                || remoteAmount != expectedPaise
                || !"INR".equalsIgnoreCase(remoteCurrency)
                || !"captured".equalsIgnoreCase(remoteStatus)) {
            jdbcTemplate.update("UPDATE razorpay_payments SET payment_status = 'FAILED', updated_at = NOW() WHERE booking_id = ?", bookingId);
            throw new BadRequestException("Razorpay payment verification failed authoritative order/amount/currency/captured check");
        }
        jdbcTemplate.update(
                "UPDATE razorpay_payments SET razorpay_payment_id = ?, razorpay_signature = ?, payment_status = 'SUCCESS', updated_at = NOW() WHERE booking_id = ?",
                razorpayPaymentId, razorpaySignature, bookingId);
        jdbcTemplate.update(
                "UPDATE ticket_bookings SET booking_status = 'CONFIRMED', qr_token = COALESCE(qr_token, ?), updated_at = NOW() WHERE id = ? AND booking_status <> 'CONFIRMED'",
                qrToken, bookingId);

        return Map.of(
                "bookingId", bookingId,
                "bookingReference", booking.get("booking_reference"),
                "razorpayPaymentId", razorpayPaymentId,
                "bookingStatus", "CONFIRMED",
                "qrToken", qrToken
        );
    }

    @Transactional
    public Map<String, Object> handleWebhook(String signature, String rawPayload) {
        if (razorpayWebhookSecret == null || razorpayWebhookSecret.isBlank()) {
            throw new ForbiddenException("Razorpay webhook secret is not configured");
        }
        String expected = hmacSha256Hex(rawPayload, razorpayWebhookSecret);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                (signature == null ? "" : signature).getBytes(StandardCharsets.UTF_8))) {
            throw new ForbiddenException("Invalid Razorpay webhook signature");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = objectMapper.readValue(rawPayload, Map.class);
            String event = String.valueOf(body.getOrDefault("event", ""));
            String eventId = String.valueOf(body.getOrDefault("id",
                    event + ":" + Optional.ofNullable(extractNested(body, "payload", "payment", "entity", "id")).orElse(UUID.randomUUID().toString())));
            int inserted = jdbcTemplate.update(
                    "INSERT INTO razorpay_webhook_events (event_id, event_type) VALUES (?, ?) ON CONFLICT (event_id) DO NOTHING",
                    eventId, event);
            if (inserted == 0) {
                return Map.of("received", true, "duplicate", true, "event", event);
            }
            if ("payment.captured".equals(event)) {
                String orderId = extractNested(body, "payload", "payment", "entity", "order_id");
                String paymentId = extractNested(body, "payload", "payment", "entity", "id");
                String currency = extractNested(body, "payload", "payment", "entity", "currency");
                String amountStr = extractNested(body, "payload", "payment", "entity", "amount");
                if (orderId != null && amountStr != null) {
                    if ("PENDING_PAYMENT".equals(row.get("booking_status"))) {
            jdbcTemplate.update("UPDATE ticket_bookings SET booking_status = 'CANCELLED', updated_at = NOW() WHERE id = ?", bookingId);
            jdbcTemplate.update("DELETE FROM ticket_booking_seats WHERE booking_id = ?", bookingId);
            return Map.of("bookingId", bookingId, "bookingStatus", "CANCELLED");
        }
        List<Map<String, Object>> payRows = jdbcTemplate.queryForList(
                            "SELECT booking_id, amount, currency FROM razorpay_payments WHERE razorpay_order_id = ?", orderId);
                    if (!payRows.isEmpty()) {
                        long expectedPaise = ((BigDecimal) payRows.get(0).get("amount")).multiply(BigDecimal.valueOf(100)).longValueExact();
                        long webhookPaise = Long.parseLong(amountStr);
                        String expectedCurrency = String.valueOf(payRows.get(0).get("currency"));
                        if (webhookPaise == expectedPaise && expectedCurrency.equalsIgnoreCase(currency)) {
                            jdbcTemplate.update("UPDATE razorpay_payments SET payment_status = 'SUCCESS', razorpay_payment_id = COALESCE(razorpay_payment_id, ?), updated_at = NOW() WHERE razorpay_order_id = ?", paymentId, orderId);
                            jdbcTemplate.update("UPDATE ticket_bookings SET booking_status = 'CONFIRMED', qr_token = COALESCE(qr_token, ?), updated_at = NOW() WHERE id = ? AND booking_status <> 'CONFIRMED'", "QR-" + UUID.randomUUID(), payRows.get(0).get("booking_id"));
                        }
                    }
                }
            } else if ("payment.failed".equals(event)) {
                String orderId = extractNested(body, "payload", "payment", "entity", "order_id");
                if (orderId != null) {
                    jdbcTemplate.update("UPDATE razorpay_payments SET payment_status = 'FAILED', updated_at = NOW() WHERE razorpay_order_id = ? AND payment_status <> 'SUCCESS'", orderId);
                }
            } else if ("refund.processed".equals(event)) {
                String paymentId = extractNested(body, "payload", "refund", "entity", "payment_id");
                if (paymentId != null) {
                    jdbcTemplate.update("UPDATE razorpay_payments SET payment_status = 'REFUNDED', updated_at = NOW() WHERE razorpay_payment_id = ?", paymentId);
                    jdbcTemplate.update("UPDATE ticket_bookings SET booking_status = 'REFUNDED', updated_at = NOW() WHERE id = (SELECT booking_id FROM razorpay_payments WHERE razorpay_payment_id = ?)", paymentId);
                }
            }
            return Map.of("received", true, "event", event);
        } catch (Exception e) {
            throw new BadRequestException("Invalid Razorpay webhook payload");
        }
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void expirePendingReservations() {
        List<UUID> expiredIds = jdbcTemplate.queryForList(
                "SELECT id FROM ticket_bookings WHERE booking_status = 'PENDING_PAYMENT' AND expires_at < NOW()",
                UUID.class);
        for (UUID id : expiredIds) {
            int updated = jdbcTemplate.update("UPDATE ticket_bookings SET booking_status = 'EXPIRED', updated_at = NOW() WHERE id = ? AND booking_status = 'PENDING_PAYMENT'", id);
            if (updated > 0) {
                jdbcTemplate.update("DELETE FROM ticket_booking_seats WHERE booking_id = ?", id);
            }
        }
    }

    // ==================== QR CHECK-IN, CANCELLATION & OCCUPANCY ====================

    @Transactional
    public Map<String, Object> validateQrEntry(String qrToken) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only authorized stadium staff can validate QR tickets");
        }
        int updated = jdbcTemplate.update(
                "UPDATE ticket_bookings SET checked_in_at = NOW(), checked_in_by = ?, updated_at = NOW() " +
                        "WHERE qr_token = ? AND booking_status = 'CONFIRMED' AND checked_in_at IS NULL",
                currentUserId(), qrToken);
        if (updated == 1) {
            return Map.of("status", "VALID", "valid", true);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT booking_status, checked_in_at FROM ticket_bookings WHERE qr_token = ?", qrToken);
        if (rows.isEmpty()) {
            return Map.of("status", "INVALID", "valid", false);
        }
        Map<String, Object> row = rows.get(0);
        if (row.get("checked_in_at") != null) {
            return Map.of("status", "ALREADY_USED", "valid", false, "checkedInAt", row.get("checked_in_at"));
        }
        return Map.of("status", row.get("booking_status"), "valid", false);
    }

    @Transactional
    public Map<String, Object> cancelBooking(UUID bookingId) {
        UUID userId = currentUserId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, user_id, booking_status, total_amount FROM ticket_bookings WHERE id = ?",
                bookingId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Booking not found");
        }
        Map<String, Object> row = rows.get(0);
        if (!userId.equals(row.get("user_id")) && !scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Cannot cancel another user's booking");
        }
        if ("PENDING_PAYMENT".equals(row.get("booking_status"))) {
            jdbcTemplate.update("UPDATE ticket_bookings SET booking_status = 'CANCELLED', updated_at = NOW() WHERE id = ?", bookingId);
            jdbcTemplate.update("DELETE FROM ticket_booking_seats WHERE booking_id = ?", bookingId);
            return Map.of("bookingId", bookingId, "bookingStatus", "CANCELLED");
        }
        List<Map<String, Object>> payRows = jdbcTemplate.queryForList(
                "SELECT razorpay_payment_id, amount, payment_status, refund_id FROM razorpay_payments WHERE booking_id = ?",
                bookingId);
        if (!payRows.isEmpty()) {
            String pStatus = String.valueOf(payRows.get(0).get("payment_status"));
            if ("REFUND_PENDING".equals(pStatus) || "REFUNDED".equals(pStatus) || payRows.get(0).get("refund_id") != null) {
                return Map.of("bookingId", bookingId, "bookingStatus", row.get("booking_status"), "idempotent", true);
            }
            if ("SUCCESS".equals(pStatus) && payRows.get(0).get("razorpay_payment_id") != null) {
                String paymentId = String.valueOf(payRows.get(0).get("razorpay_payment_id"));
                long paise = ((BigDecimal) payRows.get(0).get("amount")).multiply(BigDecimal.valueOf(100)).longValueExact();
                String refundId = createRemoteRazorpayRefund(paymentId, paise);
                jdbcTemplate.update("UPDATE razorpay_payments SET payment_status = 'REFUND_PENDING', refund_id = ?, refund_amount = amount, updated_at = NOW() WHERE booking_id = ?", refundId, bookingId);
            } else {
                jdbcTemplate.update("UPDATE razorpay_payments SET payment_status = 'REFUND_PENDING', refund_amount = amount, updated_at = NOW() WHERE booking_id = ?", bookingId);
            }
        }
        jdbcTemplate.update("UPDATE ticket_bookings SET booking_status = 'REFUND_PENDING', updated_at = NOW() WHERE id = ?", bookingId);
        jdbcTemplate.update("DELETE FROM ticket_booking_seats WHERE booking_id = ?", bookingId);
        return Map.of("bookingId", bookingId, "bookingStatus", "REFUND_PENDING");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myBookings() {
        return jdbcTemplate.queryForList(
                "SELECT id, booking_reference, match_id, booking_status, total_amount, currency, qr_token, checked_in_at, created_at " +
                        "FROM ticket_bookings WHERE user_id = ? ORDER BY created_at DESC",
                currentUserId());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOccupancyAndPaymentAnalytics(UUID matchId) {
        requireLeagueAdminOrSuperAdmin();
        Map<String, Object> paymentStats = matchId != null
                ? jdbcTemplate.queryForMap("""
                        SELECT
                            COUNT(*) AS total_transactions,
                            COUNT(*) FILTER (WHERE payment_status = 'SUCCESS') AS successful_payments,
                            COUNT(*) FILTER (WHERE payment_status = 'FAILED') AS failed_payments,
                            COUNT(*) FILTER (WHERE payment_status IN ('CREATED','PENDING','AUTHORIZED')) AS pending_payments,
                            COUNT(*) FILTER (WHERE payment_status IN ('REFUND_PENDING','REFUNDED','PARTIALLY_REFUNDED')) AS refunds,
                            COALESCE(SUM(amount) FILTER (WHERE payment_status = 'SUCCESS'), 0) AS total_revenue
                        FROM razorpay_payments
                        WHERE booking_id IN (SELECT id FROM ticket_bookings WHERE match_id = ?)
                        """, matchId)
                : jdbcTemplate.queryForMap("""
                        SELECT
                            COUNT(*) AS total_transactions,
                            COUNT(*) FILTER (WHERE payment_status = 'SUCCESS') AS successful_payments,
                            COUNT(*) FILTER (WHERE payment_status = 'FAILED') AS failed_payments,
                            COUNT(*) FILTER (WHERE payment_status IN ('CREATED','PENDING','AUTHORIZED')) AS pending_payments,
                            COUNT(*) FILTER (WHERE payment_status IN ('REFUND_PENDING','REFUNDED','PARTIALLY_REFUNDED')) AS refunds,
                            COALESCE(SUM(amount) FILTER (WHERE payment_status = 'SUCCESS'), 0) AS total_revenue
                        FROM razorpay_payments
                        """);
        Map<String, Object> result = new LinkedHashMap<>(paymentStats);
        if (matchId != null) {
            Long bookedSeats = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM ticket_booking_seats WHERE match_id = ?", Long.class, matchId);
            result.put("matchId", matchId);
            result.put("bookedSeats", bookedSeats != null ? bookedSeats : 0L);
        }
        return result;
    }

    private Map<String, Object> fetchRemoteRazorpayPayment(String paymentId) {
        try {
            String auth = Base64.getEncoder().encodeToString((razorpayKeyId + ":" + razorpayKeySecret).getBytes(StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/payments/" + paymentId))
                    .header("Authorization", "Basic " + auth)
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BadRequestException("Razorpay payment lookup failed: HTTP " + resp.statusCode());
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(resp.body(), Map.class);
            return parsed;
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Failed to verify payment with Razorpay API: " + e.getMessage());
        }
    }

    private String createRemoteRazorpayRefund(String paymentId, long amountPaise) {
        if (razorpayKeyId == null || razorpayKeyId.isBlank() || razorpayKeySecret == null || razorpayKeySecret.isBlank()) {
            throw new BadRequestException("Razorpay credentials are not configured; cannot initiate refund");
        }
        try {
            String auth = Base64.getEncoder().encodeToString((razorpayKeyId + ":" + razorpayKeySecret).getBytes(StandardCharsets.UTF_8));
            String json = objectMapper.writeValueAsString(Map.of("amount", amountPaise));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/payments/" + paymentId + "/refund"))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BadRequestException("Razorpay refund failed: HTTP " + resp.statusCode());
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(resp.body(), Map.class);
            return String.valueOf(parsed.get("id"));
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Failed to contact Razorpay Refunds API: " + e.getMessage());
        }
    }

    private String createRemoteRazorpayOrder(long amountPaise, String currency, String receipt) {
        try {
            String auth = Base64.getEncoder().encodeToString((razorpayKeyId + ":" + razorpayKeySecret).getBytes(StandardCharsets.UTF_8));
            String json = objectMapper.writeValueAsString(Map.of(
                    "amount", amountPaise,
                    "currency", currency,
                    "receipt", receipt
            ));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/orders"))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BadRequestException("Razorpay order creation failed: HTTP " + resp.statusCode());
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(resp.body(), Map.class);
            return String.valueOf(parsed.get("id"));
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Failed to contact Razorpay Orders API: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private String extractNested(Map<String, Object> map, String... keys) {
        Object cur = map;
        for (String k : keys) {
            if (!(cur instanceof Map<?, ?> m)) return null;
            cur = m.get(k);
        }
        return cur != null ? String.valueOf(cur) : null;
    }

    private String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("HMAC calculation failed", e);
        }
    }
}
