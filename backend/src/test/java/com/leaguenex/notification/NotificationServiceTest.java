package com.leaguenex.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.notification.application.NotificationService;
import com.leaguenex.notification.domain.Notification;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastRequest;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastResponse;
import com.leaguenex.notification.dto.NotificationDtos.NotificationResponse;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private NotificationService notificationService;
    private Authentication auth;
    private UUID userId;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(notificationRepository, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void getMyNotificationRejectsOtherUsersNotification() {
        UUID notifId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(notificationRepository.findByIdAndUserId(notifId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.getMyNotification(auth, notifId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markReadSetsReadAt() {
        UUID notifId = UUID.randomUUID();
        Notification n = new Notification();
        n.setId(notifId);
        n.setUserId(userId);
        n.setNotificationType("INFO");
        n.setTitle("Match Reminder");
        n.setMessage("Kickoff in 1 hour");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(notificationRepository.findByIdAndUserId(notifId, userId)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse res = notificationService.markRead(auth, notifId);

        assertThat(res.readAt()).isNotNull();
    }

    @Test
    void broadcastRejectsEmptyRecipients() {
        assertThatThrownBy(() -> notificationService.broadcast(auth, new BroadcastRequest(
                List.of(), null, null, "ANNOUNCEMENT", "Title", "Body", List.of("IN_APP"))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void broadcastCreatesNotificationsAndDeliveries() {
        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(UUID.randomUUID());
            return n;
        });

        BroadcastResponse res = notificationService.broadcast(auth, new BroadcastRequest(
                List.of(r1, r2), null, null, "LEAGUE_ALERT", "Notice", "Updated schedule", List.of("IN_APP", "EMAIL")));

        assertThat(res.recipientsCount()).isEqualTo(2);
        assertThat(res.deliveriesQueued()).isEqualTo(4);
    }
}
