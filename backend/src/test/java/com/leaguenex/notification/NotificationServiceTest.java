package com.leaguenex.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.notification.application.NotificationService;
import com.leaguenex.notification.domain.Notification;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastRequest;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastResponse;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class NotificationServiceTest {

    @Test
    void resendFailedDeliveriesThrowsWhenLatestAttemptSucceeded() {
        NotificationRepository repo = mock(NotificationRepository.class);
        ScopedAccessService access = mock(ScopedAccessService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        NotificationService service = new NotificationService(repo, access, jdbc);

        UUID id = UUID.randomUUID();
        when(repo.existsById(id)).thenReturn(true);
        when(jdbc.queryForList(anyString(), eq(id))).thenReturn(List.of());

        assertThrows(BusinessRuleException.class,
                () -> service.resendFailedDeliveries(mock(Authentication.class), id));
    }

    @Test
    void broadcastDeduplicatesChannelsAndEnforcesOrgAccess() {
        NotificationRepository repo = mock(NotificationRepository.class);
        ScopedAccessService access = mock(ScopedAccessService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        NotificationService service = new NotificationService(repo, access, jdbc);

        Authentication auth = mock(Authentication.class);
        UUID orgId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(access.currentUserId(auth)).thenReturn(actorId);
        when(repo.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(UUID.randomUUID());
            return n;
        });

        BroadcastRequest req = new BroadcastRequest(
                List.of(recipientId),
                null,
                orgId,
                "SYSTEM",
                "Title",
                "Message",
                List.of("EMAIL", "email", "IN_APP")
        );

        BroadcastResponse res = service.broadcast(auth, req);
        assertEquals(1, res.recipientCount());
        assertEquals(2, res.deliveriesQueued());
        verify(access, times(1)).requireOrganizationAccess(auth, orgId);
    }
}
