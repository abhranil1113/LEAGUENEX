package com.leaguenex.transfer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.transfer.api.TransferController;
import com.leaguenex.transfer.application.TransferService;
import com.leaguenex.transfer.dto.TransferDtos.CreateTransferRequest;
import com.leaguenex.transfer.dto.TransferDtos.RejectTransferRequest;
import com.leaguenex.transfer.dto.TransferDtos.TransferResponse;
import java.math.BigDecimal;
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

@WebMvcTest(TransferController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class TransferControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private TransferService transferService;

    @Test
    void listTransfersRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/transfers"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void approveForbiddenWithoutTransferReviewPermission() throws Exception {
        mockMvc.perform(post("/api/v1/transfers/{id}/approve", UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createTransferRejectsInvalidCurrency() throws Exception {
        CreateTransferRequest req = new CreateTransferRequest(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "PERMANENT", null, null, null, new BigDecimal("100.00"), "US", null);

        mockMvc.perform(post("/api/v1/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currency").exists());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createTransferSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        TransferResponse res = new TransferResponse(
                id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, "PERMANENT", "REQUESTED", UUID.randomUUID(), null,
                Instant.now(), null, null, null, null, null, null, null);
        when(transferService.create(any(), any(), any())).thenReturn(res);

        CreateTransferRequest req = new CreateTransferRequest(
                res.athleteId(), res.fromTeamId(), res.toTeamId(),
                "PERMANENT", null, null, null, null, null, null);

        mockMvc.perform(post("/api/v1/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("REQUESTED"));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void listTransfersReturnsPaginatedResponse() throws Exception {
        when(transferService.list(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/transfers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getTransferReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(transferService.get(any(), eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/transfers/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getTransferReturns403OnCrossOrgAccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(transferService.get(any(), eq(id))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/transfers/{id}", id))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"TRANSFER_REVIEW"})
    void approveAndRejectSucceed() throws Exception {
        UUID id = UUID.randomUUID();
        TransferResponse approved = new TransferResponse(
                id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, "PERMANENT", "APPROVED", UUID.randomUUID(), UUID.randomUUID(),
                Instant.now(), Instant.now(), null, null, null, null, null, null);
        when(transferService.approve(any(), eq(id), any())).thenReturn(approved);

        mockMvc.perform(post("/api/v1/transfers/{id}/approve", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        TransferResponse rejected = new TransferResponse(
                id, approved.athleteId(), approved.fromTeamId(), approved.toTeamId(), approved.sportId(),
                null, "PERMANENT", "REJECTED", approved.requestedBy(), UUID.randomUUID(),
                Instant.now(), Instant.now(), null, null, null, null, null, "Fee mismatch");
        when(transferService.reject(any(), eq(id), eq("Fee mismatch"), any())).thenReturn(rejected);

        mockMvc.perform(post("/api/v1/transfers/{id}/reject", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectTransferRequest("Fee mismatch"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
    }
}
