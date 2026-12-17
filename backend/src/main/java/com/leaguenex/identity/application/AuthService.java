package com.leaguenex.identity.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.domain.RefreshToken;
import com.leaguenex.identity.domain.User;
import com.leaguenex.identity.dto.AuthDtos.AuthResponse;
import com.leaguenex.identity.dto.AuthDtos.ChangePasswordRequest;
import com.leaguenex.identity.dto.AuthDtos.LoginRequest;
import com.leaguenex.identity.dto.AuthDtos.RegisterRequest;
import com.leaguenex.identity.dto.AuthDtos.SessionResponse;
import com.leaguenex.identity.dto.AuthDtos.UpdateProfileRequest;
import com.leaguenex.identity.dto.AuthDtos.UserPreferencesDto;
import com.leaguenex.identity.dto.AuthDtos.UserSummary;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.identity.infrastructure.RefreshTokenRepository;
import com.leaguenex.identity.infrastructure.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordResetTokenDelivery passwordResetTokenDelivery;
    private final LoginAttemptRecorder loginAttemptRecorder;
    private final long refreshTokenExpirationMs;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JdbcTemplate jdbcTemplate,
            PasswordResetTokenDelivery passwordResetTokenDelivery,
            @Value("${leaguenex.security.jwt.refresh-token-expiration-ms:604800000}") long refreshTokenExpirationMs
    ) {
        this(userRepository, refreshTokenRepository, passwordEncoder, jwtService, jdbcTemplate,
                passwordResetTokenDelivery, new LoginAttemptRecorder(jdbcTemplate), refreshTokenExpirationMs);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JdbcTemplate jdbcTemplate,
            PasswordResetTokenDelivery passwordResetTokenDelivery,
            LoginAttemptRecorder loginAttemptRecorder,
            @Value("${leaguenex.security.jwt.refresh-token-expiration-ms:604800000}") long refreshTokenExpirationMs
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jdbcTemplate = jdbcTemplate;
        this.passwordResetTokenDelivery = passwordResetTokenDelivery;
        this.loginAttemptRecorder = loginAttemptRecorder;
        this.refreshTokenExpirationMs = refreshTokenExpirationMs;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsActiveByEmail(normalizedEmail)) {
            throw new BusinessRuleException("Email is already registered");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhoneNumber(request.phoneNumber());
        user.setStatus("ACTIVE");
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        jdbcTemplate.update(
                "INSERT INTO user_preferences (user_id) VALUES (?) ON CONFLICT (user_id) DO NOTHING",
                user.getId()
        );

        // Public self-registration grants only the non-privileged ATHLETE onboarding role.
        int assigned = jdbcTemplate.update(
                """
                INSERT INTO user_role_assignments (user_id, role_id)
                SELECT ?, r.id FROM roles r WHERE r.code = 'ATHLETE'
                ON CONFLICT DO NOTHING
                """,
                user.getId()
        );
        if (assigned == 0) {
            throw new IllegalStateException("Default ATHLETE role is not configured");
        }

        return issueTokens(user, "signup");
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String ipAddress, String userAgent) {
        String normalizedEmail = request.email().trim().toLowerCase();
        enforceLoginRateLimit(normalizedEmail, ipAddress);
        User user = userRepository.findActiveByEmail(normalizedEmail).orElse(null);

        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            recordLoginAttempt(normalizedEmail, user != null ? user.getId() : null, ipAddress, userAgent, false, "INVALID_CREDENTIALS");
            throw new UnauthorizedOperationException("Invalid email or password");
        }

        if (!"ACTIVE".equals(user.getStatus())) {
            recordLoginAttempt(normalizedEmail, user.getId(), ipAddress, userAgent, false, "ACCOUNT_" + user.getStatus());
            throw new UnauthorizedOperationException("Account is not active");
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        recordLoginAttempt(normalizedEmail, user.getId(), ipAddress, userAgent, true, null);
        return issueTokens(user, request.deviceLabel());
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(sha256(rawRefreshToken))
                .orElseThrow(() -> new UnauthorizedOperationException("Invalid refresh token"));

        if (existing.getRevokedAt() != null) {
            // Reuse detection: revoke all active sessions for this user immediately
            refreshTokenRepository.revokeAllForUser(existing.getUserId(), Instant.now());
            throw new UnauthorizedOperationException("Refresh token reuse detected; all sessions revoked");
        }
        if (existing.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedOperationException("Refresh token expired");
        }

        User user = userRepository.findById(existing.getUserId())
                .filter(u -> u.getDeletedAt() == null && "ACTIVE".equals(u.getStatus()))
                .orElseThrow(() -> new UnauthorizedOperationException("User account unavailable"));

        AuthResponse response = issueTokens(user, existing.getDeviceLabel());
        RefreshToken replacement = refreshTokenRepository.findByTokenHash(sha256(response.refreshToken()))
                .orElseThrow();
        existing.setRevokedAt(Instant.now());
        existing.setReplacedById(replacement.getId());
        refreshTokenRepository.save(existing);
        return response;
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenRepository.findByTokenHash(sha256(rawRefreshToken)).ifPresent(rt -> {
            if (rt.getRevokedAt() == null) {
                rt.setRevokedAt(Instant.now());
                refreshTokenRepository.save(rt);
            }
        });
    }

    @Transactional
    public void forgotPassword(String email, String ipAddress) {
        String normalizedEmail = email.trim().toLowerCase();
        if (isPasswordResetRateLimited(normalizedEmail, ipAddress)) {
            return;
        }
        userRepository.findActiveByEmail(normalizedEmail).ifPresent(user -> {
            String rawToken = generateOpaqueToken();
            jdbcTemplate.update(
                    "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at, requested_ip) VALUES (?, ?, ?, ?::inet)",
                    user.getId(),
                    sha256(rawToken),
                    java.sql.Timestamp.from(Instant.now().plusSeconds(3600)),
                    ipAddress
            );
            passwordResetTokenDelivery.deliver(user.getId(), user.getEmail(), rawToken);
        });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        String tokenHash = sha256(rawToken);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, user_id FROM password_reset_tokens WHERE token_hash = ? AND consumed_at IS NULL AND expires_at > now() FOR UPDATE",
                tokenHash
        );
        if (rows.isEmpty()) {
            throw new BusinessRuleException("Invalid or expired password reset token");
        }
        UUID tokenId = (UUID) rows.getFirst().get("id");
        UUID userId = (UUID) rows.getFirst().get("user_id");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        jdbcTemplate.update("UPDATE password_reset_tokens SET consumed_at = now() WHERE id = ?", tokenId);
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new UnauthorizedOperationException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    @Transactional(readOnly = true)
    public UserSummary getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toSummary(user, loadRoleCodes(userId));
    }

    @Transactional
    public UserSummary updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (request.firstName() != null) user.setFirstName(request.firstName().trim());
        if (request.lastName() != null) user.setLastName(request.lastName().trim());
        if (request.phoneNumber() != null) user.setPhoneNumber(request.phoneNumber().trim());
        user = userRepository.save(user);
        return toSummary(user, loadRoleCodes(userId));
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listSessions(UUID userId) {
        return refreshTokenRepository.findByUserIdAndRevokedAtIsNullAndExpiresAtAfter(userId, Instant.now())
                .stream()
                .map(rt -> new SessionResponse(rt.getId(), rt.getDeviceLabel(), rt.getCreatedAt(), rt.getExpiresAt()))
                .toList();
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        RefreshToken rt = refreshTokenRepository.findById(sessionId)
                .filter(token -> token.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        rt.setRevokedAt(Instant.now());
        refreshTokenRepository.save(rt);
    }

    @Transactional
    public void revokeAllSessions(UUID userId) {
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    @Transactional(readOnly = true)
    public UserPreferencesDto getPreferences(UUID userId) {
        List<UserPreferencesDto> rows = jdbcTemplate.query(
                "SELECT locale, timezone, notification_email, notification_in_app, theme FROM user_preferences WHERE user_id = ?",
                (rs, rowNum) -> new UserPreferencesDto(
                        rs.getString("locale"),
                        rs.getString("timezone"),
                        rs.getBoolean("notification_email"),
                        rs.getBoolean("notification_in_app"),
                        Map.of(),
                        rs.getString("theme")
                ),
                userId
        );
        return rows.isEmpty()
                ? new UserPreferencesDto("en", "UTC", true, true, Map.of(), "SYSTEM")
                : rows.getFirst();
    }

    @Transactional
    public UserPreferencesDto updatePreferences(UUID userId, UserPreferencesDto dto) {
        jdbcTemplate.update(
                """
                INSERT INTO user_preferences (user_id, locale, timezone, notification_email, notification_in_app, theme)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET
                    locale = EXCLUDED.locale,
                    timezone = EXCLUDED.timezone,
                    notification_email = EXCLUDED.notification_email,
                    notification_in_app = EXCLUDED.notification_in_app,
                    theme = EXCLUDED.theme,
                    updated_at = now()
                """,
                userId,
                dto.locale() != null ? dto.locale() : "en",
                dto.timezone() != null ? dto.timezone() : "UTC",
                dto.notificationEmail(),
                dto.notificationInApp(),
                dto.theme() != null ? dto.theme() : "SYSTEM"
        );
        return getPreferences(userId);
    }

    private AuthResponse issueTokens(User user, String deviceLabel) {
        List<String> roles = loadRoleCodes(user.getId());
        List<String> permissions = loadPermissionCodes(user.getId());
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), roles, permissions);

        String rawRefreshToken = generateOpaqueToken();
        RefreshToken rt = new RefreshToken();
        rt.setUserId(user.getId());
        rt.setTokenHash(sha256(rawRefreshToken));
        rt.setExpiresAt(Instant.now().plusMillis(refreshTokenExpirationMs));
        rt.setDeviceLabel(deviceLabel);
        refreshTokenRepository.save(rt);

        return new AuthResponse(accessToken, rawRefreshToken, toSummary(user, roles));
    }

    private List<String> loadRoleCodes(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT r.code
                FROM user_role_assignments ura
                JOIN roles r ON r.id = ura.role_id
                WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now())
                """,
                String.class,
                userId
        );
    }

    private List<String> loadPermissionCodes(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT p.code
                FROM user_role_assignments ura
                JOIN role_permissions rp ON rp.role_id = ura.role_id
                JOIN permissions p ON p.id = rp.permission_id
                WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now())
                """,
                String.class,
                userId
        );
    }

    private void enforceLoginRateLimit(String email, String ipAddress) {
        Integer recentFailures = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM login_attempts
                WHERE success = false
                  AND attempted_at > GREATEST(
                      now() - interval '15 minutes',
                      COALESCE(
                          (SELECT MAX(attempted_at) FROM login_attempts WHERE lower(email) = lower(?) AND success = true),
                          to_timestamp(0)
                      )
                  )
                  AND (lower(email) = lower(?) OR (?::text IS NOT NULL AND ip_address::text = ?))
                """,
                Integer.class,
                email, email, ipAddress, ipAddress
        );
        if (recentFailures != null && recentFailures >= 10) {
            throw new BusinessRuleException("Too many failed login attempts. Please try again later.");
        }
    }

    private boolean isPasswordResetRateLimited(String email, String ipAddress) {
        Integer recentRequests = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM password_reset_tokens prt
                JOIN users u ON u.id = prt.user_id
                WHERE prt.created_at > now() - interval '15 minutes'
                  AND (lower(u.email) = lower(?) OR (?::text IS NOT NULL AND prt.requested_ip::text = ?))
                """,
                Integer.class,
                email, ipAddress, ipAddress
        );
        return recentRequests != null && recentRequests >= 5;
    }

    private void recordLoginAttempt(String email, UUID userId, String ip, String userAgent, boolean success, String failureReason) {
        loginAttemptRecorder.record(email, userId, ip, userAgent, success, failureReason);
    }

    private UserSummary toSummary(User user, List<String> roles) {
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhoneNumber(),
                user.getStatus(),
                roles,
                user.getLastLoginAt()
        );
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
