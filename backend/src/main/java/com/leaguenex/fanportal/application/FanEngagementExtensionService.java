package com.leaguenex.fanportal.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Achievements & Private Fantasy Leagues backed by V43 migration.
 */
@Service
public class FanEngagementExtensionService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public FanEngagementExtensionService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMyAchievements(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                """
                SELECT a.code, a.name, a.description, a.category, a.points_reward,
                       u.unlocked_at, (u.id IS NOT NULL) AS unlocked
                FROM fan_achievements a
                LEFT JOIN fan_achievement_unlocks u ON u.achievement_code = a.code AND u.user_id = ?
                ORDER BY unlocked DESC, a.points_reward DESC
                """,
                userId);
    }

    @Transactional
    public boolean awardAchievementIfEligible(UUID userId, String achievementCode) {
        int inserted = jdbcTemplate.update(
                """
                INSERT INTO fan_achievement_unlocks (id, user_id, achievement_code)
                VALUES (?, ?, ?)
                ON CONFLICT (user_id, achievement_code) DO NOTHING
                """,
                UUID.randomUUID(), userId, achievementCode);
        return inserted > 0;
    }

    @Transactional
    public Map<String, Object> createPrivateLeague(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String name = String.valueOf(body.getOrDefault("name", "")).trim();
        if (name.isEmpty()) {
            throw new BadRequestException("League name is required");
        }
        String visibility = String.valueOf(body.getOrDefault("visibility", "PRIVATE")).toUpperCase();
        if (!Set.of("PUBLIC", "PRIVATE", "INVITE_ONLY").contains(visibility)) {
            throw new BadRequestException("Invalid visibility: " + visibility);
        }
        int maxMembers = body.get("maxMembers") instanceof Number n ? Math.max(2, Math.min(n.intValue(), 200)) : 20;
        String rawInviteCode = generateInviteCode();
        String inviteHash = sha256(rawInviteCode);
        UUID leagueId = UUID.randomUUID();
        UUID compId = body.get("competitionId") != null ? UUID.fromString(String.valueOf(body.get("competitionId"))) : null;

        jdbcTemplate.update(
                """
                INSERT INTO private_fantasy_leagues (id, name, description, competition_id, owner_user_id, visibility, invite_code_hash, max_members)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                leagueId, name, body.get("description"), compId, userId, visibility, inviteHash, maxMembers);
        jdbcTemplate.update(
                "INSERT INTO private_fantasy_league_members (id, league_id, user_id, role) VALUES (?, ?, ?, 'OWNER')",
                UUID.randomUUID(), leagueId, userId);

        return Map.of("id", leagueId, "name", name, "visibility", visibility, "inviteCode", rawInviteCode);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMyPrivateLeagues(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                """
                SELECT l.id, l.name, l.description, l.competition_id, l.visibility, l.max_members, l.created_at,
                       m.role AS my_role
                FROM private_fantasy_leagues l
                LEFT JOIN private_fantasy_league_members m ON m.league_id = l.id AND m.user_id = ?
                WHERE m.user_id IS NOT NULL OR l.visibility = 'PUBLIC'
                ORDER BY l.created_at DESC
                """,
                userId);
    }

    @Transactional
    public Map<String, Object> joinPrivateLeague(Authentication auth, UUID leagueId, String inviteCode) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, visibility, invite_code_hash, invite_expires_at, invite_revoked, max_members FROM private_fantasy_leagues WHERE id = ? FOR UPDATE",
                leagueId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Private fantasy league not found");
        }
        Map<String, Object> league = rows.get(0);
        if (!"PUBLIC".equals(league.get("visibility"))) {
            if (Boolean.TRUE.equals(league.get("invite_revoked"))) {
                throw new ForbiddenException("Invitation has been revoked");
            }
            Object exp = league.get("invite_expires_at");
            if (exp instanceof java.sql.Timestamp ts && ts.toInstant().isBefore(java.time.Instant.now())) {
                throw new ForbiddenException("Invitation has expired");
            }
            if (inviteCode == null || !sha256(inviteCode.trim()).equals(league.get("invite_code_hash"))) {
                throw new ForbiddenException("Invalid invite code");
            }
        }
        Integer memberCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM private_fantasy_league_members WHERE league_id = ?", Integer.class, leagueId);
        int maxMembers = ((Number) league.get("max_members")).intValue();
        if (memberCount != null && memberCount >= maxMembers) {
            throw new BadRequestException("League has reached maximum capacity");
        }
        jdbcTemplate.update(
                "INSERT INTO private_fantasy_league_members (id, league_id, user_id, role) VALUES (?, ?, ?, 'MEMBER') ON CONFLICT (league_id, user_id) DO NOTHING",
                UUID.randomUUID(), leagueId, userId);
        return Map.of("leagueId", leagueId, "joined", true);
    }

    @Transactional
    public void leavePrivateLeague(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "DELETE FROM private_fantasy_league_members WHERE league_id = ? AND user_id = ? AND role <> 'OWNER'",
                leagueId, userId);
    }

    @Transactional
    public void revokeInvite(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        int updated = jdbcTemplate.update(
                "UPDATE private_fantasy_leagues SET invite_revoked = TRUE, updated_at = now() WHERE id = ? AND owner_user_id = ?",
                leagueId, userId);
        if (updated == 0) {
            throw new ForbiddenException("Only the league owner can revoke invitations");
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMembers(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        requireLeagueMemberOrPublic(userId, leagueId);
        return jdbcTemplate.queryForList(
                """
                SELECT m.user_id, m.role, m.joined_at, u.first_name, u.last_name
                FROM private_fantasy_league_members m
                JOIN users u ON u.id = m.user_id
                WHERE m.league_id = ?
                ORDER BY m.role ASC, m.joined_at ASC
                """,
                leagueId);
    }

    @Transactional
    public void removeMember(Authentication auth, UUID leagueId, UUID targetUserId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Integer isOwner = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM private_fantasy_leagues WHERE id = ? AND owner_user_id = ?",
                Integer.class, leagueId, actorId);
        if (isOwner == null || isOwner == 0) {
            throw new ForbiddenException("Only the league owner can remove members");
        }
        jdbcTemplate.update(
                "DELETE FROM private_fantasy_league_members WHERE league_id = ? AND user_id = ? AND role <> 'OWNER'",
                leagueId, targetUserId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPrivateLeaderboard(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        requireLeagueMemberOrPublic(userId, leagueId);
        return jdbcTemplate.queryForList(
                """
                SELECT m.user_id, u.first_name, u.last_name, m.role, m.joined_at,
                       COALESCE(SUM(ft.total_points), 0) AS total_points
                FROM private_fantasy_league_members m
                JOIN users u ON u.id = m.user_id
                LEFT JOIN fantasy_teams ft ON ft.user_id = m.user_id
                WHERE m.league_id = ?
                GROUP BY m.user_id, u.first_name, u.last_name, m.role, m.joined_at
                ORDER BY total_points DESC, m.joined_at ASC
                """,
                leagueId);
    }

    @Transactional
    public Map<String, Object> claimReferral(Authentication auth, UUID referrerUserId, String referralCode) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (userId.equals(referrerUserId)) {
            throw new BadRequestException("Self-referrals are not permitted");
        }
        if (referralCode == null || referralCode.isBlank()) {
            throw new BadRequestException("Referral code is required");
        }
        UUID id = UUID.randomUUID();
        int inserted = jdbcTemplate.update(
                """
                INSERT INTO fan_referrals (id, referrer_user_id, referred_user_id, referral_code, status)
                VALUES (?, ?, ?, ?, 'PENDING')
                ON CONFLICT (referred_user_id) DO NOTHING
                """, id, referrerUserId, userId, referralCode.trim());
        if (inserted == 0) {
            throw new BadRequestException("Referral already claimed for this account");
        }
        return Map.of("id", id, "referrerUserId", referrerUserId, "status", "PENDING");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyActivityTimeline(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForList(
                """
                SELECT 'ACHIEVEMENT' AS activity_type, achievement_code AS reference, unlocked_at AS occurred_at
                FROM fan_achievement_unlocks WHERE user_id = ?
                UNION ALL
                SELECT 'PRIVATE_LEAGUE' AS activity_type, league_id::text AS reference, joined_at AS occurred_at
                FROM private_fantasy_league_members WHERE user_id = ?
                UNION ALL
                SELECT 'REFERRAL' AS activity_type, referral_code AS reference, created_at AS occurred_at
                FROM fan_referrals WHERE referrer_user_id = ?
                ORDER BY occurred_at DESC
                LIMIT 50
                """, userId, userId, userId);
    }

    private void requireLeagueMemberOrPublic(UUID userId, UUID leagueId) {
        Integer allowed = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM private_fantasy_leagues l
                LEFT JOIN private_fantasy_league_members m ON m.league_id = l.id AND m.user_id = ?
                WHERE l.id = ? AND (l.visibility = 'PUBLIC' OR m.user_id IS NOT NULL)
                """,
                Integer.class, userId, leagueId);
        if (allowed == null || allowed == 0) {
            throw new ForbiddenException("Access denied to private fantasy league");
        }
    }

    private String generateInviteCode() {
        byte[] bytes = new byte[9];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
