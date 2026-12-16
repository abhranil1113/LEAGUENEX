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
import com.leaguenex.registration.api.RegistrationController;
import com.leaguenex.registration.application.RegistrationService;
import com.leaguenex.registration.dto.RegistrationDtos.CreateRegistrationRequest;
import com.leaguenex.registration.dto.RegistrationDtos.RegistrationResponse;
import com.leaguenex.registration.dto.RegistrationDtos.RejectRegistrationRequest;
import com.leaguenex.registration.dto.RegistrationDtos.UpdateJerseyRequest;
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

@WebMvcTest(RegistrationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class RegistrationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RegistrationService registrationService;

    @Test
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/registrations"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void approveForbiddenWithoutReviewPermission() throws Exception {
        mockMvc.perform(post("/api/v1/registrations/{id}/approve", UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_WRITE"})
    void createRegistrationRejectsInvalidJerseyNumber() throws Exception {
        CreateRegistrationRequest req = new CreateRegistrationRequest(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1500);

        mockMvc.perform(post("/api/v1/registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.jerseyNumber").exists());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_WRITE"})
    void createRegistrationSucceeds() throws Exception {
        UUID regId = UUID.randomUUID();
        RegistrationResponse res = new RegistrationResponse(
                regId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 7,
                "PENDING", UUID.randomUUID(), null, Instant.now(), null, null);
        when(registrationService.create(any(), any(), any())).thenReturn(res);

        CreateRegistrationRequest req = new CreateRegistrationRequest(
                res.competitionId(), res.teamId(), res.athleteId(), 7);

        mockMvc.perform(post("/api/v1/registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(regId.toString()))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void listRegistrationsReturnsPaginatedResponse() throws Exception {
        when(registrationService.list(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/registrations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void getRegistrationReturns404WhenMissing() throws Exception {
        UUID regId = UUID.randomUUID();
        when(registrationService.get(any(), eq(regId))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/registrations/{id}", regId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void getRegistrationReturns403OnCrossOrgAccess() throws Exception {
        UUID regId = UUID.randomUUID();
        when(registrationService.get(any(), eq(regId))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/registrations/{id}", regId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"REGISTRATION_REVIEW"})
    void approveRegistrationSucceeds() throws Exception {
        UUID regId = UUID.randomUUID();
        RegistrationResponse res = new RegistrationResponse(
                regId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 10,
                "APPROVED", UUID.randomUUID(), UUID.randomUUID(), Instant.now(), Instant.now(), null);
        when(registrationService.approve(any(), eq(regId), any())).thenReturn(res);

        mockMvc.perform(post("/api/v1/registrations/{id}/approve", regId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    @WithMockUser(authorities = {"REGISTRATION_REVIEW"})
    void rejectRegistrationSucceeds() throws Exception {
        UUID regId = UUID.randomUUID();
        RegistrationResponse res = new RegistrationResponse(
                regId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 10,
                "REJECTED", UUID.randomUUID(), UUID.randomUUID(), Instant.now(), Instant.now(), "Missing ID");
        when(registrationService.reject(any(), eq(regId), eq("Missing ID"), any())).thenReturn(res);

        mockMvc.perform(post("/api/v1/registrations/{id}/reject", regId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectRegistrationRequest("Missing ID"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_WRITE"})
    void updateJerseyNumberSucceeds() throws Exception {
        UUID regId = UUID.randomUUID();
        RegistrationResponse res = new RegistrationResponse(
                regId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 23,
                "PENDING", UUID.randomUUID(), null, Instant.now(), null, null);
        when(registrationService.updateJerseyNumber(any(), eq(regId), eq(23))).thenReturn(res);

        mockMvc.perform(patch("/api/v1/registrations/{id}/jersey-number", regId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateJerseyRequest(23))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jerseyNumber").value(23));
    }
}
