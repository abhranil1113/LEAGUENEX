package com.leaguenex.league;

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
import com.leaguenex.league.api.LeagueAnnouncementController;
import com.leaguenex.league.api.LeagueController;
import com.leaguenex.league.api.SeasonController;
import com.leaguenex.league.api.TransferWindowController;
import com.leaguenex.league.application.LeagueAnnouncementService;
import com.leaguenex.league.application.LeagueService;
import com.leaguenex.league.application.SeasonService;
import com.leaguenex.league.application.TransferWindowService;
import com.leaguenex.league.dto.LeagueDtos.AnnouncementResponse;
import com.leaguenex.league.dto.LeagueDtos.CreateLeagueRequest;
import com.leaguenex.league.dto.LeagueDtos.CreateSeasonRequest;
import com.leaguenex.league.dto.LeagueDtos.LeagueResponse;
import com.leaguenex.league.dto.LeagueDtos.SeasonResponse;
import com.leaguenex.league.dto.LeagueDtos.TransferWindowResponse;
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

@WebMvcTest({
        LeagueController.class,
        SeasonController.class,
        LeagueAnnouncementController.class,
        TransferWindowController.class
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class LeagueControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LeagueService leagueService;

    @MockitoBean
    private SeasonService seasonService;

    @MockitoBean
    private LeagueAnnouncementService announcementService;

    @MockitoBean
    private TransferWindowService transferWindowService;

    @Test
    void listLeaguesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/leagues"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void createLeagueForbiddenWithoutWritePermission() throws Exception {
        CreateLeagueRequest req = new CreateLeagueRequest(
                UUID.randomUUID(), UUID.randomUUID(), "League A", "league-a", null, "IN");

        mockMvc.perform(post("/api/v1/leagues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void createLeagueReturnsBadRequestOnInvalidCountryCode() throws Exception {
        CreateLeagueRequest req = new CreateLeagueRequest(
                UUID.randomUUID(), UUID.randomUUID(), "League A", "league-a", null, "IND");

        mockMvc.perform(post("/api/v1/leagues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.countryCode").exists());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void createLeagueSucceeds() throws Exception {
        UUID leagueId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID sportId = UUID.randomUUID();
        LeagueResponse res = new LeagueResponse(
                leagueId, orgId, sportId, "ISL", "isl", "Football league", "IN", "DRAFT",
                UUID.randomUUID(), Instant.now(), Instant.now());
        when(leagueService.create(any(), any())).thenReturn(res);

        CreateLeagueRequest req = new CreateLeagueRequest(orgId, sportId, "ISL", "isl", "Football league", "IN");

        mockMvc.perform(post("/api/v1/leagues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(leagueId.toString()))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listLeaguesReturnsPaginatedResponse() throws Exception {
        PageResponse<LeagueResponse> page = new PageResponse<>(List.of(), 0, 20, 0, 0, true);
        when(leagueService.list(any(), any(), any(), any(), any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/leagues?page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getLeagueReturns403OnCrossOrgAccess() throws Exception {
        UUID leagueId = UUID.randomUUID();
        when(leagueService.get(any(), eq(leagueId))).thenThrow(new UnauthorizedOperationException("Access denied"));

        mockMvc.perform(get("/api/v1/leagues/{leagueId}", leagueId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getLeagueReturns404WhenMissing() throws Exception {
        UUID leagueId = UUID.randomUUID();
        when(leagueService.get(any(), eq(leagueId))).thenThrow(new ResourceNotFoundException("League not found"));

        mockMvc.perform(get("/api/v1/leagues/{leagueId}", leagueId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void createSeasonSucceeds() throws Exception {
        UUID leagueId = UUID.randomUUID();
        UUID seasonId = UUID.randomUUID();
        SeasonResponse res = new SeasonResponse(
                seasonId, leagueId, "2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 5, 1),
                "PLANNED", Instant.now(), Instant.now());
        when(seasonService.create(any(), eq(leagueId), any())).thenReturn(res);

        CreateSeasonRequest req = new CreateSeasonRequest("2026-27", LocalDate.of(2026, 8, 1), LocalDate.of(2027, 5, 1));

        mockMvc.perform(post("/api/v1/leagues/{leagueId}/seasons", leagueId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("2026-27"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void publishAnnouncementSucceeds() throws Exception {
        UUID leagueId = UUID.randomUUID();
        UUID announcementId = UUID.randomUUID();
        AnnouncementResponse res = new AnnouncementResponse(
                announcementId, leagueId, null, "Schedule Out", "Matches start Friday", "HIGH",
                Instant.now(), null, UUID.randomUUID(), Instant.now(), Instant.now());
        when(announcementService.publish(any(), eq(leagueId), eq(announcementId))).thenReturn(res);

        mockMvc.perform(patch("/api/v1/leagues/{leagueId}/announcements/{id}/publish", leagueId, announcementId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.priority").value("HIGH"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void activateTransferWindowSucceeds() throws Exception {
        UUID leagueId = UUID.randomUUID();
        UUID windowId = UUID.randomUUID();
        TransferWindowResponse res = new TransferWindowResponse(
                windowId, leagueId, null, "Winter Window", "PERMANENT",
                Instant.now(), Instant.now().plusSeconds(86400), true, Instant.now());
        when(transferWindowService.setActive(any(), eq(leagueId), eq(windowId), eq(true))).thenReturn(res);

        mockMvc.perform(patch("/api/v1/leagues/{leagueId}/transfer-windows/{id}/activate", leagueId, windowId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));
    }
}
