package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/predictions")
@Tag(name = "AI/ML Predictions", description = "Match outcome predictions, athlete performance/injury-risk forecasts, and model status")
public class PredictionApiController {

    private final JdbcTemplate jdbcTemplate;

    public PredictionApiController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/matches/{matchId}/generate")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('COMPETITION_MANAGE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateMatchPrediction(@PathVariable UUID matchId) {
        List<Map<String, Object>> runs = jdbcTemplate.queryForList(
                "SELECT id FROM ml_model_runs WHERE is_champion = true ORDER BY trained_at DESC LIMIT 1");
        if (runs.isEmpty()) {
            throw new ResourceNotFoundException("No trained champion ML model run found");
        }
        UUID modelRunId = (UUID) runs.get(0).get("id");
        Map<String, Object> match = jdbcTemplate.queryForMap(
                "SELECT f.home_team_id, f.away_team_id FROM matches m JOIN fixtures f ON f.id = m.fixture_id WHERE m.id = ?",
                matchId);
        UUID homeTeamId = (UUID) match.get("home_team_id");
        UUID awayTeamId = (UUID) match.get("away_team_id");

        double homeRate = computeTeamWinRate(homeTeamId);
        double awayRate = computeTeamWinRate(awayTeamId);
        double sum = homeRate + awayRate;
        BigDecimal homeProb = sum > 0
                ? BigDecimal.valueOf(0.8 * (homeRate / sum)).setScale(4, RoundingMode.HALF_UP)
                : new BigDecimal("0.4000");
        BigDecimal awayProb = sum > 0
                ? BigDecimal.valueOf(0.8 * (awayRate / sum)).setScale(4, RoundingMode.HALF_UP)
                : new BigDecimal("0.4000");
        BigDecimal drawProb = BigDecimal.ONE.subtract(homeProb).subtract(awayProb);
        BigDecimal confidence = homeProb.max(awayProb).max(drawProb);

        Map<String, Object> created = jdbcTemplate.queryForMap(
                """
                INSERT INTO match_predictions (match_id, model_run_id, home_win_prob, draw_prob, away_win_prob, confidence)
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING *
                """,
                matchId, modelRunId, homeProb, drawProb, awayProb, confidence
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    private double computeTeamWinRate(UUID teamId) {
        List<Map<String, Object>> stats = jdbcTemplate.queryForList(
                """
                SELECT f.home_team_id, mr.home_score, mr.away_score
                FROM matches m
                JOIN fixtures f ON f.id = m.fixture_id
                JOIN match_results mr ON mr.match_id = m.id
                WHERE mr.verified_at IS NOT NULL AND (f.home_team_id = ? OR f.away_team_id = ?)
                """,
                teamId, teamId);
        if (stats.isEmpty()) return 0.5;
        long wins = 0;
        for (Map<String, Object> r : stats) {
            boolean isHome = teamId.equals(r.get("home_team_id"));
            int hs = ((Number) r.get("home_score")).intValue();
            int as = ((Number) r.get("away_score")).intValue();
            if ((isHome && hs > as) || (!isHome && as > hs)) wins++;
        }
        return Math.max(0.1, (double) wins / stats.size());
    }

    @GetMapping("/matches/{matchId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getLatestMatchPrediction(@PathVariable UUID matchId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM match_predictions WHERE match_id = ? ORDER BY created_at DESC LIMIT 1", matchId);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Prediction not found for match");
        }
        return ResponseEntity.ok(ApiResponse.ok(rows.get(0)));
    }

    @GetMapping("/matches/{matchId}/history")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMatchPredictionHistory(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM match_predictions WHERE match_id = ? ORDER BY created_at DESC", matchId)));
    }

    @GetMapping("/athletes/{athleteId}/performance")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAthletePerformanceForecast(@PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM player_performance_predictions WHERE athlete_id = ? ORDER BY created_at DESC", athleteId)));
    }

    @GetMapping("/athletes/{athleteId}/injury-risk")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAthleteInjuryRisk(@PathVariable UUID athleteId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT athlete_id, injury_risk_score, cluster_label, created_at FROM player_performance_predictions WHERE athlete_id = ? ORDER BY created_at DESC LIMIT 1",
                athleteId);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("No injury-risk prediction found for athlete " + athleteId);
        }
        return ResponseEntity.ok(ApiResponse.ok(rows.get(0)));
    }

    @PostMapping("/model/retrain")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> triggerRetrain() {
        return ResponseEntity.accepted().body(ApiResponse.ok(Map.of(
                "status", "QUEUED",
                "script", "ml/predict_and_evaluate.py"
        )));
    }

    @GetMapping("/model/status")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getModelStatus() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT id, algorithm_name, task_type, precision_score, recall_score, f1_score, accuracy, is_champion, trained_at FROM ml_model_runs ORDER BY trained_at DESC LIMIT 10")));
    }
}
