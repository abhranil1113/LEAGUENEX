package com.leaguenex.identity.application;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists login attempts in an independent transaction so failed attempts
 * are not rolled back when authentication throws an exception.
 */
@Service
public class LoginAttemptRecorder {

    private final JdbcTemplate jdbcTemplate;

    public LoginAttemptRecorder(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            String email,
            UUID userId,
            String ipAddress,
            String userAgent,
            boolean success,
            String failureReason
    ) {
        jdbcTemplate.update(
                "INSERT INTO login_attempts (email, user_id, ip_address, user_agent, success, failure_reason) VALUES (?, ?, ?::inet, ?, ?, ?)",
                email, userId, ipAddress, userAgent, success, failureReason
        );
    }
}
