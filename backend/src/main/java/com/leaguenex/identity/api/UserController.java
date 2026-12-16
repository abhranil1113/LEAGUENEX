package com.leaguenex.identity.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.identity.domain.User;
import com.leaguenex.identity.infrastructure.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
@Tag(name = "Users", description = "User management and scoped role assignments")
public class UserController {

    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public UserController(
            UserRepository userRepository,
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService
    ) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    public record StatusUpdateRequest(@NotBlank String status) {}

    public record RoleAssignmentRequest(
            @NotBlank String roleCode,
            UUID organizationId,
            UUID leagueId,
            UUID clubId,
            UUID teamId,
            Instant expiresAt
    ) {}

    @GetMapping
    public ApiResponse<PageResponse<Map<String, Object>>> listUsers(
            Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        UUID callerId = scopedAccessService.currentUserId(auth);
        boolean superAdmin = scopedAccessService.isSuperAdmin(callerId);
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 20 : Math.min(size, 100);

        String where = """
                FROM users u
                LEFT JOIN user_role_assignments ura ON ura.user_id = u.id
                LEFT JOIN roles r ON r.id = ura.role_id
                WHERE u.deleted_at IS NULL
                  AND (?::text IS NULL OR u.status = ?)
                  AND (?::text IS NULL OR lower(u.email) LIKE '%' || lower(?) || '%')
                  AND (?::text IS NULL OR r.code = ?)
                  AND (? = true OR EXISTS (
                      SELECT 1 FROM organization_memberships om_target
                      JOIN organization_memberships om_caller
                        ON om_caller.organization_id = om_target.organization_id
                      WHERE om_target.user_id = u.id
                        AND om_caller.user_id = ?
                        AND om_caller.membership_status = 'ACTIVE'
                  ))
                """;
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT u.id) " + where,
                Long.class,
                status, status, email, email, role, role, superAdmin, callerId
        );
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT DISTINCT u.id, u.email, u.first_name, u.last_name, u.phone_number, u.status, u.last_login_at, u.created_at
                """ + where + " ORDER BY u.created_at DESC LIMIT ? OFFSET ?",
                status, status, email, email, role, role, superAdmin, callerId, safeSize, (long) safePage * safeSize
        );
        return ApiResponse.ok(PageResponse.from(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), total != null ? total : 0L)));
    }

    @GetMapping("/{userId}")
    public ApiResponse<Map<String, Object>> getUser(Authentication auth, @PathVariable UUID userId) {
        requireUserManagementScope(auth, userId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, email, first_name, last_name, phone_number, status, last_login_at, created_at FROM users WHERE id = ? AND deleted_at IS NULL",
                userId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("User not found");
        return ApiResponse.ok(rows.getFirst());
    }

    private static final Set<String> ALLOWED_STATUSES = Set.of("ACTIVE", "PENDING", "SUSPENDED", "DEACTIVATED");

    @PatchMapping("/{userId}/status")
    @Transactional
    public ApiResponse<Void> updateStatus(
            Authentication auth,
            @PathVariable UUID userId,
            @Valid @RequestBody StatusUpdateRequest request
    ) {
        requireUserManagementScope(auth, userId);
        if (!ALLOWED_STATUSES.contains(request.status())) {
            throw new BusinessRuleException("Invalid user status: " + request.status());
        }
        User user = userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setStatus(request.status());
        userRepository.save(user);
        writeAuditLog(scopedAccessService.currentUserId(auth), "USER_STATUS_UPDATED", userId);
        return ApiResponse.okMessage("User status updated");
    }

    @PatchMapping("/{userId}/activate")
    @Transactional
    public ApiResponse<Void> activate(Authentication auth, @PathVariable UUID userId) {
        return updateStatus(auth, userId, new StatusUpdateRequest("ACTIVE"));
    }

    @PatchMapping("/{userId}/deactivate")
    @Transactional
    public ApiResponse<Void> deactivate(Authentication auth, @PathVariable UUID userId) {
        return updateStatus(auth, userId, new StatusUpdateRequest("DEACTIVATED"));
    }

    @DeleteMapping("/{userId}")
    @Transactional
    public ApiResponse<Void> softDelete(Authentication auth, @PathVariable UUID userId) {
        requireUserManagementScope(auth, userId);
        User user = userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setDeletedAt(Instant.now());
        user.setStatus("DEACTIVATED");
        userRepository.save(user);
        writeAuditLog(scopedAccessService.currentUserId(auth), "USER_SOFT_DELETED", userId);
        return ApiResponse.okMessage("User deleted");
    }

    @GetMapping("/{userId}/role-assignments")
    public ApiResponse<List<Map<String, Object>>> listRoleAssignments(Authentication auth, @PathVariable UUID userId) {
        requireUserManagementScope(auth, userId);
        return ApiResponse.ok(jdbcTemplate.queryForList(
                """
                SELECT ura.id, r.code AS role_code, r.name AS role_name,
                       ura.organization_id, ura.league_id, ura.club_id, ura.team_id,
                       ura.assigned_at, ura.expires_at
                FROM user_role_assignments ura
                JOIN roles r ON r.id = ura.role_id
                WHERE ura.user_id = ?
                ORDER BY ura.assigned_at DESC
                """,
                userId
        ));
    }

    @PostMapping("/{userId}/role-assignments")
    @Transactional
    public ApiResponse<Map<String, Object>> assignRole(
            Authentication auth,
            @PathVariable UUID userId,
            @Valid @RequestBody RoleAssignmentRequest request
    ) {
        UUID callerId = scopedAccessService.currentUserId(auth);
        boolean superAdmin = scopedAccessService.isSuperAdmin(callerId);
        int scopeCount = 0;
        if (request.organizationId() != null) scopeCount++;
        if (request.leagueId() != null) scopeCount++;
        if (request.clubId() != null) scopeCount++;
        if (request.teamId() != null) scopeCount++;
        if (scopeCount > 1) {
            throw new BusinessRuleException("At most one scope (organizationId, leagueId, clubId, or teamId) may be specified");
        }
        if ("SUPER_ADMIN".equals(request.roleCode()) && !superAdmin) {
            throw new UnauthorizedOperationException("Only SUPER_ADMIN can assign SUPER_ADMIN role");
        }
        if (scopeCount == 0 && !superAdmin) {
            throw new UnauthorizedOperationException("Non-super-admins must specify a resource scope for role assignments");
        }
        validateScopeTargetAndAccess(auth, request);

        userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Integer roleExists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM roles WHERE code = ?", Integer.class, request.roleCode());
        if (roleExists == null || roleExists == 0) {
            throw new BusinessRuleException("Invalid role code: " + request.roleCode());
        }

        UUID id = jdbcTemplate.queryForObject(
                """
                INSERT INTO user_role_assignments (user_id, role_id, organization_id, league_id, club_id, team_id, assigned_by, expires_at)
                SELECT ?, r.id, ?, ?, ?, ?, ?, ?
                FROM roles r WHERE r.code = ?
                RETURNING id
                """,
                UUID.class,
                userId, request.organizationId(), request.leagueId(), request.clubId(), request.teamId(),
                callerId, request.expiresAt() != null ? java.sql.Timestamp.from(request.expiresAt()) : null,
                request.roleCode()
        );
        writeAuditLog(callerId, "USER_ROLE_ASSIGNED", userId);
        return ApiResponse.ok("Role assigned", Map.of("id", id));
    }

    @DeleteMapping("/{userId}/role-assignments/{assignmentId}")
    @Transactional
    public ApiResponse<Void> removeRoleAssignment(
            Authentication auth,
            @PathVariable UUID userId,
            @PathVariable UUID assignmentId
    ) {
        requireUserManagementScope(auth, userId);
        jdbcTemplate.update("DELETE FROM user_role_assignments WHERE id = ? AND user_id = ?", assignmentId, userId);
        writeAuditLog(scopedAccessService.currentUserId(auth), "USER_ROLE_REMOVED", userId);
        return ApiResponse.okMessage("Role assignment removed");
    }

    @PostMapping("/{userId}/role-assignments/{assignmentId}/expire")
    @Transactional
    public ApiResponse<Void> expireRoleAssignment(
            Authentication auth,
            @PathVariable UUID userId,
            @PathVariable UUID assignmentId
    ) {
        requireUserManagementScope(auth, userId);
        jdbcTemplate.update("UPDATE user_role_assignments SET expires_at = now() WHERE id = ? AND user_id = ?", assignmentId, userId);
        writeAuditLog(scopedAccessService.currentUserId(auth), "USER_ROLE_EXPIRED", userId);
        return ApiResponse.okMessage("Role assignment expired");
    }

    private void requireUserManagementScope(Authentication auth, UUID targetUserId) {
        UUID callerId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(callerId) || callerId.equals(targetUserId)) {
            return;
        }
        Integer shared = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM organization_memberships om_target
                JOIN organization_memberships om_caller
                  ON om_caller.organization_id = om_target.organization_id
                WHERE om_target.user_id = ?
                  AND om_caller.user_id = ?
                  AND om_caller.membership_status = 'ACTIVE'
                """,
                Integer.class,
                targetUserId, callerId
        );
        if (shared == null || shared == 0) {
            throw new UnauthorizedOperationException("Access denied to manage user outside your organization");
        }
    }

    private void validateScopeTargetAndAccess(Authentication auth, RoleAssignmentRequest request) {
        if (request.organizationId() != null) {
            Integer exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations WHERE id = ?", Integer.class, request.organizationId());
            if (exists == null || exists == 0) throw new ResourceNotFoundException("Organization not found");
            scopedAccessService.requireOrganizationAccess(auth, request.organizationId());
        } else if (request.leagueId() != null) {
            List<UUID> orgIds = jdbcTemplate.queryForList("SELECT organization_id FROM leagues WHERE id = ?", UUID.class, request.leagueId());
            if (orgIds.isEmpty()) throw new ResourceNotFoundException("League not found");
            scopedAccessService.requireLeagueAccess(auth, request.leagueId(), orgIds.getFirst());
        } else if (request.clubId() != null) {
            List<UUID> orgIds = jdbcTemplate.queryForList("SELECT organization_id FROM clubs WHERE id = ?", UUID.class, request.clubId());
            if (orgIds.isEmpty()) throw new ResourceNotFoundException("Club not found");
            scopedAccessService.requireClubAccess(auth, request.clubId(), orgIds.getFirst());
        } else if (request.teamId() != null) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT t.club_id, c.organization_id FROM teams t JOIN clubs c ON c.id = t.club_id WHERE t.id = ?",
                    request.teamId()
            );
            if (rows.isEmpty()) throw new ResourceNotFoundException("Team not found");
            scopedAccessService.requireTeamAccess(
                    auth,
                    request.teamId(),
                    (UUID) rows.getFirst().get("club_id"),
                    (UUID) rows.getFirst().get("organization_id")
            );
        }
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID targetUserId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'USER', ?)",
                actorUserId, action, targetUserId
        );
    }
}
