package com.leaguenex.club.application;

import com.leaguenex.club.domain.Club;
import com.leaguenex.club.domain.Team;
import com.leaguenex.club.dto.ClubDtos.CreateTeamRequest;
import com.leaguenex.club.dto.ClubDtos.TeamMemberRequest;
import com.leaguenex.club.dto.ClubDtos.TeamMemberUpdateRequest;
import com.leaguenex.club.dto.ClubDtos.TeamResponse;
import com.leaguenex.club.dto.ClubDtos.TeamRosterEntryResponse;
import com.leaguenex.club.dto.ClubDtos.TeamStatisticsResponse;
import com.leaguenex.club.dto.ClubDtos.UpdateTeamRequest;
import com.leaguenex.club.infrastructure.ClubRepository;
import com.leaguenex.club.infrastructure.TeamRepository;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TeamService {

    private static final Set<String> GENDER_CATEGORIES = Set.of("OPEN", "MEN", "WOMEN", "MIXED");
    private static final Set<String> TEAM_STATUSES = Set.of("ACTIVE", "INACTIVE", "SUSPENDED", "ARCHIVED");
    private static final Set<String> TEAM_MEMBER_TYPES = Set.of("COACH", "MANAGER", "ANALYST", "MEDICAL_STAFF", "OTHER");
    private static final Set<String> MEMBERSHIP_STATUSES = Set.of("INVITED", "ACTIVE", "SUSPENDED", "ENDED");

    private final TeamRepository teamRepository;
    private final ClubRepository clubRepository;
    private final ClubService clubService;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public TeamService(
            TeamRepository teamRepository,
            ClubRepository clubRepository,
            ClubService clubService,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.teamRepository = teamRepository;
        this.clubRepository = clubRepository;
        this.clubService = clubService;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<TeamResponse> listByClub(Authentication auth, UUID clubId, Pageable pageable) {
        clubService.requireClubWithAccess(auth, clubId);
        Page<TeamResponse> page = teamRepository.findByClubId(clubId, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public TeamResponse create(Authentication auth, UUID clubId, CreateTeamRequest req) {
        clubService.requireClubWithAccess(auth, clubId);
        requireActiveSportExists(req.sportId());

        String gender = normalizeGender(req.genderCategory());
        String name = req.name().trim();
        if (teamRepository.existsByClubIdAndSportIdAndName(clubId, req.sportId(), name)) {
            throw new BusinessRuleException("Team name already exists for this club and sport: " + name);
        }

        Team team = new Team();
        team.setClubId(clubId);
        team.setSportId(req.sportId());
        team.setName(name);
        team.setAgeCategory(req.ageCategory() != null ? req.ageCategory().trim() : "SENIOR");
        team.setGenderCategory(gender);
        team.setStatus("ACTIVE");
        return toResponse(teamRepository.save(team));
    }

    @Transactional(readOnly = true)
    public TeamResponse get(Authentication auth, UUID teamId) {
        return toResponse(requireTeamWithAccess(auth, teamId));
    }

    @Transactional
    public TeamResponse update(Authentication auth, UUID teamId, UpdateTeamRequest req) {
        Team team = requireTeamWithAccess(auth, teamId);
        String name = req.name().trim();
        if (teamRepository.existsByClubIdAndSportIdAndNameAndIdNot(team.getClubId(), team.getSportId(), name, teamId)) {
            throw new BusinessRuleException("Team name already exists for this club and sport: " + name);
        }
        team.setName(name);
        if (req.ageCategory() != null) {
            team.setAgeCategory(req.ageCategory().trim());
        }
        if (req.genderCategory() != null) {
            team.setGenderCategory(normalizeGender(req.genderCategory()));
        }
        return toResponse(teamRepository.save(team));
    }

    @Transactional
    public TeamResponse updateStatus(Authentication auth, UUID teamId, String newStatus) {
        if (!TEAM_STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid team status: " + newStatus);
        }
        Team team = requireTeamWithAccess(auth, teamId);
        team.setStatus(newStatus);
        return toResponse(teamRepository.save(team));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMembers(Authentication auth, UUID teamId) {
        requireTeamWithAccess(auth, teamId);
        return jdbcTemplate.queryForList(
                """
                SELECT tm.id, tm.user_id, u.email, u.first_name, u.last_name, tm.membership_type, tm.status, tm.created_at
                FROM team_memberships tm
                JOIN users u ON u.id = tm.user_id
                WHERE tm.team_id = ?
                ORDER BY tm.created_at DESC
                """,
                teamId
        );
    }

    @Transactional
    public Map<String, Object> addMember(Authentication auth, UUID teamId, TeamMemberRequest req) {
        requireTeamWithAccess(auth, teamId);
        requireActiveUserExists(req.userId());
        String memberType = req.membershipType().trim().toUpperCase();
        if (!TEAM_MEMBER_TYPES.contains(memberType)) {
            throw new BusinessRuleException("Invalid team membershipType: " + req.membershipType());
        }
        String status = req.status() != null ? req.status().trim().toUpperCase() : "ACTIVE";
        if (!MEMBERSHIP_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid team membership status: " + status);
        }
        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM team_memberships WHERE team_id = ? AND user_id = ? AND membership_type = ?",
                Integer.class,
                teamId, req.userId(), memberType
        );
        if (existing != null && existing > 0) {
            throw new BusinessRuleException("User already holds this membershipType on the team");
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO team_memberships (team_id, user_id, membership_type, status)
                VALUES (?, ?, ?, ?)
                RETURNING *
                """,
                teamId, req.userId(), memberType, status
        );
    }

    @Transactional
    public void updateMember(Authentication auth, UUID teamId, UUID userId, TeamMemberUpdateRequest req) {
        requireTeamWithAccess(auth, teamId);
        String memberType = req.membershipType().trim().toUpperCase();
        String status = req.status().trim().toUpperCase();
        if (!TEAM_MEMBER_TYPES.contains(memberType)) {
            throw new BusinessRuleException("Invalid team membershipType: " + req.membershipType());
        }
        if (!MEMBERSHIP_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid team membership status: " + status);
        }
        int updated = jdbcTemplate.update(
                "UPDATE team_memberships SET status = ? WHERE team_id = ? AND user_id = ? AND membership_type = ?",
                status, teamId, userId, memberType
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Team membership not found");
        }
    }

    @Transactional
    public void removeMember(Authentication auth, UUID teamId, UUID userId) {
        requireTeamWithAccess(auth, teamId);
        int deleted = jdbcTemplate.update("DELETE FROM team_memberships WHERE team_id = ? AND user_id = ?", teamId, userId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Team membership not found");
        }
    }

    @Transactional(readOnly = true)
    public List<TeamRosterEntryResponse> getRoster(Authentication auth, UUID teamId) {
        requireTeamWithAccess(auth, teamId);
        return jdbcTemplate.query(
                """
                SELECT a.id AS athlete_id, a.first_name, a.last_name, a.display_name,
                       ar.competition_id, ar.jersey_number, ar.status AS registration_status,
                       pc.contract_number, pc.contract_status
                FROM athlete_registrations ar
                JOIN athletes a ON a.id = ar.athlete_id
                LEFT JOIN player_contracts pc
                       ON pc.athlete_id = ar.athlete_id
                      AND pc.team_id = ar.team_id
                      AND pc.contract_status = 'ACTIVE'
                WHERE ar.team_id = ? AND ar.status = 'APPROVED'
                ORDER BY ar.jersey_number NULLS LAST, a.last_name, a.first_name
                """,
                (rs, rowNum) -> new TeamRosterEntryResponse(
                        UUID.fromString(rs.getString("athlete_id")),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("display_name"),
                        UUID.fromString(rs.getString("competition_id")),
                        rs.getObject("jersey_number", Integer.class),
                        rs.getString("registration_status"),
                        rs.getString("contract_number"),
                        rs.getString("contract_status")
                ),
                teamId
        );
    }

    @Transactional(readOnly = true)
    public TeamStatisticsResponse getStatistics(Authentication auth, UUID teamId) {
        requireTeamWithAccess(auth, teamId);
        long staff = count("SELECT COUNT(*) FROM team_memberships WHERE team_id = ? AND status = 'ACTIVE'", teamId);
        long roster = count("SELECT COUNT(DISTINCT athlete_id) FROM athlete_registrations WHERE team_id = ? AND status = 'APPROVED'", teamId);
        long contracts = count("SELECT COUNT(*) FROM player_contracts WHERE team_id = ? AND contract_status = 'ACTIVE'", teamId);
        long competitions = count("SELECT COUNT(*) FROM competition_teams WHERE team_id = ? AND registration_status = 'APPROVED'", teamId);
        return new TeamStatisticsResponse(teamId, staff, roster, contracts, competitions);
    }

    private Team requireTeamWithAccess(Authentication auth, UUID teamId) {
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        Club club = clubRepository.findById(team.getClubId())
                .orElseThrow(() -> new ResourceNotFoundException("Club not found"));
        scopedAccessService.requireTeamAccess(auth, team.getId(), club.getId(), club.getOrganizationId());
        return team;
    }

    private void requireActiveSportExists(UUID sportId) {
        List<Boolean> flags = jdbcTemplate.queryForList("SELECT is_active FROM sports WHERE id = ?", Boolean.class, sportId);
        if (flags.isEmpty()) {
            throw new ResourceNotFoundException("Sport not found");
        }
        if (!Boolean.TRUE.equals(flags.getFirst())) {
            throw new BusinessRuleException("Sport is not active");
        }
    }

    private void requireActiveUserExists(UUID userId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, userId);
        if (count == null || count == 0) {
            throw new ResourceNotFoundException("User not found");
        }
    }

    private String normalizeGender(String gender) {
        String g = gender != null ? gender.trim().toUpperCase() : "OPEN";
        if (!GENDER_CATEGORIES.contains(g)) {
            throw new BusinessRuleException("Invalid genderCategory: " + gender);
        }
        return g;
    }

    private long count(String sql, UUID id) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, id);
        return value != null ? value : 0L;
    }

    private TeamResponse toResponse(Team t) {
        return new TeamResponse(
                t.getId(),
                t.getClubId(),
                t.getSportId(),
                t.getName(),
                t.getAgeCategory(),
                t.getGenderCategory(),
                t.getStatus(),
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }
}
