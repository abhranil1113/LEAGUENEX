package com.leaguenex.fanportal.application;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WinPredictorService {

    private static final String MODEL_VERSION = "baseline-logistic-v1";
    private final JdbcTemplate jdbcTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final Map<UUID, Deque<Map<String, Object>>> liveHistoryCache = new ConcurrentHashMap<>();

    public WinPredictorService(JdbcTemplate jdbcTemplate, SimpMessagingTemplate messagingTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMatchesWithPredictions(String stageFilter) {
        String statusClause = switch (stageFilter == null ? "" : stageFilter.toUpperCase()) {
            case "LIVE" -> "m.status IN ('LIVE', 'IN_PROGRESS')";
            case "COMPLETED" -> "m.status IN ('COMPLETED', 'FINISHED')";
            default -> "m.status IN ('SCHEDULED', 'UPCOMING')";
        };
        return jdbcTemplate.queryForList("""
                SELECT m.id AS match_id, m.status, m.scheduled_start,
                       ht.name AS home_team_name, at.name AS away_team_name,
                       c.name AS competition_name, v.name AS venue_name,
                       mr.home_score, mr.away_score,
                       s.home_win_prob, s.away_win_prob, s.predicted_winner,
                       s.confidence_score, s.stage, s.model_version, s.created_at AS predicted_at
                FROM matches m
                LEFT JOIN teams ht ON ht.id = m.home_team_id
                LEFT JOIN teams at ON at.id = m.away_team_id
                LEFT JOIN competitions c ON c.id = m.competition_id
                LEFT JOIN venues v ON v.id = m.venue_id
                LEFT JOIN match_results mr ON mr.match_id = m.id
                LEFT JOIN LATERAL (
                    SELECT * FROM match_win_predictor_snapshots w
                    WHERE w.match_id = m.id ORDER BY w.created_at DESC LIMIT 1
                ) s ON TRUE
                WHERE """ + statusClause + """
                ORDER BY m.scheduled_start DESC
                LIMIT 30
                """);
    }

    @Transactional
    public Map<String, Object> getOrComputeMatchPrediction(UUID matchId) {
        List<Map<String, Object>> matches = jdbcTemplate.queryForList("""
                SELECT m.id, m.status, m.home_team_id, m.away_team_id, m.venue_id,
                       ht.name AS home_team_name, at.name AS away_team_name,
                       mr.home_score, mr.away_score, mr.winner_team_id
                FROM matches m
                LEFT JOIN teams ht ON ht.id = m.home_team_id
                LEFT JOIN teams at ON at.id = m.away_team_id
                LEFT JOIN match_results mr ON mr.match_id = m.id
                WHERE m.id = ?
                """, matchId);
        if (matches.isEmpty()) {
            throw new NotFoundException("Match not found");
        }
        Map<String, Object> m = matches.get(0);
        String status = String.valueOf(m.getOrDefault("status", "SCHEDULED")).toUpperCase();
        String stage = (status.equals("LIVE") || status.equals("IN_PROGRESS")) ? "LIVE"
                : (status.equals("COMPLETED") || status.equals("FINISHED")) ? "POST_MATCH" : "PRE_MATCH";

        UUID homeId = (UUID) m.get("home_team_id");
        UUID awayId = (UUID) m.get("away_team_id");
        double homeWinRate = teamWinRate(homeId);
        double awayWinRate = teamWinRate(awayId);

        int homeScore = m.get("home_score") != null ? ((Number) m.get("home_score")).intValue() : 0;
        int awayScore = m.get("away_score") != null ? ((Number) m.get("away_score")).intValue() : 0;

        double z = (homeWinRate - awayWinRate) * 2.0 + 0.15; // slight home advantage
        if ("LIVE".equals(stage) || "POST_MATCH".equals(stage)) {
            z += (homeScore - awayScore) * 0.04;
        }
        double homeProb = round2(100.0 / (1.0 + Math.exp(-z)));
        double awayProb = round2(100.0 - homeProb);
        String predictedWinner = homeProb >= awayProb ? "HOME" : "AWAY";
        double confidence = round2(Math.abs(homeProb - 50.0) * 2.0);

        List<String> factors = List.of(
                "Historical team win-rate differential",
                "Home venue advantage baseline",
                "LIVE".equals(stage) ? "Current live score differential (" + homeScore + " vs " + awayScore + ")" : "Pre-match form & head-to-head baseline"
        );
        Map<String, Object> situation = Map.of(
                "status", status,
                "homeScore", homeScore,
                "awayScore", awayScore
        );

        Deque<Map<String, Object>> historyDeque = liveHistoryCache.computeIfAbsent(matchId, k -> new ConcurrentLinkedDeque<>());
        Map<String, Object> snapshot = Map.of(
                "stage", stage,
                "home_win_prob", homeProb,
                "away_win_prob", awayProb,
                "predicted_winner", predictedWinner,
                "confidence_score", confidence,
                "model_version", MODEL_VERSION,
                "created_at", java.time.Instant.now().toString()
        );
        historyDeque.addFirst(snapshot);
        while (historyDeque.size() > 50) {
            historyDeque.removeLast();
        }
        List<Map<String, Object>> history = new ArrayList<>(historyDeque);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("matchId", matchId);
        payload.put("homeTeamName", m.get("home_team_name"));
        payload.put("awayTeamName", m.get("away_team_name"));
        payload.put("stage", stage);
        payload.put("homeWinProb", homeProb);
        payload.put("awayWinProb", awayProb);
        payload.put("predictedWinner", predictedWinner);
        payload.put("confidenceScore", confidence);
        payload.put("modelVersion", MODEL_VERSION);
        payload.put("factors", factors);
        payload.put("matchSituation", situation);
        payload.put("history", history);

        if ("LIVE".equals(stage)) {
            messagingTemplate.convertAndSend("/topic/matches/" + matchId + "/win-predictor", payload);
        }
        return payload;
    }

    private double teamWinRate(UUID teamId) {
        if (teamId == null) return 0.5;
        Map<String, Object> row = jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS total,
                       COUNT(*) FILTER (WHERE winner_team_id = ?) AS wins
                FROM match_results mr
                JOIN matches m ON m.id = mr.match_id
                WHERE m.home_team_id = ? OR m.away_team_id = ?
                """, teamId, teamId, teamId);
        long total = ((Number) row.get("total")).longValue();
        long wins = ((Number) row.get("wins")).longValue();
        return total == 0 ? 0.5 : (double) wins / total;
    }

    private double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private String sha256(String s) {
        try {
            byte[] b = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}
