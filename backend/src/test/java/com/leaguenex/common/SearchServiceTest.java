package com.leaguenex.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.search.SearchDtos.SearchResponse;
import com.leaguenex.common.search.SearchDtos.SearchResultItem;
import com.leaguenex.common.search.SearchService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private ScopedAccessService scopedAccessService;

    private SearchService searchService;
    private UUID userId;
    private Authentication fullAuth;
    private Authentication leagueOnlyAuth;

    @BeforeEach
    void setUp() {
        searchService = new SearchService(jdbcTemplate, scopedAccessService);
        userId = UUID.randomUUID();
        fullAuth = new UsernamePasswordAuthenticationToken(
                userId.toString(),
                null,
                List.of(
                        new SimpleGrantedAuthority("ATHLETE_READ"),
                        new SimpleGrantedAuthority("CLUB_READ"),
                        new SimpleGrantedAuthority("LEAGUE_READ")
                )
        );
        leagueOnlyAuth = new UsernamePasswordAuthenticationToken(
                userId.toString(),
                null,
                List.of(new SimpleGrantedAuthority("LEAGUE_READ"))
        );
    }

    @Test
    void searchRejectsShortQuery() {
        assertThatThrownBy(() -> searchService.search(fullAuth, "a", "leagues", null, 0, 20, "name"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void searchRejectsUnsupportedTypeAndSort() {
        assertThatThrownBy(() -> searchService.search(fullAuth, "mumbai", "venues", null, 0, 20, "name"))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> searchService.search(fullAuth, "mumbai", "leagues", null, 0, 20, "drop table"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void searchRejectsTypeWithoutRequiredPermission() {
        assertThatThrownBy(() -> searchService.search(leagueOnlyAuth, "mumbai", "athletes", null, 0, 20, "name"))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEnforcesOrganizationIsolationAndPagination() {
        UUID orgId = UUID.randomUUID();
        UUID leagueId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(leagueOnlyAuth)).thenReturn(userId);
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(false);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(1L);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of(
                new SearchResultItem(leagueId, "LEAGUE", "Premier League", "premier-league", "ACTIVE", orgId, Instant.now())
        ));

        SearchResponse res = searchService.search(leagueOnlyAuth, "Premier", null, orgId, 0, 10, "name");

        verify(scopedAccessService).requireOrganizationAccess(leagueOnlyAuth, orgId);
        assertThat(res.types()).containsExactly("leagues");
        assertThat(res.results().content()).hasSize(1);
        assertThat(res.results().totalElements()).isEqualTo(1L);
    }
}
