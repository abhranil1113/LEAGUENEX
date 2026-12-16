package com.leaguenex.league.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.league.domain.League;
import com.leaguenex.league.dto.LeagueDtos.CreateLeagueRequest;
import com.leaguenex.league.dto.LeagueDtos.LeagueMemberRequest;
import com.leaguenex.league.dto.LeagueDtos.LeagueResponse;
import com.leaguenex.league.dto.LeagueDtos.LeagueStatisticsResponse;
import com.leaguenex.league.dto.LeagueDtos.UpdateLeagueRequest;
import com.leaguenex.league.infrastructure.LeagueRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeagueService {

    private static final Set<String> VALID_STATUSES = Set.of("DRAFT", "ACTIVE", "PAUSED", "COMPLETED", "ARCHIVED");
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "DRAFT", Set.of("ACTIVE", "ARCHIVED"),
            "ACTIVE", Set.of("PAUSED", "COMPLETED", "ARCHIVED"),
            "PAUSED", Set.of("ACTIVE", "COMPLETED", "ARCHIVED"),
            "COMPLETED", Set.of("ARCHIVED"),
            "ARCHIVED", Set.of()
    );
    private static final Set<String> MEMBER_TYPES = Set.of("STAFF", "ADMINISTRATOR", "OFFICIAL", "OTHER");
    private static final Set<String> MEMBER_STATUSES = Set.of("INVITED", "ACTIVE", "SUSPENDED", "ENDED");

    private final LeagueRepository leagueRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public LeagueService(
            LeagueRepository leagueRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.leagueRepository = leagueRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<LeagueResponse> list(
            Authentication auth,
            UUID organizationId,
            UUID sportId,
            String status,
            String countryCode,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleOrgIds = isSuperAdmin ? List.of() : loadAccessibleOrgIds(userId);
        List<UUID> accessibleLeagueIds = isSuperAdmin ? List.of() : loadAccessibleLeagueIds(userId);

        if (!isSuperAdmin && accessibleOrgIds.isEmpty() && accessibleLeagueIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<League> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                List<Predicate> scopePredicates = new ArrayList<>();
                if (!accessibleOrgIds.isEmpty()) {
                    scopePredicates.add(root.get("organizationId").in(accessibleOrgIds));
                }
                if (!accessibleLeagueIds.isEmpty()) {
                    scopePredicates.add(root.get("id").in(accessibleLeagueIds));
                }
                predicates.add(cb.or(scopePredicates.toArray(Predicate[]::new)));
            }
            if (organizationId != null) {
                predicates.add(cb.equal(root.get("organizationId"), organizationId));
            }
            if (sportId != null) {
                predicates.add(cb.equal(root.get("sportId"), sportId));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (countryCode != null && !countryCode.isBlank()) {
                predicates.add(cb.equal(root.get("countryCode"), countryCode.toUpperCase()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<LeagueResponse> page = leagueRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public LeagueResponse create(Authentication auth, CreateLeagueRequest req) {
        scopedAccessService.requireOrganizationAccess(auth, req.organizationId());
        requireOrganizationExists(req.organizationId());
        requireActiveSportExists(req.sportId());

        String slug = req.slug().trim().toLowerCase();
        if (leagueRepository.existsByOrganizationIdAndSlug(req.organizationId(), slug)) {
            throw new BusinessRuleException("League slug already exists in this organization: " + slug);
        }

        UUID userId = scopedAccessService.currentUserId(auth);
        League league = new League();
        league.setOrganizationId(req.organizationId());
        league.setSportId(req.sportId());
        league.setName(req.name().trim());
        league.setSlug(slug);
        league.setDescription(req.description());
        league.setCountryCode(req.countryCode());
        league.setStatus("DRAFT");
        league.setCreatedBy(userId);
        league = leagueRepository.save(league);

        jdbcTemplate.update(
                """
                INSERT INTO league_memberships (league_id, user_id, member_type, status)
                VALUES (?, ?, 'ADMINISTRATOR', 'ACTIVE')
                ON CONFLICT (league_id, user_id) DO NOTHING
                """,
                league.getId(), userId
        );

        return toResponse(league);
    }

    @Transactional(readOnly = true)
    public LeagueResponse get(Authentication auth, UUID leagueId) {
        League league = requireLeagueWithAccess(auth, leagueId);
        return toResponse(league);
    }

    @Transactional
    public LeagueResponse update(Authentication auth, UUID leagueId, UpdateLeagueRequest req) {
        League league = requireLeagueWithAccess(auth, leagueId);
        String slug = req.slug().trim().toLowerCase();
        if (leagueRepository.existsByOrganizationIdAndSlugAndIdNot(league.getOrganizationId(), slug, leagueId)) {
            throw new BusinessRuleException("League slug already exists in this organization: " + slug);
        }
        league.setName(req.name().trim());
        league.setSlug(slug);
        league.setDescription(req.description());
        league.setCountryCode(req.countryCode());
        return toResponse(leagueRepository.save(league));
    }

    @Transactional
    public LeagueResponse updateStatus(Authentication auth, UUID leagueId, String newStatus) {
        if (!VALID_STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid league status: " + newStatus);
        }
        League league = requireLeagueWithAccess(auth, leagueId);
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(league.getStatus(), Set.of());
        if (!allowed.contains(newStatus)) {
            throw new BusinessRuleException("Invalid league status transition from " + league.getStatus() + " to " + newStatus);
        }
        league.setStatus(newStatus);
        return toResponse(leagueRepository.save(league));
    }

    @Transactional
    public void archive(Authentication auth, UUID leagueId) {
        League league = requireLeagueWithAccess(auth, leagueId);
        if (!"ARCHIVED".equals(league.getStatus())) {
            league.setStatus("ARCHIVED");
            leagueRepository.save(league);
        }
    }

    @Transactional(readOnly = true)
    public LeagueStatisticsResponse getStatistics(Authentication auth, UUID leagueId) {
        requireLeagueWithAccess(auth, leagueId);
        long seasons = countForLeague("SELECT COUNT(*) FROM seasons WHERE league_id = ?", leagueId);
        long competitions = countForLeague("SELECT COUNT(*) FROM competitions WHERE league_id = ?", leagueId);
        long members = countForLeague("SELECT COUNT(*) FROM league_memberships WHERE league_id = ? AND status = 'ACTIVE'", leagueId);
        long announcements = countForLeague("SELECT COUNT(*) FROM league_announcements WHERE league_id = ? AND published_at IS NOT NULL", leagueId);
        long windows = countForLeague("SELECT COUNT(*) FROM transfer_windows WHERE league_id = ? AND is_active = TRUE", leagueId);
        return new LeagueStatisticsResponse(leagueId, seasons, competitions, members, announcements, windows);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMembers(Authentication auth, UUID leagueId) {
        requireLeagueWithAccess(auth, leagueId);
        return jdbcTemplate.queryForList(
                """
                SELECT lm.id, lm.user_id, u.email, u.first_name, u.last_name, lm.member_type, lm.status, lm.created_at
                FROM league_memberships lm
                JOIN users u ON u.id = lm.user_id
                WHERE lm.league_id = ?
                ORDER BY lm.created_at DESC
                """,
                leagueId
        );
    }

    @Transactional
    public Map<String, Object> addMember(Authentication auth, UUID leagueId, LeagueMemberRequest req) {
        requireLeagueWithAccess(auth, leagueId);
        String memberType = req.memberType() != null ? req.memberType() : "ADMINISTRATOR";
        String status = req.status() != null ? req.status() : "ACTIVE";
        if (!MEMBER_TYPES.contains(memberType)) {
            throw new BusinessRuleException("Invalid league memberType: " + memberType);
        }
        if (!MEMBER_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid league membership status: " + status);
        }
        Integer userExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, req.userId());
        if (userExists == null || userExists == 0) {
            throw new ResourceNotFoundException("User not found");
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO league_memberships (league_id, user_id, member_type, status)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (league_id, user_id) DO UPDATE SET member_type = EXCLUDED.member_type, status = EXCLUDED.status
                RETURNING *
                """,
                leagueId, req.userId(), memberType, status
        );
    }

    @Transactional
    public void removeMember(Authentication auth, UUID leagueId, UUID userId) {
        requireLeagueWithAccess(auth, leagueId);
        int deleted = jdbcTemplate.update("DELETE FROM league_memberships WHERE league_id = ? AND user_id = ?", leagueId, userId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("League membership not found");
        }
    }

    public League requireLeagueWithAccess(Authentication auth, UUID leagueId) {
        League league = leagueRepository.findById(leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("League not found"));
        scopedAccessService.requireLeagueAccess(auth, league.getId(), league.getOrganizationId());
        return league;
    }

    private void requireOrganizationExists(UUID organizationId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations WHERE id = ?", Integer.class, organizationId);
        if (count == null || count == 0) {
            throw new ResourceNotFoundException("Organization not found");
        }
    }

    private void requireActiveSportExists(UUID sportId) {
        List<Boolean> activeFlags = jdbcTemplate.queryForList("SELECT is_active FROM sports WHERE id = ?", Boolean.class, sportId);
        if (activeFlags.isEmpty()) {
            throw new ResourceNotFoundException("Sport not found");
        }
        if (!Boolean.TRUE.equals(activeFlags.getFirst())) {
            throw new BusinessRuleException("Sport is not active");
        }
    }

    private List<UUID> loadAccessibleOrgIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT organization_id FROM (
                    SELECT organization_id FROM organization_memberships WHERE user_id = ? AND membership_status = 'ACTIVE'
                    UNION
                    SELECT organization_id FROM user_role_assignments WHERE user_id = ? AND organization_id IS NOT NULL
                      AND (expires_at IS NULL OR expires_at > now())
                ) orgs
                """,
                UUID.class,
                userId, userId
        );
    }

    private List<UUID> loadAccessibleLeagueIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT league_id FROM (
                    SELECT league_id FROM league_memberships WHERE user_id = ? AND status = 'ACTIVE'
                    UNION
                    SELECT league_id FROM user_role_assignments WHERE user_id = ? AND league_id IS NOT NULL
                      AND (expires_at IS NULL OR expires_at > now())
                ) lgs
                """,
                UUID.class,
                userId, userId
        );
    }

    private long countForLeague(String sql, UUID leagueId) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class, leagueId);
        return count != null ? count : 0L;
    }

    private LeagueResponse toResponse(League l) {
        return new LeagueResponse(
                l.getId(),
                l.getOrganizationId(),
                l.getSportId(),
                l.getName(),
                l.getSlug(),
                l.getDescription(),
                l.getCountryCode(),
                l.getStatus(),
                l.getCreatedBy(),
                l.getCreatedAt(),
                l.getUpdatedAt()
        );
    }
}
