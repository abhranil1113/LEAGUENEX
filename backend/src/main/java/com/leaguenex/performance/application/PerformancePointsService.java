package com.leaguenex.performance.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PerformancePointsService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public PerformancePointsService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    // ── Scoring Policy Management (Super Admin) ─────────────────────────────

    @Transactional
    public Map<String, Object> createPolicy(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID sportId = UUID.fromString(String.valueOf(body.get("sportId")));
        UUID competitionId = body.get("competitionId") != null ? UUID.fromString(String.valueOf(body.get("competitionId"))) : null;
        return jdbcTemplate.queryForMap(
                "INSERT INTO athlete_scoring_policies (sport_id, competition_id, name, created_by) VALUES (?, ?, ?, ?) RETURNING *",
                sportId, competitionId, String.valueOf(body.get("name")), userId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPolicies(UUID sportId, UUID competitionId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM athlete_scoring_policies WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (sportId != null) {
            sql.append(" AND sport_id = ?");
            params.add(sportId);
        }
        if (competitionId != null) {
            sql.append(" AND competition_id = ?");
            params.add(competitionId);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 50");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPolicy(UUID policyId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_scoring_policies WHERE id = ?", policyId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Scoring policy not found");
        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_scoring_rules WHERE policy_id = ? ORDER BY priority ASC, threshold_value DESC",
                policyId);
        return Map.of("policy", rows.get(0), "rules", rules);
    }

    @Transactional
    public Map<String, Object> addRule(UUID policyId, Map<String, Object> body) {
        List<Map<String, Object>> policies = jdbcTemplate.queryForList(
                "SELECT status FROM athlete_scoring_policies WHERE id = ?", policyId);
        if (policies.isEmpty()) throw new ResourceNotFoundException("Scoring policy not found");
        if (!"DRAFT".equals(policies.get(0).get("status"))) {
            throw new BusinessRuleException("Cannot modify rules of a PUBLISHED or ARCHIVED policy; create a new draft policy");
        }
        String strategy = String.valueOf(body.getOrDefault("awardStrategy", "PER_EVENT")).toUpperCase();
        if (!Set.of("PER_EVENT", "HIGHEST_MILESTONE", "CUMULATIVE_MILESTONE").contains(strategy)) {
            throw new BusinessRuleException("Invalid awardStrategy: " + strategy);
        }
        BigDecimal threshold = new BigDecimal(String.valueOf(body.getOrDefault("thresholdValue", "1")));
        BigDecimal points = new BigDecimal(String.valueOf(body.get("pointsAwarded")));
        if (threshold.compareTo(BigDecimal.ZERO) <= 0) throw new BusinessRuleException("thresholdValue must be > 0");
        if (points.compareTo(BigDecimal.ZERO) < 0) throw new BusinessRuleException("pointsAwarded cannot be negative");

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO athlete_scoring_rules
                (policy_id, rule_group, metric_code, achievement_code, award_strategy, threshold_value, points_awarded, priority, enabled)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING *
                """,
                policyId,
                String.valueOf(body.getOrDefault("ruleGroup", "GENERAL")).toUpperCase(),
                String.valueOf(body.get("metricCode")).toUpperCase(),
                String.valueOf(body.get("achievementCode")).toUpperCase(),
                strategy,
                threshold,
                points,
                body.get("priority") != null ? ((Number) body.get("priority")).intValue() : 1,
                !Boolean.FALSE.equals(body.get("enabled")));
    }

    @Transactional
    public Map<String, Object> publishPolicy(Authentication auth, UUID policyId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rules = (List<Map<String, Object>>) getPolicy(policyId).get("rules");
        if (rules.isEmpty()) throw new BusinessRuleException("Policy must have at least one rule before publishing");

        Integer maxVer = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_number), 0) FROM athlete_scoring_policy_versions WHERE policy_id = ?",
                Integer.class, policyId);
        int nextVer = (maxVer != null ? maxVer : 0) + 1;

        jdbcTemplate.update(
                "INSERT INTO athlete_scoring_policy_versions (policy_id, version_number, rules_snapshot_json, published_by) VALUES (?, ?, ?::jsonb, ?)",
                policyId, nextVer, toJson(rules), userId);
        return jdbcTemplate.queryForMap(
                "UPDATE athlete_scoring_policies SET status = 'PUBLISHED', active_version = ?, updated_at = now() WHERE id = ? RETURNING *",
                nextVer, policyId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPolicyVersions(UUID policyId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_scoring_policy_versions WHERE policy_id = ? ORDER BY version_number DESC", policyId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getActivePolicyForCompetition(UUID competitionId) {
        UUID sportId = jdbcTemplate.queryForObject("SELECT sport_id FROM competitions WHERE id = ?", UUID.class, competitionId);
        List<Map<String, Object>> compPolicies = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_scoring_policies WHERE competition_id = ? AND status = 'PUBLISHED' ORDER BY active_version DESC LIMIT 1",
                competitionId);
        Map<String, Object> policy = !compPolicies.isEmpty() ? compPolicies.get(0) : null;
        if (policy == null) {
            List<Map<String, Object>> sportPolicies = jdbcTemplate.queryForList(
                    "SELECT * FROM athlete_scoring_policies WHERE competition_id IS NULL AND sport_id = ? AND status = 'PUBLISHED' ORDER BY active_version DESC LIMIT 1",
                    sportId);
            if (sportPolicies.isEmpty()) throw new ResourceNotFoundException("No published scoring policy found for competition or sport");
            policy = sportPolicies.get(0);
        }
        return getPolicy((UUID) policy.get("id"));
    }

    // ── Match Performance Submission & Verification ─────────────────────────

    @Transactional
    public Map<String, Object> submitPerformance(Authentication auth, UUID matchId, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID athleteId = UUID.fromString(String.valueOf(body.get("athleteId")));
        UUID teamId = UUID.fromString(String.valueOf(body.get("teamId")));

        Map<String, Object> match = jdbcTemplate.queryForMap(
                "SELECT competition_id, home_team_id, away_team_id FROM matches WHERE id = ?", matchId);
        if (!teamId.equals(match.get("home_team_id")) && !teamId.equals(match.get("away_team_id"))) {
            throw new BusinessRuleException("Team is not participating in this match");
        }
        Long inRoster = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM team_roster WHERE team_id = ? AND athlete_id = ?", Long.class, teamId, athleteId);
        if (inRoster == null || inRoster == 0) {
            throw new BusinessRuleException("Athlete does not belong to the participating team roster");
        }

        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT id, status FROM athlete_performance_submissions WHERE match_id = ? AND athlete_id = ?",
                matchId, athleteId);
        if (!existing.isEmpty() && "VERIFIED".equals(existing.get(0).get("status"))) {
            throw new BusinessRuleException("Verified performance cannot be overwritten; reopen submission first");
        }

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO athlete_performance_submissions (match_id, competition_id, team_id, athlete_id, metrics_json, status, submitted_by)
                VALUES (?, ?, ?, ?, ?::jsonb, 'SUBMITTED', ?)
                ON CONFLICT (match_id, athlete_id) DO UPDATE
                SET metrics_json = EXCLUDED.metrics_json, status = 'SUBMITTED', submitted_by = EXCLUDED.submitted_by, version = athlete_performance_submissions.version + 1, updated_at = now()
                RETURNING *
                """,
                matchId, match.get("competition_id"), teamId, athleteId, toJson(body.getOrDefault("metrics", Map.of())), userId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMatchSubmissions(UUID matchId) {
        return jdbcTemplate.queryForList(
                "SELECT s.*, a.first_name, a.last_name FROM athlete_performance_submissions s JOIN athletes a ON a.id = s.athlete_id WHERE s.match_id = ? ORDER BY s.created_at ASC",
                matchId);
    }

    @Transactional
    public Map<String, Object> verifySubmission(Authentication auth, UUID submissionId) {
        UUID verifierId = scopedAccessService.currentUserId(auth);
        Map<String, Object> sub = jdbcTemplate.queryForMap(
                "SELECT * FROM athlete_performance_submissions WHERE id = ?", submissionId);
        if ("VERIFIED".equals(sub.get("status"))) {
            throw new BusinessRuleException("Submission is already verified");
        }

        UUID competitionId = (UUID) sub.get("competition_id");
        UUID matchId = (UUID) sub.get("match_id");
        UUID teamId = (UUID) sub.get("team_id");
        UUID athleteId = (UUID) sub.get("athlete_id");
        int subVersion = ((Number) sub.get("version")).intValue();

        int claimed = jdbcTemplate.update(
                "UPDATE athlete_performance_submissions SET status = 'VERIFIED', verified_by = ?, verified_at = now(), version = version + 1, updated_at = now() WHERE id = ? AND status IN ('SUBMITTED', 'REOPENED') AND version = ?",
                verifierId, submissionId, subVersion);
        if (claimed == 0) {
            throw new ConflictException("Submission was already verified or modified concurrently");
        }

        Map<String, Object> active = getActivePolicyForCompetition(competitionId);
        @SuppressWarnings("unchecked")
        Map<String, Object> policy = (Map<String, Object>) active.get("policy");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rules = (List<Map<String, Object>>) active.get("rules");
        UUID policyId = (UUID) policy.get("id");
        int policyVersion = ((Number) policy.get("active_version")).intValue();

        Map<String, Object> metrics = parseJsonMap(sub.get("metrics_json"));
        List<Map<String, Object>> awards = evaluateRules(rules, metrics);

        BigDecimal totalAwarded = BigDecimal.ZERO;
        for (Map<String, Object> award : awards) {
            UUID ruleId = (UUID) award.get("ruleId");
            String achievementCode = String.valueOf(award.get("achievementCode"));
            BigDecimal pts = (BigDecimal) award.get("points");
            String idemKey = submissionId + ":" + ruleId + ":v" + subVersion;

            int inserted = jdbcTemplate.update(
                    """
                    INSERT INTO athlete_points_ledger
                    (athlete_id, competition_id, match_id, team_id, submission_id, policy_id, policy_version, rule_id, achievement_code, points_awarded, entry_type, idempotency_key, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'AWARD', ?, ?)
                    ON CONFLICT (idempotency_key) DO NOTHING
                    """,
                    athleteId, competitionId, matchId, teamId, submissionId, policyId, policyVersion,
                    ruleId, achievementCode, pts, idemKey, verifierId);
            if (inserted > 0) {
                totalAwarded = totalAwarded.add(pts);
            }
        }

        recalculateCompetitionRankings(competitionId);
        return Map.of("submissionId", submissionId, "status", "VERIFIED", "pointsAwarded", totalAwarded, "awardsCount", awards.size());
    }

    @Transactional
    public Map<String, Object> rejectSubmission(Authentication auth, UUID submissionId, String reason) {
        UUID verifierId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "UPDATE athlete_performance_submissions SET status = 'REJECTED', rejection_reason = ?, verified_by = ?, updated_at = now() WHERE id = ? RETURNING *",
                reason, verifierId, submissionId);
    }

    @Transactional
    public Map<String, Object> reopenSubmission(Authentication auth, UUID submissionId, String reason) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> sub = jdbcTemplate.queryForMap(
                "SELECT * FROM athlete_performance_submissions WHERE id = ?", submissionId);
        if (!"VERIFIED".equals(sub.get("status"))) {
            throw new BusinessRuleException("Only VERIFIED submissions can be reopened");
        }
        UUID competitionId = (UUID) sub.get("competition_id");

        List<Map<String, Object>> awards = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_points_ledger WHERE submission_id = ? AND entry_type = 'AWARD'", submissionId);
        for (Map<String, Object> a : awards) {
            String revKey = "REV:" + a.get("id");
            jdbcTemplate.update(
                    """
                    INSERT INTO athlete_points_ledger
                    (athlete_id, competition_id, match_id, team_id, submission_id, policy_id, policy_version, rule_id, achievement_code, points_awarded, entry_type, reason, idempotency_key, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'REVERSAL', ?, ?, ?)
                    ON CONFLICT (idempotency_key) DO NOTHING
                    """,
                    a.get("athlete_id"), competitionId, a.get("match_id"), a.get("team_id"), submissionId,
                    a.get("policy_id"), a.get("policy_version"), a.get("rule_id"), a.get("achievement_code"),
                    ((BigDecimal) a.get("points_awarded")).negate(), reason, revKey, actorId);
        }

        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE athlete_performance_submissions SET status = 'REOPENED', version = version + 1, updated_at = now() WHERE id = ? RETURNING *",
                submissionId);
        recalculateCompetitionRankings(competitionId);
        return updated;
    }

    @Transactional
    public Map<String, Object> manualAdjustment(Authentication auth, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        if (!scopedAccessService.isSuperAdmin(actorId)) {
            throw new UnauthorizedOperationException("Only Super Admin can perform manual points adjustments");
        }
        String reason = body.get("reason") != null ? String.valueOf(body.get("reason")).trim() : "";
        if (reason.isBlank()) throw new BusinessRuleException("Manual adjustment requires a reason");
        UUID athleteId = UUID.fromString(String.valueOf(body.get("athleteId")));
        UUID competitionId = UUID.fromString(String.valueOf(body.get("competitionId")));
        BigDecimal points = new BigDecimal(String.valueOf(body.get("points")));

        Map<String, Object> entry = jdbcTemplate.queryForMap(
                """
                INSERT INTO athlete_points_ledger
                (athlete_id, competition_id, achievement_code, points_awarded, entry_type, reason, idempotency_key, created_by)
                VALUES (?, ?, 'MANUAL_ADJUSTMENT', ?, 'MANUAL_ADJUSTMENT', ?, ?, ?) RETURNING *
                """,
                athleteId, competitionId, points, reason, "MAN:" + UUID.randomUUID(), actorId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, 'MANUAL_POINTS_ADJUSTMENT', 'ATHLETE_POINTS_LEDGER', ?)",
                actorId, entry.get("id"));
        recalculateCompetitionRankings(competitionId);
        return entry;
    }

    // ── Points Evaluation Engine (Data-Driven + Milestone Strategy) ─────────

    public List<Map<String, Object>> evaluateRules(List<Map<String, Object>> rules, Map<String, Object> metrics) {
        Map<String, List<Map<String, Object>>> byGroup = new LinkedHashMap<>();
        for (Map<String, Object> r : rules) {
            if (!Boolean.TRUE.equals(r.get("enabled"))) continue;
            String group = String.valueOf(r.getOrDefault("rule_group", "GENERAL"));
            byGroup.computeIfAbsent(group, k -> new ArrayList<>()).add(r);
        }

        List<Map<String, Object>> awards = new ArrayList<>();
        for (List<Map<String, Object>> groupRules : byGroup.values()) {
            // Check if this group uses HIGHEST_MILESTONE
            boolean highestMilestone = groupRules.stream()
                    .anyMatch(r -> "HIGHEST_MILESTONE".equals(r.get("award_strategy")));
            if (highestMilestone) {
                groupRules.stream()
                        .filter(r -> qualifies(r, metrics))
                        .max(Comparator.comparing(r -> (BigDecimal) r.get("threshold_value")))
                        .ifPresent(best -> awards.add(Map.of(
                                "ruleId", best.get("id"),
                                "achievementCode", best.get("achievement_code"),
                                "points", best.get("points_awarded"))));
            } else {
                for (Map<String, Object> r : groupRules) {
                    if (!qualifies(r, metrics)) continue;
                    String strategy = String.valueOf(r.get("award_strategy"));
                    BigDecimal val = metricValue(metrics, String.valueOf(r.get("metric_code")));
                    BigDecimal pts = (BigDecimal) r.get("points_awarded");
                    if ("PER_EVENT".equals(strategy)) {
                        pts = pts.multiply(val);
                    }
                    awards.add(Map.of(
                            "ruleId", r.get("id"),
                            "achievementCode", r.get("achievement_code"),
                            "points", pts));
                }
            }
        }
        return awards;
    }

    private boolean qualifies(Map<String, Object> rule, Map<String, Object> metrics) {
        BigDecimal val = metricValue(metrics, String.valueOf(rule.get("metric_code")));
        BigDecimal threshold = (BigDecimal) rule.get("threshold_value");
        return val.compareTo(threshold) >= 0 && val.compareTo(BigDecimal.ZERO) > 0;
    }

    private BigDecimal metricValue(Map<String, Object> metrics, String code) {
        if (metrics == null) return BigDecimal.ZERO;
        Object v = metrics.get(code);
        if (v == null) v = metrics.get(code.toLowerCase());
        if (v == null) return BigDecimal.ZERO;
        return new BigDecimal(String.valueOf(v));
    }

    @Transactional
    public void recalculateCompetitionRankings(UUID competitionId) {
        List<Map<String, Object>> totals = jdbcTemplate.queryForList(
                """
                SELECT athlete_id, COALESCE(SUM(points_awarded), 0) AS total_points
                FROM athlete_points_ledger
                WHERE competition_id = ?
                GROUP BY athlete_id
                ORDER BY total_points DESC, athlete_id ASC
                """,
                competitionId);
        jdbcTemplate.update(
                "DELETE FROM athlete_rankings WHERE competition_id = ? AND ranking_type = 'PERFORMANCE_POINTS'",
                competitionId);
        int rank = 1;
        for (Map<String, Object> row : totals) {
            jdbcTemplate.update(
                    """
                    INSERT INTO athlete_rankings (competition_id, athlete_id, ranking_type, rank_position, ranking_score, ranking_details)
                    VALUES (?, ?, 'PERFORMANCE_POINTS', ?, ?, '{"source":"athlete_points_ledger"}'::jsonb)
                    """,
                    competitionId, row.get("athlete_id"), rank++, row.get("total_points"));
        }
    }

    // ── Queries & Leaderboards ──────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getAthleteSummary(Authentication auth, UUID athleteId) {
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(points_awarded), 0) FROM athlete_points_ledger WHERE athlete_id = ?",
                BigDecimal.class, athleteId);
        List<Map<String, Object>> byAchievement = jdbcTemplate.queryForList(
                "SELECT achievement_code, SUM(points_awarded) AS points FROM athlete_points_ledger WHERE athlete_id = ? GROUP BY achievement_code ORDER BY points DESC",
                athleteId);
        List<Map<String, Object>> history = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_points_ledger WHERE athlete_id = ? ORDER BY created_at DESC LIMIT 50",
                athleteId);
        return Map.of(
                "athleteId", athleteId,
                "totalPoints", total != null ? total : BigDecimal.ZERO,
                "achievementBreakdown", byAchievement,
                "ledgerHistory", history);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getCompetitionLeaderboard(UUID competitionId) {
        return jdbcTemplate.queryForList(
                """
                SELECT ar.rank_position, ar.athlete_id, ar.ranking_score AS total_points,
                       a.first_name, a.last_name
                FROM athlete_rankings ar
                JOIN athletes a ON a.id = ar.athlete_id
                WHERE ar.competition_id = ? AND ar.ranking_type = 'PERFORMANCE_POINTS'
                ORDER BY ar.rank_position ASC
                """,
                competitionId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTopAthletes(UUID sportId, UUID clubId, UUID teamId) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT apl.athlete_id, a.first_name, a.last_name, SUM(apl.points_awarded) AS total_points
                FROM athlete_points_ledger apl
                JOIN athletes a ON a.id = apl.athlete_id
                JOIN competitions c ON c.id = apl.competition_id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();
        if (sportId != null) {
            sql.append(" AND c.sport_id = ?");
            params.add(sportId);
        }
        if (teamId != null) {
            sql.append(" AND apl.team_id = ?");
            params.add(teamId);
        }
        if (clubId != null) {
            sql.append(" AND apl.team_id IN (SELECT id FROM teams WHERE club_id = ?)");
            params.add(clubId);
        }
        sql.append(" GROUP BY apl.athlete_id, a.first_name, a.last_name ORDER BY total_points DESC LIMIT 50");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseJsonMap(Object raw) {
        if (raw == null) return Map.of();
        try {
            return objectMapper.readValue(String.valueOf(raw), Map.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
