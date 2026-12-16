package com.leaguenex.league.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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
public class OrganizationController {

    private final JdbcTemplate jdbcTemplate;

    public OrganizationController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
        UUID userId = UUID.fromString(auth.getName());
        return ApiResponse.ok(jdbcTemplate.queryForList(
                """
                SELECT o.* FROM organizations o
                JOIN organization_memberships om ON om.organization_id = o.id
                WHERE om.user_id = ? AND om.membership_status = 'ACTIVE'
                ORDER BY o.created_at DESC
                """,
                userId
        ));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ApiResponse<Map<String, Object>> create(Authentication auth, @Valid @RequestBody OrganizationRequest req) {
        UUID userId = UUID.fromString(auth.getName());
        Map<String, Object> created = jdbcTemplate.queryForMap(
                """
                INSERT INTO organizations (name, slug, organization_type, country_code, timezone, created_by)
                VALUES (?, ?, COALESCE(?, 'SPORTS_ORGANIZATION'), ?, COALESCE(?, 'UTC'), ?)
                RETURNING *
                """,
                req.name(), req.slug(), req.organizationType(), req.countryCode(), req.timezone(), userId
        );
        return ApiResponse.ok("Organization created", created);
    }

    @GetMapping("/{orgId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<Map<String, Object>> get(@PathVariable UUID orgId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM organizations WHERE id = ?", orgId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Organization not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @PutMapping("/{orgId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Map<String, Object>> update(@PathVariable UUID orgId, @Valid @RequestBody OrganizationRequest req) {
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
    public ApiResponse<Void> updateStatus(@PathVariable UUID orgId, @Valid @RequestBody StatusRequest req) {
        int updated = jdbcTemplate.update("UPDATE organizations SET status = ?, updated_at = now() WHERE id = ?", req.status(), orgId);
        if (updated == 0) throw new ResourceNotFoundException("Organization not found");
        return ApiResponse.okMessage("Organization status updated");
    }

    @GetMapping("/{orgId}/members")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<List<Map<String, Object>>> listMembers(@PathVariable UUID orgId) {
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
    public ApiResponse<Map<String, Object>> addMember(@PathVariable UUID orgId, @Valid @RequestBody MemberRequest req) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                INSERT INTO organization_memberships (organization_id, user_id, membership_status, joined_at)
                VALUES (?, ?, COALESCE(?, 'ACTIVE'), now())
                RETURNING *
                """,
                orgId, req.userId(), req.status()
        );
        return ApiResponse.ok(row);
    }

    @PatchMapping("/{orgId}/members/{userId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Void> updateMember(@PathVariable UUID orgId, @PathVariable UUID userId, @Valid @RequestBody MemberStatusRequest req) {
        int updated = jdbcTemplate.update(
                "UPDATE organization_memberships SET membership_status = ? WHERE organization_id = ? AND user_id = ?",
                req.membershipStatus(), orgId, userId
        );
        if (updated == 0) throw new ResourceNotFoundException("Membership not found");
        return ApiResponse.okMessage("Membership updated");
    }

    @DeleteMapping("/{orgId}/members/{userId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Void> removeMember(@PathVariable UUID orgId, @PathVariable UUID userId) {
        jdbcTemplate.update("DELETE FROM organization_memberships WHERE organization_id = ? AND user_id = ?", orgId, userId);
        return ApiResponse.okMessage("Member removed");
    }
}
