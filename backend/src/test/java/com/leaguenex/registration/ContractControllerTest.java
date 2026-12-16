package com.leaguenex.registration;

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
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.registration.api.ContractController;
import com.leaguenex.registration.application.ContractService;
import com.leaguenex.registration.dto.ContractDtos.ContractResponse;
import com.leaguenex.registration.dto.ContractDtos.CreateContractRequest;
import com.leaguenex.registration.dto.ContractDtos.TerminateContractRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

@WebMvcTest(ContractController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class ContractControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ContractService contractService;

    @Test
    void listContractsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/contracts"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void createContractForbiddenWithoutWritePermission() throws Exception {
        CreateContractRequest req = new CreateContractRequest(
                UUID.randomUUID(), UUID.randomUUID(), "CTR-1", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31), new BigDecimal("1000.00"), "USD");

        mockMvc.perform(post("/api/v1/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createContractRejectsInvalidCurrency() throws Exception {
        CreateContractRequest req = new CreateContractRequest(
                UUID.randomUUID(), UUID.randomUUID(), "CTR-1", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31), new BigDecimal("1000.00"), "USDD");

        mockMvc.perform(post("/api/v1/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currency").exists());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createContractSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        ContractResponse res = new ContractResponse(
                id, UUID.randomUUID(), UUID.randomUUID(), "CTR-2026-01",
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), "DRAFT",
                new BigDecimal("5000.00"), "USD", null, UUID.randomUUID(), Instant.now(), Instant.now());
        when(contractService.create(any(), any(), any())).thenReturn(res);

        CreateContractRequest req = new CreateContractRequest(
                res.athleteId(), res.teamId(), "CTR-2026-01",
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("5000.00"), "USD");

        mockMvc.perform(post("/api/v1/contracts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.contractStatus").value("DRAFT"));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void listContractsReturnsPaginatedResponse() throws Exception {
        when(contractService.list(any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/contracts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getContractReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(contractService.get(any(), eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/contracts/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getContractReturns403OnCrossOrgAccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(contractService.get(any(), eq(id))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/contracts/{id}", id))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void activateAndTerminateContractSucceed() throws Exception {
        UUID id = UUID.randomUUID();
        ContractResponse activated = new ContractResponse(
                id, UUID.randomUUID(), UUID.randomUUID(), "CTR-1",
                LocalDate.of(2026, 1, 1), null, "ACTIVE", null, null, null,
                UUID.randomUUID(), Instant.now(), Instant.now());
        when(contractService.activate(any(), eq(id))).thenReturn(activated);

        mockMvc.perform(patch("/api/v1/contracts/{id}/activate", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contractStatus").value("ACTIVE"));

        ContractResponse terminated = new ContractResponse(
                id, activated.athleteId(), activated.teamId(), "CTR-1",
                LocalDate.of(2026, 1, 1), LocalDate.now(), "TERMINATED", null, null, null,
                UUID.randomUUID(), Instant.now(), Instant.now());
        when(contractService.terminate(any(), eq(id), eq("Ended"))).thenReturn(terminated);

        mockMvc.perform(patch("/api/v1/contracts/{id}/terminate", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TerminateContractRequest("Ended"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contractStatus").value("TERMINATED"));
    }
}
