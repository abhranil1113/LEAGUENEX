package com.leaguenex.commercial.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommercialOpsService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public CommercialOpsService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    // 5. Club Subscriptions
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPlans() {
        return jdbcTemplate.queryForList("SELECT * FROM club_subscription_plans WHERE is_active = TRUE ORDER BY monthly_price ASC");
    }

    @Transactional
    public Map<String, Object> createPlan(String name, BigDecimal monthlyPrice, int maxTeams) {
        if (!scopedAccessService.isSuperAdmin()) throw new ForbiddenException("Only SUPER_ADMIN can create subscription plans");
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO club_subscription_plans (id, name, monthly_price, max_teams) VALUES (?, ?, ?, ?)", id, name, monthlyPrice, maxTeams);
        return Map.of("id", id, "name", name);
    }

    @Transactional
    public Map<String, Object> subscribeClub(UUID clubId, UUID planId) {
        scopedAccessService.requireClubAccess(clubId);
        UUID id = UUID.randomUUID();
        Instant exp = Instant.now().plus(30, ChronoUnit.DAYS);
        jdbcTemplate.update("INSERT INTO club_subscriptions (id, club_id, plan_id, status, expires_at) VALUES (?, ?, ?, 'ACTIVE', ?)",
                id, clubId, planId, java.sql.Timestamp.from(exp));
        return Map.of("id", id, "clubId", clubId, "status", "ACTIVE");
    }

    // 6. Advanced Payment Ledger
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listLedger() {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Unauthorized to view financial ledger");
        }
        return jdbcTemplate.queryForList("SELECT * FROM financial_ledger_entries ORDER BY created_at DESC LIMIT 100");
    }

    @Transactional
    public Map<String, Object> reconcileEntry(UUID entryId) {
        if (!scopedAccessService.isSuperAdmin()) throw new ForbiddenException("Only SUPER_ADMIN can reconcile ledger entries");
        jdbcTemplate.update("UPDATE financial_ledger_entries SET reconciled = TRUE WHERE id = ?", entryId);
        return Map.of("id", entryId, "reconciled", true);
    }

    // 7. Player Transfer Marketplace
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTransferListings() {
        return jdbcTemplate.queryForList("SELECT * FROM transfer_market_listings WHERE status = 'OPEN' ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createTransferListing(UUID athleteId, UUID clubId, BigDecimal askingFee) {
        scopedAccessService.requireClubAccess(clubId);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO transfer_market_listings (id, athlete_id, club_id, asking_fee) VALUES (?, ?, ?, ?)",
                id, athleteId, clubId, askingFee);
        return Map.of("id", id, "status", "OPEN");
    }

    @Transactional
    public Map<String, Object> submitTransferOffer(UUID listingId, UUID buyingClubId, BigDecimal offerAmount, String message) {
        scopedAccessService.requireClubAccess(buyingClubId);
        if (offerAmount == null || offerAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Offer amount must be positive");
        }
        Long open = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transfer_market_listings WHERE id = ? AND status = 'OPEN'",
                Long.class, listingId);
        if (open == null || open == 0) {
            throw new BadRequestException("Transfer listing is not open for offers");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO transfer_market_offers (id, listing_id, buying_club_id, offer_amount, message) VALUES (?, ?, ?, ?, ?)",
                id, listingId, buyingClubId, offerAmount, message);
        return Map.of("id", id, "status", "PENDING");
    }

    // 8. Venue Booking Marketplace
    @Transactional
    public Map<String, Object> bookVenueSlot(UUID venueId, LocalDate slotDate, LocalTime startTime, LocalTime endTime, BigDecimal fee) {
        if (startTime == null || endTime == null || !startTime.isBefore(endTime)) {
            throw new BadRequestException("startTime must be before endTime");
        }
        jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))", Object.class, "venue_book_" + venueId + "_" + slotDate);
        Long overlaps = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM venue_marketplace_bookings
                WHERE venue_id = ? AND slot_date = ? AND status <> 'CANCELLED'
                  AND start_time < ? AND end_time > ?
                """, Long.class, venueId, slotDate, endTime, startTime);
        if (overlaps != null && overlaps > 0) {
            throw new BadRequestException("Venue slot overlaps with an existing booking");
        }
        UUID id = UUID.randomUUID();
        try {
            jdbcTemplate.update("""
                    INSERT INTO venue_marketplace_bookings (id, venue_id, booked_by, slot_date, start_time, end_time, total_fee)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, id, venueId, currentUserId(), slotDate, startTime, endTime, fee != null ? fee : BigDecimal.ZERO);
            return Map.of("id", id, "venueId", venueId, "status", "CONFIRMED");
        } catch (DataIntegrityViolationException ex) {
            throw new BadRequestException("Venue slot is already booked");
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myVenueBookings() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM venue_marketplace_bookings WHERE booked_by = ? ORDER BY slot_date DESC LIMIT 50",
                currentUserId());
    }

    // 9. Merchandise Marketplace
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listShopProducts() {
        return jdbcTemplate.queryForList("SELECT * FROM shop_products WHERE is_active = TRUE ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> placeShopOrder(UUID productId, int quantity) {
        if (quantity <= 0) throw new BadRequestException("Quantity must be positive");
        int updated = jdbcTemplate.update(
                "UPDATE shop_products SET stock_qty = stock_qty - ? WHERE id = ? AND is_active = TRUE AND stock_qty >= ?",
                quantity, productId, quantity);
        if (updated == 0) throw new BadRequestException("Insufficient product stock or product unavailable");
        BigDecimal price = jdbcTemplate.queryForObject("SELECT price FROM shop_products WHERE id = ?", BigDecimal.class, productId);
        BigDecimal total = price.multiply(BigDecimal.valueOf(quantity));
        UUID orderId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO shop_orders (id, user_id, product_id, quantity, total_amount, status) VALUES (?, ?, ?, ?, ?, 'PLACED')",
                orderId, currentUserId(), productId, quantity, total);
        return Map.of("orderId", orderId, "totalAmount", total, "status", "PLACED");
    }

    // 10. Sponsorship Contracts
    @Transactional
    public Map<String, Object> createSponsorshipContract(UUID leagueId, String sponsorName, String tier, BigDecimal value) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only LEAGUE_ADMIN or SUPER_ADMIN can create sponsorship contracts");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO sponsorship_contracts_v2 (id, league_id, sponsor_name, package_tier, contract_value)
                VALUES (?, ?, ?, ?, ?)
                """, id, leagueId, sponsorName, tier, value);
        return Map.of("id", id, "status", "DRAFT");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSponsorshipContracts(UUID leagueId) {
        if (!scopedAccessService.isSuperAdmin()
                && (!scopedAccessService.hasRole("LEAGUE_ADMIN") || !scopedAccessService.authorizedLeagueIds().contains(leagueId))) {
            throw new ForbiddenException("Unauthorized to view sponsorship contracts for this league");
        }
        return jdbcTemplate.queryForList("SELECT * FROM sponsorship_contracts_v2 WHERE league_id = ? ORDER BY created_at DESC", leagueId);
    }

    // 11. Prize Distribution
    @Transactional
    public Map<String, Object> createPrizePool(UUID competitionId, BigDecimal totalPool) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only LEAGUE_ADMIN or SUPER_ADMIN can manage prize pools");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO competition_prize_pools (id, competition_id, total_pool) VALUES (?, ?, ?)",
                id, competitionId, totalPool);
        return Map.of("id", id, "totalPool", totalPool, "status", "DRAFT");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPrizePools(UUID competitionId) {
        scopedAccessService.requireLeagueOrSuperAdmin();
        return jdbcTemplate.queryForList("SELECT * FROM competition_prize_pools WHERE competition_id = ? ORDER BY created_at DESC", competitionId);
    }

    // ==================== EXTENDED PHASE 2 WORKFLOWS ====================

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getClubSubscription(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForList(
                "SELECT cs.*, p.name AS plan_name, p.monthly_price FROM club_subscriptions cs JOIN club_subscription_plans p ON p.id = cs.plan_id WHERE cs.club_id = ? ORDER BY cs.created_at DESC",
                clubId);
    }

    @Transactional
    public Map<String, Object> cancelClubSubscription(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        jdbcTemplate.update("UPDATE club_subscriptions SET status = 'CANCELLED' WHERE club_id = ? AND status = 'ACTIVE'", clubId);
        return Map.of("clubId", clubId, "status", "CANCELLED");
    }

    @Transactional
    public Map<String, Object> withdrawTransferListing(UUID listingId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT club_id FROM transfer_market_listings WHERE id = ? AND status = 'OPEN'", listingId);
        if (rows.isEmpty()) throw new BadRequestException("Open transfer listing not found");
        scopedAccessService.requireClubAccess((UUID) rows.get(0).get("club_id"));
        jdbcTemplate.update("UPDATE transfer_market_listings SET status = 'WITHDRAWN' WHERE id = ? AND status = 'OPEN'", listingId);
        return Map.of("listingId", listingId, "status", "WITHDRAWN");
    }

    @Transactional
    public Map<String, Object> respondTransferOffer(UUID offerId, String status) {
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("ACCEPTED", "REJECTED", "COUNTERED", "WITHDRAWN").contains(norm)) {
            throw new BadRequestException("Invalid offer status: " + status);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT o.buying_club_id, l.club_id AS selling_club_id
                FROM transfer_market_offers o
                JOIN transfer_market_listings l ON l.id = o.listing_id
                WHERE o.id = ?
                """, offerId);
        if (rows.isEmpty()) throw new BadRequestException("Transfer offer not found");
        UUID clubToVerify = "WITHDRAWN".equals(norm)
                ? (UUID) rows.get(0).get("buying_club_id")
                : (UUID) rows.get(0).get("selling_club_id");
        scopedAccessService.requireClubAccess(clubToVerify);
        jdbcTemplate.update("UPDATE transfer_market_offers SET status = ? WHERE id = ?", norm, offerId);
        return Map.of("offerId", offerId, "status", norm);
    }

    @Transactional
    public Map<String, Object> cancelVenueBooking(UUID bookingId) {
        int updated = jdbcTemplate.update(
                "UPDATE venue_marketplace_bookings SET status = 'CANCELLED' WHERE id = ? AND booked_by = ?",
                bookingId, currentUserId());
        if (updated == 0) throw new BadRequestException("Booking not found or unauthorized");
        return Map.of("bookingId", bookingId, "status", "CANCELLED");
    }

    @Transactional
    public Map<String, Object> cancelShopOrder(UUID orderId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE shop_orders SET status = 'CANCELLED' WHERE id = ? AND user_id = ? AND status = 'PLACED' RETURNING product_id, quantity",
                orderId, currentUserId());
        if (rows.isEmpty()) throw new BadRequestException("Order cannot be cancelled");
        UUID productId = (UUID) rows.get(0).get("product_id");
        Integer qty = rows.get(0).get("quantity") != null ? ((Number) rows.get(0).get("quantity")).intValue() : 0;
        if (productId != null && qty > 0) {
            jdbcTemplate.update("UPDATE shop_products SET stock_qty = stock_qty + ? WHERE id = ?", qty, productId);
        }
        return Map.of("orderId", orderId, "status", "CANCELLED");
    }

    @Transactional
    public Map<String, Object> activateSponsorshipContract(UUID contractId) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only LEAGUE_ADMIN or SUPER_ADMIN can activate contracts");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT league_id FROM sponsorship_contracts_v2 WHERE id = ?", contractId);
        if (rows.isEmpty()) throw new BadRequestException("Sponsorship contract not found");
        UUID leagueId = (UUID) rows.get(0).get("league_id");
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.authorizedLeagueIds().contains(leagueId)) {
            throw new ForbiddenException("Unauthorized to activate contract for this league");
        }
        jdbcTemplate.update("UPDATE sponsorship_contracts_v2 SET status = 'ACTIVE' WHERE id = ? AND status = 'DRAFT'", contractId);
        return Map.of("contractId", contractId, "status", "ACTIVE");
    }

    @Transactional
    public Map<String, Object> createPrizePayout(UUID poolId, UUID recipientId, BigDecimal amount) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only LEAGUE_ADMIN or SUPER_ADMIN can create prize payouts");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Payout amount must be positive");
        }
        BigDecimal totalPool = jdbcTemplate.queryForObject(
                "SELECT total_pool FROM competition_prize_pools WHERE id = ? FOR UPDATE", BigDecimal.class, poolId);
        BigDecimal allocated = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM prize_payouts WHERE pool_id = ? AND status <> 'REJECTED'",
                BigDecimal.class, poolId);
        if (totalPool == null || allocated.add(amount).compareTo(totalPool) > 0) {
            throw new BadRequestException("Payout exceeds available prize pool balance");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO prize_payouts (id, pool_id, recipient_id, amount) VALUES (?, ?, ?, ?)",
                id, poolId, recipientId, amount);
        return Map.of("id", id, "poolId", poolId, "status", "PENDING");
    }

    @Transactional
    public Map<String, Object> approvePrizePayout(UUID payoutId, String status) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only LEAGUE_ADMIN or SUPER_ADMIN can approve payouts");
        }
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("APPROVED", "REJECTED", "PAID").contains(norm)) {
            throw new BadRequestException("Invalid payout status: " + status);
        }
        jdbcTemplate.update("UPDATE prize_payouts SET status = ? WHERE id = ?", norm, payoutId);
        return Map.of("payoutId", payoutId, "status", norm);
    }
}
