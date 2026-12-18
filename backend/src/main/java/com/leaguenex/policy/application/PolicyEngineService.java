package com.leaguenex.policy.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PolicyEngineService {

    private static final Set<String> SUPPORTED_RULES = Set.of(
            "POINTS", "GOAL_DIFFERENCE", "HEAD_TO_HEAD", "GOALS_FOR", "WIN_PERCENTAGE", "NET_RUN_RATE", "BONUS_POINTS");

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public PolicyEngineService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> createPolicy(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID competitionId = UUID.fromString(String.valueOf(body.get("competitionId")));
        UUID sportId = jdbcTemplate.queryForObject(
                "SELECT sport_id FROM competitions WHERE id = ?", UUID.class, competitionId);
        return jdbcTemplate.queryForMap(
                "INSERT INTO competition_policies (competition_id, sport_id, name, created_by) VALUES (?, ?, ?, ?) RETURNING *",
                competitionId, sportId, String.valueOf(body.get("name")), userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPolicy(UUID policyId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM competition_policies WHERE id = ?", policyId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition policy not found");
        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "SELECT * FROM competition_policy_rules WHERE policy_id = ? ORDER BY priority ASC", policyId);
        return Map.of("policy", rows.get(0), "rules", rules);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPolicies(UUID competitionId, UUID sportId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM competition_policies WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (competitionId != null) {
            sql.append(" AND competition_id = ?");
            params.add(competitionId);
        }
        if (sportId != null) {
            sql.append(" AND sport_id = ?");
            params.add(sportId);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 50");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> addRule(UUID policyId, Map<String, Object> body) {
        String ruleCode = String.valueOf(body.get("ruleCode")).toUpperCase();
        if (!SUPPORTED_RULES.contains(ruleCode)) {
            throw new BusinessRuleException("Unsupported rule code: " + ruleCode);
        }
        int priority = ((Number) body.get("priority")).intValue();
        if (priority <= 0) throw new BusinessRuleException("priority must be > 0");
        String dir = String.valueOf(body.getOrDefault("direction", "DESC")).toUpperCase();
        if (!"ASC".equals(dir) && !"DESC".equals(dir)) throw new BusinessRuleException("direction must be ASC or DESC");

        return jdbcTemplate.queryForMap(
                "INSERT INTO competition_policy_rules (policy_id, priority, rule_code, direction, config_json) VALUES (?, ?, ?, ?, ?::jsonb) RETURNING *",
                policyId, priority, ruleCode, dir, toJson(body.getOrDefault("config", Map.of())));
    }

    @Transactional
    public Map<String, Object> updateRule(UUID policyId, UUID ruleId, Map<String, Object> body) {
        Integer priority = body.get("priority") != null ? ((Number) body.get("priority")).intValue() : null;
        String dir = body.get("direction") != null ? String.valueOf(body.get("direction")).toUpperCase() : null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE competition_policy_rules SET priority = COALESCE(?, priority), direction = COALESCE(?, direction) WHERE id = ? AND policy_id = ? RETURNING *",
                priority, dir, ruleId, policyId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Policy rule not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> validatePolicy(UUID policyId) {
        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "SELECT * FROM competition_policy_rules WHERE policy_id = ? ORDER BY priority ASC", policyId);
        if (rules.isEmpty()) throw new BusinessRuleException("Policy must contain at least one rule before validation");
        Set<Integer> priorities = new HashSet<>();
        for (Map<String, Object> r : rules) {
            int p = ((Number) r.get("priority")).intValue();
            if (!priorities.add(p)) {
                throw new BusinessRuleException("Duplicate rule priority detected: " + p);
            }
        }
        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE competition_policies SET status = 'VALIDATED', updated_at = now() WHERE id = ? RETURNING *", policyId);
        return Map.of("valid", true, "ruleCount", rules.size(), "policy", updated);
    }

    @Transactional
    public Map<String, Object> createVersionSnapshot(Authentication auth, UUID policyId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rules = (List<Map<String, Object>>) getPolicy(policyId).get("rules");
        Integer maxVer = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_number), 0) FROM competition_policy_versions WHERE policy_id = ?",
                Integer.class, policyId);
        int nextVer = (maxVer != null ? maxVer : 0) + 1;

        Map<String, Object> ver = jdbcTemplate.queryForMap(
                "INSERT INTO competition_policy_versions (policy_id, version_number, rules_snapshot_json, created_by) VALUES (?, ?, ?::jsonb, ?) RETURNING *",
                policyId, nextVer, toJson(rules), userId);
        jdbcTemplate.update(
                "UPDATE competition_policies SET active_version = ?, status = 'ACTIVE', updated_at = now() WHERE id = ?",
                nextVer, policyId);
        return ver;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listVersions(UUID policyId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM competition_policy_versions WHERE policy_id = ? ORDER BY version_number DESC", policyId);
    }

    @Transactional
    public Map<String, Object> rollbackPolicy(Authentication auth, UUID policyId, int targetVersion) {
        List<Map<String, Object>> vers = jdbcTemplate.queryForList(
                "SELECT rules_snapshot_json::text AS snapshot FROM competition_policy_versions WHERE policy_id = ? AND version_number = ?",
                policyId, targetVersion);
        if (vers.isEmpty()) throw new ResourceNotFoundException("Policy version " + targetVersion + " not found");
        try {
            List<Map<String, Object>> rules = objectMapper.readValue(
                    String.valueOf(vers.get(0).get("snapshot")), new TypeReference<>() {});
            jdbcTemplate.update("DELETE FROM competition_policy_rules WHERE policy_id = ?", policyId);
            for (Map<String, Object> r : rules) {
                jdbcTemplate.update(
                        "INSERT INTO competition_policy_rules (policy_id, priority, rule_code, direction) VALUES (?, ?, ?, ?)",
                        policyId, ((Number) r.get("priority")).intValue(), r.get("rule_code"), r.get("direction"));
            }
            return jdbcTemplate.queryForMap(
                    "UPDATE competition_policies SET active_version = ?, updated_at = now() WHERE id = ? RETURNING *",
                    targetVersion, policyId);
        } catch (Exception ex) {
            throw new BusinessRuleException("Failed to restore policy snapshot: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> previewImpact(UUID policyId) {
        @SuppressWarnings("unchecked")
        Map<String, Object> policy = (Map<String, Object>) getPolicy(policyId).get("policy");
        UUID competitionId = (UUID) policy.get("competition_id");
        return explainStandings(competitionId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> explainStandings(UUID competitionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT s.team_id, t.name AS team_name, s.position, s.points, s.played, s.won, s.drawn, s.lost,
                       s.goals_for, s.goals_against, (s.goals_for - s.goals_against) AS goal_difference
                FROM standings s
                JOIN teams t ON t.id = s.team_id
                WHERE s.competition_id = ?
                ORDER BY s.position ASC
                """,
                competitionId);
        List<Map<String, Object>> trace = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> item = new HashMap<>(r);
            item.put("explanation", "Ranked #" + r.get("position") + " via POINTS (" + r.get("points")
                    + "), GOAL_DIFFERENCE (" + r.get("goal_difference") + "), GOALS_FOR (" + r.get("goals_for") + ")");
            trace.add(item);
        }
        trace.sort(Comparator.comparingInt(m -> ((Number) m.get("position")).intValue()));
        return Map.of("competitionId", competitionId, "standingsTrace", trace);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }
}
