package com.leaguenex.discipline;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.discipline.api.DisciplinaryController;
import com.leaguenex.discipline.api.RefereeReportController;
import com.leaguenex.discipline.application.DisciplinaryService;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseResponse;
import com.leaguenex.discipline.dto.DisciplinaryDtos.RefereeReportRequest;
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

@WebMvcTest({DisciplinaryController.class, RefereeReportController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class DisciplinaryAndRefereeControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private DisciplinaryService disciplinaryService;

    @Test
    void listCasesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/discipline/cases"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void createCaseForbiddenWithoutDisciplineManage() throws Exception {
        CaseRequest req = new CaseRequest(
                null, null, "ATHLETE", UUID.randomUUID(), null, null, "Red Card", "Foul", null);

        mockMvc.perform(post("/api/v1/discipline/cases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"DISCIPLINE_MANAGE"})
    void createCaseSucceeds() throws Exception {
        UUID caseId = UUID.randomUUID();
        UUID athleteId = UUID.randomUUID();
        CaseResponse res = new CaseResponse(
                caseId, null, null, "ATHLETE", athleteId, null, null,
                "Red Card", "Violent conduct", null, "OPEN", UUID.randomUUID(), null,
                Instant.now(), Instant.now());
        when(disciplinaryService.createCase(any(), any(), any())).thenReturn(res);

        mockMvc.perform(post("/api/v1/discipline/cases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CaseRequest(
                                null, null, "ATHLETE", athleteId, null, null, "Red Card", "Violent conduct", null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("OPEN"));
    }

    @Test
    @WithMockUser(authorities = {"ATHLETE_READ"})
    void listCasesReturnsPaginatedResponse() throws Exception {
        when(disciplinaryService.listCases(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/discipline/cases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"DISCIPLINE_MANAGE"})
    void getCaseReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(disciplinaryService.getCase(any(), eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/discipline/cases/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"MATCH_OPERATE"})
    void submitRefereeReportSucceeds() throws Exception {
        UUID matchId = UUID.randomUUID();
        when(disciplinaryService.createRefereeReport(any(), eq(matchId), any(), any()))
                .thenReturn(Map.of("id", UUID.randomUUID(), "match_id", matchId, "report_type", "POST_MATCH"));

        mockMvc.perform(post("/api/v1/matches/{matchId}/referee-reports", matchId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RefereeReportRequest("POST_MATCH", "Clean match", "[]"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.report_type").value("POST_MATCH"));
    }
}
