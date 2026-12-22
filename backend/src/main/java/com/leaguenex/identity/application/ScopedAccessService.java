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
}
