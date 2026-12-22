package com.leaguenex.fanportal.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.fanportal.application.MatchIntelligenceService;
import com.leaguenex.fanportal.application.WinPredictorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/fan-portal/public/win-predictor")
@Tag(name = "Fan Win Predictor", description = "Pre-match, live, and post-match win probability predictions for the Fan Portal")
public class WinPredictorController {

    private final WinPredictorService service;
    private final MatchIntelligenceService intelligenceService;

    public WinPredictorController(WinPredictorService service, MatchIntelligenceService intelligenceService) {
        this.service = service;
        this.intelligenceService = intelligenceService;
    }

    @GetMapping("/matches")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMatches(
            @RequestParam(defaultValue = "UPCOMING") String stage) {
        return ResponseEntity.ok(ApiResponse.ok(service.listMatchesWithPredictions(stage)));
    }

    @GetMapping("/matches/{matchId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMatchPrediction(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getOrComputeMatchPrediction(matchId)));
    }

    @GetMapping("/matches/{matchId}/intelligence")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMatchIntelligence(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(intelligenceService.getMatchIntelligence(matchId)));
    }
}
