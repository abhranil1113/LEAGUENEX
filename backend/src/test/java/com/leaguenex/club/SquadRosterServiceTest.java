package com.leaguenex.club;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.leaguenex.club.application.SquadRosterService;
import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SquadRosterServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private SquadRosterService service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        service = new SquadRosterService(jdbcTemplate, scopedAccessService);
    }

    @Test
    void rejectsInvalidSquadSizeBounds() {
        assertThrows(BadRequestException.class, () -> service.setSquadRule(UUID.randomUUID(), 20, 15));
    }

    @Test
    void validatesSquadAgainstCompetitionRule() {
        UUID teamId = UUID.randomUUID();
        UUID compId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(contains("FROM athlete_registrations"), eq(Integer.class), eq(teamId)))
                .thenReturn(8);
        when(jdbcTemplate.queryForList(contains("FROM competition_squad_rules"), eq(compId)))
                .thenReturn(List.of(Map.of("min_squad_size", 11, "max_squad_size", 25)));

        Map<String, Object> result = service.validateTeamSquad(teamId, compId);
        assertEquals(false, result.get("valid"));
        assertEquals(8, result.get("registeredCount"));
    }
}
