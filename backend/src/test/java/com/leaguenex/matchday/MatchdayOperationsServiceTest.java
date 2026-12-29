package com.leaguenex.matchday;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.matchday.application.MatchdayOperationsService;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class MatchdayOperationsServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private MatchdayOperationsService service;
    private Authentication auth;
    private UUID leagueId;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        service = new MatchdayOperationsService(jdbcTemplate, scopedAccessService);
        auth = mock(Authentication.class);
        leagueId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(UUID.randomUUID());
        when(scopedAccessService.isSuperAdmin(any())).thenReturn(false);
        when(scopedAccessService.hasRole("LEAGUE_ADMIN")).thenReturn(true);
        when(scopedAccessService.authorizedLeagueIds()).thenReturn(Set.of(leagueId));
    }

    @Test
    void rejectsCrossLeagueAccess() {
        UUID otherLeague = UUID.randomUUID();
        assertThrows(ForbiddenException.class, () -> service.listSecurityPersonnel(auth, otherLeague, null));
    }

    @Test
    void rejectsAssigningSuspendedSecurityPersonnel() {
        UUID personnelId = UUID.randomUUID();
        UUID matchId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(contains("FROM security_personnel WHERE id = ? AND league_id = ?"), eq(personnelId), eq(leagueId)))
                .thenReturn(List.of(Map.of("id", personnelId, "league_id", leagueId, "status", "SUSPENDED")));

        assertThrows(BusinessRuleException.class, () -> service.assignSecurityPersonnel(auth, leagueId, Map.of(
                "personnelId", personnelId.toString(),
                "matchId", matchId.toString(),
                "zoneName", "Main Entrance"
        )));
    }
}
