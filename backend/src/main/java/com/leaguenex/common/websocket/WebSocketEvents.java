package com.leaguenex.common.websocket;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class WebSocketEvents {

    private WebSocketEvents() {}

    public record MatchLiveUpdateEvent(
            UUID matchId,
            String updateType,
            Map<String, Object> payload
    ) {}

    public record StandingsUpdatedEvent(
            UUID competitionId,
            long calculationVersion,
            int rowCount,
            Instant updatedAt
    ) {}

    public record LeagueAnnouncementPublishedEvent(
            UUID leagueId,
            UUID announcementId,
            String title,
            String priority,
            Instant publishedAt
    ) {}

    public record UserNotificationEvent(
            UUID userId,
            UUID notificationId,
            String notificationType,
            String title,
            Instant createdAt
    ) {}

    public record TransferStatusChangedEvent(
            List<UUID> recipientUserIds,
            UUID transferId,
            UUID athleteId,
            UUID fromTeamId,
            UUID toTeamId,
            String status,
            Instant occurredAt
    ) {}
}
