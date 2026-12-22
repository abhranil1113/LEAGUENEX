package com.leaguenex.fanportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.fanportal.application.FanEngagementExtensionService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class FanEngagementExtensionServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private FanEngagementExtensionService service;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        service = new FanEngagementExtensionService(jdbcTemplate, scopedAccessService);
        auth = mock(Authentication.class);
        when(scopedAccessService.currentUserId(auth)).thenReturn(UUID.randomUUID());
    }

    @Test
    void awardAchievementIsIdempotent() {
        UUID userId = UUID.randomUUID();
        when(jdbcTemplate.update(contains("ON CONFLICT (user_id, achievement_code) DO NOTHING"), any(), eq(userId), eq("FIRST_PREDICTION")))
                .thenReturn(1)
                .thenReturn(0);

        assertTrue(service.awardAchievementIfEligible(userId, "FIRST_PREDICTION"));
        assertFalse(service.awardAchievementIfEligible(userId, "FIRST_PREDICTION"));
    }

    @Test
    void joinPrivateLeagueRejectsInvalidInviteCode() {
        UUID leagueId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(contains("FOR UPDATE"), eq(leagueId)))
                .thenReturn(List.of(Map.of(
                        "id", leagueId,
                        "visibility", "PRIVATE",
                        "invite_code_hash", "different-hash",
                        "max_members", 10
                )));

        assertThrows(ForbiddenException.class, () -> service.joinPrivateLeague(auth, leagueId, "wrong-code"));
    }

    @Test
    void joinPrivateLeagueRejectsWhenAtMaxCapacity() {
        UUID leagueId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(contains("FOR UPDATE"), eq(leagueId)))
                .thenReturn(List.of(Map.of(
                        "id", leagueId,
                        "visibility", "PUBLIC",
                        "invite_code_hash", "",
                        "max_members", 2
                )));
        when(jdbcTemplate.queryForObject(contains("COUNT(*) FROM private_fantasy_league_members"), eq(Integer.class), eq(leagueId)))
                .thenReturn(2);

        assertThrows(BadRequestException.class, () -> service.joinPrivateLeague(auth, leagueId, null));
    }
}
