package com.leaguenex.standings;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.standings.api.RankingsController;
import com.leaguenex.standings.api.StandingsController;
import com.leaguenex.standings.application.StandingsService;
import com.leaguenex.standings.dto.StandingsDtos.RecalculateResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({StandingsController.class, RankingsController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class StandingsAndRankingsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StandingsService standingsService;

    @Test
    void getCompetitionStandingsIsPublic() throws Exception {
        UUID compId = UUID.randomUUID();
        when(standingsService.getByCompetition(compId)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/standings/{competitionId}", compId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void recalculateForbiddenWithoutResultVerifyPermission() throws Exception {
        mockMvc.perform(post("/api/v1/standings/{competitionId}/recalculate", UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"RESULT_VERIFY"})
    void recalculateSucceeds() throws Exception {
        UUID compId = UUID.randomUUID();
        when(standingsService.recalculate(any(), eq(compId), any()))
                .thenReturn(new RecalculateResponse(compId, 4L, 8, List.of()));

        mockMvc.perform(post("/api/v1/standings/{competitionId}/recalculate", compId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.calculationVersion").value(4));
    }

    @Test
    @WithMockUser(authorities = {"RESULT_VERIFY"})
    void historyReturns403OnCrossOrgAccess() throws Exception {
        UUID compId = UUID.randomUUID();
        when(standingsService.getHistory(any(), eq(compId), any()))
                .thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/standings/{competitionId}/history", compId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listAthleteAndTeamRankingsSucceed() throws Exception {
        when(standingsService.listAthleteRankings(any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));
        when(standingsService.listTeamRankings(any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/rankings/athletes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));

        mockMvc.perform(get("/api/v1/rankings/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }
}
