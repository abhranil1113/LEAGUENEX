package com.leaguenex.communication.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.communication.application.CoachChatService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Coach Announcements & Private Chat", description = "Coach-to-athlete announcements and private group chat with configurable retention")
public class CoachChatController {

    private final CoachChatService service;

    public CoachChatController(CoachChatService service) {
        this.service = service;
    }

    @PostMapping("/coach/announcements")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAnnouncement(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createAnnouncement(auth, body)));
    }

    @GetMapping("/coach/announcements")
    @PreAuthorize("hasAuthority('TEAM_READ') or hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAnnouncements(
            Authentication auth, @RequestParam(required = false) UUID teamId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listAnnouncements(auth, teamId)));
    }

    @PostMapping("/chat/groups")
    @PreAuthorize("hasAuthority('TEAM_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createGroup(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createGroup(auth, body)));
    }

    @GetMapping("/chat/groups")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMyGroups(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(service.listMyGroups(auth)));
    }

    @PostMapping("/chat/groups/{groupId}/members")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addMember(
            Authentication auth, @PathVariable UUID groupId, @RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.addGroupMember(auth, groupId, UUID.fromString(body.get("userId")), body.get("role"))));
    }

    @DeleteMapping("/chat/groups/{groupId}/members/{userId}")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            Authentication auth, @PathVariable UUID groupId, @PathVariable UUID userId) {
        service.removeGroupMember(auth, groupId, userId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PatchMapping("/chat/groups/{groupId}/retention")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRetention(
            Authentication auth, @PathVariable UUID groupId, @RequestBody Map<String, Object> body) {
        Integer days = body.get("retentionDays") != null ? ((Number) body.get("retentionDays")).intValue() : null;
        return ResponseEntity.ok(ApiResponse.ok(service.updateRetentionPolicy(auth, groupId, days)));
    }

    @PostMapping("/chat/groups/{groupId}/messages")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendMessage(
            Authentication auth, @PathVariable UUID groupId, @RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                service.sendMessage(auth, groupId, body.get("content"))));
    }

    @GetMapping("/chat/groups/{groupId}/messages")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listMessages(
            Authentication auth,
            @PathVariable UUID groupId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        return ResponseEntity.ok(ApiResponse.ok(service.listMessages(auth, groupId, page, size)));
    }

    @DeleteMapping("/chat/messages/{messageId}")
    public ResponseEntity<ApiResponse<Void>> deleteMessage(Authentication auth, @PathVariable UUID messageId) {
        service.deleteMessage(auth, messageId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
