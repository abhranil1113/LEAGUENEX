package com.leaguenex.identity.application;

import com.leaguenex.common.exception.UnauthorizedOperationException;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class ScopedAccessService {

    private final JdbcTemplate jdbcTemplate;

    public ScopedAccessService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UUID currentUserId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }

    public boolean isSuperAdmin(UUID userId) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM user_role_assignments ura
                JOIN roles r ON r.id = ura.role_id
                WHERE ura.user_id = ?
                  AND r.code = 'SUPER_ADMIN'
                  AND ura.organization_id IS NULL
                  AND ura.league_id IS NULL
                  AND ura.club_id IS NULL
                  AND ura.team_id IS NULL
                  AND (ura.expires_at IS NULL OR ura.expires_at > now())
                """,
                Integer.class,
                userId
        );
        return count != null && count > 0;
    }

    public void requireOrganizationAccess(Authentication auth, UUID organizationId) {
        UUID userId = currentUserId(auth);
        if (isSuperAdmin(userId)) {
            return;
        }
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT (
                    SELECT COUNT(*) FROM organization_memberships om
                    WHERE om.organization_id = ? AND om.user_id = ? AND om.membership_status = 'ACTIVE'
                ) + (
                    SELECT COUNT(*) FROM user_role_assignments ura
                    WHERE ura.organization_id = ? AND ura.user_id = ?
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                )
                """,
                Integer.class,
                organizationId, userId, organizationId, userId
        );
        if (count == null || count == 0) {
            throw new UnauthorizedOperationException("Access denied to organization");
        }
    }

    public void requireLeagueAccess(Authentication auth, UUID leagueId, UUID organizationId) {
        UUID userId = currentUserId(auth);
        if (isSuperAdmin(userId)) {
            return;
        }
        Integer leagueCount = jdbcTemplate.queryForObject(
                """
                SELECT (
                    SELECT COUNT(*) FROM league_memberships lm
                    WHERE lm.league_id = ? AND lm.user_id = ? AND lm.status = 'ACTIVE'
                ) + (
                    SELECT COUNT(*) FROM user_role_assignments ura
                    WHERE ura.league_id = ? AND ura.user_id = ?
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                )
                """,
                Integer.class,
                leagueId, userId, leagueId, userId
        );
        if (leagueCount != null && leagueCount > 0) {
            return;
        }
        requireOrganizationAccess(auth, organizationId);
    }
}
