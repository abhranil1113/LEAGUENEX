package com.leaguenex.common.search;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.search.SearchDtos.SearchResponse;
import com.leaguenex.common.search.SearchDtos.SearchResultItem;
import com.leaguenex.identity.application.ScopedAccessService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SearchService {

    private static final int MIN_QUERY_LENGTH = 2;
    private static final int MAX_QUERY_LENGTH = 100;
    private static final int MAX_PAGE_SIZE = 50;

    private static final Map<String, String> TYPE_PERMISSIONS = Map.of(
            "athletes", "ATHLETE_READ",
            "clubs", "CLUB_READ",
            "teams", "CLUB_READ",
            "leagues", "LEAGUE_READ"
    );

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "name", "name ASC, created_at DESC",
            "createdat", "created_at DESC, name ASC",
            "created_at", "created_at DESC, name ASC"
    );

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public SearchService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @Transactional(readOnly = true)
    public SearchResponse search(
            Authentication auth,
            String query,
            String typesParam,
            UUID organizationId,
            int page,
            int size,
            String sort
    ) {
        String normalizedQuery = validateQuery(query);
        List<String> requestedTypes = resolveAndAuthorizeTypes(auth, typesParam);
        String orderBy = resolveOrderBy(sort);

        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE);

        if (organizationId != null) {
            scopedAccessService.requireOrganizationAccess(auth, organizationId);
        }

        UUID userId = scopedAccessService.currentUserId(auth);
        boolean superAdmin = scopedAccessService.isSuperAdmin(userId);
        String likeContains = "%" + escapeLike(normalizedQuery.toLowerCase(Locale.ROOT)) + "%";
        String likePrefix = escapeLike(normalizedQuery.toLowerCase(Locale.ROOT)) + "%";

        List<String> unionParts = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        for (String type : requestedTypes) {
            switch (type) {
                case "athletes" -> appendAthletesQuery(unionParts, params, userId, superAdmin, organizationId, likePrefix, likeContains);
                case "clubs" -> appendClubsQuery(unionParts, params, userId, superAdmin, organizationId, likeContains);
                case "teams" -> appendTeamsQuery(unionParts, params, userId, superAdmin, organizationId, likeContains);
                case "leagues" -> appendLeaguesQuery(unionParts, params, userId, superAdmin, organizationId, likeContains);
                default -> throw new BusinessRuleException("Unsupported search type: " + type);
            }
        }

        String combinedSql = String.join(" UNION ALL ", unionParts);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM (" + combinedSql + ") s",
                Long.class,
                params.toArray()
        );
        long totalCount = total != null ? total : 0L;

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add((long) safePage * safeSize);

        List<SearchResultItem> items = jdbcTemplate.query(
                "SELECT id, type, name, slug, status, organization_id, created_at FROM (" + combinedSql
                        + ") s ORDER BY " + orderBy + " LIMIT ? OFFSET ?",
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new SearchResultItem(
                            rs.getObject("id", UUID.class),
                            rs.getString("type"),
                            rs.getString("name"),
                            rs.getString("slug"),
                            rs.getString("status"),
                            rs.getObject("organization_id", UUID.class),
                            ts != null ? ts.toInstant() : Instant.EPOCH
                    );
                },
                pageParams.toArray()
        );

        return new SearchResponse(
                normalizedQuery,
                requestedTypes,
                PageResponse.from(new PageImpl<>(items, PageRequest.of(safePage, safeSize), totalCount))
        );
    }

    private void appendAthletesQuery(
            List<String> unionParts,
            List<Object> params,
            UUID userId,
            boolean superAdmin,
            UUID organizationId,
            String likePrefix,
            String likeContains
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.id,
                       'ATHLETE' AS type,
                       COALESCE(NULLIF(a.display_name, ''), a.first_name || ' ' || a.last_name) AS name,
                       NULL::text AS slug,
                       a.status,
                       NULL::uuid AS organization_id,
                       a.created_at
                FROM athletes a
                WHERE (lower(a.last_name) LIKE ? ESCAPE '\\'
                   OR lower(a.first_name) LIKE ? ESCAPE '\\'
                   OR lower(COALESCE(a.display_name, '')) LIKE ? ESCAPE '\\')
                """);
        params.add(likePrefix);
        params.add(likePrefix);
        params.add(likeContains);

        if (organizationId != null) {
            sql.append("""
                    AND EXISTS (
                        SELECT 1 FROM athlete_registrations ar
                        JOIN teams t ON t.id = ar.team_id
                        JOIN clubs c ON c.id = t.club_id
                        WHERE ar.athlete_id = a.id AND c.organization_id = ?
                          AND ar.status IN ('PENDING', 'APPROVED')
                    )
                    """);
            params.add(organizationId);
        }

        if (!superAdmin) {
            sql.append("""
                    AND (
                        EXISTS (SELECT 1 FROM athlete_user_links aul WHERE aul.athlete_id = a.id AND aul.user_id = ?)
                        OR EXISTS (
                            SELECT 1 FROM athlete_registrations ar
                            JOIN teams t ON t.id = ar.team_id
                            JOIN clubs c ON c.id = t.club_id
                            WHERE ar.athlete_id = a.id AND ar.status IN ('PENDING', 'APPROVED')
                              AND (
                                  EXISTS (SELECT 1 FROM team_memberships tm WHERE tm.team_id = t.id AND tm.user_id = ? AND tm.status = 'ACTIVE')
                                  OR EXISTS (SELECT 1 FROM club_memberships cm WHERE cm.club_id = c.id AND cm.user_id = ? AND cm.status = 'ACTIVE')
                                  OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = c.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                                  OR EXISTS (SELECT 1 FROM user_role_assignments ura WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now()) AND (ura.team_id = t.id OR ura.club_id = c.id OR ura.organization_id = c.organization_id))
                              )
                        )
                    )
                    """);
            params.add(userId);
            params.add(userId);
            params.add(userId);
            params.add(userId);
            params.add(userId);
        }

        unionParts.add(sql.toString());
    }

    private void appendClubsQuery(
            List<String> unionParts,
            List<Object> params,
            UUID userId,
            boolean superAdmin,
            UUID organizationId,
            String likeContains
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT c.id,
                       'CLUB' AS type,
                       c.name,
                       c.slug,
                       c.status,
                       c.organization_id,
                       c.created_at
                FROM clubs c
                WHERE (lower(c.name) LIKE ? ESCAPE '\\'
                   OR lower(c.slug) LIKE ? ESCAPE '\\'
                   OR lower(COALESCE(c.short_name, '')) LIKE ? ESCAPE '\\')
                """);
        params.add(likeContains);
        params.add(likeContains);
        params.add(likeContains);

        if (organizationId != null) {
            sql.append(" AND c.organization_id = ? ");
            params.add(organizationId);
        }
        if (!superAdmin) {
            sql.append("""
                    AND (
                        EXISTS (SELECT 1 FROM club_memberships cm WHERE cm.club_id = c.id AND cm.user_id = ? AND cm.status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = c.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM user_role_assignments ura WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now()) AND (ura.club_id = c.id OR ura.organization_id = c.organization_id))
                    )
                    """);
            params.add(userId);
            params.add(userId);
            params.add(userId);
        }

        unionParts.add(sql.toString());
    }

    private void appendTeamsQuery(
            List<String> unionParts,
            List<Object> params,
            UUID userId,
            boolean superAdmin,
            UUID organizationId,
            String likeContains
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.id,
                       'TEAM' AS type,
                       t.name,
                       NULL::text AS slug,
                       t.status,
                       c.organization_id,
                       t.created_at
                FROM teams t
                JOIN clubs c ON c.id = t.club_id
                WHERE lower(t.name) LIKE ? ESCAPE '\\'
                """);
        params.add(likeContains);

        if (organizationId != null) {
            sql.append(" AND c.organization_id = ? ");
            params.add(organizationId);
        }
        if (!superAdmin) {
            sql.append("""
                    AND (
                        EXISTS (SELECT 1 FROM team_memberships tm WHERE tm.team_id = t.id AND tm.user_id = ? AND tm.status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM club_memberships cm WHERE cm.club_id = c.id AND cm.user_id = ? AND cm.status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = c.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM user_role_assignments ura WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now()) AND (ura.team_id = t.id OR ura.club_id = c.id OR ura.organization_id = c.organization_id))
                    )
                    """);
            params.add(userId);
            params.add(userId);
            params.add(userId);
            params.add(userId);
        }

        unionParts.add(sql.toString());
    }

    private void appendLeaguesQuery(
            List<String> unionParts,
            List<Object> params,
            UUID userId,
            boolean superAdmin,
            UUID organizationId,
            String likeContains
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT l.id,
                       'LEAGUE' AS type,
                       l.name,
                       l.slug,
                       l.status,
                       l.organization_id,
                       l.created_at
                FROM leagues l
                WHERE (lower(l.name) LIKE ? ESCAPE '\\' OR lower(l.slug) LIKE ? ESCAPE '\\')
                """);
        params.add(likeContains);
        params.add(likeContains);

        if (organizationId != null) {
            sql.append(" AND l.organization_id = ? ");
            params.add(organizationId);
        }
        if (!superAdmin) {
            sql.append("""
                    AND (
                        EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                        OR EXISTS (SELECT 1 FROM user_role_assignments ura WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now()) AND (ura.league_id = l.id OR ura.organization_id = l.organization_id))
                    )
                    """);
            params.add(userId);
            params.add(userId);
            params.add(userId);
        }

        unionParts.add(sql.toString());
    }

    private String validateQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new BusinessRuleException("Search query parameter 'q' is required");
        }
        String trimmed = query.trim();
        if (trimmed.length() < MIN_QUERY_LENGTH || trimmed.length() > MAX_QUERY_LENGTH) {
            throw new BusinessRuleException("Search query must be between 2 and 100 characters");
        }
        return trimmed;
    }

    private List<String> resolveAndAuthorizeTypes(Authentication auth, String typesParam) {
        Set<String> resolved = new LinkedHashSet<>();
        if (typesParam == null || typesParam.isBlank()) {
            for (Map.Entry<String, String> entry : TYPE_PERMISSIONS.entrySet()) {
                if (hasAuthority(auth, entry.getValue())) {
                    resolved.add(entry.getKey());
                }
            }
            if (resolved.isEmpty()) {
                throw new UnauthorizedOperationException("No search permissions granted for any entity type");
            }
            return List.copyOf(resolved);
        }

        for (String raw : typesParam.split(",")) {
            String type = raw.trim().toLowerCase(Locale.ROOT);
            if (type.isEmpty()) {
                continue;
            }
            String requiredPermission = TYPE_PERMISSIONS.get(type);
            if (requiredPermission == null) {
                throw new BusinessRuleException("Unsupported search type: " + raw.trim());
            }
            if (!hasAuthority(auth, requiredPermission)) {
                throw new UnauthorizedOperationException("Missing permission " + requiredPermission + " to search " + type);
            }
            resolved.add(type);
        }
        if (resolved.isEmpty()) {
            throw new BusinessRuleException("At least one valid search type must be specified");
        }
        return List.copyOf(resolved);
    }

    private String resolveOrderBy(String sort) {
        String key = (sort == null || sort.isBlank()) ? "name" : sort.trim().toLowerCase(Locale.ROOT);
        String orderBy = SORT_COLUMNS.get(key);
        if (orderBy == null) {
            throw new BusinessRuleException("Unsupported sort field: " + sort);
        }
        return orderBy;
    }

    private static boolean hasAuthority(Authentication auth, String permission) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> permission.equals(a.getAuthority()));
    }

    private static String escapeLike(String input) {
        return input.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
