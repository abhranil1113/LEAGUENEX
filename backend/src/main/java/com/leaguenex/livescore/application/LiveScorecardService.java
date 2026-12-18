package com.leaguenex.livescore.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LiveScorecardService {

    private static final Set<String> VALID_STATUSES = Set.of(
            "SCHEDULED", "UPCOMING", "LIVE", "PAUSED", "COMPLETED", "ABANDONED", "CANCELLED");

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    public LiveScorecardService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            SimpMessagingTemplate messagingTemplate,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> startSession(Authentication auth, UUID matchId, String sportCode, String periodLabel) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String sport = (sportCode != null && !sportCode.isBlank()) ? sportCode.toUpperCase() : "FOOTBALL";
        String period = (periodLabel != null && !periodLabel.isBlank()) ? periodLabel : defaultPeriodForSport(sport);

        Map<String, Object> card = jdbcTemplate.queryForMap(
                """
                INSERT INTO live_scorecards (match_id, sport_code, status, period_label, updated_by)
                VALUES (?, ?, 'LIVE', ?, ?)
                ON CONFLICT (match_id) DO UPDATE
                SET status = 'LIVE', period_label = COALESCE(EXCLUDED.period_label, live_scorecards.period_label),
                    updated_by = EXCLUDED.updated_by, version = live_scorecards.version + 1, updated_at = now()
                RETURNING *
                """,
                matchId, sport, period, userId);
        broadcast(matchId, card);
        return card;
    }

    @Transactional
    public Map<String, Object> updateScore(Authentication auth, UUID matchId, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> existing = getOrThrow(matchId);
        String sport = String.valueOf(existing.get("sport_code"));
        int version = ((Number) existing.get("version")).intValue();

        int homeScore = body.get("homeScore") != null
                ? ((Number) body.get("homeScore")).intValue()
                : ((Number) existing.get("home_score")).intValue();
        int awayScore = body.get("awayScore") != null
                ? ((Number) body.get("awayScore")).intValue()
                : ((Number) existing.get("away_score")).intValue();
        if (homeScore < 0 || awayScore < 0) {
            throw new BusinessRuleException("Scores cannot be negative");
        }

        String status = body.get("status") != null ? String.valueOf(body.get("status")).toUpperCase() : String.valueOf(existing.get("status"));
        if (!VALID_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid scorecard status: " + status);
        }
        String periodLabel = body.get("periodLabel") != null ? String.valueOf(body.get("periodLabel")) : String.valueOf(existing.get("period_label"));
        String eventType = body.get("eventType") != null ? String.valueOf(body.get("eventType")).toUpperCase() : "SCORE_UPDATE";
        int pointsDelta = body.get("pointsDelta") != null ? ((Number) body.get("pointsDelta")).intValue() : 0;

        validateSportScoringRule(sport, eventType, pointsDelta);

        List<Map<String, Object>> updated = jdbcTemplate.queryForList(
                """
                UPDATE live_scorecards
                SET home_score = ?, away_score = ?, status = ?, period_label = ?,
                    details_json = COALESCE(?::jsonb, details_json),
                    updated_by = ?, version = version + 1, updated_at = now()
                WHERE match_id = ? AND version = ?
                RETURNING *
                """,
                homeScore, awayScore, status, periodLabel,
                body.get("details") != null ? toJson(body.get("details")) : null,
                userId, matchId, version);
        if (updated.isEmpty()) throw new ConflictException("Scorecard was updated concurrently");

        jdbcTemplate.update(
                "INSERT INTO live_score_events (scorecard_id, match_id, event_type, team_id, athlete_id, period_label, minute_mark, points_delta, payload_json, recorded_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)",
                existing.get("id"), matchId, eventType,
                body.get("teamId") != null ? UUID.fromString(String.valueOf(body.get("teamId"))) : null,
                body.get("athleteId") != null ? UUID.fromString(String.valueOf(body.get("athleteId"))) : null,
                periodLabel,
                body.get("minuteMark") != null ? ((Number) body.get("minuteMark")).intValue() : null,
                pointsDelta,
                toJson(body.getOrDefault("payload", Map.of())),
                userId);

        jdbcTemplate.update(
                "UPDATE match_results SET home_score = ?, away_score = ?, updated_at = now() WHERE match_id = ?",
                homeScore, awayScore, matchId);

        broadcast(matchId, updated.get(0));
        return updated.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPublicScorecards(String status) {
        if (status != null && !status.isBlank()) {
            return jdbcTemplate.queryForList(
                    """
                    SELECT ls.*, m.competition_id, ht.name AS home_team_name, at.name AS away_team_name
                    FROM live_scorecards ls
                    JOIN matches m ON m.id = ls.match_id
                    LEFT JOIN teams ht ON ht.id = m.home_team_id
                    LEFT JOIN teams at ON at.id = m.away_team_id
                    WHERE ls.status = ?
                    ORDER BY ls.updated_at DESC LIMIT 50
                    """,
                    status.toUpperCase());
        }
        return jdbcTemplate.queryForList(
                """
                SELECT ls.*, m.competition_id, ht.name AS home_team_name, at.name AS away_team_name
                FROM live_scorecards ls
                JOIN matches m ON m.id = ls.match_id
                LEFT JOIN teams ht ON ht.id = m.home_team_id
                LEFT JOIN teams at ON at.id = m.away_team_id
                ORDER BY ls.updated_at DESC LIMIT 50
                """);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPublicScorecard(UUID matchId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT ls.*, m.competition_id, ht.name AS home_team_name, at.name AS away_team_name
                FROM live_scorecards ls
                JOIN matches m ON m.id = ls.match_id
                LEFT JOIN teams ht ON ht.id = m.home_team_id
                LEFT JOIN teams at ON at.id = m.away_team_id
                WHERE ls.match_id = ?
                """,
                matchId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Live scorecard not found for match");
        List<Map<String, Object>> timeline = jdbcTemplate.queryForList(
                "SELECT id, event_type, team_id, athlete_id, period_label, minute_mark, points_delta, created_at FROM live_score_events WHERE match_id = ? ORDER BY created_at DESC LIMIT 100",
                matchId);
        return Map.of("scorecard", rows.get(0), "timeline", timeline);
    }

    private void validateSportScoringRule(String sport, String eventType, int pointsDelta) {
        if (pointsDelta < 0) throw new BusinessRuleException("pointsDelta cannot be negative");
        if ("BASKETBALL".equals(sport) && "SCORE_UPDATE".equals(eventType) && pointsDelta > 3) {
            throw new BusinessRuleException("Basketball single scoring event cannot exceed 3 points");
        }
        if ("CRICKET".equals(sport) && "RUNS".equals(eventType) && pointsDelta > 6) {
            throw new BusinessRuleException("Cricket single ball cannot exceed 6 runs");
        }
    }

    private String defaultPeriodForSport(String sport) {
        return switch (sport) {
            case "CRICKET" -> "1st Innings";
            case "BASKETBALL" -> "Q1";
            case "TENNIS" -> "Set 1";
            default -> "1st Half";
        };
    }

    private Map<String, Object> getOrThrow(UUID matchId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM live_scorecards WHERE match_id = ?", matchId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Live scorecard session not started for match");
        return rows.get(0);
    }

    private void broadcast(UUID matchId, Map<String, Object> payload) {
        try {
            messagingTemplate.convertAndSend("/topic/matches/" + matchId, payload);
        } catch (Exception ignored) {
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
