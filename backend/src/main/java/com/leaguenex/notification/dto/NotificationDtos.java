package com.leaguenex.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {}

    public record NotificationResponse(
            UUID id,
            UUID userId,
            String notificationType,
            String title,
            String message,
            String payload,
            Instant readAt,
            Instant createdAt
    ) {}

    public record UnreadCountResponse(long unreadCount) {}

    public record BroadcastRequest(
            List<UUID> userIds,
            String roleCode,
            UUID organizationId,
            @NotBlank @Size(max = 60) String notificationType,
            @NotBlank @Size(max = 180) String title,
            @NotBlank String message,
            List<String> channels
    ) {}

    public record BroadcastResponse(
            int recipientsCount,
            int deliveriesQueued
    ) {}
}
