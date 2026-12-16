package com.leaguenex.fixture;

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
import com.leaguenex.fixture.api.FixtureController;
import com.leaguenex.fixture.application.FixtureService;
import com.leaguenex.fixture.dto.FixtureDtos.CheckConflictsRequest;
import com.leaguenex.fixture.dto.FixtureDtos.ConflictCheckResponse;
import com.leaguenex.fixture.dto.FixtureDtos.CreateFixtureRequest;
import com.leaguenex.fixture.dto.FixtureDtos.FixtureResponse;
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

@WebMvcTest(FixtureController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class FixtureControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private FixtureService fixtureService;

    @Test
    void listFixturesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/fixtures"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void createFixtureForbiddenWithoutManagePermission() throws Exception {
        Instant now = Instant.now();
        CreateFixtureRequest req = new CreateFixtureRequest(
                UUID.randomUUID(), null, null, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, (short) 1, now, now.plusSeconds(3600), "SCHEDULED");

        mockMvc.perform(post("/api/v1/fixtures")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"FIXTURE_MANAGE"})
    void createFixtureSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        FixtureResponse res = new FixtureResponse(
                id, UUID.randomUUID(), null, null, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, (short) 1, now, now.plusSeconds(3600),
                "SCHEDULED", null, UUID.randomUUID(), now, now);
        when(fixtureService.create(any(), any(), any())).thenReturn(res);

        CreateFixtureRequest req = new CreateFixtureRequest(
                res.competitionId(), null, null, res.homeTeamId(), res.awayTeamId(),
                res.venueId(), 1, (short) 1, now, now.plusSeconds(3600), "SCHEDULED");

        mockMvc.perform(post("/api/v1/fixtures")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listFixturesReturnsPaginatedResponse() throws Exception {
        when(fixtureService.list(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/fixtures"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getFixtureReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(fixtureService.get(any(), eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/fixtures/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getFixtureReturns403OnCrossOrgAccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(fixtureService.get(any(), eq(id))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/fixtures/{id}", id))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"FIXTURE_MANAGE"})
    void confirmFixtureAndCheckConflictsSucceed() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        FixtureResponse confirmed = new FixtureResponse(
                id, UUID.randomUUID(), null, null, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, (short) 1, now, now.plusSeconds(3600),
                "CONFIRMED", null, UUID.randomUUID(), now, now);
        when(fixtureService.confirm(any(), eq(id))).thenReturn(confirmed);

        mockMvc.perform(patch("/api/v1/fixtures/{id}/confirm", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        when(fixtureService.checkConflicts(any()))
                .thenReturn(new ConflictCheckResponse(false, List.of(), false));

        mockMvc.perform(post("/api/v1/fixtures/check-conflicts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CheckConflictsRequest(UUID.randomUUID(), now, now.plusSeconds(3600), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conflict").value(false));
    }
}
