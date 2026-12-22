package com.leaguenex.fanportal.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FanPortalService {

    private static final Set<String> FOLLOW_TARGETS = Set.of("CLUB", "TEAM", "ATHLETE");
    private static final Set<String> POLL_STATUSES = Set.of("DRAFT", "SCHEDULED", "OPEN", "PAUSED", "CLOSED", "ARCHIVED");

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final PasswordEncoder passwordEncoder;

    public FanPortalService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.passwordEncoder = passwordEncoder;
    }

    // ── Fan Auth & Profile ──────────────────────────────────────────────────

    @Transactional
    public Map<String, Object> registerFan(Map<String, Object> body) {
        String email = String.valueOf(body.get("email")).trim().toLowerCase();
        String password = String.valueOf(body.get("password"));
        String firstName = String.valueOf(body.get("firstName")).trim();
        String lastName = String.valueOf(body.get("lastName")).trim();
        if (password.length() < 8) throw new BusinessRuleException("Password must be at least 8 characters");

        Long exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE lower(email) = ?", Long.class, email);
        if (exists != null && exists > 0) throw new ConflictException("Email is already registered");

        Map<String, Object> user = jdbcTemplate.queryForMap(
                "INSERT INTO users (email, password_hash, first_name, last_name, status) VALUES (?, ?, ?, ?, 'ACTIVE') RETURNING id, email, first_name, last_name",
                email, passwordEncoder.encode(password), firstName, lastName);
        UUID userId = (UUID) user.get("id");

        jdbcTemplate.update(
                "INSERT INTO user_role_assignments (user_id, role_id) SELECT ?, id FROM roles WHERE code = 'FAN' ON CONFLICT DO NOTHING",
                userId);
        jdbcTemplate.update("INSERT INTO user_preferences (user_id) VALUES (?) ON CONFLICT DO NOTHING", userId);

        String token = UUID.randomUUID().toString().replace("-", "");
        String displayName = String.valueOf(body.getOrDefault("displayName", firstName + " " + lastName));
        jdbcTemplate.update(
                "INSERT INTO fan_profiles (user_id, display_name, bio, verification_token) VALUES (?, ?, ?, ?)",
                userId, displayName, body.get("bio"), token);

        return Map.of("user", user, "role", "FAN", "emailVerified", false, "verificationToken", token);
    }

    @Transactional
    public Map<String, Object> verifyEmail(String token) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE fan_profiles SET email_verified = TRUE, verification_token = NULL, updated_at = now() WHERE verification_token = ? RETURNING user_id, email_verified",
                token);
        if (rows.isEmpty()) throw new BusinessRuleException("Invalid or expired verification token");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMyProfile(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                """
                SELECT u.id, u.email, u.first_name, u.last_name,
                       fp.display_name, fp.bio, fp.favorite_sport_id, fp.email_verified, fp.account_status
                FROM users u
                LEFT JOIN fan_profiles fp ON fp.user_id = u.id
                WHERE u.id = ?
                """,
                userId);
    }

    @Transactional
    public Map<String, Object> updateMyProfile(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Object fullNameObj = body.get("fullName");
        if (fullNameObj != null && !String.valueOf(fullNameObj).trim().isEmpty()) {
            String fullName = String.valueOf(fullNameObj).trim();
            int spaceIdx = fullName.indexOf(' ');
            String firstName = spaceIdx > 0 ? fullName.substring(0, spaceIdx) : fullName;
            String lastName = spaceIdx > 0 ? fullName.substring(spaceIdx + 1).trim() : "";
            jdbcTemplate.update(
                    "UPDATE users SET first_name = ?, last_name = ?, updated_at = now() WHERE id = ?",
                    firstName, lastName, userId);
        }
        Object displayName = body.get("displayName") != null ? body.get("displayName") : fullNameObj;
        jdbcTemplate.update(
                "INSERT INTO fan_profiles (user_id, display_name) VALUES (?, 'Fan') ON CONFLICT (user_id) DO NOTHING",
                userId);
        return jdbcTemplate.queryForMap(
                "UPDATE fan_profiles SET display_name = COALESCE(?, display_name), bio = COALESCE(?, bio), updated_at = now() WHERE user_id = ? RETURNING *",
                displayName, body.get("bio"), userId);
    }

    @Transactional
    public void changePassword(Authentication auth, String newPassword) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (newPassword == null || newPassword.length() < 8) {
            throw new BusinessRuleException("Password must be at least 8 characters");
        }
        jdbcTemplate.update(
                "UPDATE users SET password_hash = ?, last_password_change_at = now(), updated_at = now() WHERE id = ?",
                passwordEncoder.encode(newPassword), userId);
    }

    @Transactional
    public void deactivateAccount(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update("UPDATE fan_profiles SET account_status = 'INACTIVE', updated_at = now() WHERE user_id = ?", userId);
        jdbcTemplate.update("UPDATE users SET status = 'DEACTIVATED', updated_at = now() WHERE id = ?", userId);
    }

    // ── Fan Dashboard & Following ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboard(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> dash = new LinkedHashMap<>();
        dash.put("liveMatches", listPublicMatches("LIVE"));
        dash.put("upcomingMatches", listPublicMatches("UPCOMING"));
        dash.put("completedMatches", listPublicMatches("COMPLETED"));
        dash.put("competitions", listPublicCompetitions());
        dash.put("openPolls", listOpenPolls());
        dash.put("announcements", listPublicAnnouncements());
        dash.put("follows", listFollows(userId));
        return dash;
    }

    @Transactional
    public Map<String, Object> follow(Authentication auth, String targetType, UUID targetId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String type = targetType.toUpperCase();
        if (!FOLLOW_TARGETS.contains(type)) throw new BusinessRuleException("Invalid follow targetType: " + type);
        return jdbcTemplate.queryForMap(
                "INSERT INTO fan_follows (user_id, target_type, target_id) VALUES (?, ?, ?) ON CONFLICT (user_id, target_type, target_id) DO UPDATE SET target_id = EXCLUDED.target_id RETURNING *",
                userId, type, targetId);
    }

    @Transactional
    public void unfollow(Authentication auth, String targetType, UUID targetId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update("DELETE FROM fan_follows WHERE user_id = ? AND target_type = ? AND target_id = ?",
                userId, targetType.toUpperCase(), targetId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFollows(UUID userId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM fan_follows WHERE user_id = ? ORDER BY created_at DESC", userId);
    }

    // ── Polls & Privacy-Preserving Voting ───────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listOpenPolls() {
        return jdbcTemplate.queryForList(
                "SELECT id, title, question, description, poll_type, status, starts_at, expires_at, voting_enabled, public_results_visible FROM fan_polls WHERE visible_to_fans = TRUE AND status IN ('OPEN', 'CLOSED') ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPollDetail(Authentication auth, UUID pollId) {
        List<Map<String, Object>> polls = jdbcTemplate.queryForList(
                "SELECT id, title, question, description, poll_type, status, starts_at, expires_at, visible_to_fans, voting_enabled, public_results_visible, allow_multiple_choice FROM fan_polls WHERE id = ? AND visible_to_fans = TRUE",
                pollId);
        if (polls.isEmpty()) throw new ResourceNotFoundException("Poll not found");
        List<Map<String, Object>> questions = jdbcTemplate.queryForList(
                "SELECT * FROM fan_poll_questions WHERE poll_id = ? ORDER BY sort_order ASC", pollId);
        for (Map<String, Object> q : questions) {
            q.put("options", jdbcTemplate.queryForList(
                    "SELECT * FROM fan_poll_options WHERE question_id = ? ORDER BY sort_order ASC", q.get("id")));
        }
        boolean hasVoted = false;
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            UUID userId = scopedAccessService.currentUserId(auth);
            Long cnt = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM fan_poll_question_votes WHERE poll_id = ? AND user_id = ?",
                    Long.class, pollId, userId);
            hasVoted = cnt != null && cnt > 0;
        }
        return Map.of("poll", polls.get(0), "questions", questions, "hasVoted", hasVoted);
    }

    @Transactional
    public Map<String, Object> castVotes(Authentication auth, UUID pollId, List<Map<String, String>> answers) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> poll = jdbcTemplate.queryForMap("SELECT * FROM fan_polls WHERE id = ?", pollId);
        if (!Boolean.TRUE.equals(poll.get("visible_to_fans")) || !Boolean.TRUE.equals(poll.get("voting_enabled"))
                || !"OPEN".equals(poll.get("status"))) {
            throw new BusinessRuleException("Voting is not currently open for this poll");
        }
        Long alreadyVoted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_poll_question_votes WHERE poll_id = ? AND user_id = ?",
                Long.class, pollId, userId);
        if (alreadyVoted != null && alreadyVoted > 0) {
            throw new ConflictException("You have already voted in this poll");
        }
        for (Map<String, String> ans : answers) {
            UUID questionId = UUID.fromString(ans.get("questionId"));
            UUID optionId = UUID.fromString(ans.get("optionId"));
            Long validOption = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM fan_poll_options o
                    JOIN fan_poll_questions q ON q.id = o.question_id
                    WHERE q.id = ? AND q.poll_id = ? AND o.id = ?
                    """,
                    Long.class, questionId, pollId, optionId);
            if (validOption == null || validOption == 0) {
                throw new BadRequestException("Invalid question or option for this poll");
            }
            jdbcTemplate.update(
                    "INSERT INTO fan_poll_question_votes (poll_id, question_id, option_id, user_id) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING",
                    pollId, questionId, optionId, userId);
        }
        return Map.of("pollId", pollId, "voted", true);
    }

    /**
     * Strictly aggregated results — NEVER exposes voter names, emails, or user IDs.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAggregatedResults(UUID pollId) {
        Map<String, Object> poll = jdbcTemplate.queryForMap(
                "SELECT id, title, status, public_results_visible FROM fan_polls WHERE id = ?", pollId);
        if (!Boolean.TRUE.equals(poll.get("public_results_visible"))) {
            throw new BusinessRuleException("Results are not publicly visible for this poll");
        }
        List<Map<String, Object>> counts = jdbcTemplate.queryForList(
                """
                SELECT o.id AS option_id, o.question_id, o.option_text, COUNT(v.id) AS votes
                FROM fan_poll_options o
                JOIN fan_poll_questions q ON q.id = o.question_id
                LEFT JOIN fan_poll_question_votes v ON v.option_id = o.id
                WHERE q.poll_id = ?
                GROUP BY o.id, o.question_id, o.option_text
                ORDER BY o.question_id, o.sort_order ASC
                """,
                pollId);
        return Map.of("poll", poll, "results", counts);
    }

    // ── Admin Poll Management ───────────────────────────────────────────────

    @Transactional
    public Map<String, Object> adminCreatePoll(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String title = String.valueOf(body.get("title"));
        String status = String.valueOf(body.getOrDefault("status", "DRAFT")).toUpperCase();
        if (!POLL_STATUSES.contains(status)) throw new BusinessRuleException("Invalid poll status: " + status);
        Instant expiresAt = body.get("expiresAt") != null
                ? Instant.parse(String.valueOf(body.get("expiresAt")))
                : Instant.now().plusSeconds(7 * 86400L);

        Map<String, Object> poll = jdbcTemplate.queryForMap(
                """
                INSERT INTO fan_polls (created_by, title, question, description, poll_type, options_json, expires_at, status, visible_to_fans, voting_enabled, public_results_visible)
                VALUES (?, ?, ?, ?, 'COMMUNITY', '[]'::jsonb, ?, ?, ?, ?, ?) RETURNING *
                """,
                userId, title, title, body.get("description"), Timestamp.from(expiresAt), status,
                !Boolean.FALSE.equals(body.get("visibleToFans")),
                !Boolean.FALSE.equals(body.get("votingEnabled")),
                !Boolean.FALSE.equals(body.get("publicResultsVisible")));
        UUID pollId = (UUID) poll.get("id");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> questions = (List<Map<String, Object>>) body.get("questions");
        if (questions != null) {
            int qOrder = 1;
            for (Map<String, Object> q : questions) {
                Object qText = q.get("questionText") != null ? q.get("questionText") : q.get("prompt");
                Map<String, Object> savedQ = jdbcTemplate.queryForMap(
                        "INSERT INTO fan_poll_questions (poll_id, question_text, question_type, sort_order) VALUES (?, ?, ?, ?) RETURNING *",
                        pollId, String.valueOf(qText),
                        String.valueOf(q.getOrDefault("questionType", "SINGLE_CHOICE")).toUpperCase(), qOrder++);
                UUID qId = (UUID) savedQ.get("id");
                @SuppressWarnings("unchecked")
                List<String> opts = (List<String>) q.get("options");
                if (opts != null) {
                    int oOrder = 1;
                    for (String opt : opts) {
                        jdbcTemplate.update(
                                "INSERT INTO fan_poll_options (question_id, option_text, sort_order) VALUES (?, ?, ?)",
                                qId, opt, oOrder++);
                    }
                }
            }
        }
        return poll;
    }

    @Transactional
    public Map<String, Object> adminUpdatePollStatus(UUID pollId, Map<String, Object> body) {
        String status = body.get("status") != null ? String.valueOf(body.get("status")).toUpperCase() : null;
        if (status != null && !POLL_STATUSES.contains(status)) throw new BusinessRuleException("Invalid poll status");
        Boolean visible = body.get("visibleToFans") != null ? Boolean.valueOf(String.valueOf(body.get("visibleToFans"))) : null;
        Boolean voting = body.get("votingEnabled") != null ? Boolean.valueOf(String.valueOf(body.get("votingEnabled"))) : null;
        Boolean results = body.get("publicResultsVisible") != null ? Boolean.valueOf(String.valueOf(body.get("publicResultsVisible"))) : null;
        return jdbcTemplate.queryForMap(
                """
                UPDATE fan_polls
                SET status = COALESCE(?, status),
                    visible_to_fans = COALESCE(?, visible_to_fans),
                    voting_enabled = COALESCE(?, voting_enabled),
                    public_results_visible = COALESCE(?, public_results_visible),
                    updated_at = now()
                WHERE id = ? RETURNING *
                """,
                status, visible, voting, results, pollId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminGetPollVoters(UUID pollId) {
        return jdbcTemplate.queryForList(
                """
                SELECT v.user_id, u.email, u.first_name, u.last_name, v.question_id, v.option_id, v.created_at
                FROM fan_poll_question_votes v
                JOIN users u ON u.id = v.user_id
                WHERE v.poll_id = ?
                ORDER BY v.created_at DESC LIMIT 200
                """,
                pollId);
    }

    // ── Public Sports Information (No PII) ──────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicMatches(String status) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT m.id, m.competition_id, m.status, m.scheduled_start,
                       ht.name AS home_team_name, at.name AS away_team_name,
                       mr.home_score, mr.away_score, v.name AS venue_name
                FROM matches m
                LEFT JOIN teams ht ON ht.id = m.home_team_id
                LEFT JOIN teams at ON at.id = m.away_team_id
                LEFT JOIN match_results mr ON mr.match_id = m.id
                LEFT JOIN venues v ON v.id = m.venue_id
                WHERE 1=1
                """);
        if (status != null && !status.isBlank()) {
            sql.append(" AND m.status = ? ORDER BY m.scheduled_start DESC LIMIT 50");
            return jdbcTemplate.queryForList(sql.toString(), status.toUpperCase());
        }
        sql.append(" ORDER BY m.scheduled_start DESC LIMIT 50");
        return jdbcTemplate.queryForList(sql.toString());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPublicMatchDetail(UUID matchId) {
        Map<String, Object> match = jdbcTemplate.queryForMap(
                "SELECT m.id, m.competition_id, m.status, m.scheduled_start, mr.home_score, mr.away_score FROM matches m LEFT JOIN match_results mr ON mr.match_id = m.id WHERE m.id = ?",
                matchId);
        List<Map<String, Object>> events = jdbcTemplate.queryForList(
                "SELECT id, event_type, minute_mark, team_id, athlete_id, created_at FROM match_events WHERE match_id = ? ORDER BY minute_mark ASC NULLS LAST",
                matchId);
        return Map.of("match", match, "events", events);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicCompetitions() {
        return jdbcTemplate.queryForList(
                "SELECT id, league_id, season_id, sport_id, name, competition_type, format, status, start_date, end_date FROM competitions WHERE status <> 'DRAFT' ORDER BY created_at DESC LIMIT 50");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicClubs() {
        return jdbcTemplate.queryForList(
                "SELECT id, name, short_name, city, country_code, status FROM clubs WHERE status = 'ACTIVE' ORDER BY name ASC LIMIT 100");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicTeams() {
        return jdbcTemplate.queryForList(
                "SELECT id, club_id, sport_id, name, short_name, status FROM teams WHERE status = 'ACTIVE' ORDER BY name ASC LIMIT 100");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicAthletes() {
        // Strictly public fields — NEVER expose email, phone, Aadhaar, PAN, medical, or salary
        return jdbcTemplate.queryForList(
                "SELECT id, first_name, last_name, nationality, account_status FROM athletes WHERE account_status = 'ACTIVE' ORDER BY last_name ASC LIMIT 100");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicAnnouncements() {
        return jdbcTemplate.queryForList(
                "SELECT id, league_id, title, body, priority, published_at FROM league_announcements WHERE published_at IS NOT NULL ORDER BY published_at DESC LIMIT 50");
    }

    // ==================== SUPER ADMIN / LEAGUE ADMIN FAN MANAGEMENT ====================

    private void requireSuperAdminOrLeagueAdmin() {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("LEAGUE_ADMIN")) {
            throw new ForbiddenException("Only SUPER_ADMIN or LEAGUE_ADMIN can access private fan records");
        }
    }

    private void requireSuperAdmin() {
        if (!scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Only SUPER_ADMIN can perform global fan administration");
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminListFans(String search, String status, String sortBy, String sortDir, int page, int size) {
        requireSuperAdminOrLeagueAdmin();
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int offset = safePage * safeSize;

        String orderCol = switch (sortBy == null ? "" : sortBy) {
            case "firstName" -> "u.first_name";
            case "lastName" -> "u.last_name";
            case "email" -> "u.email";
            case "status" -> "fp.account_status";
            default -> "fp.created_at";
        };
        String dir = "ASC".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append(" AND fp.account_status = ? ");
            params.add(status.trim().toUpperCase());
        }
        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(u.first_name) LIKE ? OR LOWER(u.last_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(fp.display_name) LIKE ?) ");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }

        if (!scopedAccessService.isSuperAdmin()) {
            Set<UUID> leagueIds = scopedAccessService.authorizedLeagueIds();
            if (leagueIds.isEmpty()) {
                return Map.of("content", List.of(), "page", safePage, "size", safeSize, "totalElements", 0L);
            }
            String placeholders = String.join(",", Collections.nCopies(leagueIds.size(), "?"));
            where.append(" AND (EXISTS (SELECT 1 FROM fan_poll_question_votes v JOIN fan_polls p ON p.id = v.poll_id WHERE v.user_id = fp.user_id AND p.league_id IN (" + placeholders + ")) " +
                    "OR EXISTS (SELECT 1 FROM fan_follows ff JOIN clubs c ON c.id = ff.target_id WHERE ff.user_id = fp.user_id AND ff.target_type = 'CLUB' AND c.organization_id IN (SELECT organization_id FROM leagues WHERE id IN (" + placeholders + ")))) ");
            params.addAll(leagueIds);
            params.addAll(leagueIds);
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_profiles fp JOIN users u ON u.id = fp.user_id " + where,
                Long.class,
                params.toArray());

        List<Object> queryParams = new ArrayList<>(params);
        queryParams.add(safeSize);
        queryParams.add(offset);

        List<Map<String, Object>> content = jdbcTemplate.queryForList(
                "SELECT fp.user_id, u.first_name, u.last_name, u.email, fp.display_name, fp.favorite_sport_id, " +
                        "fp.account_status, fp.email_verified, fp.created_at, fp.updated_at " +
                        "FROM fan_profiles fp JOIN users u ON u.id = fp.user_id " +
                        where + " ORDER BY " + orderCol + " " + dir + " LIMIT ? OFFSET ?",
                queryParams.toArray());

        return Map.of(
                "content", content,
                "page", safePage,
                "size", safeSize,
                "totalElements", total != null ? total : 0L
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminGetFanStats() {
        if (!scopedAccessService.isSuperAdmin()
                && !scopedAccessService.hasRole("LEAGUE_ADMIN")
                && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Unauthorized to view fan aggregate statistics");
        }
        Map<String, Object> counts = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_fans,
                    COUNT(*) FILTER (WHERE account_status = 'ACTIVE') AS active_fans,
                    COUNT(*) FILTER (WHERE account_status = 'SUSPENDED') AS suspended_fans,
                    COUNT(*) FILTER (WHERE account_status = 'INACTIVE') AS inactive_fans,
                    COUNT(*) FILTER (WHERE email_verified = TRUE) AS verified_fans
                FROM fan_profiles
                """);
        Long totalFollows = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fan_follows", Long.class);
        Long totalVotes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fan_poll_question_votes", Long.class);
        Map<String, Object> result = new LinkedHashMap<>(counts);
        result.put("total_follows", totalFollows != null ? totalFollows : 0L);
        result.put("total_poll_votes", totalVotes != null ? totalVotes : 0L);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminGetFanDetail(UUID fanUserId) {
        requireSuperAdminOrLeagueAdmin();
        List<Map<String, Object>> profiles = jdbcTemplate.queryForList(
                "SELECT fp.user_id, u.first_name, u.last_name, u.email, fp.display_name, fp.favorite_sport_id, " +
                        "fp.bio, fp.account_status, fp.email_verified, fp.created_at, fp.updated_at " +
                        "FROM fan_profiles fp JOIN users u ON u.id = fp.user_id WHERE fp.user_id = ?",
                fanUserId);
        if (profiles.isEmpty()) {
            throw new NotFoundException("Fan profile not found");
        }
        if (!scopedAccessService.isSuperAdmin()) {
            Set<UUID> leagueIds = scopedAccessService.authorizedLeagueIds();
            if (leagueIds.isEmpty()) {
                throw new ForbiddenException("No authorized league scope");
            }
            String placeholders = String.join(",", Collections.nCopies(leagueIds.size(), "?"));
            List<Object> scopeParams = new ArrayList<>();
            scopeParams.add(fanUserId);
            scopeParams.addAll(leagueIds);
            Long inScope = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM fan_poll_question_votes v JOIN fan_polls p ON p.id = v.poll_id WHERE v.user_id = ? AND p.league_id IN (" + placeholders + ")",
                    Long.class,
                    scopeParams.toArray());
            if (inScope == null || inScope == 0) {
                throw new ForbiddenException("Fan is outside your authorized league scope");
            }
        }
        List<Map<String, Object>> follows = jdbcTemplate.queryForList(
                "SELECT id, target_type, target_id, created_at FROM fan_follows WHERE user_id = ? ORDER BY created_at DESC",
                fanUserId);
        List<Map<String, Object>> votingHistory = jdbcTemplate.queryForList("""
                SELECT v.id, v.poll_id, p.title AS poll_title, v.question_id, q.question_text,
                       v.option_id, o.option_text, v.created_at
                FROM fan_poll_question_votes v
                JOIN fan_polls p ON p.id = v.poll_id
                LEFT JOIN fan_poll_questions q ON q.id = v.question_id
                JOIN fan_poll_options o ON o.id = v.option_id
                WHERE v.user_id = ?
                ORDER BY v.created_at DESC
                """, fanUserId);

        return Map.of(
                "profile", profiles.get(0),
                "follows", follows,
                "votingHistory", votingHistory
        );
    }

    @Transactional
    public Map<String, Object> adminUpdateFanStatus(UUID fanUserId, String newStatus, String reason) {
        requireSuperAdmin();
        String normalized = newStatus == null ? "" : newStatus.trim().toUpperCase();
        if (!Set.of("ACTIVE", "SUSPENDED", "INACTIVE", "DEACTIVATED").contains(normalized)) {
            throw new BadRequestException("Invalid fan account status: " + newStatus);
        }
        int updated = jdbcTemplate.update(
                "UPDATE fan_profiles SET account_status = ?, updated_at = NOW() WHERE user_id = ?",
                normalized, fanUserId);
        if (updated == 0) {
            throw new NotFoundException("Fan profile not found");
        }
        String userStatus = "ACTIVE".equals(normalized) ? "ACTIVE" : ("DEACTIVATED".equals(normalized) ? "DEACTIVATED" : "SUSPENDED");
        jdbcTemplate.update("UPDATE users SET status = ?, updated_at = NOW() WHERE id = ?", userStatus, fanUserId);

        UUID actorId = currentUserId();
        jdbcTemplate.update(
                "INSERT INTO audit_logs (id, actor_user_id, action, entity_type, entity_id, details, created_at) " +
                        "VALUES (?, ?, ?, 'FAN_PROFILE', ?, ?, NOW())",
                UUID.randomUUID(),
                actorId,
                "FAN_STATUS_" + normalized,
                fanUserId,
                reason != null ? reason : "Status updated by SUPER_ADMIN"
        );
        return Map.of("fanUserId", fanUserId, "accountStatus", normalized);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminListFanAuditLogs(int limit) {
        requireSuperAdmin();
        int safeLimit = Math.min(Math.max(1, limit), 200);
        return jdbcTemplate.queryForList(
                "SELECT id, actor_user_id, action, entity_type, entity_id, details, created_at " +
                        "FROM audit_logs WHERE entity_type IN ('FAN_PROFILE', 'FAN_POLL') " +
                        "ORDER BY created_at DESC LIMIT ?",
                safeLimit);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminExportFansReport() {
        requireSuperAdminOrLeagueAdmin();
        return jdbcTemplate.queryForList("""
                SELECT fp.user_id, u.first_name, u.last_name, u.email, fp.display_name, fp.favorite_sport_id,
                       fp.account_status, fp.email_verified, fp.created_at,
                       (SELECT COUNT(*) FROM fan_follows ff WHERE ff.user_id = fp.user_id) AS follow_count,
                       (SELECT COUNT(*) FROM fan_poll_question_votes fv WHERE fv.user_id = fp.user_id) AS vote_count
                FROM fan_profiles fp
                JOIN users u ON u.id = fp.user_id
                ORDER BY fp.created_at DESC
                """);
    }
}
