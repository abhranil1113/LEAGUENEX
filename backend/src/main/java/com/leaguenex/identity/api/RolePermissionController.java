package com.leaguenex.identity.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
@Tag(name = "Roles & Permissions", description = "System roles and permission management")
public class RolePermissionController {

    private final JdbcTemplate jdbcTemplate;

    public RolePermissionController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record ReplacePermissionsRequest(List<String> permissionCodes) {}

    @GetMapping("/roles")
    public ApiResponse<List<Map<String, Object>>> listRoles() {
        return ApiResponse.ok(jdbcTemplate.queryForList("SELECT id, code, name, description, is_system FROM roles ORDER BY code"));
    }

    @GetMapping("/roles/{roleCode}/permissions")
    public ApiResponse<List<Map<String, Object>>> getRolePermissions(@PathVariable String roleCode) {
        requireRoleExists(roleCode);
        return ApiResponse.ok(jdbcTemplate.queryForList(
                """
                SELECT p.id, p.code, p.description
                FROM role_permissions rp
                JOIN roles r ON r.id = rp.role_id
                JOIN permissions p ON p.id = rp.permission_id
                WHERE r.code = ?
                ORDER BY p.code
                """,
                roleCode
        ));
    }

    @PutMapping("/roles/{roleCode}/permissions")
    @Transactional
    public ApiResponse<Void> replaceRolePermissions(@PathVariable String roleCode, @RequestBody ReplacePermissionsRequest request) {
        List<Boolean> flags = jdbcTemplate.queryForList("SELECT is_system FROM roles WHERE code = ?", Boolean.class, roleCode);
        if (flags.isEmpty()) {
            throw new ResourceNotFoundException("Role not found: " + roleCode);
        }
        if (Boolean.TRUE.equals(flags.getFirst())) {
            throw new BusinessRuleException("System roles cannot have their permissions replaced");
        }
        if (request.permissionCodes() != null) {
            for (String code : request.permissionCodes()) {
                Integer exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM permissions WHERE code = ?", Integer.class, code);
                if (exists == null || exists == 0) {
                    throw new BusinessRuleException("Invalid permission code: " + code);
                }
            }
        }
        jdbcTemplate.update("DELETE FROM role_permissions WHERE role_id = (SELECT id FROM roles WHERE code = ?)", roleCode);
        if (request.permissionCodes() != null) {
            for (String code : request.permissionCodes()) {
                jdbcTemplate.update(
                        "INSERT INTO role_permissions (role_id, permission_id) SELECT r.id, p.id FROM roles r, permissions p WHERE r.code = ? AND p.code = ? ON CONFLICT DO NOTHING",
                        roleCode, code
                );
            }
        }
        return ApiResponse.okMessage("Permissions updated");
    }

    @GetMapping("/permissions")
    public ApiResponse<List<Map<String, Object>>> listPermissions() {
        return ApiResponse.ok(jdbcTemplate.queryForList("SELECT id, code, description FROM permissions ORDER BY code"));
    }

    private void requireRoleExists(String roleCode) {
        Integer exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM roles WHERE code = ?", Integer.class, roleCode);
        if (exists == null || exists == 0) {
            throw new ResourceNotFoundException("Role not found: " + roleCode);
        }
    }
}
