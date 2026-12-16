package com.leaguenex.league.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations")
@Tag(name = "Organizations", description = "Tenant organization and membership management")
public class OrganizationController {

    private static final Set<String> ORG_STATUSES = Set.of("ACTIVE", "SUSPENDED", "ARCHIVED");
    private static final Set<String> MEMBERSHIP_STATUSES = Set.of("INVITED", "ACTIVE", "SUSPENDED", "ENDED");

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public OrganizationController(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    public record OrganizationRequest(
            @NotBlank String name,
            @NotBlank String slug,
            String organizationType,
            String countryCode,
            String timezone
    ) {}

    public record StatusRequest(@NotBlank String status) {}
    public record MemberRequest(@NotNull UUID userId, String status) {}
    public record MemberStatusRequest(@NotBlank String membershipStatus) {}

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<List<Map<String, Object>>> list(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) {
            return ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM organizations ORDER BY created_at DESC"));
        }
        return ApiResponse.ok(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT o.* FROM organizations o
                LEFT JOIN organization_memberships om ON om.organization_id = o.id AND om.user_id = ? AND om.membership_status = 'ACTIVE'
                LEFT JOIN user_role_assignments ura ON ura.organization_id = o.id AND ura.user_id = ?
                     AND (ura.expires_at IS NULL OR ura.expires_at > now())
                WHERE om.id IS NOT NULL OR ura.id IS NOT NULL
                ORDER BY o.created_at DESC
                """,
                userId, userId
        ));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Transactional
    public ApiResponse<Map<String, Object>> create(Authentication auth, @Valid @RequestBody OrganizationRequest req) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> created = jdbcTemplate.queryForMap(
                """
                INSERT INTO organizations (name, slug, organization_type, country_code, timezone, created_by)
                VALUES (?, ?, COALESCE(?, 'SPORTS_ORGANIZATION'), ?, COALESCE(?, 'UTC'), ?)
                RETURNING *
                """,
                req.name(), req.slug(), req.organizationType(), req.countryCode(), req.timezone(), userId
        );
        UUID orgId = (UUID) created.get("id");
        jdbcTemplate.update(
                """
                INSERT INTO organization_memberships (organization_id, user_id, membership_status, joined_at)
                VALUES (?, ?, 'ACTIVE', now())
                ON CONFLICT (organization_id, user_id) DO NOTHING
                """,
                orgId, userId
        );
        return ApiResponse.ok("Organization created", created);
    }

    @GetMapping("/{orgId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<Map<String, Object>> get(Authentication auth, @PathVariable UUID orgId) {
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM organizations WHERE id = ?", orgId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Organization not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @PutMapping("/{orgId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Map<String, Object>> update(Authentication auth, @PathVariable UUID orgId, @Valid @RequestBody OrganizationRequest req) {
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE organizations
                SET name = ?, slug = ?, organization_type = COALESCE(?, organization_type),
                    country_code = ?, timezone = COALESCE(?, timezone), updated_at = now()
                WHERE id = ?
                RETURNING *
                """,
                req.name(), req.slug(), req.organizationType(), req.countryCode(), req.timezone(), orgId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Organization not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @PatchMapping("/{orgId}/status")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Void> updateStatus(Authentication auth, @PathVariable UUID orgId, @Valid @RequestBody StatusRequest req) {
        if (!ORG_STATUSES.contains(req.status())) {
            throw new BusinessRuleException("Invalid organization status: " + req.status());
        }
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        int updated = jdbcTemplate.update("UPDATE organizations SET status = ?, updated_at = now() WHERE id = ?", req.status(), orgId);
        if (updated == 0) throw new ResourceNotFoundException("Organization not found");
        return ApiResponse.okMessage("Organization status updated");
    }

    @GetMapping("/{orgId}/members")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<List<Map<String, Object>>> listMembers(Authentication auth, @PathVariable UUID orgId) {
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        return ApiResponse.ok(jdbcTemplate.queryForList(
                """
                SELECT om.id, om.user_id, u.email, u.first_name, u.last_name, om.membership_status, om.joined_at
                FROM organization_memberships om
                JOIN users u ON u.id = om.user_id
                WHERE om.organization_id = ?
                """,
                orgId
        ));
    }

    @PostMapping("/{orgId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Map<String, Object>> addMember(Authentication auth, @PathVariable UUID orgId, @Valid @RequestBody MemberRequest req) {
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        String status = req.status() != null ? req.status() : "ACTIVE";
        if (!MEMBERSHIP_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid membership status: " + status);
        }
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO organization_memberships (organization_id, user_id, membership_status, joined_at)
                VALUES (?, ?, ?, now())
                RETURNING *
                """,
                orgId, req.userId(), status
        );
        return ApiResponse.ok(row);
    }

    @PatchMapping("/{orgId}/members/{userId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Void> updateMember(
            Authentication auth,
            @PathVariable UUID orgId,
            @PathVariable UUID userId,
            @Valid @RequestBody MemberStatusRequest req
    ) {
        if (!MEMBERSHIP_STATUSES.contains(req.membershipStatus())) {
            throw new BusinessRuleException("Invalid membership status: " + req.membershipStatus());
        }
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        int updated = jdbcTemplate.update(
                "UPDATE organization_memberships SET membership_status = ? WHERE organization_id = ? AND user_id = ?",
                req.membershipStatus(), orgId, userId
        );
        if (updated == 0) throw new ResourceNotFoundException("Membership not found");
        return ApiResponse.okMessage("Membership updated");
    }

    @DeleteMapping("/{orgId}/members/{userId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Void> removeMember(Authentication auth, @PathVariable UUID orgId, @PathVariable UUID userId) {
        scopedAccessService.requireOrganizationAccess(auth, orgId);
        int deleted = jdbcTemplate.update("DELETE FROM organization_memberships WHERE organization_id = ? AND user_id = ?", orgId, userId);
        if (deleted == 0) throw new ResourceNotFoundException("Membership not found");
        return ApiResponse.okMessage("Member removed");
    }
}
