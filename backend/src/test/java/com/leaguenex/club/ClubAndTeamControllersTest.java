package com.leaguenex.club;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.club.api.ClubController;
import com.leaguenex.club.api.TeamController;
import com.leaguenex.club.application.ClubService;
import com.leaguenex.club.application.TeamService;
import com.leaguenex.club.dto.ClubDtos.ClubResponse;
import com.leaguenex.club.dto.ClubDtos.CreateClubRequest;
import com.leaguenex.club.dto.ClubDtos.CreateTeamRequest;
import com.leaguenex.club.dto.ClubDtos.TeamResponse;
import com.leaguenex.club.dto.ClubDtos.TeamStatisticsResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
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

@WebMvcTest({ClubController.class, TeamController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class ClubAndTeamControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ClubService clubService;

    @MockitoBean
    private TeamService teamService;

    @Test
    void listClubsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/clubs"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void createClubForbiddenWithoutWritePermission() throws Exception {
        CreateClubRequest req = new CreateClubRequest(
                UUID.randomUUID(), "Club A", "club-a", "CA", (short) 2020, "IN");

        mockMvc.perform(post("/api/v1/clubs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createClubRejectsInvalidCountryCode() throws Exception {
        CreateClubRequest req = new CreateClubRequest(
                UUID.randomUUID(), "Club A", "club-a", "CA", (short) 2020, "IND");

        mockMvc.perform(post("/api/v1/clubs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.countryCode").exists());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createClubSucceeds() throws Exception {
        UUID clubId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        ClubResponse res = new ClubResponse(
                clubId, orgId, "Mumbai FC", "mumbai-fc", "MFC", (short) 2014, "IN", "ACTIVE",
                Instant.now(), Instant.now());
        when(clubService.create(any(), any())).thenReturn(res);

        CreateClubRequest req = new CreateClubRequest(orgId, "Mumbai FC", "mumbai-fc", "MFC", (short) 2014, "IN");

        mockMvc.perform(post("/api/v1/clubs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(clubId.toString()))
                .andExpect(jsonPath("$.data.slug").value("mumbai-fc"));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void listClubsReturnsPaginatedResponse() throws Exception {
        when(clubService.list(any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/clubs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getClubReturns404WhenMissing() throws Exception {
        UUID clubId = UUID.randomUUID();
        when(clubService.get(any(), eq(clubId))).thenThrow(new ResourceNotFoundException("Club not found"));

        mockMvc.perform(get("/api/v1/clubs/{clubId}", clubId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getClubReturns403OnCrossOrgAccess() throws Exception {
        UUID clubId = UUID.randomUUID();
        when(clubService.get(any(), eq(clubId))).thenThrow(new UnauthorizedOperationException("Access denied"));

        mockMvc.perform(get("/api/v1/clubs/{clubId}", clubId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"CLUB_WRITE"})
    void createTeamSucceeds() throws Exception {
        UUID clubId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID sportId = UUID.randomUUID();
        TeamResponse res = new TeamResponse(
                teamId, clubId, sportId, "First XI", "SENIOR", "MEN", "ACTIVE", Instant.now(), Instant.now());
        when(teamService.create(any(), eq(clubId), any())).thenReturn(res);

        CreateTeamRequest req = new CreateTeamRequest(sportId, "First XI", "SENIOR", "MEN");

        mockMvc.perform(post("/api/v1/clubs/{clubId}/teams", clubId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("First XI"));
    }

    @Test
    @WithMockUser(authorities = {"CLUB_READ"})
    void getTeamRosterSucceeds() throws Exception {
        UUID teamId = UUID.randomUUID();
        when(teamService.getRoster(any(), eq(teamId))).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/teams/{teamId}/roster", teamId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @WithMockUser(authorities = {"ANALYTICS_READ"})
    void getTeamStatisticsSucceeds() throws Exception {
        UUID teamId = UUID.randomUUID();
        when(teamService.getStatistics(any(), eq(teamId)))
                .thenReturn(new TeamStatisticsResponse(teamId, 3, 22, 18, 2));

        mockMvc.perform(get("/api/v1/teams/{teamId}/statistics", teamId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeRosterCount").value(22));
    }
}
