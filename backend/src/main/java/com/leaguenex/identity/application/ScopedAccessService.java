package com.leaguenex.identity.application;

import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class ScopedAccessService {

    private final JdbcTemplate jdbcTemplate;

    public ScopedAccessService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UUID currentUserId(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            throw new UnauthorizedOperationException("Authentication required");
        }
        try {
            return UUID.fromString(auth.getName());
        } catch (IllegalArgumentException ex) {
            throw new UnauthorizedOperationException("Invalid authenticated user identifier");
        }
    }

    public boolean isSuperAdmin(UUID userId) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM user_role_assignments ura
                JOIN roles r ON r.id = ura.role_id
                JOIN users u ON u.id = ura.user_id
                WHERE ura.user_id = ?
                  AND u.status = 'ACTIVE'
                  AND u.deleted_at IS NULL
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

    public void requireClubAccess(Authentication auth, UUID clubId, UUID organizationId) {
        UUID userId = currentUserId(auth);
        if (isSuperAdmin(userId)) {
            return;
        }
        Integer clubCount = jdbcTemplate.queryForObject(
                """
                SELECT (
                    SELECT COUNT(*) FROM club_memberships cm
                    WHERE cm.club_id = ? AND cm.user_id = ? AND cm.status = 'ACTIVE'
                ) + (
                    SELECT COUNT(*) FROM user_role_assignments ura
                    WHERE ura.club_id = ? AND ura.user_id = ?
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                )
                """,
                Integer.class,
                clubId, userId, clubId, userId
        );
        if (clubCount != null && clubCount > 0) {
            return;
        }
        requireOrganizationAccess(auth, organizationId);
    }

    public void requireTeamAccess(Authentication auth, UUID teamId, UUID clubId, UUID organizationId) {
        UUID userId = currentUserId(auth);
        if (isSuperAdmin(userId)) {
            return;
        }
        Integer teamCount = jdbcTemplate.queryForObject(
                """
                SELECT (
                    SELECT COUNT(*) FROM team_memberships tm
                    WHERE tm.team_id = ? AND tm.user_id = ? AND tm.status = 'ACTIVE'
                ) + (
                    SELECT COUNT(*) FROM user_role_assignments ura
                    WHERE ura.team_id = ? AND ura.user_id = ?
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                )
                """,
                Integer.class,
                teamId, userId, teamId, userId
        );
        if (teamCount != null && teamCount > 0) {
            return;
        }
        requireClubAccess(auth, clubId, organizationId);
    }

    public void requireAthleteAccess(Authentication auth, UUID athleteId) {
        UUID userId = currentUserId(auth);
        if (isSuperAdmin(userId)) {
            return;
        }
        Integer selfLinked = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM athlete_user_links WHERE athlete_id = ? AND user_id = ?",
                Integer.class,
                athleteId, userId
        );
        if (selfLinked != null && selfLinked > 0) {
            return;
        }
        Integer boundCount = jdbcTemplate.queryForObject(
                """
                SELECT (
                    SELECT COUNT(*) FROM athlete_registrations ar
                    WHERE ar.athlete_id = ? AND ar.status IN ('PENDING', 'APPROVED')
                ) + (
                    SELECT COUNT(*) FROM player_contracts pc
                    WHERE pc.athlete_id = ? AND pc.contract_status = 'ACTIVE'
                )
                """,
                Integer.class,
                athleteId, athleteId
        );
        if (boundCount == null || boundCount == 0) {
            throw new UnauthorizedOperationException("Athlete is not bound to any active registration or contract");
        }
        Integer authorizedCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM (
                    SELECT t.id AS team_id, c.id AS club_id, c.organization_id
                    FROM teams t
                    JOIN clubs c ON c.id = t.club_id
                    WHERE t.id IN (
                        SELECT team_id FROM athlete_registrations WHERE athlete_id = ? AND status IN ('PENDING', 'APPROVED')
                        UNION
                        SELECT team_id FROM player_contracts WHERE athlete_id = ? AND contract_status = 'ACTIVE'
                    )
                ) target
                WHERE EXISTS (
                    SELECT 1 FROM team_memberships tm WHERE tm.team_id = target.team_id AND tm.user_id = ? AND tm.status = 'ACTIVE'
                ) OR EXISTS (
                    SELECT 1 FROM club_memberships cm WHERE cm.club_id = target.club_id AND cm.user_id = ? AND cm.status = 'ACTIVE'
                ) OR EXISTS (
                    SELECT 1 FROM organization_memberships om WHERE om.organization_id = target.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE'
                ) OR EXISTS (
                    SELECT 1 FROM user_role_assignments ura
                    WHERE ura.user_id = ?
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                      AND (ura.team_id = target.team_id OR ura.club_id = target.club_id OR ura.organization_id = target.organization_id)
                )
                """,
                Integer.class,
                athleteId, athleteId, userId, userId, userId, userId
        );
        if (authorizedCount == null || authorizedCount == 0) {
            throw new UnauthorizedOperationException("Access denied to athlete record");
        }
    }

    public boolean isSuperAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return false;
        }
        return isSuperAdmin(currentUserId(auth));
    }

    public boolean hasRole(String roleCode) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return false;
        }
        UUID userId = currentUserId(auth);
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM user_role_assignments ura
                JOIN roles r ON r.id = ura.role_id
                JOIN users u ON u.id = ura.user_id
                WHERE ura.user_id = ?
                  AND u.status = 'ACTIVE'
                  AND u.deleted_at IS NULL
                  AND r.code = ?
                  AND (ura.expires_at IS NULL OR ura.expires_at > now())
                """,
                Integer.class,
                userId, roleCode
        );
        return count != null && count > 0;
    }

    public void requireClubAccess(UUID clubId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            throw new UnauthorizedOperationException("Authentication required");
        }
        List<UUID> orgIds = jdbcTemplate.queryForList(
                "SELECT organization_id FROM clubs WHERE id = ?", UUID.class, clubId);
        if (orgIds.isEmpty()) {
            throw new ResourceNotFoundException("Club not found");
        }
        requireClubAccess(auth, clubId, orgIds.get(0));
    }

    public void requireLeagueOrSuperAdmin() {
        if (!isSuperAdmin() && !hasRole("LEAGUE_ADMIN")) {
            throw new UnauthorizedOperationException("Only SUPER_ADMIN or LEAGUE_ADMIN is authorized");
        }
    }

    public Set<UUID> authorizedLeagueIds() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return Set.of();
        }
        UUID userId = currentUserId(auth);
        List<UUID> ids = jdbcTemplate.queryForList(
                """
                SELECT league_id FROM league_memberships
                WHERE user_id = ? AND status = 'ACTIVE'
                UNION
                SELECT ura.league_id FROM user_role_assignments ura
                WHERE ura.user_id = ? AND ura.league_id IS NOT NULL
                  AND (ura.expires_at IS NULL OR ura.expires_at > now())
                UNION
                SELECT l.id FROM leagues l
                WHERE l.organization_id IN (
                    SELECT om.organization_id FROM organization_memberships om
                    WHERE om.user_id = ? AND om.membership_status = 'ACTIVE'
                    UNION
                    SELECT ura.organization_id FROM user_role_assignments ura
                    WHERE ura.user_id = ? AND ura.organization_id IS NOT NULL
                      AND (ura.expires_at IS NULL OR ura.expires_at > now())
                )
                """,
                UUID.class,
                userId, userId, userId, userId
        );
        return new HashSet<>(ids);
    }
}
