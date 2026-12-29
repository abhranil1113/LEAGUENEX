package com.leaguenex.fanportal.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.fanportal.application.FanEngagementExtensionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/fan-portal")
@Tag(name = "Fan Achievements & Private Leagues", description = "Achievements, badges, and private fantasy leagues")
public class FanEngagementExtensionController {

    private final FanEngagementExtensionService service;

    public FanEngagementExtensionController(FanEngagementExtensionService service) {
        this.service = service;
    }

    @GetMapping("/achievements")
    public ApiResponse<List<Map<String, Object>>> listMyAchievements(Authentication auth) {
        return ApiResponse.ok(service.listMyAchievements(auth));
    }

    @PostMapping("/private-leagues")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPrivateLeague(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createPrivateLeague(auth, body)));
    }

    @GetMapping("/private-leagues")
    public ApiResponse<List<Map<String, Object>>> listMyPrivateLeagues(Authentication auth) {
        return ApiResponse.ok(service.listMyPrivateLeagues(auth));
    }

    @PostMapping("/private-leagues/{leagueId}/join")
    public ApiResponse<Map<String, Object>> joinPrivateLeague(
            Authentication auth, @PathVariable UUID leagueId, @RequestBody(required = false) Map<String, String> body) {
        return ApiResponse.ok(service.joinPrivateLeague(auth, leagueId, body != null ? body.get("inviteCode") : null));
    }

    @DeleteMapping("/private-leagues/{leagueId}/leave")
    public ApiResponse<Void> leavePrivateLeague(Authentication auth, @PathVariable UUID leagueId) {
        service.leavePrivateLeague(auth, leagueId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/private-leagues/{leagueId}/revoke-invite")
    public ApiResponse<Void> revokeInvite(Authentication auth, @PathVariable UUID leagueId) {
        service.revokeInvite(auth, leagueId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/private-leagues/{leagueId}/members")
    public ApiResponse<List<Map<String, Object>>> listMembers(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.listMembers(auth, leagueId));
    }

    @DeleteMapping("/private-leagues/{leagueId}/members/{targetUserId}")
    public ApiResponse<Void> removeMember(
            Authentication auth, @PathVariable UUID leagueId, @PathVariable UUID targetUserId) {
        service.removeMember(auth, leagueId, targetUserId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/private-leagues/{leagueId}/leaderboard")
    public ApiResponse<List<Map<String, Object>>> getPrivateLeaderboard(Authentication auth, @PathVariable UUID leagueId) {
        return ApiResponse.ok(service.getPrivateLeaderboard(auth, leagueId));
    }

    @PostMapping("/referrals/claim")
    public ResponseEntity<ApiResponse<Map<String, Object>>> claimReferral(
            Authentication auth, @RequestBody Map<String, String> body) {
        UUID referrerId = UUID.fromString(String.valueOf(body.get("referrerUserId")));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.claimReferral(auth, referrerId, body.get("referralCode"))));
    }

    @GetMapping("/activity-timeline")
    public ApiResponse<List<Map<String, Object>>> getActivityTimeline(Authentication auth) {
        return ApiResponse.ok(service.getMyActivityTimeline(auth));
    }
}
