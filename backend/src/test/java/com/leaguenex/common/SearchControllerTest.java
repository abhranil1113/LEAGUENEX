package com.leaguenex.common;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.search.SearchController;
import com.leaguenex.common.search.SearchDtos.SearchResponse;
import com.leaguenex.common.search.SearchDtos.SearchResultItem;
import com.leaguenex.common.search.SearchService;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SearchController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class SearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchService searchService;

    @Test
    void searchRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/search").param("q", "mumbai"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void searchReturnsMatchingResults() throws Exception {
        UUID id = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        when(searchService.search(any(), eq("mumbai"), eq("leagues"), any(), anyInt(), anyInt(), eq("name")))
                .thenReturn(new SearchResponse(
                        "mumbai",
                        List.of("leagues"),
                        new PageResponse<>(
                                List.of(new SearchResultItem(id, "LEAGUE", "Mumbai League", "mumbai-league", "ACTIVE", orgId, Instant.now())),
                                0, 20, 1, 1, true
                        )
                ));

        mockMvc.perform(get("/api/v1/search").param("q", "mumbai").param("types", "leagues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.query").value("mumbai"))
                .andExpect(jsonPath("$.data.results.content[0].type").value("LEAGUE"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void searchInvalidQueryReturns422() throws Exception {
        when(searchService.search(any(), eq("x"), any(), any(), anyInt(), anyInt(), any()))
                .thenThrow(new BusinessRuleException("Search query must be between 2 and 100 characters"));

        mockMvc.perform(get("/api/v1/search").param("q", "x"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void searchUnauthorizedTypeReturns403() throws Exception {
        when(searchService.search(any(), eq("virat"), eq("athletes"), any(), anyInt(), anyInt(), any()))
                .thenThrow(new UnauthorizedOperationException("Missing permission ATHLETE_READ"));

        mockMvc.perform(get("/api/v1/search").param("q", "virat").param("types", "athletes"))
                .andExpect(status().isForbidden());
    }
}
