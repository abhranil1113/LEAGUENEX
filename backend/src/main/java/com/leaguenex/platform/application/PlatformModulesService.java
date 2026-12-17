package com.leaguenex.platform.application;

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
public class PlatformModulesService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public PlatformModulesService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    // ── Phase 1: Fan Engagement ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFanPosts() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM fan_posts WHERE moderation_status <> 'REMOVED' ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createFanPost(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String targetType = String.valueOf(body.getOrDefault("targetType", "GENERAL")).toUpperCase();
        UUID targetId = body.get("targetId") != null && !String.valueOf(body.get("targetId")).isBlank()
                ? UUID.fromString(String.valueOf(body.get("targetId"))) : null;
        return jdbcTemplate.queryForMap(
                "INSERT INTO fan_posts (author_user_id, target_type, target_id, title, content) VALUES (?, ?, ?, ?, ?) RETURNING *",
                userId, targetType, targetId,
                body.get("title") != null ? String.valueOf(body.get("title")) : null,
                String.valueOf(body.get("content"))
        );
    }

    @Transactional
    public Map<String, Object> toggleFanLike(Authentication auth, String targetType, UUID targetId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        int deleted = jdbcTemplate.update(
                "DELETE FROM fan_likes WHERE user_id = ? AND target_type = ? AND target_id = ?",
                userId, targetType.toUpperCase(), targetId);
        if (deleted > 0) {
            return Map.of("liked", false);
        }
        jdbcTemplate.update(
                "INSERT INTO fan_likes (user_id, target_type, target_id) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                userId, targetType.toUpperCase(), targetId);
        return Map.of("liked", true);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFanPolls() {
        return jdbcTemplate.queryForList("SELECT * FROM fan_polls ORDER BY created_at DESC LIMIT 30");
    }

    @Transactional
    public Map<String, Object> voteFanPoll(Authentication auth, UUID pollId, String option) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO fan_poll_votes (poll_id, user_id, selected_option) VALUES (?, ?, ?) RETURNING *",
                pollId, userId, option);
    }

    // ── Phase 2: Merchandise & E-Commerce ───────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listProducts() {
        return jdbcTemplate.queryForList("SELECT * FROM products WHERE active = true ORDER BY created_at DESC");
    }

    @Transactional
    public Map<String, Object> createProduct(Authentication auth, Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        return jdbcTemplate.queryForMap(
                "INSERT INTO products (organization_id, name, category, description, base_price) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId,
                String.valueOf(body.get("name")),
                String.valueOf(body.getOrDefault("category", "APPAREL")),
                body.get("description") != null ? String.valueOf(body.get("description")) : null,
                new BigDecimal(String.valueOf(body.get("basePrice")))
        );
    }

    @Transactional
    public Map<String, Object> placeMerchOrder(Authentication auth, UUID variantId, int quantity) {
        if (quantity <= 0) throw new BusinessRuleException("Quantity must be positive");
        UUID userId = scopedAccessService.currentUserId(auth);
        int updated = jdbcTemplate.update(
                "UPDATE product_variants SET stock_quantity = stock_quantity - ? WHERE id = ? AND stock_quantity >= ?",
                quantity, variantId, quantity);
        if (updated == 0) throw new BusinessRuleException("Insufficient stock for variant");

        BigDecimal unitPrice = jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(pv.price_override, p.base_price)
                FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE pv.id = ?
                """,
                BigDecimal.class, variantId);
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(quantity));
        Map<String, Object> order = jdbcTemplate.queryForMap(
                "INSERT INTO merch_orders (user_id, total_amount, status) VALUES (?, ?, 'PENDING') RETURNING *",
                userId, total);
        jdbcTemplate.update(
                "INSERT INTO merch_order_items (order_id, variant_id, quantity, unit_price) VALUES (?, ?, ?, ?)",
                order.get("id"), variantId, quantity, unitPrice);
        return order;
    }

    // ── Phase 3: Media, News & Live Streams ─────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listNewsArticles() {
        return jdbcTemplate.queryForList("SELECT * FROM news_articles ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createNewsArticle(Authentication auth, Map<String, Object> body) {
        UUID authorId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO news_articles (author_user_id, title, category, content, status) VALUES (?, ?, ?, ?, ?) RETURNING *",
                authorId,
                String.valueOf(body.get("title")),
                String.valueOf(body.getOrDefault("category", "LEAGUE_NEWS")),
                String.valueOf(body.get("content")),
                String.valueOf(body.getOrDefault("status", "DRAFT"))
        );
    }

    // ── Phase 4: Financial Management ───────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listBudgets() {
        return jdbcTemplate.queryForList("SELECT * FROM budgets ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createBudget(Authentication auth, Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        return jdbcTemplate.queryForMap(
                "INSERT INTO budgets (organization_id, scope_type, scope_id, fiscal_year, allocated_amount) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId,
                String.valueOf(body.getOrDefault("scopeType", "ORGANIZATION")),
                UUID.fromString(String.valueOf(body.getOrDefault("scopeId", orgId.toString()))),
                String.valueOf(body.get("fiscalYear")),
                new BigDecimal(String.valueOf(body.get("allocatedAmount")))
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listExpenses() {
        return jdbcTemplate.queryForList("SELECT * FROM expenses ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> submitExpense(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        return jdbcTemplate.queryForMap(
                "INSERT INTO expenses (organization_id, category, description, amount, submitted_by) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId,
                String.valueOf(body.get("category")),
                String.valueOf(body.get("description")),
                new BigDecimal(String.valueOf(body.get("amount"))),
                userId
        );
    }

    // ── Phase 5: Training & Youth Academy ───────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTrainingSessions(UUID teamId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM training_sessions WHERE team_id = ? ORDER BY session_date DESC", teamId);
    }

    @Transactional
    public Map<String, Object> createTrainingSession(Authentication auth, Map<String, Object> body) {
        UUID coachId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO training_sessions (team_id, coach_user_id, title, session_date, location) VALUES (?, ?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("teamId"))),
                coachId,
                String.valueOf(body.get("title")),
                Timestamp.from(Instant.parse(String.valueOf(body.get("sessionDate")))),
                body.get("location") != null ? String.valueOf(body.get("location")) : null
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAcademyPrograms() {
        return jdbcTemplate.queryForList("SELECT * FROM academy_programs WHERE active = true ORDER BY created_at DESC");
    }

    // ── Phase 6: Equipment & Travel ─────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listEquipmentItems() {
        return jdbcTemplate.queryForList("SELECT * FROM equipment_items ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTravelPlans(UUID teamId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM travel_plans WHERE team_id = ? ORDER BY departure_at DESC", teamId);
    }

    // ── Phase 7: Volunteers & Referee Evaluations ───────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listVolunteers() {
        return jdbcTemplate.queryForList("SELECT * FROM volunteers ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> submitRefereeEvaluation(Authentication auth, UUID matchId, Map<String, Object> body) {
        UUID assessorId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO referee_evaluations (match_id, referee_user_id, assessor_user_id, overall_score, feedback) VALUES (?, ?, ?, ?, ?) RETURNING *",
                matchId,
                UUID.fromString(String.valueOf(body.get("refereeUserId"))),
                assessorId,
                new BigDecimal(String.valueOf(body.get("overallScore"))),
                body.get("feedback") != null ? String.valueOf(body.get("feedback")) : null
        );
    }

    // ── Phase 8: Fantasy Sports ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFantasyLeagues() {
        return jdbcTemplate.queryForList("SELECT * FROM fantasy_leagues ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createFantasyLeague(Authentication auth, Map<String, Object> body) {
        UUID ownerId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO fantasy_leagues (competition_id, owner_user_id, name, visibility) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("competitionId"))),
                ownerId,
                String.valueOf(body.get("name")),
                String.valueOf(body.getOrDefault("visibility", "PUBLIC"))
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getFantasyLeaderboard(UUID fantasyLeagueId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM fantasy_leaderboards WHERE fantasy_league_id = ? ORDER BY rank_position ASC",
                fantasyLeagueId);
    }
}
