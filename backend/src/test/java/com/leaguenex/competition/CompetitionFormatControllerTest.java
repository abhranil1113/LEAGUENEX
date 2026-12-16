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
import com.leaguenex.competition.api.CompetitionFormatController;
import com.leaguenex.competition.application.CompetitionFormatService;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CompetitionFormatResponse;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CreateCompetitionFormatRequest;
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

@WebMvcTest(CompetitionFormatController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class CompetitionFormatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CompetitionFormatService formatService;

    @Test
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/competition-formats"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void createForbiddenWithoutWritePermission() throws Exception {
        CreateCompetitionFormatRequest req = new CreateCompetitionFormatRequest(
                UUID.randomUUID(), "RR", "Round Robin", null, "ROUND_ROBIN", "{}");

        mockMvc.perform(post("/api/v1/competition-formats")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void createRejectsBlankCode() throws Exception {
        CreateCompetitionFormatRequest req = new CreateCompetitionFormatRequest(
                UUID.randomUUID(), "", "Round Robin", null, "ROUND_ROBIN", "{}");

        mockMvc.perform(post("/api/v1/competition-formats")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").exists());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void createSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        UUID sportId = UUID.randomUUID();
        CompetitionFormatResponse res = new CompetitionFormatResponse(
                id, sportId, "RR", "Round Robin", null, "ROUND_ROBIN", "{}", true, Instant.now(), Instant.now());
        when(formatService.create(any(), any())).thenReturn(res);

        CreateCompetitionFormatRequest req = new CreateCompetitionFormatRequest(
                sportId, "RR", "Round Robin", null, "ROUND_ROBIN", "{}");

        mockMvc.perform(post("/api/v1/competition-formats")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("RR"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listReturnsPaginatedResponse() throws Exception {
        when(formatService.list(any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/competition-formats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(formatService.get(eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/competition-formats/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_WRITE"})
    void deactivateSucceeds() throws Exception {
        UUID id = UUID.randomUUID();
        CompetitionFormatResponse res = new CompetitionFormatResponse(
                id, UUID.randomUUID(), "RR", "Round Robin", null, "ROUND_ROBIN", "{}", false, Instant.now(), Instant.now());
        when(formatService.deactivate(any(), eq(id))).thenReturn(res);

        mockMvc.perform(patch("/api/v1/competition-formats/{id}/deactivate", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
    }
}
