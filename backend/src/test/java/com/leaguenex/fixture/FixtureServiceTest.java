package com.leaguenex.fixture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.fixture.application.FixtureService;
import com.leaguenex.fixture.domain.Fixture;
import com.leaguenex.fixture.dto.FixtureDtos.AssignOfficialRequest;
import com.leaguenex.fixture.dto.FixtureDtos.CreateFixtureRequest;
import com.leaguenex.fixture.dto.FixtureDtos.FixtureResponse;
import com.leaguenex.fixture.dto.FixtureDtos.GenerateFixturesRequest;
import com.leaguenex.fixture.infrastructure.FixtureRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import java.time.Instant;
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
class FixtureServiceTest {

    @Mock
    private FixtureRepository fixtureRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private FixtureService fixtureService;
    private Authentication auth;
    private UUID userId;
    private UUID compId;
    private UUID homeTeamId;
    private UUID awayTeamId;
    private UUID venueId;
    private UUID leagueId;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        fixtureService = new FixtureService(fixtureRepository, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        compId = UUID.randomUUID();
        homeTeamId = UUID.randomUUID();
        awayTeamId = UUID.randomUUID();
        venueId = UUID.randomUUID();
        leagueId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createFixtureRejectsVenueBlockedConflict() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(compId), eq(homeTeamId), eq(awayTeamId)))
                .thenReturn(2);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(venueId), any(), any()))
                .thenReturn(1);

        Instant start = Instant.now().plusSeconds(3600);
        assertThatThrownBy(() -> fixtureService.create(auth, new CreateFixtureRequest(
                compId, null, null, homeTeamId, awayTeamId, venueId, 1, (short) 1,
                start, start.plusSeconds(7200), "SCHEDULED"), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void generateRoundRobinCreatesFixturesForAllPairs() {
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), eq(compId)))
                .thenReturn(List.of(t1, t2, t3));
        when(fixtureRepository.saveAll(any())).thenAnswer(inv -> {
            List<Fixture> list = inv.getArgument(0);
            list.forEach(f -> f.setId(UUID.randomUUID()));
            return list;
        });

        List<FixtureResponse> res = fixtureService.generate(auth, new GenerateFixturesRequest(
                compId, "ROUND_ROBIN", Instant.now().plusSeconds(3600), 90, 24, venueId), null);

        assertThat(res).hasSize(3);
        assertThat(res).allMatch(f -> "DRAFT".equals(f.status()));
    }

    @Test
    void assignOfficialRejectsConflictingFixture() {
        UUID fixtureId = UUID.randomUUID();
        UUID officialId = UUID.randomUUID();
        Fixture fixture = new Fixture();
        fixture.setId(fixtureId);
        fixture.setCompetitionId(compId);
        fixture.setScheduledStart(Instant.now());
        fixture.setScheduledEnd(Instant.now().plusSeconds(7200));

        when(fixtureRepository.findByIdForUpdate(fixtureId)).thenReturn(Optional.of(fixture));
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL"),
                eq(Integer.class), eq(officialId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM fixture_officials WHERE fixture_id = ? AND official_user_id = ? AND official_role = ?"),
                eq(Integer.class), eq(fixtureId), eq(officialId), eq("REFEREE"))).thenReturn(0);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(officialId), eq(fixtureId), any(), any()))
                .thenReturn(1);

        assertThatThrownBy(() -> fixtureService.assignOfficial(
                auth, fixtureId, new AssignOfficialRequest(officialId, "REFEREE")))
                .isInstanceOf(BusinessRuleException.class);
    }
}
