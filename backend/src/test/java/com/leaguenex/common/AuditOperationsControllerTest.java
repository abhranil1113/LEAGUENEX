package com.leaguenex.common;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.audit.AuditOperationsController;
import com.leaguenex.common.audit.AuditOperationsDtos.DeadLetterEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.OutboxEventResponse;
import com.leaguenex.common.audit.AuditOperationsDtos.ResolveDeadLetterRequest;
import com.leaguenex.common.audit.AuditOperationsService;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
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

@WebMvcTest(AuditOperationsController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class AuditOperationsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuditOperationsService auditOperationsService;

    @Test
    void auditLogsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/audit/logs"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void auditLogsForbiddenWithoutIdentityManage() throws Exception {
        mockMvc.perform(get("/api/v1/audit/logs"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void listAuditLogsAndProcessedEventsSucceed() throws Exception {
        when(auditOperationsService.listAuditLogs(any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));
        when(auditOperationsService.listProcessedEvents(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/audit/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());

        mockMvc.perform(get("/api/v1/audit/processed-events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void getMissingAuditLogReturns404() throws Exception {
        UUID logId = UUID.randomUUID();
        when(auditOperationsService.getAuditLog(any(), eq(logId)))
                .thenThrow(new ResourceNotFoundException("Audit log not found"));

        mockMvc.perform(get("/api/v1/audit/logs/" + logId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void replayOutboxAndResolveDeadLetterSucceed() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(auditOperationsService.replayOutboxEvent(any(), eq(eventId)))
                .thenReturn(new OutboxEventResponse(
                        eventId, "MATCH", UUID.randomUUID(), "MATCH_VERIFIED", 1,
                        "{}", Instant.now(), null, "PENDING", 1, Instant.now(), null));
        when(auditOperationsService.resolveDeadLetter(any(), eq(eventId), any()))
                .thenReturn(new DeadLetterEventResponse(
                        eventId, UUID.randomUUID(), "matches", 0, 1L, "k", "{}", "{}", "c",
                        "err", 1, Instant.now(), Instant.now(), Instant.now(), UUID.randomUUID(), "Fixed manually"));

        mockMvc.perform(post("/api/v1/audit/outbox/" + eventId + "/replay"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(patch("/api/v1/audit/dead-letters/" + eventId + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResolveDeadLetterRequest("Fixed manually"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resolutionNote").value("Fixed manually"));
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void resolveDeadLetterRejectsBlankNote() throws Exception {
        UUID eventId = UUID.randomUUID();
        mockMvc.perform(patch("/api/v1/audit/dead-letters/" + eventId + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResolveDeadLetterRequest("   "))))
                .andExpect(status().isBadRequest());
    }
}
