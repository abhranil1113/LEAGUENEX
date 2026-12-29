package com.leaguenex.discipline;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.discipline.application.OfficiatingComplianceService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class OfficiatingComplianceServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private OfficiatingComplianceService service;
    private Authentication auth;
    private UUID leagueId;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        service = new OfficiatingComplianceService(jdbcTemplate, scopedAccessService);
        auth = mock(Authentication.class);
        leagueId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(UUID.randomUUID());
        when(scopedAccessService.isSuperAdmin(any())).thenReturn(false);
        when(scopedAccessService.hasRole("LEAGUE_ADMIN")).thenReturn(true);
        when(scopedAccessService.authorizedLeagueIds()).thenReturn(Set.of(leagueId));
    }

    @Test
    void rejectsCrossLeagueAccess() {
        assertThrows(ForbiddenException.class,
                () -> service.recommendRefereesForMatch(auth, UUID.randomUUID(), UUID.randomUUID()));
    }

    @Test
    void validatesAppealWindowRange() {
        assertThrows(BadRequestException.class,
                () -> service.setAppealDeadlineRule(auth, leagueId, UUID.randomUUID(), 0, 24));
        assertThrows(BadRequestException.class,
                () -> service.setAppealDeadlineRule(auth, leagueId, UUID.randomUUID(), 120, 24));
    }
}
