package com.leaguenex.notification.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.notification.application.NotificationService;
import com.leaguenex.notification.dto.NotificationDtos.NotificationResponse;
import com.leaguenex.notification.dto.NotificationDtos.UnreadCountResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "User-scoped notifications, read tracking, and delivery management")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "List my notifications", description = "Paginated list of the current user's notifications with unread and type filters")
    public ApiResponse<PageResponse<NotificationResponse>> list(
            Authentication auth,
            @RequestParam(required = false) Boolean unread,
            @RequestParam(required = false) String type,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(notificationService.listMyNotifications(auth, unread, type, pageable));
    }

    @GetMapping("/count-unread")
    @Operation(summary = "Count unread notifications", description = "Returns unread notification badge count for the current user")
    public ApiResponse<UnreadCountResponse> countUnread(Authentication auth) {
        return ApiResponse.ok(notificationService.countUnread(auth));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all notifications read", description = "Marks all unread notifications as read for the current user")
    public ApiResponse<Map<String, Integer>> markAllRead(Authentication auth) {
        int updated = notificationService.markAllRead(auth);
        return ApiResponse.ok(Map.of("updated", updated));
    }

    @GetMapping("/{notificationId}")
    @Operation(summary = "Get notification", description = "Retrieves a notification owned by the current user")
    public ApiResponse<NotificationResponse> get(Authentication auth, @PathVariable UUID notificationId) {
        return ApiResponse.ok(notificationService.getMyNotification(auth, notificationId));
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "Mark notification read", description = "Marks a single notification owned by the current user as read")
    public ApiResponse<NotificationResponse> markRead(Authentication auth, @PathVariable UUID notificationId) {
        return ApiResponse.ok(notificationService.markRead(auth, notificationId));
    }

    @DeleteMapping("/{notificationId}")
    @Operation(summary = "Delete notification", description = "Deletes a notification owned by the current user")
    public ApiResponse<Void> delete(Authentication auth, @PathVariable UUID notificationId) {
        notificationService.deleteMyNotification(auth, notificationId);
        return ApiResponse.okMessage("Notification deleted");
    }

    @GetMapping("/{notificationId}/delivery")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Get notification delivery attempts", description = "Lists channel delivery attempts from notification_delivery")
    public ApiResponse<List<Map<String, Object>>> getDelivery(@PathVariable UUID notificationId) {
        return ApiResponse.ok(notificationService.getDeliveryHistory(notificationId));
    }

    @PostMapping("/{notificationId}/resend")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Resend failed notification channels", description = "Creates new PENDING delivery attempts for failed channels and queues an outbox event")
    public ApiResponse<List<Map<String, Object>>> resend(Authentication auth, @PathVariable UUID notificationId) {
        return ApiResponse.ok(notificationService.resendFailedDeliveries(auth, notificationId));
    }
}
