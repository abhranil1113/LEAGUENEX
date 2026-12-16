package com.leaguenex.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.notification.api.AdminNotificationController;
import com.leaguenex.notification.api.NotificationController;
import com.leaguenex.notification.application.NotificationService;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastRequest;
import com.leaguenex.notification.dto.NotificationDtos.BroadcastResponse;
import com.leaguenex.notification.dto.NotificationDtos.NotificationResponse;
import com.leaguenex.notification.dto.NotificationDtos.UnreadCountResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({NotificationController.class, AdminNotificationController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class NotificationControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    void listNotificationsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void listAndUnreadCountSucceed() throws Exception {
        when(notificationService.listMyNotifications(any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));
        when(notificationService.countUnread(any())).thenReturn(new UnreadCountResponse(3));

        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));

        mockMvc.perform(get("/api/v1/notifications/count-unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(3));
    }

    @Test
    @WithMockUser
    void markReadAndNotFoundWork() throws Exception {
        UUID id = UUID.randomUUID();
        when(notificationService.markRead(any(), eq(id)))
                .thenReturn(new NotificationResponse(id, UUID.randomUUID(), "INFO", "Hi", "Body", "{}", Instant.now(), Instant.now()));

        mockMvc.perform(patch("/api/v1/notifications/{id}/read", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.readAt").exists());

        UUID missing = UUID.randomUUID();
        when(notificationService.getMyNotification(any(), eq(missing))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/notifications/{id}", missing))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void broadcastForbiddenWithoutIdentityManage() throws Exception {
        BroadcastRequest req = new BroadcastRequest(
                List.of(UUID.randomUUID()), null, null, "ALERT", "Title", "Body", List.of("IN_APP"));

        mockMvc.perform(post("/api/v1/admin/notifications/broadcast")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void broadcastSucceeds() throws Exception {
        when(notificationService.broadcast(any(), any())).thenReturn(new BroadcastResponse(2, 2));

        BroadcastRequest req = new BroadcastRequest(
                List.of(UUID.randomUUID(), UUID.randomUUID()), null, null, "ALERT", "Title", "Body", List.of("IN_APP"));

        mockMvc.perform(post("/api/v1/admin/notifications/broadcast")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recipientsCount").value(2));
    }
}
