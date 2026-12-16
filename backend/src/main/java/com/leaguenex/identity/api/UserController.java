package com.leaguenex.identity.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

    public UserController(UserRepository userRepository, JdbcTemplate jdbcTemplate) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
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
    public ApiResponse<List<Map<String, Object>>> listUsers(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String role
    ) {
        String sql = """
                SELECT DISTINCT u.id, u.email, u.first_name, u.last_name, u.phone_number, u.status, u.last_login_at, u.created_at
                FROM users u
                LEFT JOIN user_role_assignments ura ON ura.user_id = u.id
                LEFT JOIN roles r ON r.id = ura.role_id
                WHERE u.deleted_at IS NULL
                  AND (?::text IS NULL OR u.status = ?)
                  AND (?::text IS NULL OR lower(u.email) LIKE '%' || lower(?) || '%')
                  AND (?::text IS NULL OR r.code = ?)
                ORDER BY u.created_at DESC
                """;
        return ApiResponse.ok(jdbcTemplate.queryForList(sql, status, status, email, email, role, role));
    }

    @GetMapping("/{userId}")
    public ApiResponse<Map<String, Object>> getUser(@PathVariable UUID userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, email, first_name, last_name, phone_number, status, last_login_at, created_at FROM users WHERE id = ? AND deleted_at IS NULL",
                userId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("User not found");
        return ApiResponse.ok(rows.getFirst());
    }

    private static final Set<String> ALLOWED_STATUSES = Set.of("ACTIVE", "PENDING", "SUSPENDED", "DEACTIVATED");

    @PatchMapping("/{userId}/status")
    public ApiResponse<Void> updateStatus(@PathVariable UUID userId, @Valid @RequestBody StatusUpdateRequest request) {
        if (!ALLOWED_STATUSES.contains(request.status())) {
            throw new BusinessRuleException("Invalid user status: " + request.status());
        }
        User user = userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setStatus(request.status());
        userRepository.save(user);
        return ApiResponse.okMessage("User status updated");
    }

    @PatchMapping("/{userId}/activate")
    public ApiResponse<Void> activate(@PathVariable UUID userId) {
        return updateStatus(userId, new StatusUpdateRequest("ACTIVE"));
    }

    @PatchMapping("/{userId}/deactivate")
    public ApiResponse<Void> deactivate(@PathVariable UUID userId) {
        return updateStatus(userId, new StatusUpdateRequest("DEACTIVATED"));
    }

    @DeleteMapping("/{userId}")
    public ApiResponse<Void> softDelete(@PathVariable UUID userId) {
        User user = userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setDeletedAt(Instant.now());
        user.setStatus("DEACTIVATED");
        userRepository.save(user);
        return ApiResponse.okMessage("User deleted");
    }

    @GetMapping("/{userId}/role-assignments")
    public ApiResponse<List<Map<String, Object>>> listRoleAssignments(@PathVariable UUID userId) {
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
    public ApiResponse<Map<String, Object>> assignRole(
            Authentication auth,
            @PathVariable UUID userId,
            @Valid @RequestBody RoleAssignmentRequest request
    ) {
        int scopeCount = 0;
        if (request.organizationId() != null) scopeCount++;
        if (request.leagueId() != null) scopeCount++;
        if (request.clubId() != null) scopeCount++;
        if (request.teamId() != null) scopeCount++;
        if (scopeCount > 1) {
            throw new BusinessRuleException("At most one scope (organizationId, leagueId, clubId, or teamId) may be specified");
        }
        userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Integer roleExists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM roles WHERE code = ?", Integer.class, request.roleCode());
        if (roleExists == null || roleExists == 0) {
            throw new BusinessRuleException("Invalid role code: " + request.roleCode());
        }

        UUID assignedBy = UUID.fromString(auth.getName());
        UUID id = jdbcTemplate.queryForObject(
                """
                INSERT INTO user_role_assignments (user_id, role_id, organization_id, league_id, club_id, team_id, assigned_by, expires_at)
                SELECT ?, r.id, ?, ?, ?, ?, ?, ?
                FROM roles r WHERE r.code = ?
                RETURNING id
                """,
                UUID.class,
                userId, request.organizationId(), request.leagueId(), request.clubId(), request.teamId(),
                assignedBy, request.expiresAt() != null ? java.sql.Timestamp.from(request.expiresAt()) : null,
                request.roleCode()
        );
        return ApiResponse.ok("Role assigned", Map.of("id", id));
    }

    @DeleteMapping("/{userId}/role-assignments/{assignmentId}")
    public ApiResponse<Void> removeRoleAssignment(@PathVariable UUID userId, @PathVariable UUID assignmentId) {
        jdbcTemplate.update("DELETE FROM user_role_assignments WHERE id = ? AND user_id = ?", assignmentId, userId);
        return ApiResponse.okMessage("Role assignment removed");
    }

    @PostMapping("/{userId}/role-assignments/{assignmentId}/expire")
    public ApiResponse<Void> expireRoleAssignment(@PathVariable UUID userId, @PathVariable UUID assignmentId) {
        jdbcTemplate.update("UPDATE user_role_assignments SET expires_at = now() WHERE id = ? AND user_id = ?", assignmentId, userId);
        return ApiResponse.okMessage("Role assignment expired");
    }
}
