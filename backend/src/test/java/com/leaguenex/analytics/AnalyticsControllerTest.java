package com.leaguenex.analytics;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leaguenex.analytics.api.AnalyticsController;
import com.leaguenex.analytics.application.AnalyticsService;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AnalyticsController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalyticsService analyticsService;

    @Test
    void dashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void dashboardForbiddenWithoutAnalyticsRead() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ANALYTICS_READ"})
    void dashboardAndSummariesSucceed() throws Exception {
        when(analyticsService.getDashboard(any(), any(), any()))
                .thenReturn(Map.of("active_leagues", 2));
        when(analyticsService.getTopAthletes(any(), any(), eq(10)))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/analytics/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active_leagues").value(2));

        mockMvc.perform(get("/api/v1/analytics/athletes/top"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @WithMockUser(authorities = {"ANALYTICS_READ"})
    void leagueOverviewReturns403OnCrossOrgAccess() throws Exception {
        UUID leagueId = UUID.randomUUID();
        when(analyticsService.getLeagueOverview(any(), eq(leagueId), any(), any()))
                .thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/analytics/leagues/{leagueId}/overview", leagueId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void refreshSnapshotsSucceeds() throws Exception {
        when(analyticsService.refreshSnapshots(any())).thenReturn(Map.of("refreshed", true));

        mockMvc.perform(post("/api/v1/analytics/snapshots/refresh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshed").value(true));
    }
}
