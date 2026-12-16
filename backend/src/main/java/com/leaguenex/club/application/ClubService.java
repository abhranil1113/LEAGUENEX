package com.leaguenex.club.application;

import com.leaguenex.club.domain.Club;
import com.leaguenex.club.dto.ClubDtos.ClubMemberRequest;
import com.leaguenex.club.dto.ClubDtos.ClubMemberUpdateRequest;
import com.leaguenex.club.dto.ClubDtos.ClubResponse;
import com.leaguenex.club.dto.ClubDtos.ClubStatisticsResponse;
import com.leaguenex.club.dto.ClubDtos.CreateClubRequest;
import com.leaguenex.club.dto.ClubDtos.UpdateClubRequest;
import com.leaguenex.club.infrastructure.ClubRepository;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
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
public class ClubService {

    private static final Set<String> CLUB_STATUSES = Set.of("ACTIVE", "SUSPENDED", "INACTIVE", "ARCHIVED");
    private static final Set<String> MEMBERSHIP_STATUSES = Set.of("INVITED", "ACTIVE", "SUSPENDED", "ENDED");

    private final ClubRepository clubRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public ClubService(
            ClubRepository clubRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.clubRepository = clubRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<ClubResponse> list(
            Authentication auth,
            UUID organizationId,
            String status,
            String countryCode,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleOrgIds = isSuperAdmin ? List.of() : loadAccessibleOrgIds(userId);
        List<UUID> accessibleClubIds = isSuperAdmin ? List.of() : loadAccessibleClubIds(userId);

        if (!isSuperAdmin && accessibleOrgIds.isEmpty() && accessibleClubIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<Club> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                List<Predicate> scopePredicates = new ArrayList<>();
                if (!accessibleOrgIds.isEmpty()) {
                    scopePredicates.add(root.get("organizationId").in(accessibleOrgIds));
                }
                if (!accessibleClubIds.isEmpty()) {
                    scopePredicates.add(root.get("id").in(accessibleClubIds));
                }
                predicates.add(cb.or(scopePredicates.toArray(Predicate[]::new)));
            }
            if (organizationId != null) {
                predicates.add(cb.equal(root.get("organizationId"), organizationId));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (countryCode != null && !countryCode.isBlank()) {
                predicates.add(cb.equal(root.get("countryCode"), countryCode.toUpperCase()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<ClubResponse> page = clubRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public ClubResponse create(Authentication auth, CreateClubRequest req) {
        scopedAccessService.requireOrganizationAccess(auth, req.organizationId());
        requireOrganizationExists(req.organizationId());

        String slug = req.slug().trim().toLowerCase();
        if (clubRepository.existsByOrganizationIdAndSlug(req.organizationId(), slug)) {
            throw new BusinessRuleException("Club slug already exists in this organization: " + slug);
        }

        Club club = new Club();
        club.setOrganizationId(req.organizationId());
        club.setName(req.name().trim());
        club.setSlug(slug);
        club.setShortName(req.shortName() != null ? req.shortName().trim() : null);
        club.setFoundedYear(req.foundedYear());
        club.setCountryCode(req.countryCode());
        club.setStatus("ACTIVE");
        club = clubRepository.save(club);

        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                """
                INSERT INTO club_memberships (club_id, user_id, membership_type, status)
                VALUES (?, ?, 'ADMINISTRATOR', 'ACTIVE')
                ON CONFLICT (club_id, user_id) DO NOTHING
                """,
                club.getId(), userId
        );

        return toResponse(club);
    }

    @Transactional(readOnly = true)
    public ClubResponse get(Authentication auth, UUID clubId) {
        return toResponse(requireClubWithAccess(auth, clubId));
    }

    @Transactional
    public ClubResponse update(Authentication auth, UUID clubId, UpdateClubRequest req) {
        Club club = requireClubWithAccess(auth, clubId);
        String slug = req.slug().trim().toLowerCase();
        if (clubRepository.existsByOrganizationIdAndSlugAndIdNot(club.getOrganizationId(), slug, clubId)) {
            throw new BusinessRuleException("Club slug already exists in this organization: " + slug);
        }
        club.setName(req.name().trim());
        club.setSlug(slug);
        club.setShortName(req.shortName() != null ? req.shortName().trim() : null);
        club.setFoundedYear(req.foundedYear());
        club.setCountryCode(req.countryCode());
        return toResponse(clubRepository.save(club));
    }

    @Transactional
    public ClubResponse updateStatus(Authentication auth, UUID clubId, String newStatus) {
        if (!CLUB_STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid club status: " + newStatus);
        }
        Club club = requireClubWithAccess(auth, clubId);
        club.setStatus(newStatus);
        return toResponse(clubRepository.save(club));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMembers(Authentication auth, UUID clubId) {
        requireClubWithAccess(auth, clubId);
        return jdbcTemplate.queryForList(
                """
                SELECT cm.id, cm.user_id, u.email, u.first_name, u.last_name, cm.membership_type, cm.status, cm.created_at
                FROM club_memberships cm
                JOIN users u ON u.id = cm.user_id
                WHERE cm.club_id = ?
                ORDER BY cm.created_at DESC
                """,
                clubId
        );
    }

    @Transactional
    public Map<String, Object> addMember(Authentication auth, UUID clubId, ClubMemberRequest req) {
        requireClubWithAccess(auth, clubId);
        requireActiveUserExists(req.userId());
        String membershipType = req.membershipType() != null ? req.membershipType().trim() : "STAFF";
        String status = req.status() != null ? req.status().trim() : "ACTIVE";
        if (!MEMBERSHIP_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid club membership status: " + status);
        }
        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM club_memberships WHERE club_id = ? AND user_id = ?",
                Integer.class,
                clubId, req.userId()
        );
        if (existing != null && existing > 0) {
            throw new BusinessRuleException("User is already a member of this club");
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO club_memberships (club_id, user_id, membership_type, status)
                VALUES (?, ?, ?, ?)
                RETURNING *
                """,
                clubId, req.userId(), membershipType, status
        );
    }

    @Transactional
    public void updateMember(Authentication auth, UUID clubId, UUID userId, ClubMemberUpdateRequest req) {
        requireClubWithAccess(auth, clubId);
        if (req.status() != null && !MEMBERSHIP_STATUSES.contains(req.status())) {
            throw new BusinessRuleException("Invalid club membership status: " + req.status());
        }
        int updated = jdbcTemplate.update(
                """
                UPDATE club_memberships
                SET membership_type = COALESCE(?, membership_type),
                    status = COALESCE(?, status)
                WHERE club_id = ? AND user_id = ?
                """,
                req.membershipType(), req.status(), clubId, userId
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Club membership not found");
        }
    }

    @Transactional
    public void removeMember(Authentication auth, UUID clubId, UUID userId) {
        requireClubWithAccess(auth, clubId);
        int deleted = jdbcTemplate.update("DELETE FROM club_memberships WHERE club_id = ? AND user_id = ?", clubId, userId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Club membership not found");
        }
    }

    @Transactional(readOnly = true)
    public ClubStatisticsResponse getStatistics(Authentication auth, UUID clubId) {
        requireClubWithAccess(auth, clubId);
        long teams = count("SELECT COUNT(*) FROM teams WHERE club_id = ?", clubId);
        long activeTeams = count("SELECT COUNT(*) FROM teams WHERE club_id = ? AND status = 'ACTIVE'", clubId);
        long activeMembers = count("SELECT COUNT(*) FROM club_memberships WHERE club_id = ? AND status = 'ACTIVE'", clubId);
        long activeContracts = count(
                """
                SELECT COUNT(*) FROM player_contracts pc
                JOIN teams t ON t.id = pc.team_id
                WHERE t.club_id = ? AND pc.contract_status = 'ACTIVE'
                """,
                clubId
        );
        return new ClubStatisticsResponse(clubId, teams, activeTeams, activeMembers, activeContracts);
    }

    public Club requireClubWithAccess(Authentication auth, UUID clubId) {
        Club club = clubRepository.findById(clubId)
                .orElseThrow(() -> new ResourceNotFoundException("Club not found"));
        scopedAccessService.requireClubAccess(auth, club.getId(), club.getOrganizationId());
        return club;
    }

    private void requireOrganizationExists(UUID organizationId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations WHERE id = ?", Integer.class, organizationId);
        if (count == null || count == 0) {
            throw new ResourceNotFoundException("Organization not found");
        }
    }

    private void requireActiveUserExists(UUID userId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, userId);
        if (count == null || count == 0) {
            throw new ResourceNotFoundException("User not found");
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

    private List<UUID> loadAccessibleClubIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT club_id FROM (
                    SELECT club_id FROM club_memberships WHERE user_id = ? AND status = 'ACTIVE'
                    UNION
                    SELECT club_id FROM user_role_assignments WHERE user_id = ? AND club_id IS NOT NULL
                      AND (expires_at IS NULL OR expires_at > now())
                ) cls
                """,
                UUID.class,
                userId, userId
        );
    }

    private long count(String sql, UUID id) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, id);
        return value != null ? value : 0L;
    }

    private ClubResponse toResponse(Club c) {
        return new ClubResponse(
                c.getId(),
                c.getOrganizationId(),
                c.getName(),
                c.getSlug(),
                c.getShortName(),
                c.getFoundedYear(),
                c.getCountryCode(),
                c.getStatus(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }
}
