package com.leaguenex.match;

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
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.match.api.MatchController;
import com.leaguenex.match.application.MatchService;
import com.leaguenex.match.dto.MatchDtos.CreateMatchEventRequest;
import com.leaguenex.match.dto.MatchDtos.CreateMatchRequest;
import com.leaguenex.match.dto.MatchDtos.MatchResponse;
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

@WebMvcTest(MatchController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class MatchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MatchService matchService;

    @Test
    void listMatchesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matches"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void createMatchForbiddenWithoutOperatePermission() throws Exception {
        mockMvc.perform(post("/api/v1/matches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateMatchRequest(UUID.randomUUID()))))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"MATCH_OPERATE"})
    void createMatchAndRecordEventSucceed() throws Exception {
        UUID matchId = UUID.randomUUID();
        MatchResponse res = new MatchResponse(
                matchId, UUID.randomUUID(), UUID.randomUUID(), "NOT_STARTED",
                null, null, null, null, "{}", Instant.now(), Instant.now());
        when(matchService.create(any(), eq(res.fixtureId()), any())).thenReturn(res);

        mockMvc.perform(post("/api/v1/matches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateMatchRequest(res.fixtureId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("NOT_STARTED"));

        when(matchService.recordEvent(any(), eq(matchId), any(), any()))
                .thenReturn(Map.of("id", UUID.randomUUID(), "sequence_number", 1, "event_type", "GOAL"));

        mockMvc.perform(post("/api/v1/matches/{id}/events", matchId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateMatchEventRequest("GOAL", "1H", 120, UUID.randomUUID(), UUID.randomUUID(), null, "{}"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sequence_number").value(1));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listMatchesReturnsPaginatedResponse() throws Exception {
        when(matchService.list(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getMatchReturns404WhenMissing() throws Exception {
        UUID matchId = UUID.randomUUID();
        when(matchService.getDetail(any(), eq(matchId))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/matches/{id}", matchId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"RESULT_VERIFY"})
    void verifyResultSucceeds() throws Exception {
        UUID matchId = UUID.randomUUID();
        when(matchService.verifyResult(any(), eq(matchId), any()))
                .thenReturn(Map.of("match_id", matchId, "result_type", "HOME_WIN"));

        mockMvc.perform(patch("/api/v1/matches/{id}/result/verify", matchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result_type").value("HOME_WIN"));
    }
}
