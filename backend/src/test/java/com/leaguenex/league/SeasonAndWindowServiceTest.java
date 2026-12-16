package com.leaguenex.league;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.league.application.LeagueService;
import com.leaguenex.league.application.SeasonService;
import com.leaguenex.league.application.TransferWindowService;
import com.leaguenex.league.domain.League;
import com.leaguenex.league.domain.Season;
import com.leaguenex.league.domain.TransferWindow;
import com.leaguenex.league.dto.LeagueDtos.CreateSeasonRequest;
import com.leaguenex.league.dto.LeagueDtos.CreateTransferWindowRequest;
import com.leaguenex.league.dto.LeagueDtos.SeasonResponse;
import com.leaguenex.league.dto.LeagueDtos.TransferWindowResponse;
import com.leaguenex.league.infrastructure.SeasonRepository;
import com.leaguenex.league.infrastructure.TransferWindowRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class SeasonAndWindowServiceTest {

    @Mock
    private SeasonRepository seasonRepository;

    @Mock
    private TransferWindowRepository transferWindowRepository;

    @Mock
    private LeagueService leagueService;

    private SeasonService seasonService;
    private TransferWindowService transferWindowService;
    private Authentication auth;
    private UUID leagueId;

    @BeforeEach
    void setUp() {
        seasonService = new SeasonService(seasonRepository, leagueService);
        transferWindowService = new TransferWindowService(transferWindowRepository, seasonRepository, leagueService);
        auth = new UsernamePasswordAuthenticationToken(UUID.randomUUID().toString(), null, List.of());
        leagueId = UUID.randomUUID();
        when(leagueService.requireLeagueWithAccess(auth, leagueId)).thenReturn(new League());
    }

    @Test
    void createSeasonRejectsEndDateBeforeStartDate() {
        assertThatThrownBy(() -> seasonService.create(
                auth,
                leagueId,
                new CreateSeasonRequest("2026", LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 1))
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateSeasonStatusRejectsInvalidTransition() {
        UUID seasonId = UUID.randomUUID();
        Season season = new Season();
        season.setId(seasonId);
        season.setLeagueId(leagueId);
        season.setStatus("COMPLETED");
        when(seasonRepository.findByIdAndLeagueId(seasonId, leagueId)).thenReturn(Optional.of(season));

        assertThatThrownBy(() -> seasonService.updateStatus(auth, leagueId, seasonId, "IN_PROGRESS"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createSeasonSucceeds() {
        when(seasonRepository.existsByLeagueIdAndName(leagueId, "2026")).thenReturn(false);
        when(seasonRepository.save(any(Season.class))).thenAnswer(inv -> {
            Season s = inv.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });

        SeasonResponse res = seasonService.create(
                auth,
                leagueId,
                new CreateSeasonRequest("2026", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        );

        assertThat(res.status()).isEqualTo("PLANNED");
        assertThat(res.name()).isEqualTo("2026");
    }

    @Test
    void createTransferWindowRejectsInvalidTimestampOrder() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> transferWindowService.create(
                auth,
                leagueId,
                new CreateTransferWindowRequest(null, "Summer", "PERMANENT", now, now.minusSeconds(60))
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createTransferWindowRejectsForeignSeason() {
        UUID foreignSeasonId = UUID.randomUUID();
        when(seasonRepository.findByIdAndLeagueId(foreignSeasonId, leagueId)).thenReturn(Optional.empty());
        Instant now = Instant.now();

        assertThatThrownBy(() -> transferWindowService.create(
                auth,
                leagueId,
                new CreateTransferWindowRequest(foreignSeasonId, "Summer", "PERMANENT", now, now.plusSeconds(3600))
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createTransferWindowSucceeds() {
        Instant now = Instant.now();
        when(transferWindowRepository.existsByLeagueIdAndSeasonIdAndName(leagueId, null, "Summer")).thenReturn(false);
        when(transferWindowRepository.save(any(TransferWindow.class))).thenAnswer(inv -> {
            TransferWindow tw = inv.getArgument(0);
            tw.setId(UUID.randomUUID());
            return tw;
        });

        TransferWindowResponse res = transferWindowService.create(
                auth,
                leagueId,
                new CreateTransferWindowRequest(null, "Summer", "LOAN", now, now.plusSeconds(3600))
        );

        assertThat(res.windowType()).isEqualTo("LOAN");
        assertThat(res.active()).isTrue();
    }
}
