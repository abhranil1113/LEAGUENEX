package com.leaguenex.league;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.league.application.LeagueService;
import com.leaguenex.league.domain.League;
import com.leaguenex.league.dto.LeagueDtos.CreateLeagueRequest;
import com.leaguenex.league.dto.LeagueDtos.LeagueResponse;
import com.leaguenex.league.infrastructure.LeagueRepository;
import java.util.List;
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
class LeagueServiceTest {

    @Mock
    private LeagueRepository leagueRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private LeagueService leagueService;
    private UUID userId;
    private UUID orgId;
    private UUID sportId;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        leagueService = new LeagueService(leagueRepository, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        sportId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createLeagueSucceedsAndRegistersMembership() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM organizations WHERE id = ?"), eq(Integer.class), eq(orgId)))
                .thenReturn(1);
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(true));
        when(leagueRepository.existsByOrganizationIdAndSlug(orgId, "premier-league")).thenReturn(false);
        when(leagueRepository.save(any(League.class))).thenAnswer(inv -> {
            League l = inv.getArgument(0);
            l.setId(UUID.randomUUID());
            return l;
        });

        LeagueResponse res = leagueService.create(
                auth,
                new CreateLeagueRequest(orgId, sportId, "Premier League", "Premier-League", "Top tier", "GB")
        );

        assertThat(res.status()).isEqualTo("DRAFT");
        assertThat(res.slug()).isEqualTo("premier-league");
        verify(jdbcTemplate).update(anyString(), eq(res.id()), eq(userId));
    }

    @Test
    void createLeagueRejectsDuplicateSlugInOrg() {
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM organizations WHERE id = ?"), eq(Integer.class), eq(orgId)))
                .thenReturn(1);
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(true));
        when(leagueRepository.existsByOrganizationIdAndSlug(orgId, "premier-league")).thenReturn(true);

        assertThatThrownBy(() -> leagueService.create(
                auth,
                new CreateLeagueRequest(orgId, sportId, "Premier League", "premier-league", null, "GB")
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createLeagueRejectsInactiveSport() {
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM organizations WHERE id = ?"), eq(Integer.class), eq(orgId)))
                .thenReturn(1);
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(false));

        assertThatThrownBy(() -> leagueService.create(
                auth,
                new CreateLeagueRequest(orgId, sportId, "Premier League", "premier-league", null, "GB")
        )).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateStatusRejectsInvalidTransition() {
        UUID leagueId = UUID.randomUUID();
        League league = new League();
        league.setId(leagueId);
        league.setOrganizationId(orgId);
        league.setStatus("DRAFT");
        when(leagueRepository.findById(leagueId)).thenReturn(Optional.of(league));

        assertThatThrownBy(() -> leagueService.updateStatus(auth, leagueId, "COMPLETED"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getLeagueRejectsCrossOrganizationAccess() {
        UUID leagueId = UUID.randomUUID();
        League league = new League();
        league.setId(leagueId);
        league.setOrganizationId(orgId);
        when(leagueRepository.findById(leagueId)).thenReturn(Optional.of(league));
        doThrow(new UnauthorizedOperationException("Access denied"))
                .when(scopedAccessService).requireLeagueAccess(auth, leagueId, orgId);

        assertThatThrownBy(() -> leagueService.get(auth, leagueId))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void getLeagueThrowsNotFoundWhenMissing() {
        UUID leagueId = UUID.randomUUID();
        when(leagueRepository.findById(leagueId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> leagueService.get(auth, leagueId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
