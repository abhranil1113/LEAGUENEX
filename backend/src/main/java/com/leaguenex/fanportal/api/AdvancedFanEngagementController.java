package com.leaguenex.fanportal.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.fanportal.application.AdvancedFanEngagementService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/fan-engagement")
@Tag(name = "Advanced Fan Engagement", description = "Loyalty points, prediction contests, and fan communities")
public class AdvancedFanEngagementController {

    private final AdvancedFanEngagementService service;

    public AdvancedFanEngagementController(AdvancedFanEngagementService service) {
        this.service = service;
    }

    @GetMapping("/loyalty/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> myLoyalty() {
        return ResponseEntity.ok(ApiResponse.ok(service.getMyLoyalty()));
    }

    @PostMapping("/loyalty/redeem")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> redeem(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.redeemPoints(
                Long.parseLong(String.valueOf(body.get("points"))),
                body.get("reason") != null ? String.valueOf(body.get("reason")) : null
        )));
    }

    @PostMapping("/predictions/contests")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createContest(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createPredictionContest(
                UUID.fromString(String.valueOf(body.get("matchId"))),
                body.get("leagueId") != null ? UUID.fromString(String.valueOf(body.get("leagueId"))) : null,
                String.valueOf(body.get("title")),
                Instant.parse(String.valueOf(body.get("deadlineAt"))),
                Integer.parseInt(String.valueOf(body.getOrDefault("pointsReward", 50)))
        )));
    }

    @GetMapping("/predictions/contests")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listContests() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPredictionContests()));
    }

    @PostMapping("/predictions/contests/{contestId}/entries")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitPrediction(
            @PathVariable UUID contestId,
            @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.submitPrediction(
                contestId,
                String.valueOf(body.get("predictedWinner")),
                body.get("predictedHomeScore") != null ? Integer.valueOf(String.valueOf(body.get("predictedHomeScore"))) : null,
                body.get("predictedAwayScore") != null ? Integer.valueOf(String.valueOf(body.get("predictedAwayScore"))) : null
        )));
    }

    @GetMapping("/predictions/leaderboard")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> leaderboard() {
        return ResponseEntity.ok(ApiResponse.ok(service.getPredictionLeaderboard()));
    }

    @PostMapping("/communities")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createCommunity(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createCommunity(
                body.get("leagueId") != null ? UUID.fromString(String.valueOf(body.get("leagueId"))) : null,
                body.get("clubId") != null ? UUID.fromString(String.valueOf(body.get("clubId"))) : null,
                String.valueOf(body.get("name")),
                body.get("description") != null ? String.valueOf(body.get("description")) : null,
                Boolean.parseBoolean(String.valueOf(body.getOrDefault("isPrivate", false)))
        )));
    }

    @GetMapping("/communities")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCommunities() {
        return ResponseEntity.ok(ApiResponse.ok(service.listCommunities()));
    }

    @PostMapping("/communities/{communityId}/posts")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPost(
            @PathVariable UUID communityId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.createCommunityPost(
                communityId, body.get("title"), body.get("body"))));
    }

    @GetMapping("/communities/{communityId}/posts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPosts(@PathVariable UUID communityId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listCommunityPosts(communityId)));
    }

    @PatchMapping("/communities/posts/{postId}/moderate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> moderatePost(
            @PathVariable UUID postId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.moderatePost(postId, body.get("status"))));
    }

    @PostMapping("/communities/posts/{postId}/report")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reportPost(
            @PathVariable UUID postId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.reportPost(
                postId, body.get("reason"), body.get("description"))));
    }

    @GetMapping("/moderation/reports")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<com.leaguenex.common.api.PageResponse<Map<String, Object>>>> listModerationReports(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.listModerationReports(status, page, size)));
    }

    @PatchMapping("/moderation/reports/{reportId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> moderateReport(
            @PathVariable UUID reportId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.moderateReport(
                reportId, body.get("status"), body.get("moderationNote"))));
    }
}
