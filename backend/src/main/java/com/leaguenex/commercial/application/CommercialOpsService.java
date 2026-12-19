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
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO transfer_market_offers (id, listing_id, buying_club_id, offer_amount, message) VALUES (?, ?, ?, ?, ?)",
                id, listingId, buyingClubId, offerAmount, message);
        return Map.of("id", id, "status", "PENDING");
    }

    // 8. Venue Booking Marketplace
    @Transactional
    public Map<String, Object> bookVenueSlot(UUID venueId, LocalDate slotDate, LocalTime startTime, LocalTime endTime, BigDecimal fee) {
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
        jdbcTemplate.update("INSERT INTO shop_orders (id, user_id, total_amount, status) VALUES (?, ?, ?, 'PLACED')",
                orderId, currentUserId(), total);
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
        return jdbcTemplate.queryForList("SELECT * FROM competition_prize_pools WHERE competition_id = ? ORDER BY created_at DESC", competitionId);
    }
}
