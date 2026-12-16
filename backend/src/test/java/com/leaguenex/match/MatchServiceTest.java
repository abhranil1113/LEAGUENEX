package com.leaguenex.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.match.application.MatchService;
import com.leaguenex.match.domain.Match;
import com.leaguenex.match.dto.MatchDtos.LineupPlayerEntry;
import com.leaguenex.match.dto.MatchDtos.MatchResponse;
import com.leaguenex.match.dto.MatchDtos.MatchResultRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceLineupRequest;
import com.leaguenex.match.infrastructure.MatchRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class MatchServiceTest {

    @Mock
    private MatchRepository matchRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private MatchService matchService;
    private Authentication auth;
    private UUID userId;
    private UUID matchId;
    private UUID fixtureId;
    private UUID compId;
    private UUID leagueId;
    private UUID orgId;
    private UUID teamId;

    @BeforeEach
    void setUp() {
        matchService = new MatchService(matchRepository, scopedAccessService, jdbcTemplate, new ObjectMapper());
        userId = UUID.randomUUID();
        matchId = UUID.randomUUID();
        fixtureId = UUID.randomUUID();
        compId = UUID.randomUUID();
        leagueId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        teamId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void startMatchSucceeds() {
        Match match = new Match();
        match.setId(matchId);
        match.setFixtureId(fixtureId);
        match.setCompetitionId(compId);
        match.setStatus("NOT_STARTED");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(matchRepository.findByIdForUpdate(matchId)).thenReturn(Optional.of(match));
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));
        when(matchRepository.save(any(Match.class))).thenAnswer(inv -> inv.getArgument(0));

        MatchResponse res = matchService.start(auth, matchId);

        assertThat(res.status()).isEqualTo("IN_PROGRESS");
        assertThat(res.startedAt()).isNotNull();
    }

    @Test
    void replaceLineupRejectsSuspendedAthlete() {
        UUID athleteId = UUID.randomUUID();
        Match match = new Match();
        match.setId(matchId);
        match.setFixtureId(fixtureId);
        match.setCompetitionId(compId);

        when(matchRepository.findByIdForUpdate(matchId)).thenReturn(Optional.of(match));
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));
        when(jdbcTemplate.queryForObject(
                eq("SELECT COUNT(*) FROM fixtures WHERE id = ? AND (home_team_id = ? OR away_team_id = ?)"),
                eq(Integer.class), eq(fixtureId), eq(teamId), eq(teamId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(
                eq("SELECT COUNT(*) FROM athlete_registrations WHERE competition_id = ? AND team_id = ? AND athlete_id = ? AND status = 'APPROVED'"),
                eq(Integer.class), eq(compId), eq(teamId), eq(athleteId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(
                eq("SELECT COUNT(*) FROM suspension_serving WHERE athlete_id = ? AND served = FALSE"),
                eq(Integer.class), eq(athleteId))).thenReturn(1);

        assertThatThrownBy(() -> matchService.replaceLineup(
                auth, matchId, new ReplaceLineupRequest(teamId, List.of(new LineupPlayerEntry(athleteId, 9, "STARTER", false)))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void submitResultRejectsDrawWithWinnerTeamId() {
        Match match = new Match();
        match.setId(matchId);
        match.setFixtureId(fixtureId);
        match.setCompetitionId(compId);

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(matchRepository.findByIdForUpdate(matchId)).thenReturn(Optional.of(match));
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));

        assertThatThrownBy(() -> matchService.submitOrUpdateResult(
                auth, matchId,
                new MatchResultRequest(new BigDecimal("1"), new BigDecimal("1"), "DRAW", teamId, "{}"),
                null, false))
                .isInstanceOf(BusinessRuleException.class);
    }
}
