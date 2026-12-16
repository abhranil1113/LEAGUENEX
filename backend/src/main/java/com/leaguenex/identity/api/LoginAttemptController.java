package com.leaguenex.identity.api;

import com.leaguenex.common.api.ApiResponse;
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
    public ApiResponse<List<Map<String, Object>>> listLoginAttempts(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String ip,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        String sql = """
                SELECT id, email, user_id, ip_address::text AS ip_address, user_agent, success, failure_reason, attempted_at
                FROM login_attempts
                WHERE (?::text IS NULL OR lower(email) = lower(?))
                  AND (?::text IS NULL OR ip_address::text = ?)
                  AND (?::boolean IS NULL OR success = ?)
                  AND (?::timestamptz IS NULL OR attempted_at >= ?)
                  AND (?::timestamptz IS NULL OR attempted_at <= ?)
                ORDER BY attempted_at DESC
                LIMIT 200
                """;
        return ApiResponse.ok(jdbcTemplate.queryForList(
                sql,
                email, email,
                ip, ip,
                success, success,
                from != null ? java.sql.Timestamp.from(from) : null,
                from != null ? java.sql.Timestamp.from(from) : null,
                to != null ? java.sql.Timestamp.from(to) : null,
                to != null ? java.sql.Timestamp.from(to) : null
        ));
    }
}
