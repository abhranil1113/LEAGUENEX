package com.leaguenex.fanportal.application;

import com.leaguenex.common.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leak-free pre-match feature engineering for PredictX:
 * Head-to-Head (H2H) statistics and configurable recent team form (5/10/15 matches).
 */
@Service
public class MatchIntelligenceService {

    private final JdbcTemplate jdbcTemplate;

    public MatchIntelligenceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMatchIntelligence(UUID matchId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT m.id, f.home_team_id, f.away_team_id, f.scheduled_start_time
                FROM matches m
                JOIN fixtures f ON f.id = m.fixture_id
                WHERE m.id = ?
                """,
                matchId);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Match not found");
        }
        Map<String, Object> match = rows.get(0);
        UUID homeTeamId = (UUID) match.get("home_team_id");
        UUID awayTeamId = (UUID) match.get("away_team_id");
        Instant beforeTime = match.get("scheduled_start_time") instanceof Timestamp ts
                ? ts.toInstant()
                : Instant.now();

        Map<String, Object> h2h = getHeadToHead(homeTeamId, awayTeamId, matchId, beforeTime);
        List<Map<String, Object>> homeRecent15 = fetchRecentVerifiedMatches(homeTeamId, beforeTime, 15);
        List<Map<String, Object>> awayRecent15 = fetchRecentVerifiedMatches(awayTeamId, beforeTime, 15);

        return Map.of(
                "matchId", matchId,
                "headToHead", h2h,
                "homeForm", Map.of(
                        "last5", computeFormFromMatches(homeTeamId, homeRecent15, 5),
                        "last10", computeFormFromMatches(homeTeamId, homeRecent15, 10),
                        "last15", computeFormFromMatches(homeTeamId, homeRecent15, 15)),
                "awayForm", Map.of(
                        "last5", computeFormFromMatches(awayTeamId, awayRecent15, 5),
                        "last10", computeFormFromMatches(awayTeamId, awayRecent15, 10),
                        "last15", computeFormFromMatches(awayTeamId, awayRecent15, 15))
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getHeadToHead(UUID homeTeamId, UUID awayTeamId, UUID excludeMatchId, Instant beforeTime) {
        List<Map<String, Object>> encounters = jdbcTemplate.queryForList(
                """
                SELECT m.id, f.home_team_id, f.away_team_id, f.scheduled_start_time,
                       mr.home_score, mr.away_score
                FROM matches m
                JOIN fixtures f ON f.id = m.fixture_id
                JOIN match_results mr ON mr.match_id = m.id
                WHERE mr.verified_at IS NOT NULL
                  AND m.id <> ?
                  AND f.scheduled_start_time < ?
                  AND ((f.home_team_id = ? AND f.away_team_id = ?) OR (f.home_team_id = ? AND f.away_team_id = ?))
                ORDER BY f.scheduled_start_time DESC
                LIMIT 20
                """,
                excludeMatchId, Timestamp.from(beforeTime),
                homeTeamId, awayTeamId, awayTeamId, homeTeamId);

        int total = encounters.size();
        int homeTeamWins = 0;
        int awayTeamWins = 0;
        int draws = 0;
        int homeGoals = 0;
        int awayGoals = 0;

        for (Map<String, Object> e : encounters) {
            boolean homeWasHome = homeTeamId.equals(e.get("home_team_id"));
            int hs = ((Number) e.get("home_score")).intValue();
            int as = ((Number) e.get("away_score")).intValue();
            int hg = homeWasHome ? hs : as;
            int ag = homeWasHome ? as : hs;
            homeGoals += hg;
            awayGoals += ag;
            if (hg > ag) homeTeamWins++;
            else if (ag > hg) awayTeamWins++;
            else draws++;
        }

        double avgHomeGoals = total > 0 ? round2((double) homeGoals / total) : 0.0;
        double avgAwayGoals = total > 0 ? round2((double) awayGoals / total) : 0.0;
        return Map.of(
                "totalEncounters", total,
                "homeTeamWins", homeTeamWins,
                "awayTeamWins", awayTeamWins,
                "draws", draws,
                "avgHomeScored", avgHomeGoals,
                "avgAwayScored", avgAwayGoals,
                "recentEncounters", encounters.stream().limit(5).toList()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTeamForm(UUID teamId, Instant beforeTime, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 30));
        List<Map<String, Object>> matches = fetchRecentVerifiedMatches(teamId, beforeTime, safeLimit);
        return computeFormFromMatches(teamId, matches, safeLimit);
    }

    private List<Map<String, Object>> fetchRecentVerifiedMatches(UUID teamId, Instant beforeTime, int limit) {
        return jdbcTemplate.queryForList(
                """
                SELECT m.id, f.home_team_id, f.away_team_id, f.scheduled_start_time,
                       mr.home_score, mr.away_score
                FROM matches m
                JOIN fixtures f ON f.id = m.fixture_id
                JOIN match_results mr ON mr.match_id = m.id
                WHERE mr.verified_at IS NOT NULL
                  AND f.scheduled_start_time < ?
                  AND (f.home_team_id = ? OR f.away_team_id = ?)
                ORDER BY f.scheduled_start_time DESC
                LIMIT ?
                """,
                Timestamp.from(beforeTime), teamId, teamId, limit);
    }

    private Map<String, Object> computeFormFromMatches(UUID teamId, List<Map<String, Object>> allMatches, int limit) {
        List<Map<String, Object>> matches = allMatches.size() > limit ? allMatches.subList(0, limit) : allMatches;

        int played = matches.size();
        int wins = 0, draws = 0, losses = 0, scored = 0, conceded = 0;
        StringBuilder trend = new StringBuilder();
        for (Map<String, Object> m : matches) {
            boolean isHome = teamId.equals(m.get("home_team_id"));
            int hs = ((Number) m.get("home_score")).intValue();
            int as = ((Number) m.get("away_score")).intValue();
            int gf = isHome ? hs : as;
            int ga = isHome ? as : hs;
            scored += gf;
            conceded += ga;
            if (gf > ga) { wins++; trend.append("W"); }
            else if (gf == ga) { draws++; trend.append("D"); }
            else { losses++; trend.append("L"); }
        }
        double winPct = played > 0 ? round2((wins * 100.0) / played) : 0.0;
        double avgScored = played > 0 ? round2((double) scored / played) : 0.0;
        double avgConceded = played > 0 ? round2((double) conceded / played) : 0.0;

        return Map.of(
                "played", played,
                "wins", wins,
                "draws", draws,
                "losses", losses,
                "winPct", winPct,
                "avgScored", avgScored,
                "avgConceded", avgConceded,
                "goalDiff", scored - conceded,
                "trend", trend.toString()
        );
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
