package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.common.storage.FileService.DownloadableFile;
import com.leaguenex.platform.application.BatchOnePlatformService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Fan, Merch, Media & Finance", description = "Fan engagement, merchandise store, media/news/streams, and financial management")
public class FanMerchMediaFinanceController {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final BatchOnePlatformService batchOneService;

    public FanMerchMediaFinanceController(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            BatchOnePlatformService batchOneService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.batchOneService = batchOneService;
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
            Authentication auth, @PathVariable UUID productId, @RequestBody Map<String, Object> body) {
        List<UUID> orgs = jdbcTemplate.queryForList("SELECT organization_id FROM products WHERE id = ?", UUID.class, productId);
        if (orgs.isEmpty()) throw new ResourceNotFoundException("Product not found");
        scopedAccessService.requireOrganizationAccess(auth, orgs.get(0));
        BigDecimal price = body.get("basePrice") != null ? new BigDecimal(String.valueOf(body.get("basePrice"))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE products SET name = COALESCE(?, name), description = COALESCE(?, description), base_price = COALESCE(?, base_price) WHERE id = ? RETURNING *",
                body.get("name"), body.get("description"), price, productId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PatchMapping("/merch/products/{productId}/publish")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publishMerchProduct(
            Authentication auth, @PathVariable UUID productId, @RequestBody(required = false) Map<String, Object> body) {
        boolean active = body == null
                || (!Boolean.FALSE.equals(body.get("active")) && !Boolean.FALSE.equals(body.get("publish")));
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.publishProduct(auth, productId, active)));
    }

    @DeleteMapping("/merch/products/{productId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteMerchProduct(Authentication auth, @PathVariable UUID productId) {
        batchOneService.publishProduct(auth, productId, false);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/merch/products/{productId}/variants")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listProductVariants(@PathVariable UUID productId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM product_variants WHERE product_id = ?", productId)));
    }

    @PostMapping("/merch/products/{productId}/variants")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createProductVariant(
            Authentication auth, @PathVariable UUID productId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchOneService.createVariant(auth, productId, body)));
    }

    @PutMapping("/merch/variants/{variantId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateProductVariant(
            Authentication auth, @PathVariable UUID variantId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.updateVariant(auth, variantId, body)));
    }

    @DeleteMapping("/merch/variants/{variantId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Void>> deleteProductVariant(Authentication auth, @PathVariable UUID variantId) {
        batchOneService.deleteVariant(auth, variantId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PatchMapping("/merch/variants/{variantId}/stock")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adjustVariantStock(
            Authentication auth, @PathVariable UUID variantId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.adjustVariantStock(auth, variantId, body)));
    }

    @GetMapping("/merch/cart")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCart(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.getOrCreateCart(auth)));
    }

    @PostMapping("/merch/cart/items")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addCartItem(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID variantId = UUID.fromString(String.valueOf(body.get("variantId")));
        int qty = ((Number) body.get("quantity")).intValue();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchOneService.addCartItem(auth, variantId, qty)));
    }

    @PatchMapping("/merch/cart/items/{itemId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateCartItem(
            Authentication auth, @PathVariable UUID itemId, @RequestBody Map<String, Object> body) {
        int qty = ((Number) body.get("quantity")).intValue();
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.updateCartItem(auth, itemId, qty)));
    }

    @DeleteMapping("/merch/cart/items/{itemId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> removeCartItem(
            Authentication auth, @PathVariable UUID itemId) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.removeCartItem(auth, itemId)));
    }

    @DeleteMapping("/merch/cart")
    public ResponseEntity<ApiResponse<Map<String, Object>>> clearCart(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.clearCart(auth)));
    }

    @PostMapping("/merch/cart/checkout")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkoutCart(
            Authentication auth,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchOneService.checkoutCart(auth, body, idempotencyKey)));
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

    @GetMapping("/merch/admin/orders")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listAdminMerchOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.listAdminOrders(status, userId, page, size)));
    }

    @PostMapping("/merch/orders/{orderId}/refund")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> refundMerchOrder(
            Authentication auth,
            @PathVariable UUID orderId,
            @RequestBody(required = false) Map<String, String> body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.refundOrder(auth, orderId, reason, idempotencyKey)));
    }

    @PatchMapping("/merch/orders/{orderId}/status")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMerchOrderStatus(
            @PathVariable UUID orderId, @RequestBody Map<String, String> body) {
        String status = body.get("status");
        BatchOnePlatformService.validateOrderStatus(status);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE merch_orders SET status = ? WHERE id = ? RETURNING *", status.toUpperCase(), orderId);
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

    @PostMapping(value = "/media/assets/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadMultipartMediaAsset(
            Authentication auth,
            @RequestPart("file") MultipartFile file,
            @RequestParam String targetType,
            @RequestParam UUID targetId,
            @RequestParam(defaultValue = "IMAGE") String mediaType,
            @RequestParam String title,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                batchOneService.uploadMultipartMediaAsset(auth, file, targetType, targetId, mediaType, title, idempotencyKey)));
    }

    @GetMapping("/media/assets/{assetId}/download")
    public ResponseEntity<Resource> downloadMediaAsset(Authentication auth, @PathVariable UUID assetId) {
        DownloadableFile downloaded = batchOneService.downloadMediaAsset(auth, assetId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(downloaded.metadata().getMimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(downloaded.metadata().getOriginalFilename()).build().toString())
                .body(downloaded.resource());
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

    @GetMapping("/media/news/drafts")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listNewsDrafts() {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.listNewsDrafts()));
    }

    @PutMapping("/media/news/{articleId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateNewsArticle(
            Authentication auth, @PathVariable UUID articleId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.updateNewsArticle(auth, articleId, body)));
    }

    @PatchMapping("/media/news/{articleId}/archive")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> archiveNewsArticle(
            Authentication auth, @PathVariable UUID articleId) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.archiveNewsArticle(auth, articleId)));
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

    @GetMapping("/media/streams/upcoming")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listUpcomingStreams() {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.listUpcomingStreams()));
    }

    @PatchMapping("/media/streams/{streamId}/status")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateStreamStatus(
            Authentication auth, @PathVariable UUID streamId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(
                batchOneService.updateStreamStatus(auth, streamId, body.get("status"))));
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
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT organization_id, status FROM expenses WHERE id = ?", expenseId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Expense not found");
        scopedAccessService.requireOrganizationAccess(auth, (UUID) existing.get(0).get("organization_id"));
        if (!"PENDING".equals(existing.get(0).get("status"))) {
            throw new BusinessRuleException("Only PENDING expenses can be approved");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE expenses SET status = 'APPROVED', approved_by = ? WHERE id = ? RETURNING *", approverId, expenseId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PatchMapping("/finance/expenses/{expenseId}/reject")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rejectExpense(
            Authentication auth, @PathVariable UUID expenseId) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.rejectExpense(auth, expenseId)));
    }

    @PatchMapping("/finance/expenses/{expenseId}/pay")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> payExpense(
            Authentication auth,
            @PathVariable UUID expenseId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.payExpense(auth, expenseId, idempotencyKey)));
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

    @PatchMapping("/finance/prize-distributions/{prizeId}/disburse")
    @PreAuthorize("hasAuthority('COMPETITION_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> disbursePrizeDistribution(
            Authentication auth,
            @PathVariable UUID prizeId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.ok(
                batchOneService.disbursePrizeDistribution(auth, prizeId, idempotencyKey)));
    }

    @PostMapping("/finance/salary-payments")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordSalaryPayment(
            Authentication auth,
            @RequestBody Map<String, Object> body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(batchOneService.scheduleSalaryPayment(auth, body, idempotencyKey)));
    }

    @PatchMapping("/finance/salary-payments/{salaryId}/pay")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> paySalary(
            Authentication auth,
            @PathVariable UUID salaryId,
            @RequestBody(required = false) Map<String, String> body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        String txRef = body != null ? body.get("transactionReference") : null;
        return ResponseEntity.ok(ApiResponse.ok(batchOneService.paySalary(auth, salaryId, txRef, idempotencyKey)));
    }

    @GetMapping("/finance/salary-payments")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSalaryPayments() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM salary_payments ORDER BY created_at DESC")));
    }

    @GetMapping("/finance/ledger")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFinancialLedger(
            Authentication auth,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID clubId,
            @RequestParam(required = false) String entryType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                batchOneService.getFinancialLedger(auth, organizationId, clubId, entryType, page, size)));
    }

    @GetMapping("/finance/export")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> exportFinancialReport(
            Authentication auth,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID clubId,
            @RequestParam(defaultValue = "CSV") String format) {
        return ResponseEntity.ok(ApiResponse.ok(
                batchOneService.exportFinancialReport(auth, organizationId, clubId, format)));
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
