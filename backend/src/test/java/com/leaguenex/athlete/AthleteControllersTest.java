package com.leaguenex.athlete;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.athlete.api.AthleteController;
import com.leaguenex.athlete.api.AthleteSelfServiceController;
import com.leaguenex.athlete.application.AthleteService;
import com.leaguenex.athlete.dto.AthleteDtos.AthleteResponse;
import com.leaguenex.athlete.dto.AthleteDtos.CreateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UserLinkRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UserLinkResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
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

@WebMvcTest({AthleteController.class, AthleteSelfServiceController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class AthleteControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AthleteService athleteService;

    @Test
    void listAthletesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/athletes"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void createAthleteForbiddenWithoutWritePermission() throws Exception {
        CreateAthleteRequest req = new CreateAthleteRequest(
                "Alex", "Morgan", null, LocalDate.of(1995, 5, 1), "FEMALE", "US", "a@example.com", null, null);

        mockMvc.perform(post("/api/v1/athletes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_WRITE"})
    void createAthleteRejectsInvalidNationality() throws Exception {
        CreateAthleteRequest req = new CreateAthleteRequest(
                "Alex", "Morgan", null, LocalDate.of(1995, 5, 1), "FEMALE", "USA", "a@example.com", null, null);

        mockMvc.perform(post("/api/v1/athletes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.nationality").exists());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_WRITE"})
    void createAthleteSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        AthleteResponse res = new AthleteResponse(
                id, "Alex", "Morgan", "Alex Morgan", LocalDate.of(1995, 5, 1),
                "FEMALE", "US", "a@example.com", null, null, "ACTIVE", Instant.now(), Instant.now());
        when(athleteService.create(any())).thenReturn(res);

        CreateAthleteRequest req = new CreateAthleteRequest(
                "Alex", "Morgan", null, LocalDate.of(1995, 5, 1), "FEMALE", "US", "a@example.com", null, null);

        mockMvc.perform(post("/api/v1/athletes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(id.toString()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void listAthletesReturnsPaginatedResponse() throws Exception {
        when(athleteService.list(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/athletes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void getAthleteReturns403OnCrossOrgAccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(athleteService.get(any(), eq(id))).thenThrow(new UnauthorizedOperationException("Access denied"));

        mockMvc.perform(get("/api/v1/athletes/{athleteId}", id))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void getAthleteReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(athleteService.get(any(), eq(id))).thenThrow(new ResourceNotFoundException("Athlete not found"));

        mockMvc.perform(get("/api/v1/athletes/{athleteId}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void linkUserSucceeds() throws Exception {
        UUID athleteId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(athleteService.linkUser(any(), eq(athleteId), eq(userId)))
                .thenReturn(new UserLinkResponse(athleteId, userId, Instant.now(), UUID.randomUUID()));

        mockMvc.perform(post("/api/v1/athletes/{athleteId}/user-link", athleteId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLinkRequest(userId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(userId.toString()));
    }

    @Test
    @WithMockUser
    void getSelfAthleteSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        AthleteResponse res = new AthleteResponse(
                id, "Sam", "Kerr", "Sam Kerr", LocalDate.of(1993, 9, 10),
                "FEMALE", "AU", "sam@example.com", null, null, "ACTIVE", Instant.now(), Instant.now());
        when(athleteService.getSelf(any())).thenReturn(res);

        mockMvc.perform(get("/api/v1/me/athlete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Sam"));
    }
}
