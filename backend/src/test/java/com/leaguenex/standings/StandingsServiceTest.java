package com.leaguenex.standings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.standings.application.StandingsService;
import com.leaguenex.standings.dto.StandingsDtos.RecalculateResponse;
import com.leaguenex.standings.dto.StandingsDtos.StandingRowResponse;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

@ExtendWith(MockitoExtension.class)
class StandingsServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private ScopedAccessService scopedAccessService;

    private StandingsService standingsService;
    private Authentication auth;
    private UUID userId;
    private UUID compId;
    private UUID leagueId;
    private UUID orgId;
    private UUID teamA;
    private UUID teamB;

    @BeforeEach
    void setUp() {
        standingsService = new StandingsService(jdbcTemplate, scopedAccessService, new ObjectMapper());
        userId = UUID.randomUUID();
        compId = UUID.randomUUID();
        leagueId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        teamA = UUID.randomUUID();
        teamB = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    @SuppressWarnings("unchecked")
    void recalculateUsesSportRulesetAndIncrementsVersion() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)))
                .thenReturn(List.of(Map.of("sport_code", "FOOTBALL", "rules_json",
                        "{\"points_for_win\":3,\"points_for_draw\":1,\"points_for_loss\":0,\"tie_breakers\":[\"goal_difference\",\"goals_scored\"]}")))
                .thenReturn(List.of(
                        Map.of("team_id", teamA, "team_name", "Team A"),
                        Map.of("team_id", teamB, "team_name", "Team B")
                ));
        when(jdbcTemplate.queryForList(anyString(), eq(compId), eq(null), eq(null)))
                .thenReturn(List.of(Map.of(
                        "home_team_id", teamA,
                        "away_team_id", teamB,
                        "home_score", new BigDecimal("2"),
                        "away_score", new BigDecimal("0"),
                        "result_type", "HOME_WIN",
                        "winner_team_id", teamA,
                        "verified_at", Timestamp.from(Instant.now())
                )));
        when(jdbcTemplate.queryForObject(
                eq("SELECT COALESCE(MAX(calculation_version), 0) FROM competition_standings WHERE competition_id = ?"),
                eq(Long.class), eq(compId))).thenReturn(2L);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(compId), eq(compId), eq(null), eq(null), eq(null), eq(null)))
                .thenReturn(List.of(
                        new StandingRowResponse(compId, teamA, "Team A", null, 1, 1, 0, 0,
                                new BigDecimal("3"), new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("2"), null, 1, 3L, Instant.now(), Instant.now()),
                        new StandingRowResponse(compId, teamB, "Team B", null, 1, 0, 0, 1,
                                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("2"), new BigDecimal("-2"), null, 2, 3L, Instant.now(), Instant.now())
                ));

        RecalculateResponse res = standingsService.recalculate(auth, compId, null);

        assertThat(res.calculationVersion()).isEqualTo(3L);
        assertThat(res.teamsRanked()).isEqualTo(2);
        assertThat(res.standings().getFirst().teamId()).isEqualTo(teamA);
        assertThat(res.standings().getFirst().points()).isEqualByComparingTo("3");
    }
}
