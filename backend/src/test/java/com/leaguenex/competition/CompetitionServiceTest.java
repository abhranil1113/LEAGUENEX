package com.leaguenex.competition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.competition.application.CompetitionService;
import com.leaguenex.competition.domain.Competition;
import com.leaguenex.competition.dto.CompetitionDtos.CompetitionResponse;
import com.leaguenex.competition.dto.CompetitionDtos.CreateCompetitionRequest;
import com.leaguenex.competition.dto.CompetitionDtos.EnrollTeamRequest;
import com.leaguenex.competition.infrastructure.CompetitionRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import java.time.LocalDate;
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
class CompetitionServiceTest {

    @Mock
    private CompetitionRepository competitionRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private CompetitionService competitionService;
    private Authentication auth;
    private UUID userId;
    private UUID orgId;
    private UUID leagueId;
    private UUID seasonId;
    private UUID sportId;
    private UUID compId;

    @BeforeEach
    void setUp() {
        competitionService = new CompetitionService(competitionRepository, scopedAccessService, jdbcTemplate, new ObjectMapper());
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        leagueId = UUID.randomUUID();
        seasonId = UUID.randomUUID();
        sportId = UUID.randomUUID();
        compId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createCompetitionSucceeds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(eq("SELECT organization_id, sport_id FROM leagues WHERE id = ?"), eq(leagueId)))
                .thenReturn(List.of(Map.of("organization_id", orgId, "sport_id", sportId)));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM seasons WHERE id = ? AND league_id = ?"),
                eq(Integer.class), eq(seasonId), eq(leagueId))).thenReturn(1);
        when(competitionRepository.existsByLeagueIdAndSeasonIdAndName(leagueId, seasonId, "Champions Cup")).thenReturn(false);
        when(competitionRepository.save(any(Competition.class))).thenAnswer(inv -> {
            Competition c = inv.getArgument(0);
            c.setId(compId);
            return c;
        });

        CompetitionResponse res = competitionService.create(auth, new CreateCompetitionRequest(
                leagueId, seasonId, "Champions Cup", "CUP", "KNOCKOUT", null, null,
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 12, 1), "{}"), null);

        assertThat(res.status()).isEqualTo("DRAFT");
        assertThat(res.sportId()).isEqualTo(sportId);
    }

    @Test
    void enrollTeamRejectsSportMismatch() {
        UUID teamId = UUID.randomUUID();
        Competition comp = new Competition();
        comp.setId(compId);
        comp.setLeagueId(leagueId);
        comp.setSportId(sportId);

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(competitionRepository.findById(compId)).thenReturn(Optional.of(comp));
        when(jdbcTemplate.queryForList(eq("SELECT organization_id, sport_id FROM leagues WHERE id = ?"), eq(leagueId)))
                .thenReturn(List.of(Map.of("organization_id", orgId, "sport_id", sportId)));
        when(jdbcTemplate.queryForList(eq("SELECT sport_id, status FROM teams WHERE id = ?"), eq(teamId)))
                .thenReturn(List.of(Map.of("sport_id", UUID.randomUUID(), "status", "ACTIVE")));

        assertThatThrownBy(() -> competitionService.enrollTeam(
                auth, compId, new EnrollTeamRequest(teamId, null, 1), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateStatusRejectsInvalidTransition() {
        Competition comp = new Competition();
        comp.setId(compId);
        comp.setLeagueId(leagueId);
        comp.setStatus("DRAFT");

        when(competitionRepository.findByIdForUpdate(compId)).thenReturn(Optional.of(comp));
        when(jdbcTemplate.queryForList(eq("SELECT organization_id, sport_id FROM leagues WHERE id = ?"), eq(leagueId)))
                .thenReturn(List.of(Map.of("organization_id", orgId, "sport_id", sportId)));

        assertThatThrownBy(() -> competitionService.updateStatus(auth, compId, "COMPLETED"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deleteRejectsNonDraftCompetition() {
        Competition comp = new Competition();
        comp.setId(compId);
        comp.setLeagueId(leagueId);
        comp.setStatus("IN_PROGRESS");

        when(competitionRepository.findByIdForUpdate(compId)).thenReturn(Optional.of(comp));
        when(jdbcTemplate.queryForList(eq("SELECT organization_id, sport_id FROM leagues WHERE id = ?"), eq(leagueId)))
                .thenReturn(List.of(Map.of("organization_id", orgId, "sport_id", sportId)));

        assertThatThrownBy(() -> competitionService.delete(auth, compId))
                .isInstanceOf(BusinessRuleException.class);
    }
}
