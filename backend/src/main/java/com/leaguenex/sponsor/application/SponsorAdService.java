package com.leaguenex.sponsor.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SponsorAdService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public SponsorAdService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    private void requireLeagueAdminForLeague(UUID leagueId) {
        if (!scopedAccessService.hasRole("LEAGUE_ADMIN")
                || !scopedAccessService.authorizedLeagueIds().contains(leagueId)) {
            throw new ForbiddenException("Only authorized LEAGUE_ADMIN can manage league advertisements and sponsors");
        }
    }

    // ==================== ADVERTISEMENTS (MAX 3 PER LEAGUE) ====================

    @Transactional
    public Map<String, Object> uploadAdvertisementImage(UUID leagueId, String title, MultipartFile file) {
        requireLeagueAdminForLeague(leagueId);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Advertisement image file is required");
        }
        if (file.getSize() > 5L * 1024 * 1024) {
            throw new BadRequestException("Advertisement image exceeds 5 MB limit");
        }
        String contentType = file.getContentType();
        if (contentType == null || !Set.of("image/jpeg", "image/jpg", "image/png", "image/webp").contains(contentType.toLowerCase())) {
            throw new BadRequestException("Unsupported image MIME type: " + contentType);
        }
        try {
            byte[] bytes = file.getBytes();
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img == null || img.getWidth() < 300 || img.getHeight() < 60 || img.getWidth() > 2400 || img.getHeight() > 800) {
                throw new BadRequestException("Invalid image dimensions (required: 300-2400px wide, 60-800px high)");
            }
            String ext = switch (contentType.toLowerCase()) {
                case "image/png" -> ".png";
                case "image/webp" -> ".webp";
                default -> ".jpg";
            };
            java.nio.file.Path uploadDir = java.nio.file.Paths.get("uploads", "sponsor-ads");
            java.nio.file.Files.createDirectories(uploadDir);
            String filename = UUID.randomUUID() + ext;
            java.nio.file.Files.write(uploadDir.resolve(filename), bytes);
            String relativePath = "/uploads/sponsor-ads/" + filename;
            return createAdvertisement(leagueId, title, relativePath, contentType, file.getSize());
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Failed to decode advertisement image");
        }
    }

    @Transactional
    public Map<String, Object> createAdvertisement(UUID leagueId, String title, String imageUrl, String mimeType, Long sizeBytes) {
        requireLeagueAdminForLeague(leagueId);
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new BadRequestException("Advertisement poster image is required");
        }
        jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))", Object.class, "league_ad_" + leagueId);
        Long existingCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM league_advertisements WHERE league_id = ?",
                Long.class, leagueId);
        if (existingCount != null && existingCount >= 3) {
            throw new BadRequestException("Maximum of 3 advertisements allowed per league");
        }
        UUID id = UUID.randomUUID();
        int order = existingCount != null ? existingCount.intValue() + 1 : 1;
        jdbcTemplate.update("""
                INSERT INTO league_advertisements (id, league_id, title, image_url, image_mime_type, image_size_bytes, is_active, display_order, created_by)
                VALUES (?, ?, ?, ?, ?, ?, TRUE, ?, ?)
                """, id, leagueId, title, imageUrl, mimeType, sizeBytes, order, currentUserId());
        return Map.of("id", id, "leagueId", leagueId, "displayOrder", order, "isActive", true);
    }

    @Transactional
    public Map<String, Object> updateAdvertisement(UUID adId, String title, String imageUrl, Boolean isActive) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT league_id FROM league_advertisements WHERE id = ?", adId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Advertisement not found");
        }
        requireLeagueAdminForLeague((UUID) rows.get(0).get("league_id"));
        jdbcTemplate.update("""
                UPDATE league_advertisements
                SET title = COALESCE(?, title),
                    image_url = COALESCE(?, image_url),
                    is_active = COALESCE(?, is_active),
                    updated_at = NOW()
                WHERE id = ?
                """, title, imageUrl, isActive, adId);
        return Map.of("id", adId, "updated", true);
    }

    @Transactional
    public void deleteAdvertisement(UUID adId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT league_id FROM league_advertisements WHERE id = ?", adId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Advertisement not found");
        }
        requireLeagueAdminForLeague((UUID) rows.get(0).get("league_id"));
        jdbcTemplate.update("DELETE FROM league_advertisements WHERE id = ?", adId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listLeagueAdvertisements(UUID leagueId) {
        requireLeagueAdminForLeague(leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM league_advertisements WHERE league_id = ? ORDER BY display_order ASC, created_at ASC",
                leagueId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicActiveAdvertisements(UUID leagueId) {
        if (leagueId != null) {
            return jdbcTemplate.queryForList(
                    "SELECT id, league_id, title, image_url, display_order FROM league_advertisements WHERE league_id = ? AND is_active = TRUE ORDER BY display_order ASC LIMIT 3",
                    leagueId);
        }
        return jdbcTemplate.queryForList(
                "SELECT id, league_id, title, image_url, display_order FROM league_advertisements WHERE is_active = TRUE ORDER BY display_order ASC LIMIT 3");
    }

    // ==================== SPONSORS & ANALYTICS ====================

    @Transactional
    public Map<String, Object> createSponsor(UUID leagueId, String name, String logoUrl, String packageTier,
                                            BigDecimal contractAmount, LocalDate startDate, LocalDate endDate, String renewalNotes) {
        requireLeagueAdminForLeague(leagueId);
        String tier = packageTier == null ? "OFFICIAL_PARTNER" : packageTier.trim().toUpperCase();
        if (!Set.of("TITLE_SPONSOR", "GOLD_SPONSOR", "SILVER_SPONSOR", "OFFICIAL_PARTNER").contains(tier)) {
            throw new BadRequestException("Invalid sponsor package tier: " + packageTier);
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO league_sponsors
                (id, league_id, name, logo_url, package_tier, contract_amount, contract_start_date, contract_end_date, status, renewal_notes, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                """, id, leagueId, name, logoUrl, tier, contractAmount != null ? contractAmount : BigDecimal.ZERO,
                startDate, endDate, renewalNotes, currentUserId());
        return Map.of("id", id, "leagueId", leagueId, "name", name, "packageTier", tier);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSponsors(UUID leagueId) {
        requireLeagueAdminForLeague(leagueId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM league_sponsors WHERE league_id = ? ORDER BY created_at DESC", leagueId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSponsorAndAdAnalytics(UUID leagueId) {
        requireLeagueAdminForLeague(leagueId);
        Map<String, Object> sponsorStats = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_sponsors,
                    COUNT(*) FILTER (WHERE status = 'ACTIVE') AS active_sponsorships,
                    COUNT(*) FILTER (WHERE status = 'EXPIRED') AS expired_sponsorships,
                    COALESCE(SUM(contract_amount) FILTER (WHERE status = 'ACTIVE'), 0) AS total_sponsorship_revenue
                FROM league_sponsors WHERE league_id = ?
                """, leagueId);
        Map<String, Object> adStats = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_advertisements,
                    COUNT(*) FILTER (WHERE is_active = TRUE) AS active_advertisements,
                    COALESCE(SUM(impressions), 0) AS total_impressions
                FROM league_advertisements WHERE league_id = ?
                """, leagueId);
        Map<String, Object> combined = new LinkedHashMap<>(sponsorStats);
        combined.putAll(adStats);
        return combined;
    }
}
