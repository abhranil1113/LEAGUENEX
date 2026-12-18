package com.leaguenex.livescore.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.livescore.application.LiveScorecardService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Universal Live Scorecard", description = "Multi-sport live match scoring (League Admin) and public live scorecards")
public class LiveScorecardController {

    private final LiveScorecardService service;

    public LiveScorecardController(LiveScorecardService service) {
        this.service = service;
    }

    @PostMapping("/live-scorecard/matches/{matchId}/start")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('COMPETITION_MANAGE') or hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> startSession(
            Authentication auth,
            @PathVariable UUID matchId,
            @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.startSession(
                auth, matchId, body != null ? body.get("sportCode") : null, body != null ? body.get("periodLabel") : null)));
    }

    @PostMapping("/live-scorecard/matches/{matchId}/score")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('COMPETITION_MANAGE') or hasAuthority('MATCH_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateScore(
            Authentication auth, @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateScore(auth, matchId, body)));
    }

    @GetMapping("/public/live-scorecard/matches")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicScorecards(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicScorecards(status)));
    }

    @GetMapping("/public/live-scorecard/matches/{matchId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPublicScorecard(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPublicScorecard(matchId)));
    }
}
