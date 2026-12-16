package com.leaguenex.common.websocket;

import com.leaguenex.common.websocket.WebSocketEvents.LeagueAnnouncementPublishedEvent;
import com.leaguenex.common.websocket.WebSocketEvents.MatchLiveUpdateEvent;
import com.leaguenex.common.websocket.WebSocketEvents.StandingsUpdatedEvent;
import com.leaguenex.common.websocket.WebSocketEvents.TransferStatusChangedEvent;
import com.leaguenex.common.websocket.WebSocketEvents.UserNotificationEvent;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class WebSocketEventBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketEventBroadcaster(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMatchLiveUpdate(MatchLiveUpdateEvent event) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("matchId", event.matchId());
        message.put("updateType", event.updateType());
        message.put("payload", event.payload());
        message.put("timestamp", Instant.now());
        messagingTemplate.convertAndSend("/topic/matches/" + event.matchId(), message);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onStandingsUpdated(StandingsUpdatedEvent event) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("competitionId", event.competitionId());
        message.put("calculationVersion", event.calculationVersion());
        message.put("rowCount", event.rowCount());
        message.put("updatedAt", event.updatedAt());
        messagingTemplate.convertAndSend("/topic/competitions/" + event.competitionId() + "/standings", message);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLeagueAnnouncementPublished(LeagueAnnouncementPublishedEvent event) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("leagueId", event.leagueId());
        message.put("announcementId", event.announcementId());
        message.put("title", event.title());
        message.put("priority", event.priority());
        message.put("publishedAt", event.publishedAt());
        messagingTemplate.convertAndSend("/topic/leagues/" + event.leagueId() + "/announcements", message);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserNotification(UserNotificationEvent event) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("notificationId", event.notificationId());
        message.put("notificationType", event.notificationType());
        message.put("title", event.title());
        message.put("createdAt", event.createdAt());
        messagingTemplate.convertAndSendToUser(event.userId().toString(), "/queue/notifications", message);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTransferStatusChanged(TransferStatusChangedEvent event) {
        if (event.recipientUserIds() == null || event.recipientUserIds().isEmpty()) {
            return;
        }
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("transferId", event.transferId());
        message.put("athleteId", event.athleteId());
        message.put("fromTeamId", event.fromTeamId());
        message.put("toTeamId", event.toTeamId());
        message.put("status", event.status());
        message.put("occurredAt", event.occurredAt());
        for (UUID recipientId : event.recipientUserIds()) {
            messagingTemplate.convertAndSendToUser(recipientId.toString(), "/queue/transfers", message);
        }
    }
}
