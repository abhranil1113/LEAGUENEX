package com.leaguenex.platform.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.storage.FileService;
import com.leaguenex.common.storage.FileService.DownloadableFile;
import com.leaguenex.common.storage.FileService.FileUploadResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BatchOnePlatformService {

    private static final Set<String> VALID_ORDER_STATUSES =
            Set.of("PENDING", "CONFIRMED", "SHIPPED", "DELIVERED", "CANCELLED", "REFUNDED");
    private static final Set<String> VALID_STREAM_STATUSES = Set.of("SCHEDULED", "LIVE", "ENDED");
    private static final Set<String> VALID_MEDIA_TARGETS = Set.of("MATCH", "TEAM", "ATHLETE", "CLUB", "LEAGUE");
    private static final Set<String> VALID_MEDIA_TYPES = Set.of("IMAGE", "VIDEO", "HIGHLIGHT");

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final FileService fileService;
    private final ObjectMapper objectMapper;

    public BatchOnePlatformService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            FileService fileService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.fileService = fileService;
        this.objectMapper = objectMapper;
    }

    // ── Merchandise ─────────────────────────────────────────────────────────

    @Transactional
    public Map<String, Object> publishProduct(Authentication auth, UUID productId, boolean active) {
        UUID orgId = requireProductOrgAccess(auth, productId);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE products SET active = ? WHERE id = ? RETURNING *", active, productId);
        writeAuditLog(scopedAccessService.currentUserId(auth),
                active ? "MERCH_PRODUCT_PUBLISHED" : "MERCH_PRODUCT_UNPUBLISHED", "PRODUCT", productId, orgId);
        return row;
    }

    @Transactional
    public Map<String, Object> createVariant(Authentication auth, UUID productId, Map<String, Object> body) {
        UUID orgId = requireProductOrgAccess(auth, productId);
        String sku = requireNonBlank(body.get("sku"), "sku");
        int stock = body.get("stockQuantity") != null ? ((Number) body.get("stockQuantity")).intValue() : 0;
        if (stock < 0) throw new BusinessRuleException("stockQuantity cannot be negative");
        BigDecimal priceOverride = body.get("priceOverride") != null
                ? new BigDecimal(String.valueOf(body.get("priceOverride"))) : null;
        if (priceOverride != null && priceOverride.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("priceOverride cannot be negative");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO product_variants (product_id, sku, size, color, price_override, stock_quantity) VALUES (?, ?, ?, ?, ?, ?) RETURNING *",
                productId, sku, body.get("size"), body.get("color"), priceOverride, stock);
        writeAuditLog(scopedAccessService.currentUserId(auth), "MERCH_VARIANT_CREATED", "PRODUCT_VARIANT",
                (UUID) row.get("id"), orgId);
        return row;
    }

    @Transactional
    public Map<String, Object> updateVariant(Authentication auth, UUID variantId, Map<String, Object> body) {
        UUID orgId = requireVariantOrgAccess(auth, variantId);
        Integer stock = body.get("stockQuantity") != null ? ((Number) body.get("stockQuantity")).intValue() : null;
        if (stock != null && stock < 0) throw new BusinessRuleException("stockQuantity cannot be negative");
        BigDecimal priceOverride = body.get("priceOverride") != null
                ? new BigDecimal(String.valueOf(body.get("priceOverride"))) : null;
        if (priceOverride != null && priceOverride.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("priceOverride cannot be negative");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE product_variants
                SET sku = COALESCE(?, sku),
                    size = COALESCE(?, size),
                    color = COALESCE(?, color),
                    price_override = COALESCE(?, price_override),
                    stock_quantity = COALESCE(?, stock_quantity)
                WHERE id = ? RETURNING *
                """,
                body.get("sku"), body.get("size"), body.get("color"), priceOverride, stock, variantId);
        writeAuditLog(scopedAccessService.currentUserId(auth), "MERCH_VARIANT_UPDATED", "PRODUCT_VARIANT",
                variantId, orgId);
        return row;
    }

    @Transactional
    public void deleteVariant(Authentication auth, UUID variantId) {
        UUID orgId = requireVariantOrgAccess(auth, variantId);
        Long orderRefs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM merch_order_items WHERE variant_id = ?", Long.class, variantId);
        if (orderRefs != null && orderRefs > 0) {
            throw new BusinessRuleException("Cannot delete variant with existing orders; set stock to 0 instead");
        }
        jdbcTemplate.update("DELETE FROM product_variants WHERE id = ?", variantId);
        writeAuditLog(scopedAccessService.currentUserId(auth), "MERCH_VARIANT_DELETED", "PRODUCT_VARIANT",
                variantId, orgId);
    }

    @Transactional
    public Map<String, Object> adjustVariantStock(Authentication auth, UUID variantId, Map<String, Object> body) {
        UUID orgId = requireVariantOrgAccess(auth, variantId);
        if (body.containsKey("stockQuantity")) {
            int exact = ((Number) body.get("stockQuantity")).intValue();
            if (exact < 0) throw new BusinessRuleException("stockQuantity cannot be negative");
            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "UPDATE product_variants SET stock_quantity = ? WHERE id = ? RETURNING *", exact, variantId);
            writeAuditLog(scopedAccessService.currentUserId(auth), "MERCH_STOCK_SET", "PRODUCT_VARIANT",
                    variantId, orgId);
            return row;
        }
        if (body.containsKey("delta")) {
            int delta = ((Number) body.get("delta")).intValue();
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "UPDATE product_variants SET stock_quantity = stock_quantity + ? WHERE id = ? AND stock_quantity + ? >= 0 RETURNING *",
                    delta, variantId, delta);
            if (rows.isEmpty()) throw new BusinessRuleException("Resulting stock cannot be negative");
            writeAuditLog(scopedAccessService.currentUserId(auth), "MERCH_STOCK_ADJUSTED", "PRODUCT_VARIANT",
                    variantId, orgId);
            return rows.get(0);
        }
        throw new BusinessRuleException("Provide stockQuantity or delta");
    }

    @Transactional
    public Map<String, Object> getOrCreateCart(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID cartId = ensureCart(userId);
        return buildCartResponse(cartId, userId);
    }

    @Transactional
    public Map<String, Object> addCartItem(Authentication auth, UUID variantId, int quantity) {
        if (quantity <= 0) throw new BusinessRuleException("Quantity must be positive");
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID cartId = ensureCart(userId);
        List<Map<String, Object>> variantRows = jdbcTemplate.queryForList(
                "SELECT pv.id, pv.stock_quantity, p.active FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE pv.id = ?",
                variantId);
        if (variantRows.isEmpty()) throw new ResourceNotFoundException("Product variant not found");
        if (!Boolean.TRUE.equals(variantRows.get(0).get("active"))) {
            throw new BusinessRuleException("Product is not published");
        }
        int stock = ((Number) variantRows.get(0).get("stock_quantity")).intValue();
        List<Integer> existingQty = jdbcTemplate.queryForList(
                "SELECT quantity FROM merch_cart_items WHERE cart_id = ? AND variant_id = ?",
                Integer.class, cartId, variantId);
        int targetQty = quantity + (existingQty.isEmpty() ? 0 : existingQty.get(0));
        if (targetQty > stock) throw new BusinessRuleException("Requested quantity exceeds available stock");

        jdbcTemplate.update(
                """
                INSERT INTO merch_cart_items (cart_id, variant_id, quantity)
                VALUES (?, ?, ?)
                ON CONFLICT (cart_id, variant_id) DO UPDATE SET quantity = merch_cart_items.quantity + EXCLUDED.quantity
                """,
                cartId, variantId, quantity);
        jdbcTemplate.update("UPDATE merch_carts SET updated_at = now() WHERE id = ?", cartId);
        return buildCartResponse(cartId, userId);
    }

    @Transactional
    public Map<String, Object> updateCartItem(Authentication auth, UUID itemId, int quantity) {
        if (quantity <= 0) throw new BusinessRuleException("Quantity must be positive");
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID cartId = ensureCart(userId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT mci.id, pv.stock_quantity
                FROM merch_cart_items mci
                JOIN product_variants pv ON pv.id = mci.variant_id
                WHERE mci.id = ? AND mci.cart_id = ?
                """,
                itemId, cartId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Cart item not found");
        int stock = ((Number) rows.get(0).get("stock_quantity")).intValue();
        if (quantity > stock) throw new BusinessRuleException("Requested quantity exceeds available stock");
        jdbcTemplate.update("UPDATE merch_cart_items SET quantity = ? WHERE id = ?", quantity, itemId);
        jdbcTemplate.update("UPDATE merch_carts SET updated_at = now() WHERE id = ?", cartId);
        return buildCartResponse(cartId, userId);
    }

    @Transactional
    public Map<String, Object> removeCartItem(Authentication auth, UUID itemId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID cartId = ensureCart(userId);
        int deleted = jdbcTemplate.update("DELETE FROM merch_cart_items WHERE id = ? AND cart_id = ?", itemId, cartId);
        if (deleted == 0) throw new ResourceNotFoundException("Cart item not found");
        jdbcTemplate.update("UPDATE merch_carts SET updated_at = now() WHERE id = ?", cartId);
        return buildCartResponse(cartId, userId);
    }

    @Transactional
    public Map<String, Object> clearCart(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID cartId = ensureCart(userId);
        jdbcTemplate.update("DELETE FROM merch_cart_items WHERE cart_id = ?", cartId);
        jdbcTemplate.update("UPDATE merch_carts SET updated_at = now() WHERE id = ?", cartId);
        return buildCartResponse(cartId, userId);
    }

    @Transactional
    public Map<String, Object> checkoutCart(Authentication auth, Map<String, Object> body, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String requestHash = sha256("CHECKOUT:" + userId + ":" + (body != null ? body.toString() : ""));
        Map<String, Object> replay = checkIdempotency(idempotencyKey, requestHash);
        if (replay != null) return replay;

        UUID cartId = ensureCart(userId);
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                """
                SELECT mci.variant_id, mci.quantity, p.active,
                       COALESCE(pv.price_override, p.base_price) AS unit_price,
                       p.currency
                FROM merch_cart_items mci
                JOIN product_variants pv ON pv.id = mci.variant_id
                JOIN products p ON p.id = pv.product_id
                WHERE mci.cart_id = ?
                ORDER BY mci.id
                """,
                cartId);
        if (items.isEmpty()) throw new BusinessRuleException("Shopping cart is empty");

        BigDecimal total = BigDecimal.ZERO;
        String currency = "INR";
        for (Map<String, Object> item : items) {
            if (!Boolean.TRUE.equals(item.get("active"))) {
                throw new BusinessRuleException("Cart contains an unpublished product");
            }
            UUID variantId = (UUID) item.get("variant_id");
            int qty = ((Number) item.get("quantity")).intValue();
            int updated = jdbcTemplate.update(
                    "UPDATE product_variants SET stock_quantity = stock_quantity - ? WHERE id = ? AND stock_quantity >= ?",
                    qty, variantId, qty);
            if (updated == 0) {
                throw new BusinessRuleException("Insufficient stock for variant " + variantId);
            }
            BigDecimal unitPrice = (BigDecimal) item.get("unit_price");
            total = total.add(unitPrice.multiply(BigDecimal.valueOf(qty)));
            if (item.get("currency") != null) currency = String.valueOf(item.get("currency"));
        }

        String paymentRef = body != null && body.get("paymentReference") != null
                ? String.valueOf(body.get("paymentReference"))
                : "MCH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Map<String, Object> order = jdbcTemplate.queryForMap(
                "INSERT INTO merch_orders (user_id, total_amount, currency, status, payment_reference) VALUES (?, ?, ?, 'CONFIRMED', ?) RETURNING *",
                userId, total, currency, paymentRef);
        UUID orderId = (UUID) order.get("id");

        for (Map<String, Object> item : items) {
            jdbcTemplate.update(
                    "INSERT INTO merch_order_items (order_id, variant_id, quantity, unit_price) VALUES (?, ?, ?, ?)",
                    orderId, item.get("variant_id"), ((Number) item.get("quantity")).intValue(), item.get("unit_price"));
        }
        jdbcTemplate.update(
                "INSERT INTO merch_payment_transactions (merch_order_id, user_id, transaction_type, provider, provider_reference, amount, currency, status) VALUES (?, ?, 'PAYMENT', 'INTERNAL', ?, ?, ?, 'CAPTURED')",
                orderId, userId, paymentRef, total, currency);
        jdbcTemplate.update("DELETE FROM merch_cart_items WHERE cart_id = ?", cartId);
        jdbcTemplate.update("UPDATE merch_carts SET updated_at = now() WHERE id = ?", cartId);
        writeAuditLog(userId, "MERCH_ORDER_CHECKOUT", "MERCH_ORDER", orderId, null);

        Map<String, Object> response = new LinkedHashMap<>(order);
        response.put("itemCount", items.size());
        recordIdempotency(userId, idempotencyKey, requestHash, response);
        return response;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAdminOrders(String status, UUID userId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page, 0) * safeSize;
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            params.add(status.toUpperCase());
        }
        if (userId != null) {
            where.append(" AND user_id = ?");
            params.add(userId);
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM merch_orders" + where, Long.class, params.toArray());
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(offset);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM merch_orders" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                queryParams.toArray());
        return Map.of("items", rows, "page", Math.max(page, 0), "size", safeSize,
                "total", total != null ? total : 0L);
    }

    @Transactional
    public Map<String, Object> refundOrder(
            Authentication auth, UUID orderId, String reason, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        String requestHash = sha256("REFUND:" + orderId + ":" + (reason != null ? reason : ""));
        Map<String, Object> replay = checkIdempotency(idempotencyKey, requestHash);
        if (replay != null) return replay;

        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
                "SELECT * FROM merch_orders WHERE id = ?", orderId);
        if (orders.isEmpty()) throw new ResourceNotFoundException("Order not found");
        Map<String, Object> existing = orders.get(0);
        String currentStatus = String.valueOf(existing.get("status"));
        if ("REFUNDED".equals(currentStatus) || "CANCELLED".equals(currentStatus)) {
            throw new BusinessRuleException("Order is already " + currentStatus);
        }

        List<Map<String, Object>> updatedRows = jdbcTemplate.queryForList(
                "UPDATE merch_orders SET status = 'REFUNDED' WHERE id = ? AND status NOT IN ('REFUNDED', 'CANCELLED') RETURNING *",
                orderId);
        if (updatedRows.isEmpty()) {
            throw new ConflictException("Order was modified concurrently");
        }
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT variant_id, quantity FROM merch_order_items WHERE order_id = ?", orderId);
        for (Map<String, Object> item : items) {
            jdbcTemplate.update(
                    "UPDATE product_variants SET stock_quantity = stock_quantity + ? WHERE id = ?",
                    ((Number) item.get("quantity")).intValue(), item.get("variant_id"));
        }
        Map<String, Object> refundTx = jdbcTemplate.queryForMap(
                "INSERT INTO merch_payment_transactions (merch_order_id, user_id, transaction_type, provider, provider_reference, amount, currency, status, reason) VALUES (?, ?, 'REFUND', 'INTERNAL', ?, ?, ?, 'REFUNDED', ?) RETURNING *",
                orderId, existing.get("user_id"), "RFD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                existing.get("total_amount"), existing.get("currency"), reason);
        writeAuditLog(actorId, "MERCH_ORDER_REFUNDED", "MERCH_ORDER", orderId, null);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("order", updatedRows.get(0));
        response.put("refundTransaction", refundTx);
        recordIdempotency(actorId, idempotencyKey, requestHash, response);
        return response;
    }

    // ── Media & Content ─────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listNewsDrafts() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM news_articles WHERE status IN ('DRAFT', 'REVIEW', 'ARCHIVED') ORDER BY created_at DESC");
    }

    @Transactional
    public Map<String, Object> updateNewsArticle(Authentication auth, UUID articleId, Map<String, Object> body) {
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT * FROM news_articles WHERE id = ?", articleId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("News article not found");
        Timestamp scheduledAt = body.get("scheduledPublishAt") != null
                ? Timestamp.from(Instant.parse(String.valueOf(body.get("scheduledPublishAt")))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE news_articles
                SET title = COALESCE(?, title),
                    category = COALESCE(?, category),
                    content = COALESCE(?, content),
                    scheduled_publish_at = COALESCE(?, scheduled_publish_at)
                WHERE id = ? RETURNING *
                """,
                body.get("title"), body.get("category"), body.get("content"), scheduledAt, articleId);
        writeAuditLog(scopedAccessService.currentUserId(auth), "NEWS_UPDATED", "NEWS_ARTICLE", articleId, null);
        return row;
    }

    @Transactional
    public Map<String, Object> archiveNewsArticle(Authentication auth, UUID articleId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE news_articles SET status = 'ARCHIVED' WHERE id = ? RETURNING *", articleId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("News article not found");
        writeAuditLog(scopedAccessService.currentUserId(auth), "NEWS_ARCHIVED", "NEWS_ARTICLE", articleId, null);
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listUpcomingStreams() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM live_streams WHERE status IN ('SCHEDULED', 'LIVE') ORDER BY starts_at ASC");
    }

    @Transactional
    public Map<String, Object> updateStreamStatus(Authentication auth, UUID streamId, String status) {
        String normalized = requireNonBlank(status, "status").toUpperCase();
        if (!VALID_STREAM_STATUSES.contains(normalized)) {
            throw new BusinessRuleException("Invalid stream status: " + normalized);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE live_streams SET status = ?, ends_at = CASE WHEN ? = 'ENDED' THEN now() ELSE ends_at END WHERE id = ? RETURNING *",
                normalized, normalized, streamId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Live stream not found");
        writeAuditLog(scopedAccessService.currentUserId(auth), "STREAM_STATUS_" + normalized,
                "LIVE_STREAM", streamId, null);
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> uploadMultipartMediaAsset(
            Authentication auth,
            MultipartFile file,
            String targetType,
            UUID targetId,
            String mediaType,
            String title,
            String idempotencyKey) {
        String normalizedTarget = requireNonBlank(targetType, "targetType").toUpperCase();
        if (!VALID_MEDIA_TARGETS.contains(normalizedTarget)) {
            throw new BusinessRuleException("Unsupported media targetType: " + normalizedTarget);
        }
        String normalizedMediaType = (mediaType != null ? mediaType : "IMAGE").toUpperCase();
        if (!VALID_MEDIA_TYPES.contains(normalizedMediaType)) {
            throw new BusinessRuleException("Unsupported mediaType: " + normalizedMediaType);
        }
        String safeTitle = requireNonBlank(title, "title");
        String fileOwnerType = Set.of("CLUB", "TEAM", "LEAGUE").contains(normalizedTarget)
                ? normalizedTarget : "GENERAL";

        FileUploadResponse uploaded = fileService.upload(auth, file, fileOwnerType, targetId, idempotencyKey);
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> asset = jdbcTemplate.queryForMap(
                "INSERT INTO media_assets (file_upload_id, uploaded_by, target_type, target_id, media_type, title) VALUES (?, ?, ?, ?, ?, ?) RETURNING *",
                uploaded.fileId(), userId, normalizedTarget, targetId, normalizedMediaType, safeTitle);
        Map<String, Object> result = new LinkedHashMap<>(asset);
        result.put("file", uploaded);
        return result;
    }

    @Transactional(readOnly = true)
    public DownloadableFile downloadMediaAsset(Authentication auth, UUID assetId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT file_upload_id FROM media_assets WHERE id = ?", assetId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Media asset not found");
        UUID fileUploadId = (UUID) rows.get(0).get("file_upload_id");
        if (fileUploadId == null) {
            throw new BusinessRuleException("Media asset has no stored file");
        }
        return fileService.download(auth, fileUploadId);
    }

    // ── Financial Management ────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getFinancialLedger(
            Authentication auth, UUID organizationId, UUID clubId, String entryType, int page, int size) {
        if (organizationId != null) {
            scopedAccessService.requireOrganizationAccess(auth, organizationId);
        }
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page, 0) * safeSize;
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (organizationId != null) {
            where.append(" AND organization_id = ?");
            params.add(organizationId);
        }
        if (clubId != null) {
            where.append(" AND club_id = ?");
            params.add(clubId);
        }
        if (entryType != null && !entryType.isBlank()) {
            where.append(" AND entry_type = ?");
            params.add(entryType.toUpperCase());
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM financial_ledger_entries" + where, Long.class, params.toArray());
        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(offset);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM financial_ledger_entries" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                queryParams.toArray());
        return Map.of("items", rows, "page", Math.max(page, 0), "size", safeSize,
                "total", total != null ? total : 0L);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> exportFinancialReport(
            Authentication auth, UUID organizationId, UUID clubId, String format) {
        if (organizationId != null) {
            scopedAccessService.requireOrganizationAccess(auth, organizationId);
        }
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (organizationId != null) {
            where.append(" AND organization_id = ?");
            params.add(organizationId);
        }
        if (clubId != null) {
            where.append(" AND club_id = ?");
            params.add(clubId);
        }
        List<Map<String, Object>> entries = jdbcTemplate.queryForList(
                "SELECT id, organization_id, club_id, entry_type, category, reference_type, amount, currency, description, created_at FROM financial_ledger_entries"
                        + where + " ORDER BY created_at DESC LIMIT 1000",
                params.toArray());
        if ("CSV".equalsIgnoreCase(format)) {
            StringBuilder csv = new StringBuilder("id,organization_id,club_id,entry_type,category,reference_type,amount,currency,description,created_at\n");
            for (Map<String, Object> e : entries) {
                csv.append(e.get("id")).append(',')
                        .append(e.get("organization_id")).append(',')
                        .append(e.get("club_id") != null ? e.get("club_id") : "").append(',')
                        .append(e.get("entry_type")).append(',')
                        .append(e.get("category")).append(',')
                        .append(e.get("reference_type")).append(',')
                        .append(e.get("amount")).append(',')
                        .append(e.get("currency")).append(',')
                        .append('"').append(String.valueOf(e.getOrDefault("description", "")).replace("\"", "\"\"")).append('"').append(',')
                        .append(e.get("created_at")).append('\n');
            }
            return Map.of("format", "CSV", "rowCount", entries.size(), "content", csv.toString());
        }
        return Map.of("format", "JSON", "rowCount", entries.size(), "entries", entries);
    }

    @Transactional
    public Map<String, Object> scheduleSalaryPayment(
            Authentication auth, Map<String, Object> body, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        UUID orgId = UUID.fromString(String.valueOf(body.get("organizationId")));
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        UUID recipientId = UUID.fromString(String.valueOf(body.get("recipientUserId")));
        String periodLabel = requireNonBlank(body.get("periodLabel"), "periodLabel");
        BigDecimal amount = new BigDecimal(String.valueOf(body.get("amount")));
        if (amount.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessRuleException("Salary amount must be positive");

        String requestHash = sha256("SALARY_CREATE:" + orgId + ":" + recipientId + ":" + periodLabel + ":" + amount);
        Map<String, Object> replay = checkIdempotency(idempotencyKey, requestHash);
        if (replay != null) return replay;

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO salary_payments (organization_id, recipient_user_id, period_label, amount, status) VALUES (?, ?, ?, ?, 'SCHEDULED') RETURNING *",
                orgId, recipientId, periodLabel, amount);
        writeAuditLog(actorId, "SALARY_SCHEDULED", "SALARY_PAYMENT", (UUID) row.get("id"), orgId);
        recordIdempotency(actorId, idempotencyKey, requestHash, row);
        return row;
    }

    @Transactional
    public Map<String, Object> paySalary(
            Authentication auth, UUID salaryId, String transactionReference, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        String requestHash = sha256("SALARY_PAY:" + salaryId);
        Map<String, Object> replay = checkIdempotency(idempotencyKey, requestHash);
        if (replay != null) return replay;

        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT * FROM salary_payments WHERE id = ?", salaryId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Salary payment not found");
        UUID orgId = (UUID) existing.get(0).get("organization_id");
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        if (!"SCHEDULED".equals(existing.get(0).get("status"))) {
            throw new BusinessRuleException("Only SCHEDULED salary payments can be paid");
        }
        String txRef = transactionReference != null && !transactionReference.isBlank()
                ? transactionReference : "SAL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE salary_payments SET status = 'PAID', transaction_reference = ?, paid_at = now() WHERE id = ? AND status = 'SCHEDULED' RETURNING *",
                txRef, salaryId);
        jdbcTemplate.update(
                "INSERT INTO financial_ledger_entries (organization_id, entry_type, category, reference_type, reference_id, amount, currency, description, recorded_by) VALUES (?, 'DEBIT', 'SALARY', 'SALARY_PAYMENT', ?, ?, ?, ?, ?)",
                orgId, salaryId, updated.get("amount"), updated.get("currency"),
                "Salary payout " + updated.get("period_label"), actorId);
        writeAuditLog(actorId, "SALARY_PAID", "SALARY_PAYMENT", salaryId, orgId);
        recordIdempotency(actorId, idempotencyKey, requestHash, updated);
        return updated;
    }

    @Transactional
    public Map<String, Object> rejectExpense(Authentication auth, UUID expenseId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT * FROM expenses WHERE id = ?", expenseId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Expense not found");
        UUID orgId = (UUID) existing.get(0).get("organization_id");
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        if (!"PENDING".equals(existing.get(0).get("status"))) {
            throw new BusinessRuleException("Only PENDING expenses can be rejected");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE expenses SET status = 'REJECTED', approved_by = ? WHERE id = ? RETURNING *",
                actorId, expenseId);
        writeAuditLog(actorId, "EXPENSE_REJECTED", "EXPENSE", expenseId, orgId);
        return row;
    }

    @Transactional
    public Map<String, Object> payExpense(Authentication auth, UUID expenseId, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        String requestHash = sha256("EXPENSE_PAY:" + expenseId);
        Map<String, Object> replay = checkIdempotency(idempotencyKey, requestHash);
        if (replay != null) return replay;

        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT * FROM expenses WHERE id = ?", expenseId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Expense not found");
        UUID orgId = (UUID) existing.get(0).get("organization_id");
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        if (!"APPROVED".equals(existing.get(0).get("status"))) {
            throw new BusinessRuleException("Only APPROVED expenses can be paid");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE expenses SET status = 'PAID' WHERE id = ? AND status = 'APPROVED' RETURNING *", expenseId);
        jdbcTemplate.update(
                "INSERT INTO financial_ledger_entries (organization_id, entry_type, category, reference_type, reference_id, amount, currency, description, recorded_by) VALUES (?, 'DEBIT', ?, 'EXPENSE', ?, ?, ?, ?, ?)",
                orgId, row.get("category"), expenseId, row.get("amount"), row.get("currency"),
                row.get("description"), actorId);
        writeAuditLog(actorId, "EXPENSE_PAID", "EXPENSE", expenseId, orgId);
        recordIdempotency(actorId, idempotencyKey, requestHash, row);
        return row;
    }

    @Transactional
    public Map<String, Object> disbursePrizeDistribution(
            Authentication auth, UUID prizeId, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        String requestHash = sha256("PRIZE_DISBURSE:" + prizeId);
        Map<String, Object> replay = checkIdempotency(idempotencyKey, requestHash);
        if (replay != null) return replay;

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT pd.*, l.organization_id, t.club_id
                FROM prize_distributions pd
                JOIN competitions c ON c.id = pd.competition_id
                JOIN leagues l ON l.id = c.league_id
                JOIN teams t ON t.id = pd.team_id
                WHERE pd.id = ?
                """,
                prizeId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Prize distribution not found");
        UUID orgId = (UUID) rows.get(0).get("organization_id");
        UUID clubId = (UUID) rows.get(0).get("club_id");
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        if (!"PENDING".equals(rows.get(0).get("status"))) {
            throw new BusinessRuleException("Prize distribution is already disbursed");
        }
        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE prize_distributions SET status = 'DISBURSED' WHERE id = ? AND status = 'PENDING' RETURNING *",
                prizeId);
        if (((BigDecimal) updated.get("amount")).compareTo(BigDecimal.ZERO) > 0) {
            jdbcTemplate.update(
                    "INSERT INTO financial_ledger_entries (organization_id, club_id, entry_type, category, reference_type, reference_id, amount, currency, description, recorded_by) VALUES (?, ?, 'DEBIT', 'PRIZE_PAYOUT', 'PRIZE_DISTRIBUTION', ?, ?, ?, ?, ?)",
                    orgId, clubId, prizeId, updated.get("amount"), updated.get("currency"),
                    "Prize distribution rank " + updated.get("rank_position"), actorId);
        }
        writeAuditLog(actorId, "PRIZE_DISBURSED", "PRIZE_DISTRIBUTION", prizeId, orgId);
        recordIdempotency(actorId, idempotencyKey, requestHash, updated);
        return updated;
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private UUID ensureCart(UUID userId) {
        List<UUID> ids = jdbcTemplate.queryForList("SELECT id FROM merch_carts WHERE user_id = ?", UUID.class, userId);
        if (!ids.isEmpty()) return ids.get(0);
        return jdbcTemplate.queryForObject(
                "INSERT INTO merch_carts (user_id) VALUES (?) ON CONFLICT (user_id) DO UPDATE SET updated_at = now() RETURNING id",
                UUID.class, userId);
    }

    private Map<String, Object> buildCartResponse(UUID cartId, UUID userId) {
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                """
                SELECT mci.id, mci.variant_id, mci.quantity,
                       pv.sku, pv.size, pv.color, pv.stock_quantity,
                       p.id AS product_id, p.name AS product_name, p.currency,
                       COALESCE(pv.price_override, p.base_price) AS unit_price,
                       (COALESCE(pv.price_override, p.base_price) * mci.quantity) AS line_total
                FROM merch_cart_items mci
                JOIN product_variants pv ON pv.id = mci.variant_id
                JOIN products p ON p.id = pv.product_id
                WHERE mci.cart_id = ?
                ORDER BY mci.id
                """,
                cartId);
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Map<String, Object> item : items) {
            subtotal = subtotal.add((BigDecimal) item.get("line_total"));
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("cartId", cartId);
        res.put("userId", userId);
        res.put("items", items);
        res.put("subtotal", subtotal);
        return res;
    }

    private UUID requireProductOrgAccess(Authentication auth, UUID productId) {
        List<UUID> orgIds = jdbcTemplate.queryForList(
                "SELECT organization_id FROM products WHERE id = ?", UUID.class, productId);
        if (orgIds.isEmpty()) throw new ResourceNotFoundException("Product not found");
        scopedAccessService.requireOrganizationAccess(auth, orgIds.get(0));
        return orgIds.get(0);
    }

    private UUID requireVariantOrgAccess(Authentication auth, UUID variantId) {
        List<UUID> orgIds = jdbcTemplate.queryForList(
                "SELECT p.organization_id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE pv.id = ?",
                UUID.class, variantId);
        if (orgIds.isEmpty()) throw new ResourceNotFoundException("Product variant not found");
        scopedAccessService.requireOrganizationAccess(auth, orgIds.get(0));
        return orgIds.get(0);
    }

    private String requireNonBlank(Object value, String field) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new BusinessRuleException(field + " is required");
        }
        return String.valueOf(value).trim();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> checkIdempotency(String key, String requestHash) {
        if (key == null || key.isBlank()) return null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT request_hash, response_body::text AS response_body FROM api_idempotency_keys WHERE idempotency_key = ? AND expires_at > now()",
                key);
        if (rows.isEmpty()) return null;
        if (!requestHash.equals(rows.get(0).get("request_hash"))) {
            throw new ConflictException("Idempotency-Key reused with a different request payload");
        }
        String bodyJson = (String) rows.get(0).get("response_body");
        if (bodyJson == null || bodyJson.isBlank()) return null;
        try {
            return objectMapper.readValue(bodyJson, Map.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void recordIdempotency(UUID userId, String key, String requestHash, Object response) {
        if (key == null || key.isBlank()) return;
        try {
            String json = objectMapper.writeValueAsString(response);
            jdbcTemplate.update(
                    """
                    INSERT INTO api_idempotency_keys (idempotency_key, user_id, request_hash, response_status, response_body, expires_at)
                    VALUES (?, ?, ?, 200, ?::jsonb, now() + interval '24 hours')
                    ON CONFLICT (idempotency_key) DO NOTHING
                    """,
                    key, userId, requestHash, json);
        } catch (Exception ignored) {
        }
    }

    private void writeAuditLog(UUID actorId, String action, String resourceType, UUID resourceId, UUID orgId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, ?, ?, ?, ?)",
                actorId, action, resourceType, resourceId, orgId);
    }

    private String sha256(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    public static void validateOrderStatus(String status) {
        if (status == null || !VALID_ORDER_STATUSES.contains(status.toUpperCase())) {
            throw new BusinessRuleException("Invalid order status: " + status);
        }
    }
}
