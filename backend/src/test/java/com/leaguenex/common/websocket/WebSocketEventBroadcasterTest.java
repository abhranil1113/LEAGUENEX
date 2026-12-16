package com.leaguenex.common.websocket;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.leaguenex.common.websocket.WebSocketEvents.LeagueAnnouncementPublishedEvent;
import com.leaguenex.common.websocket.WebSocketEvents.MatchLiveUpdateEvent;
import com.leaguenex.common.websocket.WebSocketEvents.StandingsUpdatedEvent;
import com.leaguenex.common.websocket.WebSocketEvents.TransferStatusChangedEvent;
import com.leaguenex.common.websocket.WebSocketEvents.UserNotificationEvent;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class WebSocketEventBroadcasterTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private WebSocketEventBroadcaster broadcaster;

    @BeforeEach
    void setUp() {
        broadcaster = new WebSocketEventBroadcaster(messagingTemplate);
    }

    @Test
    void broadcastsToAllSpecifiedTopicsAndUserQueues() {
        UUID matchId = UUID.randomUUID();
        UUID compId = UUID.randomUUID();
        UUID leagueId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID transferUserId = UUID.randomUUID();

        broadcaster.onMatchLiveUpdate(new MatchLiveUpdateEvent(matchId, "MATCH_EVENT_RECORDED", Map.of("seq", 1)));
        broadcaster.onStandingsUpdated(new StandingsUpdatedEvent(compId, 2L, 8, Instant.now()));
        broadcaster.onLeagueAnnouncementPublished(
                new LeagueAnnouncementPublishedEvent(leagueId, UUID.randomUUID(), "Schedule", "HIGH", Instant.now()));
        broadcaster.onUserNotification(
                new UserNotificationEvent(userId, UUID.randomUUID(), "MATCH_UPDATE", "Kickoff", Instant.now()));
        broadcaster.onTransferStatusChanged(new TransferStatusChangedEvent(
                List.of(transferUserId), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "APPROVED", Instant.now()));

        verify(messagingTemplate).convertAndSend(eq("/topic/matches/" + matchId), anyMap());
        verify(messagingTemplate).convertAndSend(eq("/topic/competitions/" + compId + "/standings"), anyMap());
        verify(messagingTemplate).convertAndSend(eq("/topic/leagues/" + leagueId + "/announcements"), anyMap());
        verify(messagingTemplate).convertAndSendToUser(eq(userId.toString()), eq("/queue/notifications"), anyMap());
        verify(messagingTemplate).convertAndSendToUser(eq(transferUserId.toString()), eq("/queue/transfers"), anyMap());
    }
}
