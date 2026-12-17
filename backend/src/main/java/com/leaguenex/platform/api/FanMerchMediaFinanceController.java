package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Fan, Merch, Media & Finance", description = "Fan engagement, merchandise store, media/news/streams, and financial management")
public class FanMerchMediaFinanceController {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public FanMerchMediaFinanceController(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    // ── Fan Engagement (/api/v1/fan) ────────────────────────────────────────

    @PostMapping("/fan/posts")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFanPost(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String targetType = String.valueOf(body.getOrDefault("targetType", "GENERAL")).toUpperCase();
        UUID targetId = body.get("targetId") != null ? UUID.fromString(String.valueOf(body.get("targetId"))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fan_posts (author_user_id, target_type, target_id, title, content) VALUES (?, ?, ?, ?, ?) RETURNING *",
                userId, targetType, targetId, body.get("title"), String.valueOf(body.get("content")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/fan/posts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFanPosts(
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) UUID targetId) {
        if (targetType != null && targetId != null) {
            return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                    "SELECT * FROM fan_posts WHERE target_type = ? AND target_id = ? AND moderation_status <> 'REMOVED' ORDER BY created_at DESC",
                    targetType.toUpperCase(), targetId)));
        }
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM fan_posts WHERE moderation_status <> 'REMOVED' ORDER BY created_at DESC LIMIT 50")));
    }

    @PutMapping("/fan/posts/{postId}")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateFanPost(
            Authentication auth, @PathVariable UUID postId, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE fan_posts SET title = COALESCE(?, title), content = COALESCE(?, content), updated_at = now() WHERE id = ? AND author_user_id = ? RETURNING *",
                body.get("title"), body.get("content"), postId, userId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Post not found or not owned by user");
        return ResponseEntity.ok(ApiResponse.ok(rows.get(0)));
    }

    @DeleteMapping("/fan/posts/{postId}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteFanPost(Authentication auth, @PathVariable UUID postId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        int updated = jdbcTemplate.update(
                "UPDATE fan_posts SET moderation_status = 'REMOVED', updated_at = now() WHERE id = ? AND author_user_id = ?",
                postId, userId);
        if (updated == 0) throw new ResourceNotFoundException("Post not found or not owned by user");
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/fan/posts/{postId}/comments")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> addFanComment(
            Authentication auth, @PathVariable UUID postId, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fan_comments (post_id, author_user_id, content) VALUES (?, ?, ?) RETURNING *",
                postId, userId, String.valueOf(body.get("content")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/fan/posts/{postId}/comments")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFanComments(
            @PathVariable UUID postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page, 0) * safeSize;
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM fan_comments WHERE post_id = ? AND moderation_status <> 'REMOVED' ORDER BY created_at ASC LIMIT ? OFFSET ?",
                postId, safeSize, offset)));
    }

    @PostMapping("/fan/posts/{postId}/likes")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> likePost(Authentication auth, @PathVariable UUID postId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "INSERT INTO fan_likes (user_id, target_type, target_id) VALUES (?, 'POST', ?) ON CONFLICT DO NOTHING",
                userId, postId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("liked", true)));
    }

    @PostMapping("/fan/polls")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFanPoll(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fan_polls (created_by, question, poll_type, options_json, expires_at) VALUES (?, ?, ?, ?::jsonb, ?) RETURNING *",
                userId, String.valueOf(body.get("question")),
                String.valueOf(body.getOrDefault("pollType", "COMMUNITY")),
                String.valueOf(body.getOrDefault("optionsJson", "[\"YES\",\"NO\"]")),
                Timestamp.from(Instant.parse(String.valueOf(body.get("expiresAt")))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/fan/polls/{pollId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFanPoll(@PathVariable UUID pollId) {
        Map<String, Object> poll = jdbcTemplate.queryForMap("SELECT * FROM fan_polls WHERE id = ?", pollId);
        List<Map<String, Object>> tally = jdbcTemplate.queryForList(
                "SELECT selected_option, COUNT(*) AS votes FROM fan_poll_votes WHERE poll_id = ? GROUP BY selected_option", pollId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("poll", poll, "results", tally)));
    }

    @PostMapping("/fan/polls/{pollId}/votes")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> castPollVote(
            Authentication auth, @PathVariable UUID pollId, @RequestBody Map<String, String> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String option = body.get("option");
        if (option == null || option.isBlank()) {
            throw new BusinessRuleException("Poll option is required");
        }
        List<Map<String, Object>> polls = jdbcTemplate.queryForList(
                "SELECT options_json::text AS options_json, expires_at FROM fan_polls WHERE id = ?", pollId);
        if (polls.isEmpty()) throw new ResourceNotFoundException("Poll not found");
        Timestamp expiresAt = (Timestamp) polls.get(0).get("expires_at");
        if (expiresAt != null && expiresAt.toInstant().isBefore(Instant.now())) {
            throw new BusinessRuleException("Poll has expired or is closed");
        }
        String optionsJson = String.valueOf(polls.get(0).get("options_json"));
        if (!optionsJson.contains("\"" + option + "\"")) {
            throw new BusinessRuleException("Invalid option for this poll");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fan_poll_votes (poll_id, user_id, selected_option) VALUES (?, ?, ?) RETURNING *",
                pollId, userId, option);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    // ── Merchandise (/api/v1/merch) ─────────────────────────────────────────

    @GetMapping("/merch/products")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMerchProducts() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM products WHERE active = true ORDER BY created_at DESC")));
    }

    @GetMapping("/merch/products/{productId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMerchProduct(@PathVariable UUID productId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "SELECT * FROM products WHERE id = ?", productId)));
    }

    @PostMapping("/merch/products")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMerchProduct(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO products (organization_id, name, category, description, base_price) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId, String.valueOf(body.get("name")), String.valueOf(body.getOrDefault("category", "APPAREL")),
                body.get("description"), new BigDecimal(String.valueOf(body.get("basePrice"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @PutMapping("/merch/products/{productId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMerchProduct(
            @PathVariable UUID productId, @RequestBody Map<String, Object> body) {
        BigDecimal price = body.get("basePrice") != null ? new BigDecimal(String.valueOf(body.get("basePrice"))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE products SET name = COALESCE(?, name), description = COALESCE(?, description), base_price = COALESCE(?, base_price) WHERE id = ? RETURNING *",
                body.get("name"), body.get("description"), price, productId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @DeleteMapping("/merch/products/{productId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteMerchProduct(@PathVariable UUID productId) {
        jdbcTemplate.update("UPDATE products SET active = false WHERE id = ?", productId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/merch/products/{productId}/variants")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listProductVariants(@PathVariable UUID productId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM product_variants WHERE product_id = ?", productId)));
    }

    @PostMapping("/merch/orders")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> placeMerchOrder(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID variantId = UUID.fromString(String.valueOf(body.get("variantId")));
        int qty = ((Number) body.get("quantity")).intValue();
        if (qty <= 0) throw new BusinessRuleException("Quantity must be positive");
        int updated = jdbcTemplate.update(
                "UPDATE product_variants SET stock_quantity = stock_quantity - ? WHERE id = ? AND stock_quantity >= ?",
                qty, variantId, qty);
        if (updated == 0) throw new BusinessRuleException("Insufficient stock");
        BigDecimal price = jdbcTemplate.queryForObject(
                "SELECT COALESCE(pv.price_override, p.base_price) FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE pv.id = ?",
                BigDecimal.class, variantId);
        Map<String, Object> order = jdbcTemplate.queryForMap(
                "INSERT INTO merch_orders (user_id, total_amount, status) VALUES (?, ?, 'PENDING') RETURNING *",
                userId, price.multiply(BigDecimal.valueOf(qty)));
        jdbcTemplate.update(
                "INSERT INTO merch_order_items (order_id, variant_id, quantity, unit_price) VALUES (?, ?, ?, ?)",
                order.get("id"), variantId, qty, price);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(order));
    }

    @GetMapping("/merch/orders")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMyMerchOrders(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM merch_orders WHERE user_id = ? ORDER BY created_at DESC", userId)));
    }

    @GetMapping("/merch/orders/{orderId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMerchOrder(Authentication auth, @PathVariable UUID orderId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "SELECT * FROM merch_orders WHERE id = ? AND user_id = ?", orderId, userId)));
    }

    @PostMapping("/merch/orders/{orderId}/cancel")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelMerchOrder(Authentication auth, @PathVariable UUID orderId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE merch_orders SET status = 'CANCELLED' WHERE id = ? AND user_id = ? AND status IN ('PENDING', 'CONFIRMED') RETURNING *",
                orderId, userId);
        if (rows.isEmpty()) {
            throw new BusinessRuleException("Order not found or cannot be cancelled");
        }
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT variant_id, quantity FROM merch_order_items WHERE order_id = ?", orderId);
        for (Map<String, Object> item : items) {
            jdbcTemplate.update(
                    "UPDATE product_variants SET stock_quantity = stock_quantity + ? WHERE id = ?",
                    ((Number) item.get("quantity")).intValue(), item.get("variant_id"));
        }
        return ResponseEntity.ok(ApiResponse.ok(rows.get(0)));
    }

    @PatchMapping("/merch/orders/{orderId}/status")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMerchOrderStatus(
            @PathVariable UUID orderId, @RequestBody Map<String, String> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE merch_orders SET status = ? WHERE id = ? RETURNING *", body.get("status"), orderId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    // ── Media & Content (/api/v1/media) ─────────────────────────────────────

    @PostMapping("/media/assets")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadMediaAsset(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO media_assets (uploaded_by, target_type, target_id, media_type, title, external_url) VALUES (?, ?, ?, ?, ?, ?) RETURNING *",
                userId, String.valueOf(body.get("targetType")).toUpperCase(),
                UUID.fromString(String.valueOf(body.get("targetId"))),
                String.valueOf(body.getOrDefault("mediaType", "IMAGE")).toUpperCase(),
                String.valueOf(body.get("title")), body.get("externalUrl"));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/media/assets")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMediaAssets(
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) UUID targetId) {
        if (targetType != null && targetId != null) {
            return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                    "SELECT * FROM media_assets WHERE target_type = ? AND target_id = ? ORDER BY created_at DESC",
                    targetType.toUpperCase(), targetId)));
        }
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM media_assets ORDER BY created_at DESC LIMIT 50")));
    }

    @GetMapping("/media/assets/{assetId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMediaAsset(@PathVariable UUID assetId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "SELECT * FROM media_assets WHERE id = ?", assetId)));
    }

    @DeleteMapping("/media/assets/{assetId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteMediaAsset(@PathVariable UUID assetId) {
        jdbcTemplate.update("DELETE FROM media_assets WHERE id = ?", assetId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/media/news")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createNewsArticle(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO news_articles (author_user_id, title, category, content) VALUES (?, ?, ?, ?) RETURNING *",
                userId, String.valueOf(body.get("title")),
                String.valueOf(body.getOrDefault("category", "GENERAL")), String.valueOf(body.get("content")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/media/news")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublishedNews() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM news_articles WHERE status = 'PUBLISHED' ORDER BY published_at DESC NULLS LAST, created_at DESC")));
    }

    @GetMapping("/media/news/{articleId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNewsArticle(@PathVariable UUID articleId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "SELECT * FROM news_articles WHERE id = ?", articleId)));
    }

    @PatchMapping("/media/news/{articleId}/publish")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> publishNewsArticle(
            @PathVariable UUID articleId, @RequestBody(required = false) Map<String, Object> body) {
        boolean publish = body == null || !Boolean.FALSE.equals(body.get("publish"));
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE news_articles SET status = ?, published_at = CASE WHEN ? THEN now() ELSE NULL END WHERE id = ? RETURNING *",
                publish ? "PUBLISHED" : "DRAFT", publish, articleId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PostMapping("/media/streams")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('MATCH_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerLiveStream(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO live_streams (match_id, platform, stream_url, starts_at) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("matchId"))),
                String.valueOf(body.get("platform")),
                String.valueOf(body.get("streamUrl")),
                Timestamp.from(Instant.parse(String.valueOf(body.get("startsAt")))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/media/streams/{matchId}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getStreamsForMatch(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM live_streams WHERE match_id = ? ORDER BY starts_at DESC", matchId)));
    }

    // ── Finance (/api/v1/finance) ───────────────────────────────────────────

    @PostMapping("/finance/budgets")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBudget(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO budgets (organization_id, scope_type, scope_id, fiscal_year, allocated_amount) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId, String.valueOf(body.getOrDefault("scopeType", "ORGANIZATION")),
                UUID.fromString(String.valueOf(body.getOrDefault("scopeId", orgId.toString()))),
                String.valueOf(body.get("fiscalYear")), new BigDecimal(String.valueOf(body.get("allocatedAmount"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/finance/budgets")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBudgets() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM budgets ORDER BY created_at DESC")));
    }

    @GetMapping("/finance/budgets/{budgetId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBudget(@PathVariable UUID budgetId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap("SELECT * FROM budgets WHERE id = ?", budgetId)));
    }

    @PostMapping("/finance/expenses")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordExpense(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO expenses (organization_id, category, description, amount, submitted_by) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orgId, String.valueOf(body.get("category")), String.valueOf(body.get("description")),
                new BigDecimal(String.valueOf(body.get("amount"))), userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/finance/expenses")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listExpenses() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM expenses ORDER BY created_at DESC")));
    }

    @PatchMapping("/finance/expenses/{expenseId}/approve")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveExpense(
            Authentication auth, @PathVariable UUID expenseId) {
        UUID approverId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE expenses SET status = 'APPROVED', approved_by = ? WHERE id = ? RETURNING *", approverId, expenseId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PostMapping("/finance/prize-distributions")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPrizeDistribution(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO prize_distributions (competition_id, team_id, rank_position, amount) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("competitionId"))),
                UUID.fromString(String.valueOf(body.get("teamId"))),
                ((Number) body.get("rankPosition")).intValue(),
                new BigDecimal(String.valueOf(body.get("amount"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/finance/prize-distributions")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPrizeDistributions() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM prize_distributions ORDER BY created_at DESC")));
    }

    @PostMapping("/finance/salary-payments")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordSalaryPayment(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO salary_payments (organization_id, recipient_user_id, period_label, amount, status) VALUES (?, ?, ?, ?, 'PAID') RETURNING *",
                orgId, UUID.fromString(String.valueOf(body.get("recipientUserId"))),
                String.valueOf(body.get("periodLabel")), new BigDecimal(String.valueOf(body.get("amount"))));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/finance/salary-payments")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSalaryPayments() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM salary_payments ORDER BY created_at DESC")));
    }

    @GetMapping("/finance/summary/{clubId}/{season}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFinancialSummary(
            @PathVariable UUID clubId, @PathVariable String season) {
        BigDecimal budget = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(allocated_amount), 0) FROM budgets WHERE scope_id = ? AND fiscal_year = ?",
                BigDecimal.class, clubId, season);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "clubId", clubId, "season", season, "allocatedBudget", budget != null ? budget : BigDecimal.ZERO)));
    }
}
