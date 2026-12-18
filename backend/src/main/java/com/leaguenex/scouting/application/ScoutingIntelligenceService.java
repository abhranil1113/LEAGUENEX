package com.leaguenex.scouting.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScoutingIntelligenceService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public ScoutingIntelligenceService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public List<Map<String, Object>> generateRecommendations(Authentication auth, Map<String, Object> body) {
        UUID clubId = UUID.fromString(String.valueOf(body.get("clubId")));
        UUID criteriaId = body.get("criteriaId") != null ? UUID.fromString(String.valueOf(body.get("criteriaId"))) : null;
        String position = body.get("position") != null ? String.valueOf(body.get("position")) : null;
        BigDecimal maxBudget = body.get("maxBudget") != null ? new BigDecimal(String.valueOf(body.get("maxBudget"))) : null;

        List<Map<String, Object>> candidates = jdbcTemplate.queryForList(
                """
                SELECT a.id AS athlete_id, a.first_name, a.last_name, a.date_of_birth,
                       asp.primary_position,
                       COALESCE(SUM(acs.matches_played), 0) AS matches_played,
                       COALESCE(SUM(acs.goals_or_points), 0) AS goals_or_points,
                       COALESCE(SUM(acs.assists), 0) AS assists,
                       (SELECT COUNT(*) FROM fitness_tests ft WHERE ft.athlete_id = a.id) AS fitness_count,
                       (SELECT MAX(pc.salary_amount) FROM player_contracts pc WHERE pc.athlete_id = a.id AND pc.status = 'ACTIVE') AS active_salary
                FROM athletes a
                LEFT JOIN athlete_sport_profiles asp ON asp.athlete_id = a.id
                LEFT JOIN athlete_competition_statistics acs ON acs.athlete_id = a.id
                GROUP BY a.id, a.first_name, a.last_name, a.date_of_birth, asp.primary_position
                LIMIT 50
                """);

        List<Map<String, Object>> ranked = new ArrayList<>();
        for (Map<String, Object> c : candidates) {
            ScoredCandidate scored = scoreCandidate(c, position, maxBudget);
            Map<String, Object> saved = jdbcTemplate.queryForMap(
                    "INSERT INTO scouting_recommendations (club_id, criteria_id, athlete_id, overall_score, recommendation_tier, explanations_json, risk_factors_json) VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb) RETURNING *",
                    clubId, criteriaId, c.get("athlete_id"), scored.score(), scored.tier(),
                    toJson(scored.explanations()), toJson(scored.riskFactors()));
            Map<String, Object> row = new LinkedHashMap<>(saved);
            row.put("athleteName", c.get("first_name") + " " + c.get("last_name"));
            row.put("explanations", scored.explanations());
            row.put("riskFactors", scored.riskFactors());
            ranked.add(row);
        }
        ranked.sort(Comparator.comparing((Map<String, Object> m) -> ((Number) m.get("overall_score")).doubleValue()).reversed());
        return ranked;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRecommendation(UUID id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM scouting_recommendations WHERE id = ?", id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Scouting recommendation not found");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRecommendations(UUID clubId, UUID criteriaId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM scouting_recommendations WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (clubId != null) {
            sql.append(" AND club_id = ?");
            params.add(clubId);
        }
        if (criteriaId != null) {
            sql.append(" AND criteria_id = ?");
            params.add(criteriaId);
        }
        sql.append(" ORDER BY overall_score DESC, created_at DESC LIMIT 100");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> createShortlist(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID clubId = UUID.fromString(String.valueOf(body.get("clubId")));
        return jdbcTemplate.queryForMap(
                "INSERT INTO scouting_shortlists (club_id, name, created_by) VALUES (?, ?, ?) RETURNING *",
                clubId, String.valueOf(body.get("name")), userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getShortlist(UUID shortlistId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM scouting_shortlists WHERE id = ?", shortlistId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Shortlist not found");
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT ssi.*, a.first_name, a.last_name FROM scouting_shortlist_items ssi JOIN athletes a ON a.id = ssi.athlete_id WHERE ssi.shortlist_id = ? ORDER BY ssi.added_at DESC",
                shortlistId);
        return Map.of("shortlist", rows.get(0), "items", items);
    }

    @Transactional
    public Map<String, Object> addAthleteToShortlist(UUID shortlistId, UUID athleteId, String notes) {
        return jdbcTemplate.queryForMap(
                "INSERT INTO scouting_shortlist_items (shortlist_id, athlete_id, notes) VALUES (?, ?, ?) ON CONFLICT (shortlist_id, athlete_id) DO UPDATE SET notes = COALESCE(EXCLUDED.notes, scouting_shortlist_items.notes) RETURNING *",
                shortlistId, athleteId, notes);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> compareAthletes(List<UUID> athleteIds) {
        if (athleteIds == null || athleteIds.isEmpty()) {
            throw new BusinessRuleException("athleteIds query parameter is required");
        }
        List<Map<String, Object>> comparison = new ArrayList<>();
        for (UUID id : athleteIds) {
            comparison.add(explainAthlete(id));
        }
        return comparison;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> explainAthlete(UUID athleteId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT a.id AS athlete_id, a.first_name, a.last_name, a.date_of_birth,
                       asp.primary_position,
                       COALESCE(SUM(acs.matches_played), 0) AS matches_played,
                       COALESCE(SUM(acs.goals_or_points), 0) AS goals_or_points,
                       COALESCE(SUM(acs.assists), 0) AS assists,
                       (SELECT COUNT(*) FROM fitness_tests ft WHERE ft.athlete_id = a.id) AS fitness_count,
                       (SELECT MAX(pc.salary_amount) FROM player_contracts pc WHERE pc.athlete_id = a.id AND pc.status = 'ACTIVE') AS active_salary
                FROM athletes a
                LEFT JOIN athlete_sport_profiles asp ON asp.athlete_id = a.id
                LEFT JOIN athlete_competition_statistics acs ON acs.athlete_id = a.id
                WHERE a.id = ?
                GROUP BY a.id, a.first_name, a.last_name, a.date_of_birth, asp.primary_position
                """,
                athleteId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Athlete not found");
        Map<String, Object> c = rows.get(0);
        ScoredCandidate scored = scoreCandidate(c, null, null);
        return Map.of(
                "athleteId", athleteId,
                "athleteName", c.get("first_name") + " " + c.get("last_name"),
                "overallScore", scored.score(),
                "recommendation", scored.tier(),
                "explanations", scored.explanations(),
                "riskFactors", scored.riskFactors());
    }

    @Transactional
    public Map<String, Object> createCriteria(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID clubId = UUID.fromString(String.valueOf(body.get("clubId")));
        BigDecimal maxBudget = body.get("maxBudget") != null ? new BigDecimal(String.valueOf(body.get("maxBudget"))) : null;
        return jdbcTemplate.queryForMap(
                "INSERT INTO scouting_criteria (club_id, name, position, max_budget, weights_json, created_by) VALUES (?, ?, ?, ?, ?::jsonb, ?) RETURNING *",
                clubId, String.valueOf(body.get("name")), body.get("position"), maxBudget,
                toJson(body.getOrDefault("weights", Map.of("performance", 0.5, "fitness", 0.3, "budget", 0.2))), userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCriteria(UUID criteriaId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM scouting_criteria WHERE id = ?", criteriaId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Scouting criteria not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> updateCriteria(UUID criteriaId, Map<String, Object> body) {
        BigDecimal maxBudget = body.get("maxBudget") != null ? new BigDecimal(String.valueOf(body.get("maxBudget"))) : null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE scouting_criteria SET name = COALESCE(?, name), position = COALESCE(?, position), max_budget = COALESCE(?, max_budget), updated_at = now() WHERE id = ? RETURNING *",
                body.get("name"), body.get("position"), maxBudget, criteriaId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Scouting criteria not found");
        return rows.get(0);
    }

    private ScoredCandidate scoreCandidate(Map<String, Object> c, String targetPosition, BigDecimal maxBudget) {
        long matches = ((Number) c.get("matches_played")).longValue();
        long goals = ((Number) c.get("goals_or_points")).longValue();
        long assists = ((Number) c.get("assists")).longValue();
        long fitnessCount = ((Number) c.get("fitness_count")).longValue();
        BigDecimal salary = (BigDecimal) c.get("active_salary");
        String pos = c.get("primary_position") != null ? String.valueOf(c.get("primary_position")) : null;

        double score = 50.0;
        List<String> explanations = new ArrayList<>();
        List<String> risks = new ArrayList<>();

        if (matches >= 5) {
            double contribPerMatch = (goals + assists * 0.7) / matches;
            score += Math.min(25.0, contribPerMatch * 20.0);
            explanations.add("Strong statistical output (" + goals + " goals/pts across " + matches + " matches)");
        } else {
            risks.add("Limited verified match sample size (" + matches + " matches)");
        }

        if (fitnessCount > 0) {
            score += 10.0;
            explanations.add("Active fitness assessment trend on record");
        } else {
            risks.add("No recent fitness tests recorded");
        }

        if (targetPosition != null && !targetPosition.isBlank() && pos != null && pos.equalsIgnoreCase(targetPosition)) {
            score += 10.0;
            explanations.add("Direct position match (" + pos + ")");
        }

        if (maxBudget != null && salary != null) {
            if (salary.compareTo(maxBudget) <= 0) {
                score += 5.0;
                explanations.add("Current salary fits target transfer budget");
            } else {
                score -= 10.0;
                risks.add("Current salary exceeds target budget");
            }
        }

        BigDecimal finalScore = BigDecimal.valueOf(Math.max(0.0, Math.min(100.0, score)))
                .setScale(2, RoundingMode.HALF_UP);
        String tier = finalScore.doubleValue() >= 80 ? "HIGHLY_SUITABLE"
                : (finalScore.doubleValue() >= 60 ? "SUITABLE" : "DEVELOPMENT_PROSPECT");
        return new ScoredCandidate(finalScore, tier, explanations, risks);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private record ScoredCandidate(
            BigDecimal score, String tier, List<String> explanations, List<String> riskFactors) {}
}
