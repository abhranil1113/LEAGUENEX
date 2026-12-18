package com.leaguenex.simulator.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isolated What-If Competition Simulator.
 * Never mutates official matches, match_results, or standings tables.
 */
@Service
public class CompetitionSimulatorService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public CompetitionSimulatorService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> createScenario(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID competitionId = UUID.fromString(String.valueOf(body.get("competitionId")));
        UUID seasonId = body.get("seasonId") != null ? UUID.fromString(String.valueOf(body.get("seasonId"))) : null;

        Map<String, Object> scenario = jdbcTemplate.queryForMap(
                "INSERT INTO simulation_scenarios (competition_id, season_id, name, description, created_by) VALUES (?, ?, ?, ?, ?) RETURNING *",
                competitionId, seasonId, String.valueOf(body.get("name")), body.get("description"), userId);
        UUID scenarioId = (UUID) scenario.get("id");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> overrides = (List<Map<String, Object>>) body.get("overrides");
        if (overrides != null) {
            for (Map<String, Object> ov : overrides) {
                jdbcTemplate.update(
                        "INSERT INTO simulation_match_overrides (scenario_id, match_id, home_team_id, away_team_id, home_score, away_score) VALUES (?, ?, ?, ?, ?, ?)",
                        scenarioId,
                        ov.get("matchId") != null ? UUID.fromString(String.valueOf(ov.get("matchId"))) : null,
                        UUID.fromString(String.valueOf(ov.get("homeTeamId"))),
                        UUID.fromString(String.valueOf(ov.get("awayTeamId"))),
                        ((Number) ov.get("homeScore")).intValue(),
                        ((Number) ov.get("awayScore")).intValue());
            }
        }
        return scenario;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listScenarios(UUID competitionId, UUID seasonId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM simulation_scenarios WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (competitionId != null) {
            sql.append(" AND competition_id = ?");
            params.add(competitionId);
        }
        if (seasonId != null) {
            sql.append(" AND season_id = ?");
            params.add(seasonId);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 50");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getScenario(UUID scenarioId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM simulation_scenarios WHERE id = ?", scenarioId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Simulation scenario not found");
        List<Map<String, Object>> overrides = jdbcTemplate.queryForList(
                "SELECT * FROM simulation_match_overrides WHERE scenario_id = ?", scenarioId);
        return Map.of("scenario", rows.get(0), "overrides", overrides);
    }

    @Transactional
    public Map<String, Object> runSimulation(Authentication auth, UUID scenarioId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> scenario = (Map<String, Object>) getScenario(scenarioId).get("scenario");
        UUID competitionId = (UUID) scenario.get("competition_id");

        List<UUID> teamIds = jdbcTemplate.queryForList(
                "SELECT team_id FROM competition_teams WHERE competition_id = ?", UUID.class, competitionId);
        Map<UUID, TeamRow> actual = computeTable(teamIds, competitionId, List.of());
        List<Map<String, Object>> overrides = jdbcTemplate.queryForList(
                "SELECT * FROM simulation_match_overrides WHERE scenario_id = ?", scenarioId);
        Map<UUID, TeamRow> simulated = computeTable(teamIds, competitionId, overrides);

        List<TeamRow> actualSorted = sortRows(actual);
        Map<UUID, Integer> actualRankMap = new HashMap<>();
        for (int i = 0; i < actualSorted.size(); i++) {
            actualRankMap.put(actualSorted.get(i).teamId, i + 1);
        }

        List<TeamRow> simSorted = sortRows(simulated);
        jdbcTemplate.update("DELETE FROM simulation_team_standings WHERE scenario_id = ?", scenarioId);
        for (int i = 0; i < simSorted.size(); i++) {
            TeamRow r = simSorted.get(i);
            int simRank = i + 1;
            int actRank = actualRankMap.getOrDefault(r.teamId, simRank);
            jdbcTemplate.update(
                    """
                    INSERT INTO simulation_team_standings
                    (scenario_id, team_id, rank_position, played, won, drawn, lost, goals_for, goals_against, goal_difference, points, actual_rank, rank_delta)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    scenarioId, r.teamId, simRank, r.played, r.won, r.drawn, r.lost, r.gf, r.ga, r.gf - r.ga, r.points,
                    actRank, actRank - simRank);
        }

        jdbcTemplate.update("INSERT INTO simulation_execution_history (scenario_id, executed_by) VALUES (?, ?)", scenarioId, userId);
        jdbcTemplate.update("INSERT INTO simulation_results (scenario_id, executed_by, summary_json) VALUES (?, ?, ?::jsonb)",
                scenarioId, userId, toJson(Map.of("teamsSimulated", simSorted.size(), "overridesApplied", overrides.size())));
        return getComparison(scenarioId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getComparison(UUID scenarioId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT sts.*, t.name AS team_name FROM simulation_team_standings sts JOIN teams t ON t.id = sts.team_id WHERE sts.scenario_id = ? ORDER BY sts.rank_position ASC",
                scenarioId);
        return Map.of("scenarioId", scenarioId, "standings", rows, "isolated", true);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getQualificationOutlook(UUID competitionId) {
        List<UUID> teamIds = jdbcTemplate.queryForList(
                "SELECT team_id FROM competition_teams WHERE competition_id = ?", UUID.class, competitionId);
        List<TeamRow> sorted = sortRows(computeTable(teamIds, competitionId, List.of()));
        List<Map<String, Object>> outlook = new ArrayList<>();
        int total = sorted.size();
        for (int i = 0; i < total; i++) {
            TeamRow r = sorted.get(i);
            String zone = i < Math.max(1, total / 4) ? "QUALIFICATION_ZONE"
                    : (i >= Math.max(1, total - Math.max(1, total / 5)) ? "RELEGATION_ZONE" : "MID_TABLE");
            outlook.add(Map.of(
                    "teamId", r.teamId,
                    "currentRank", i + 1,
                    "points", r.points,
                    "estimatedZone", zone,
                    "note", "Model-based estimate from current table"));
        }
        return Map.of("competitionId", competitionId, "outlook", outlook);
    }

    @Transactional
    public void deleteScenario(UUID scenarioId) {
        int deleted = jdbcTemplate.update("DELETE FROM simulation_scenarios WHERE id = ?", scenarioId);
        if (deleted == 0) throw new ResourceNotFoundException("Simulation scenario not found");
    }

    @Transactional
    public Map<String, Object> cloneScenario(Authentication auth, UUID scenarioId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> orig = (Map<String, Object>) getScenario(scenarioId).get("scenario");
        Map<String, Object> cloned = jdbcTemplate.queryForMap(
                "INSERT INTO simulation_scenarios (competition_id, season_id, name, description, created_by) VALUES (?, ?, ?, ?, ?) RETURNING *",
                orig.get("competition_id"), orig.get("season_id"),
                orig.get("name") + " (Clone)", orig.get("description"), userId);
        UUID newId = (UUID) cloned.get("id");
        jdbcTemplate.update(
                "INSERT INTO simulation_match_overrides (scenario_id, match_id, home_team_id, away_team_id, home_score, away_score) SELECT ?, match_id, home_team_id, away_team_id, home_score, away_score FROM simulation_match_overrides WHERE scenario_id = ?",
                newId, scenarioId);
        return cloned;
    }

    private Map<UUID, TeamRow> computeTable(List<UUID> teamIds, UUID competitionId, List<Map<String, Object>> overrides) {
        Map<UUID, TeamRow> table = new HashMap<>();
        for (UUID tid : teamIds) table.put(tid, new TeamRow(tid));

        List<Map<String, Object>> realMatches = jdbcTemplate.queryForList(
                "SELECT m.id, m.home_team_id, m.away_team_id, mr.home_score, mr.away_score FROM matches m JOIN match_results mr ON mr.match_id = m.id WHERE m.competition_id = ? AND mr.home_score IS NOT NULL AND mr.away_score IS NOT NULL",
                competitionId);
        for (Map<String, Object> m : realMatches) {
            applyScore(table, (UUID) m.get("home_team_id"), (UUID) m.get("away_team_id"),
                    ((Number) m.get("home_score")).intValue(), ((Number) m.get("away_score")).intValue());
        }
        for (Map<String, Object> ov : overrides) {
            applyScore(table, (UUID) ov.get("home_team_id"), (UUID) ov.get("away_team_id"),
                    ((Number) ov.get("home_score")).intValue(), ((Number) ov.get("away_score")).intValue());
        }
        return table;
    }

    private void applyScore(Map<UUID, TeamRow> table, UUID hId, UUID aId, int hs, int as) {
        TeamRow h = table.computeIfAbsent(hId, TeamRow::new);
        TeamRow a = table.computeIfAbsent(aId, TeamRow::new);
        h.played++;
        a.played++;
        h.gf += hs;
        h.ga += as;
        a.gf += as;
        a.ga += hs;
        if (hs > as) {
            h.won++;
            h.points += 3;
            a.lost++;
        } else if (hs < as) {
            a.won++;
            a.points += 3;
            h.lost++;
        } else {
            h.drawn++;
            a.drawn++;
            h.points += 1;
            a.points += 1;
        }
    }

    private List<TeamRow> sortRows(Map<UUID, TeamRow> table) {
        List<TeamRow> list = new ArrayList<>(table.values());
        list.sort(Comparator.comparingInt((TeamRow r) -> r.points).reversed()
                .thenComparing(Comparator.comparingInt((TeamRow r) -> r.gf - r.ga).reversed())
                .thenComparing(Comparator.comparingInt((TeamRow r) -> r.gf).reversed()));
        return list;
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private static class TeamRow {
        final UUID teamId;
        int played, won, drawn, lost, gf, ga, points;
        TeamRow(UUID teamId) { this.teamId = teamId; }
    }
}
