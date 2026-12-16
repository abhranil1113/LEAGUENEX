package com.leaguenex.notification.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.notification.application.NotificationService;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastRequest;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/notifications")
@PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
@Tag(name = "Admin Notifications", description = "Administrative notification broadcasting and pending delivery monitoring")
public class AdminNotificationController {

    private final NotificationService notificationService;

    public AdminNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping("/broadcast")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Broadcast notification", description = "Creates notifications, delivery records, and outbox events for targeted users, role, or organization")
    public ApiResponse<BroadcastResponse> broadcast(
            Authentication auth,
            @Valid @RequestBody BroadcastRequest req
    ) {
        return ApiResponse.ok("Broadcast queued", notificationService.broadcast(auth, req));
    }

    @GetMapping("/delivery/pending")
    @Operation(summary = "List pending/failed deliveries", description = "Paginated operational view of PENDING and FAILED notification deliveries")
    public ApiResponse<PageResponse<Map<String, Object>>> listPendingDeliveries(
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(notificationService.listPendingDeliveries(pageable));
    }
}
