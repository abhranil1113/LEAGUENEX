package com.leaguenex.analytics;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.analytics.reportbuilder.service.ReportBuilderService;
import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class ReportBuilderServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private ReportBuilderService service;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        service = new ReportBuilderService(jdbcTemplate, scopedAccessService, new ObjectMapper());
        auth = mock(Authentication.class);
        when(scopedAccessService.currentUserId(auth)).thenReturn(UUID.randomUUID());
    }

    @Test
    void formulaParserRespectsPrecedenceAndParentheses() {
        Map<String, Object> row = Map.of("won", 6, "played", 10, "bonus", 2);
        assertEquals(60.0, service.evaluateFormula("(won / played) * 100", row), 0.0001);
        assertEquals(16.0, service.evaluateFormula("won + played * bonus - 10", row), 0.0001);
    }

    @Test
    void formulaParserRejectsUnknownFieldAndHandlesDivByZero() {
        Map<String, Object> row = Map.of("won", 6, "played", 0);
        assertThrows(BadRequestException.class, () -> service.evaluateFormula("unknown_field + 1", row));
        assertEquals(0.0, service.evaluateFormula("won / played", row), 0.0001);
    }

    @Test
    void restrictedDatasetsRejectNonSuperAdmin() {
        when(scopedAccessService.isSuperAdmin(any())).thenReturn(false);
        assertThrows(ForbiddenException.class,
                () -> service.runSafeDatasetQuery(auth, "FINANCIAL_ANALYTICS", 10));
        assertThrows(ForbiddenException.class,
                () -> service.runSafeDatasetQuery(auth, "ATHLETE_HEALTH_ANALYTICS", 10));
    }

    @Test
    void compareLeaguesRejectsUnauthorizedLeague() {
        UUID authorized = UUID.randomUUID();
        UUID unauthorized = UUID.randomUUID();
        when(scopedAccessService.isSuperAdmin(any())).thenReturn(false);
        when(scopedAccessService.authorizedLeagueIds()).thenReturn(Set.of(authorized));
        assertThrows(ForbiddenException.class,
                () -> service.compareLeagues(auth, List.of(authorized, unauthorized)));
    }
}
