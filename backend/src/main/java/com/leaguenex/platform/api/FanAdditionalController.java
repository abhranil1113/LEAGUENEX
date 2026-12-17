package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fan")
@Tag(name = "Fan Engagement Extended", description = "Post details, moderation, comments, likes listing, polls, and abuse reporting")
public class FanAdditionalController {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public FanAdditionalController(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @GetMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFanPost(@PathVariable UUID postId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM fan_posts WHERE id = ? AND moderation_status <> 'REMOVED'", postId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Post not found");
        Long likes = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_likes WHERE target_type = 'POST' AND target_id = ?", Long.class, postId);
        Long comments = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fan_comments WHERE post_id = ? AND moderation_status <> 'REMOVED'", Long.class, postId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "post", rows.get(0),
                "likesCount", likes != null ? likes : 0L,
                "commentsCount", comments != null ? comments : 0L)));
    }

    @PatchMapping("/posts/{postId}/moderate")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> moderatePost(
            Authentication auth, @PathVariable UUID postId, @RequestBody Map<String, String> body) {
        String status = String.valueOf(body.getOrDefault("status", "FLAGGED")).toUpperCase();
        if (!java.util.Set.of("APPROVED", "FLAGGED", "REMOVED").contains(status)) {
            throw new com.leaguenex.common.exception.BusinessRuleException("Invalid moderation status");
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE fan_posts SET moderation_status = ?, updated_at = now() WHERE id = ? RETURNING *", status, postId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, 'FAN_POST_MODERATE', 'FAN_POST', ?)",
                scopedAccessService.currentUserId(auth), postId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @DeleteMapping("/comments/{commentId}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deleteComment(Authentication auth, @PathVariable UUID commentId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        int deleted = jdbcTemplate.update("DELETE FROM fan_comments WHERE id = ? AND author_user_id = ?", commentId, userId);
        if (deleted == 0) throw new ResourceNotFoundException("Comment not found or not owned by user");
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PatchMapping("/comments/{commentId}/moderate")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> moderateComment(
            @PathVariable UUID commentId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "UPDATE fan_comments SET moderation_status = ? WHERE id = ? RETURNING *",
                String.valueOf(body.getOrDefault("status", "FLAGGED")).toUpperCase(), commentId)));
    }

    @DeleteMapping("/posts/{postId}/likes")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> unlikePost(Authentication auth, @PathVariable UUID postId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update("DELETE FROM fan_likes WHERE user_id = ? AND target_type = 'POST' AND target_id = ?", userId, postId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("liked", false)));
    }

    @GetMapping("/posts/{postId}/likes")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPostLikes(@PathVariable UUID postId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT user_id, created_at FROM fan_likes WHERE target_type = 'POST' AND target_id = ?", postId)));
    }

    @GetMapping("/polls")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPolls() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM fan_polls ORDER BY created_at DESC LIMIT 50")));
    }

    @GetMapping("/polls/{pollId}/results")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getPollResults(@PathVariable UUID pollId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT selected_option, COUNT(*) AS votes FROM fan_poll_votes WHERE poll_id = ? GROUP BY selected_option", pollId)));
    }

    @PatchMapping("/polls/{pollId}/close")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> closePoll(@PathVariable UUID pollId) {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "UPDATE fan_polls SET expires_at = now() WHERE id = ? RETURNING *", pollId)));
    }

    @PostMapping("/reports")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitReport(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "INSERT INTO fan_reports (reporter_user_id, target_type, target_id, reason) VALUES (?, ?, ?, ?) RETURNING *",
                userId, String.valueOf(body.get("targetType")).toUpperCase(),
                UUID.fromString(String.valueOf(body.get("targetId"))),
                String.valueOf(body.get("reason")));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(row));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPendingReports() {
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForList(
                "SELECT * FROM fan_reports WHERE status = 'PENDING' ORDER BY created_at ASC")));
    }

    @PatchMapping("/reports/{reportId}/resolve")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolveReport(
            Authentication auth, @PathVariable UUID reportId, @RequestBody Map<String, String> body) {
        UUID adminId = scopedAccessService.currentUserId(auth);
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "UPDATE fan_reports SET status = ?, resolved_by = ?, resolution_note = ? WHERE id = ? RETURNING *",
                String.valueOf(body.getOrDefault("status", "RESOLVED")).toUpperCase(),
                adminId, body.get("resolutionNote"), reportId)));
    }
}
