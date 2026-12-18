package com.leaguenex.fanportal.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.fanportal.application.FanPortalService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Fans Portal", description = "Fan authentication, dashboard, following, privacy-preserving polls, and public sports directory")
public class FanPortalController {

    private final FanPortalService service;

    public FanPortalController(FanPortalService service) {
        this.service = service;
    }

    // ── Fan Auth & Profile ──────────────────────────────────────────────────

    @PostMapping("/fan-portal/auth/register")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerFan(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.registerFan(body)));
    }

    @PostMapping("/fan-portal/auth/verify-email")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyEmail(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.verifyEmail(body.get("token"))));
    }

    @GetMapping("/fan-portal/me")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMyProfile(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(service.getMyProfile(auth)));
    }

    @PutMapping("/fan-portal/me")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMyProfile(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.updateMyProfile(auth, body)));
    }

    @PostMapping("/fan-portal/me/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            Authentication auth, @RequestBody Map<String, String> body) {
        service.changePassword(auth, body.get("newPassword"));
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @DeleteMapping("/fan-portal/me")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(Authentication auth) {
        service.deactivateAccount(auth);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    // ── Fan Dashboard, Following & Polls ────────────────────────────────────

    @GetMapping("/fan-portal/dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboard(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(service.getDashboard(auth)));
    }

    @PostMapping("/fan-portal/follows")
    public ResponseEntity<ApiResponse<Map<String, Object>>> follow(
            Authentication auth, @RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.follow(auth, body.get("targetType"), UUID.fromString(body.get("targetId")))));
    }

    @DeleteMapping("/fan-portal/follows/{targetType}/{targetId}")
    public ResponseEntity<ApiResponse<Void>> unfollow(
            Authentication auth, @PathVariable String targetType, @PathVariable UUID targetId) {
        service.unfollow(auth, targetType, targetId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/fan-portal/public/polls")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPolls() {
        return ResponseEntity.ok(ApiResponse.ok(service.listOpenPolls()));
    }

    @GetMapping("/fan-portal/public/polls/{pollId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPollDetail(
            Authentication auth, @PathVariable UUID pollId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPollDetail(auth, pollId)));
    }

    @PostMapping("/fan-portal/polls/{pollId}/vote")
    public ResponseEntity<ApiResponse<Map<String, Object>>> castVotes(
            Authentication auth, @PathVariable UUID pollId, @RequestBody List<Map<String, String>> answers) {
        return ResponseEntity.ok(ApiResponse.ok(service.castVotes(auth, pollId, answers)));
    }

    @GetMapping("/fan-portal/public/polls/{pollId}/results")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPollResults(@PathVariable UUID pollId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getAggregatedResults(pollId)));
    }

    // ── Public Match Centre & Sports Directory ──────────────────────────────

    @GetMapping("/fan-portal/public/matches")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicMatches(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicMatches(status)));
    }

    @GetMapping("/fan-portal/public/matches/{matchId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPublicMatch(@PathVariable UUID matchId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPublicMatchDetail(matchId)));
    }

    @GetMapping("/fan-portal/public/competitions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicCompetitions() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicCompetitions()));
    }

    @GetMapping("/fan-portal/public/clubs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicClubs() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicClubs()));
    }

    @GetMapping("/fan-portal/public/teams")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicTeams() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicTeams()));
    }

    @GetMapping("/fan-portal/public/athletes")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicAthletes() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicAthletes()));
    }

    @GetMapping("/fan-portal/public/announcements")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPublicAnnouncements() {
        return ResponseEntity.ok(ApiResponse.ok(service.listPublicAnnouncements()));
    }

    // ── League Admin Poll Management ────────────────────────────────────────

    @PostMapping("/admin/fan-polls")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminCreatePoll(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.adminCreatePoll(auth, body)));
    }

    @PatchMapping("/admin/fan-polls/{pollId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminUpdatePoll(
            @PathVariable UUID pollId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.adminUpdatePollStatus(pollId, body)));
    }

    @GetMapping("/admin/fan-polls/{pollId}/voters")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> adminGetVoters(@PathVariable UUID pollId) {
        return ResponseEntity.ok(ApiResponse.ok(service.adminGetPollVoters(pollId)));
    }

    @GetMapping("/api/v1/admin/fans")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminListFans(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.adminListFans(search, status, sortBy, sortDir, page, size)));
    }

    @GetMapping("/api/v1/admin/fans/stats")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN','CLUB_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminGetFanStats() {
        return ResponseEntity.ok(ApiResponse.ok(service.adminGetFanStats()));
    }

    @GetMapping("/api/v1/admin/fans/{fanUserId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminGetFanDetail(@PathVariable UUID fanUserId) {
        return ResponseEntity.ok(ApiResponse.ok(service.adminGetFanDetail(fanUserId)));
    }

    @PatchMapping("/api/v1/admin/fans/{fanUserId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminUpdateFanStatus(
            @PathVariable UUID fanUserId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(
                service.adminUpdateFanStatus(fanUserId, body.get("status"), body.get("reason"))));
    }

    @GetMapping("/api/v1/admin/fans/audit-logs")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> adminListFanAuditLogs(
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(ApiResponse.ok(service.adminListFanAuditLogs(limit)));
    }

    @GetMapping("/api/v1/admin/fans/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> adminExportFansReport() {
        return ResponseEntity.ok(ApiResponse.ok(service.adminExportFansReport()));
    }
}
