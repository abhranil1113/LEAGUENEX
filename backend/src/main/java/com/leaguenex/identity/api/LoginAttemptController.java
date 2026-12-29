package com.leaguenex.identity.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.api.PaginationUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit/login-attempts")
@PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
@Tag(name = "Identity Audit", description = "Login attempt audit endpoints")
public class LoginAttemptController {

    private final JdbcTemplate jdbcTemplate;

    public LoginAttemptController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public ApiResponse<PageResponse<Map<String, Object>>> listLoginAttempts(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = PaginationUtils.safePage(page);
        int safeSize = PaginationUtils.safeSize(size);
        java.sql.Timestamp fromTs = from != null ? java.sql.Timestamp.from(from) : null;
        java.sql.Timestamp toTs = to != null ? java.sql.Timestamp.from(to) : null;
        String whereClause = """
                FROM login_attempts
                WHERE (?::text IS NULL OR lower(email) = lower(?))
                  AND (?::text IS NULL OR ip_address::text = ?)
                  AND (?::boolean IS NULL OR success = ?)
                  AND (?::timestamptz IS NULL OR attempted_at >= ?)
                  AND (?::timestamptz IS NULL OR attempted_at <= ?)
                """;
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + whereClause,
                Long.class,
                email, email, ip, ip, success, success, fromTs, fromTs, toTs, toTs
        );
        long totalElements = total != null ? total : 0L;
        String sql = "SELECT id, email, user_id, ip_address::text AS ip_address, user_agent, success, failure_reason, attempted_at "
                + whereClause
                + " ORDER BY attempted_at DESC, id DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> content = jdbcTemplate.queryForList(
                sql,
                email, email, ip, ip, success, success, fromTs, fromTs, toTs, toTs,
                safeSize, (long) safePage * safeSize
        );
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        boolean first = safePage == 0;
        boolean last = totalPages == 0 || safePage >= totalPages - 1;
        return ApiResponse.ok(new PageResponse<>(
                content, safePage, safeSize, totalElements, totalPages,
                first, last, !last && totalPages > 0, safePage > 0 && totalPages > 0
        ));
    }
}
