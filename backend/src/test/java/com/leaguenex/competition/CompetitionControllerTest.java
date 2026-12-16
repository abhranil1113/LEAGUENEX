package com.leaguenex.competition;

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
import com.leaguenex.competition.api.CompetitionController;
import com.leaguenex.competition.application.CompetitionService;
import com.leaguenex.competition.dto.CompetitionDtos.CompetitionResponse;
import com.leaguenex.competition.dto.CompetitionDtos.CreateCompetitionRequest;
import com.leaguenex.competition.dto.CompetitionDtos.EnrollTeamRequest;
import com.leaguenex.competition.dto.CompetitionDtos.StageRequest;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CompetitionController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class CompetitionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CompetitionService competitionService;

    @Test
    void listCompetitionsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/competitions"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void createCompetitionForbiddenWithoutManagePermission() throws Exception {
        CreateCompetitionRequest req = new CreateCompetitionRequest(
                UUID.randomUUID(), UUID.randomUUID(), "Cup", "CUP", "KNOCKOUT", null, null, null, null, null);

        mockMvc.perform(post("/api/v1/competitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"COMPETITION_MANAGE"})
    void createCompetitionRejectsBlankName() throws Exception {
        CreateCompetitionRequest req = new CreateCompetitionRequest(
                UUID.randomUUID(), UUID.randomUUID(), "", "CUP", "KNOCKOUT", null, null, null, null, null);

        mockMvc.perform(post("/api/v1/competitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @WithMockUser(authorities = {"COMPETITION_MANAGE"})
    void createCompetitionSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        CompetitionResponse res = new CompetitionResponse(
                id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Super Cup",
                "CUP", "KNOCKOUT", null, null, "DRAFT", null, null, "{}", UUID.randomUUID(),
                Instant.now(), Instant.now());
        when(competitionService.create(any(), any(), any())).thenReturn(res);

        CreateCompetitionRequest req = new CreateCompetitionRequest(
                res.leagueId(), res.seasonId(), "Super Cup", "CUP", "KNOCKOUT", null, null, null, null, "{}");

        mockMvc.perform(post("/api/v1/competitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Super Cup"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listCompetitionsReturnsPaginatedResponse() throws Exception {
        when(competitionService.list(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/competitions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getCompetitionReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(competitionService.get(any(), eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/competitions/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getCompetitionReturns403OnCrossOrgAccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(competitionService.get(any(), eq(id))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/competitions/{id}", id))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"COMPETITION_MANAGE"})
    void createStageAndEnrollTeamSucceed() throws Exception {
        UUID compId = UUID.randomUUID();
        UUID stageId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();

        when(competitionService.createStage(any(), eq(compId), any()))
                .thenReturn(Map.of("id", stageId, "name", "Group Stage", "sequence_number", 1));
        mockMvc.perform(post("/api/v1/competitions/{id}/stages", compId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StageRequest("Group Stage", "GROUP", 1, "{}"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Group Stage"));

        when(competitionService.enrollTeam(any(), eq(compId), any(), any()))
                .thenReturn(Map.of("competition_id", compId, "team_id", teamId, "registration_status", "PENDING"));
        mockMvc.perform(post("/api/v1/competitions/{id}/teams", compId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EnrollTeamRequest(teamId, null, 1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.registration_status").value("PENDING"));

        when(competitionService.approveTeam(any(), eq(compId), eq(teamId)))
                .thenReturn(Map.of("competition_id", compId, "team_id", teamId, "registration_status", "APPROVED"));
        mockMvc.perform(patch("/api/v1/competitions/{id}/teams/{teamId}/approve", compId, teamId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registration_status").value("APPROVED"));
    }
}
