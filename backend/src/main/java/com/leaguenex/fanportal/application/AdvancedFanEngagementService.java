package com.leaguenex.fanportal.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdvancedFanEngagementService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public AdvancedFanEngagementService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    // ==================== 1. LOYALTY & REWARD POINTS ====================

    @Transactional(readOnly = true)
    public Map<String, Object> getMyLoyalty() {
        UUID userId = currentUserId();
        List<Map<String, Object>> acc = jdbcTemplate.queryForList(
                "SELECT * FROM fan_loyalty_accounts WHERE user_id = ?", userId);
        Map<String, Object> account = acc.isEmpty()
                ? Map.of("user_id", userId, "points_balance", 0, "lifetime_earned", 0, "tier", "BRONZE")
                : acc.get(0);
        List<Map<String, Object>> txs = jdbcTemplate.queryForList(
                "SELECT * FROM fan_loyalty_transactions WHERE user_id = ? ORDER BY created_at DESC LIMIT 50", userId);
        return Map.of("account", account, "transactions", txs);
    }

    @Transactional
    public Map<String, Object> awardPoints(UUID userId, long points, String reason, String referenceKey) {
        if (points <= 0) throw new BadRequestException("Points must be positive");
        try {
            jdbcTemplate.update(
                    "INSERT INTO fan_loyalty_transactions (id, user_id, tx_type, points, reason, reference_key) VALUES (?, ?, 'EARN', ?, ?, ?)",
                    UUID.randomUUID(), userId, points, reason, referenceKey);
        } catch (DataIntegrityViolationException ex) {
            return Map.of("duplicate", true, "referenceKey", referenceKey);
        }
        jdbcTemplate.update("""
                INSERT INTO fan_loyalty_accounts (user_id, points_balance, lifetime_earned, tier, updated_at)
                VALUES (?, ?, ?, CASE WHEN ? >= 1000 THEN 'GOLD' WHEN ? >= 300 THEN 'SILVER' ELSE 'BRONZE' END, NOW())
                ON CONFLICT (user_id) DO UPDATE
                SET points_balance = fan_loyalty_accounts.points_balance + EXCLUDED.points_balance,
                    lifetime_earned = fan_loyalty_accounts.lifetime_earned + EXCLUDED.lifetime_earned,
                    updated_at = NOW()
                """, userId, points, points, points, points);
        return Map.of("userId", userId, "pointsAwarded", points);
    }

    @Transactional
    public Map<String, Object> redeemPoints(long points, String reason) {
        if (points <= 0) throw new BadRequestException("Points must be positive");
        UUID userId = currentUserId();
        int updated = jdbcTemplate.update(
                "UPDATE fan_loyalty_accounts SET points_balance = points_balance - ?, updated_at = NOW() " +
                        "WHERE user_id = ? AND points_balance >= ?",
                points, userId, points);
        if (updated == 0) {
            throw new BadRequestException("Insufficient loyalty points balance");
        }
        jdbcTemplate.update(
                "INSERT INTO fan_loyalty_transactions (id, user_id, tx_type, points, reason) VALUES (?, ?, 'REDEEM', ?, ?)",
                UUID.randomUUID(), userId, -points, reason != null ? reason : "Reward redemption");
        return Map.of("redeemed", points);
    }

    // ==================== 2. PREDICTION CONTESTS ====================

    @Transactional
    public Map<String, Object> createPredictionContest(UUID matchId, UUID leagueId, String title, Instant deadlineAt, int pointsReward) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only SUPER_ADMIN or LEAGUE_ADMIN can create prediction contests");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO fan_prediction_contests (id, match_id, league_id, title, deadline_at, points_reward, status, created_by)
                VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?)
                """, id, matchId, leagueId, title, java.sql.Timestamp.from(deadlineAt), pointsReward, currentUserId());
        return Map.of("id", id, "matchId", matchId, "title", title);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPredictionContests() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM fan_prediction_contests ORDER BY deadline_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> submitPrediction(UUID contestId, String predictedWinner, Integer homeScore, Integer awayScore) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT status, deadline_at FROM fan_prediction_contests WHERE id = ?", contestId);
        if (rows.isEmpty()) throw new NotFoundException("Prediction contest not found");
        Map<String, Object> contest = rows.get(0);
        if (!"OPEN".equals(contest.get("status"))) {
            throw new BadRequestException("Prediction contest is closed");
        }
        java.sql.Timestamp deadline = (java.sql.Timestamp) contest.get("deadline_at");
        if (deadline != null && deadline.toInstant().isBefore(Instant.now())) {
            throw new BadRequestException("Prediction deadline has passed");
        }
        String winner = predictedWinner == null ? "" : predictedWinner.trim().toUpperCase();
        if (!Set.of("HOME", "AWAY", "DRAW").contains(winner)) {
            throw new BadRequestException("Invalid predictedWinner: " + predictedWinner);
        }
        try {
            UUID id = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO fan_prediction_entries (id, contest_id, user_id, predicted_winner, predicted_home_score, predicted_away_score)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, id, contestId, currentUserId(), winner, homeScore, awayScore);
            return Map.of("id", id, "contestId", contestId, "predictedWinner", winner);
        } catch (DataIntegrityViolationException ex) {
            throw new BadRequestException("You have already submitted a prediction for this contest");
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPredictionLeaderboard() {
        return jdbcTemplate.queryForList("""
                SELECT u.id AS user_id, u.first_name, u.last_name,
                       COALESCE(SUM(e.points_awarded), 0) AS total_points,
                       COUNT(*) FILTER (WHERE e.is_correct = TRUE) AS correct_predictions
                FROM fan_prediction_entries e
                JOIN users u ON u.id = e.user_id
                GROUP BY u.id, u.first_name, u.last_name
                ORDER BY total_points DESC
                LIMIT 50
                """);
    }

    // ==================== 3. FAN COMMUNITIES & MODERATION ====================

    @Transactional
    public Map<String, Object> createCommunity(UUID leagueId, UUID clubId, String name, String description, boolean isPrivate) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN") && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only administrators can create fan communities");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO fan_communities (id, league_id, club_id, name, description, is_private, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, leagueId, clubId, name, description, isPrivate, currentUserId());
        return Map.of("id", id, "name", name);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCommunities() {
        return jdbcTemplate.queryForList("SELECT * FROM fan_communities ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional
    public Map<String, Object> createCommunityPost(UUID communityId, String title, String body) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO fan_community_posts (id, community_id, user_id, title, body) VALUES (?, ?, ?, ?, ?)",
                id, communityId, currentUserId(), title, body);
        return Map.of("id", id, "communityId", communityId, "title", title);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCommunityPosts(UUID communityId) {
        return jdbcTemplate.queryForList(
                "SELECT p.*, u.first_name, u.last_name FROM fan_community_posts p JOIN users u ON u.id = p.user_id " +
                        "WHERE p.community_id = ? AND p.status = 'ACTIVE' ORDER BY p.created_at DESC LIMIT 50",
                communityId);
    }

    @Transactional
    public Map<String, Object> moderatePost(UUID postId, String status) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN") && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only administrators can moderate community posts");
        }
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("ACTIVE", "FLAGGED", "REMOVED").contains(norm)) {
            throw new BadRequestException("Invalid post status: " + status);
        }
        jdbcTemplate.update("UPDATE fan_community_posts SET status = ? WHERE id = ?", norm, postId);
        return Map.of("postId", postId, "status", norm);
    }

    @Transactional
    public Map<String, Object> reportPost(UUID postId, String reason, String description) {
        UUID reporterId = currentUserId();
        String normReason = reason == null ? "" : reason.trim().toUpperCase();
        if (!Set.of("SPAM", "HARASSMENT", "HATE_SPEECH", "MISINFORMATION", "INAPPROPRIATE", "OTHER").contains(normReason)) {
            throw new BadRequestException("Invalid report reason: " + reason);
        }
        if (description != null && description.length() > 1000) {
            throw new BadRequestException("Report description must not exceed 1000 characters");
        }
        Long postExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_community_posts WHERE id = ?",
                Long.class, postId);
        if (postExists == null || postExists == 0) {
            throw new com.leaguenex.common.exception.ResourceNotFoundException("Community post not found: " + postId);
        }
        Long existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_post_reports WHERE post_id = ? AND reporter_user_id = ?",
                Long.class, postId, reporterId);
        if (existing != null && existing > 0) {
            throw new com.leaguenex.common.exception.ConflictException("You have already reported this post");
        }
        UUID reportId = UUID.randomUUID();
        try {
            jdbcTemplate.update(
                    "INSERT INTO fan_post_reports (id, post_id, reporter_user_id, reason, description, status) VALUES (?, ?, ?, ?, ?, 'PENDING')",
                    reportId, postId, reporterId, normReason, description);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new com.leaguenex.common.exception.ConflictException("You have already reported this post");
        }
        return Map.of("id", reportId, "postId", postId, "reason", normReason, "status", "PENDING");
    }

    @Transactional(readOnly = true)
    public com.leaguenex.common.api.PageResponse<Map<String, Object>> listModerationReports(String status, int page, int size) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only moderators or administrators can view abuse reports");
        }
        int safePage = com.leaguenex.common.api.PaginationUtils.safePage(page);
        int safeSize = com.leaguenex.common.api.PaginationUtils.safeSize(size);
        String normStatus = (status == null || status.isBlank()) ? null : status.trim().toUpperCase();
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_post_reports WHERE (?::text IS NULL OR status = ?)",
                Long.class, normStatus, normStatus);
        long totalElements = total != null ? total : 0L;
        List<Map<String, Object>> content = jdbcTemplate.queryForList(
                "SELECT r.id, r.post_id, r.reason, r.description, r.status, r.moderation_note, r.resolved_at, r.created_at " +
                        "FROM fan_post_reports r WHERE (?::text IS NULL OR r.status = ?) " +
                        "ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?",
                normStatus, normStatus, safeSize, (long) safePage * safeSize);
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        boolean first = safePage == 0;
        boolean last = totalPages == 0 || safePage >= totalPages - 1;
        return new com.leaguenex.common.api.PageResponse<>(
                content, safePage, safeSize, totalElements, totalPages,
                first, last, !last && totalPages > 0, safePage > 0 && totalPages > 0);
    }

    @Transactional
    public Map<String, Object> moderateReport(UUID reportId, String status, String moderationNote) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only moderators or administrators can update abuse reports");
        }
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("UNDER_REVIEW", "RESOLVED", "DISMISSED").contains(norm)) {
            throw new BadRequestException("Invalid report status: " + status);
        }
        if (moderationNote != null && moderationNote.length() > 1000) {
            throw new BadRequestException("Moderation note must not exceed 1000 characters");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT status FROM fan_post_reports WHERE id = ?", reportId);
        if (rows.isEmpty()) {
            throw new com.leaguenex.common.exception.ResourceNotFoundException("Report not found: " + reportId);
        }
        String currentStatus = String.valueOf(rows.get(0).get("status"));
        boolean validTransition = ("PENDING".equals(currentStatus) && Set.of("UNDER_REVIEW", "RESOLVED", "DISMISSED").contains(norm))
                || ("UNDER_REVIEW".equals(currentStatus) && Set.of("RESOLVED", "DISMISSED").contains(norm));
        if (!validTransition) {
            throw new com.leaguenex.common.exception.BusinessRuleException(
                    "Invalid report status transition from " + currentStatus + " to " + norm);
        }
        UUID moderatorId = currentUserId();
        int updated = jdbcTemplate.update(
                "UPDATE fan_post_reports SET status = ?, moderator_user_id = ?, moderation_note = ?, " +
                        "resolved_at = CASE WHEN ? IN ('RESOLVED', 'DISMISSED') THEN now() ELSE resolved_at END, updated_at = now() " +
                        "WHERE id = ? AND status = ?",
                norm, moderatorId, moderationNote, norm, reportId, currentStatus);
        if (updated == 0) {
            throw new com.leaguenex.common.exception.ConflictException("Report status was concurrently modified");
        }
        return Map.of("reportId", reportId, "status", norm, "moderatorUserId", moderatorId);
    }
}
