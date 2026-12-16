package com.leaguenex.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.club.application.ClubService;
import com.leaguenex.club.application.TeamService;
import com.leaguenex.club.domain.Club;
import com.leaguenex.club.domain.Team;
import com.leaguenex.club.dto.ClubDtos.ClubMemberRequest;
import com.leaguenex.club.dto.ClubDtos.ClubResponse;
import com.leaguenex.club.dto.ClubDtos.CreateClubRequest;
import com.leaguenex.club.dto.ClubDtos.CreateTeamRequest;
import com.leaguenex.club.dto.ClubDtos.TeamMemberRequest;
import com.leaguenex.club.dto.ClubDtos.TeamResponse;
import com.leaguenex.club.infrastructure.ClubRepository;
import com.leaguenex.club.infrastructure.TeamRepository;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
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
class ClubAndTeamServiceTest {

    @Mock
    private ClubRepository clubRepository;

    @Mock
    private TeamRepository teamRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private ClubService clubService;
    private TeamService teamService;
    private UUID userId;
    private UUID orgId;
    private UUID clubId;
    private UUID sportId;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        clubService = new ClubService(clubRepository, scopedAccessService, jdbcTemplate);
        teamService = new TeamService(teamRepository, clubRepository, clubService, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        clubId = UUID.randomUUID();
        sportId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createClubSucceedsAndAddsCreatorMembership() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM organizations WHERE id = ?"), eq(Integer.class), eq(orgId)))
                .thenReturn(1);
        when(clubRepository.existsByOrganizationIdAndSlug(orgId, "mumbai-fc")).thenReturn(false);
        when(clubRepository.save(any(Club.class))).thenAnswer(inv -> {
            Club c = inv.getArgument(0);
            c.setId(clubId);
            return c;
        });

        ClubResponse res = clubService.create(
                auth,
                new CreateClubRequest(orgId, "Mumbai FC", "Mumbai-FC", "MFC", (short) 2014, "IN")
        );

        assertThat(res.status()).isEqualTo("ACTIVE");
        assertThat(res.slug()).isEqualTo("mumbai-fc");
        verify(jdbcTemplate).update(anyString(), eq(clubId), eq(userId));
    }

    @Test
    void addClubMemberRejectsDuplicate() {
        Club club = new Club();
        club.setId(clubId);
        club.setOrganizationId(orgId);
        when(clubRepository.findById(clubId)).thenReturn(Optional.of(club));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL"), eq(Integer.class), eq(userId)))
                .thenReturn(1);
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM club_memberships WHERE club_id = ? AND user_id = ?"), eq(Integer.class), eq(clubId), eq(userId)))
                .thenReturn(1);

        assertThatThrownBy(() -> clubService.addMember(auth, clubId, new ClubMemberRequest(userId, "STAFF", "ACTIVE")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getClubRejectsCrossOrganizationAccess() {
        Club club = new Club();
        club.setId(clubId);
        club.setOrganizationId(orgId);
        when(clubRepository.findById(clubId)).thenReturn(Optional.of(club));
        doThrow(new UnauthorizedOperationException("Access denied"))
                .when(scopedAccessService).requireClubAccess(auth, clubId, orgId);

        assertThatThrownBy(() -> clubService.get(auth, clubId))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void createTeamSucceeds() {
        Club club = new Club();
        club.setId(clubId);
        club.setOrganizationId(orgId);
        when(clubRepository.findById(clubId)).thenReturn(Optional.of(club));
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(true));
        when(teamRepository.existsByClubIdAndSportIdAndName(clubId, sportId, "First XI")).thenReturn(false);
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });

        TeamResponse res = teamService.create(
                auth,
                clubId,
                new CreateTeamRequest(sportId, "First XI", "SENIOR", "MEN")
        );

        assertThat(res.name()).isEqualTo("First XI");
        assertThat(res.genderCategory()).isEqualTo("MEN");
    }

    @Test
    void addTeamMemberRejectsInvalidType() {
        UUID teamId = UUID.randomUUID();
        Team team = new Team();
        team.setId(teamId);
        team.setClubId(clubId);
        Club club = new Club();
        club.setId(clubId);
        club.setOrganizationId(orgId);

        when(teamRepository.findById(teamId)).thenReturn(Optional.of(team));
        when(clubRepository.findById(clubId)).thenReturn(Optional.of(club));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL"), eq(Integer.class), eq(userId)))
                .thenReturn(1);

        assertThatThrownBy(() -> teamService.addMember(auth, teamId, new TeamMemberRequest(userId, "INVALID_ROLE", "ACTIVE")))
                .isInstanceOf(BusinessRuleException.class);
    }
}
