package com.leaguenex.common.websocket;

import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.identity.infrastructure.JwtService;
import io.jsonwebtoken.Claims;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

@Service
public class WebSocketAuthorizationService {

    private final JwtService jwtService;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public WebSocketAuthorizationService(
            JwtService jwtService,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.jwtService = jwtService;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    public Authentication authenticateJwt(String token) {
        if (token == null || token.isBlank()) {
            throw new AccessDeniedException("Missing JWT token");
        }
        try {
            Claims claims = jwtService.parseToken(token.trim());
            String userId = claims.getSubject();
            UUID.fromString(userId);
            List<GrantedAuthority> authorities = new ArrayList<>();
            Object rolesObj = claims.get("roles");
            if (rolesObj instanceof List<?> roles) {
                for (Object role : roles) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                }
            }
            Object permsObj = claims.get("permissions");
            if (permsObj instanceof List<?> perms) {
                for (Object perm : perms) {
                    authorities.add(new SimpleGrantedAuthority(String.valueOf(perm)));
                }
            }
            return new UsernamePasswordAuthenticationToken(userId, null, authorities);
        } catch (Exception ex) {
            throw new AccessDeniedException("Invalid or expired JWT token");
        }
    }

    public void requireMatchReadAccess(Authentication auth, UUID matchId) {
        requireAuthority(auth, "LEAGUE_READ");
        requireScopedMatchAccess(auth, matchId);
    }

    public void requireMatchOperateAccess(Authentication auth, UUID matchId) {
        requireAuthority(auth, "MATCH_OPERATE");
        requireScopedMatchAccess(auth, matchId);
    }

    public void requireCompetitionReadAccess(Authentication auth, UUID competitionId) {
        requireAuthority(auth, "LEAGUE_READ");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT l.id AS league_id, l.organization_id
                FROM competitions c
                JOIN leagues l ON l.id = c.league_id
                WHERE c.id = ?
                """,
                competitionId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Competition not found: " + competitionId);
        }
        UUID leagueId = (UUID) rows.getFirst().get("league_id");
        UUID orgId = (UUID) rows.getFirst().get("organization_id");
        scopedAccessService.requireLeagueAccess(auth, leagueId, orgId);
    }

    public void requireLeagueReadAccess(Authentication auth, UUID leagueId) {
        requireAuthority(auth, "LEAGUE_READ");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT organization_id FROM leagues WHERE id = ?",
                leagueId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("League not found: " + leagueId);
        }
        UUID orgId = (UUID) rows.getFirst().get("organization_id");
        scopedAccessService.requireLeagueAccess(auth, leagueId, orgId);
    }

    private void requireScopedMatchAccess(Authentication auth, UUID matchId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT l.id AS league_id, l.organization_id
                FROM matches m
                JOIN competitions c ON c.id = m.competition_id
                JOIN leagues l ON l.id = c.league_id
                WHERE m.id = ?
                """,
                matchId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Match not found: " + matchId);
        }
        UUID leagueId = (UUID) rows.getFirst().get("league_id");
        UUID orgId = (UUID) rows.getFirst().get("organization_id");
        scopedAccessService.requireLeagueAccess(auth, leagueId, orgId);
    }

    private void requireAuthority(Authentication auth, String authority) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }
        boolean has = auth.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
        if (!has) {
            throw new AccessDeniedException("Missing required authority: " + authority);
        }
    }
}
