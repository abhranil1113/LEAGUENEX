package com.leaguenex.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.api.UserController;
import com.leaguenex.identity.api.UserController.RoleAssignmentRequest;
import com.leaguenex.identity.application.AuthService;
import com.leaguenex.identity.application.LoginAttemptRecorder;
import com.leaguenex.identity.application.PasswordResetTokenDelivery;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.identity.domain.RefreshToken;
import com.leaguenex.identity.domain.User;
import com.leaguenex.identity.dto.AuthDtos.AuthResponse;
import com.leaguenex.identity.dto.AuthDtos.ChangePasswordRequest;
import com.leaguenex.identity.dto.AuthDtos.LoginRequest;
import com.leaguenex.identity.dto.AuthDtos.RegisterRequest;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.identity.infrastructure.RefreshTokenRepository;
import com.leaguenex.identity.infrastructure.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthSecurityRegressionTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PasswordResetTokenDelivery passwordResetTokenDelivery;
    @Mock
    private LoginAttemptRecorder loginAttemptRecorder;
    @Mock
    private ScopedAccessService scopedAccessService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;
    private UserController userController;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("0123456789abcdef0123456789abcdef0123456789abcdef", 900000L);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtService,
                jdbcTemplate,
                passwordResetTokenDelivery,
                loginAttemptRecorder,
                604800000L
        );
        userController = new UserController(userRepository, jdbcTemplate, scopedAccessService);
    }

    @Test
    void revokedRefreshTokenTriggersReuseDetectionAndRevokesAllSessions() {
        UUID userId = UUID.randomUUID();
        RefreshToken revoked = new RefreshToken();
        revoked.setUserId(userId);
        revoked.setRevokedAt(Instant.now().minusSeconds(60));
        revoked.setExpiresAt(Instant.now().plusSeconds(3600));
        when(refreshTokenRepository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> authService.refresh("reused-refresh-token"))
                .isInstanceOf(UnauthorizedOperationException.class)
                .hasMessageContaining("reuse");

        verify(refreshTokenRepository).revokeAllForUser(eq(userId), any(Instant.class));
    }

    @Test
    void changePasswordRevokesAllActiveRefreshTokens() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setPasswordHash(passwordEncoder.encode("OldPass@123"));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        authService.changePassword(userId, new ChangePasswordRequest("OldPass@123", "NewPass@456"));

        verify(userRepository).save(user);
        verify(refreshTokenRepository).revokeAllForUser(eq(userId), any(Instant.class));
    }

    @Test
    void resetPasswordConsumesTokenAndRevokesSessions() {
        UUID userId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setPasswordHash(passwordEncoder.encode("OldPass@123"));
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("FOR UPDATE"), anyString()))
                .thenReturn(List.of(Map.of("id", tokenId, "user_id", userId)));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        authService.resetPassword("raw-reset-token", "ResetPass@789");

        verify(jdbcTemplate).update("UPDATE password_reset_tokens SET consumed_at = now() WHERE id = ?", tokenId);
        verify(refreshTokenRepository).revokeAllForUser(eq(userId), any(Instant.class));
        assertThat(passwordEncoder.matches("ResetPass@789", user.getPasswordHash())).isTrue();
    }

    @Test
    void loginRateLimitBlocksAfterTenRecentFailures() {
        when(jdbcTemplate.queryForObject(
                org.mockito.ArgumentMatchers.contains("FROM login_attempts"),
                eq(Integer.class),
                eq("user@leaguenex.local"),
                eq("user@leaguenex.local"),
                eq("127.0.0.1"),
                eq("127.0.0.1")
        )).thenReturn(10);

        assertThatThrownBy(() -> authService.login(new LoginRequest("user@leaguenex.local", "Pass@123", null), "127.0.0.1", "JUnit"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Too many failed login attempts");
    }

    @Test
    void nonSuperAdminCannotAssignSuperAdminRole() {
        UUID callerId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        Authentication auth = new UsernamePasswordAuthenticationToken(callerId.toString(), null, List.of());
        when(scopedAccessService.currentUserId(auth)).thenReturn(callerId);
        when(scopedAccessService.isSuperAdmin(callerId)).thenReturn(false);

        assertThatThrownBy(() -> userController.assignRole(
                auth, targetId, new RoleAssignmentRequest("SUPER_ADMIN", null, null, null, null, null)))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void registerAssignsDefaultAthleteRoleAndNotSuperAdmin() {
        UUID newUserId = UUID.randomUUID();
        when(userRepository.existsActiveByEmail("new@leaguenex.local")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(newUserId);
            return u;
        });
        when(jdbcTemplate.update(org.mockito.ArgumentMatchers.contains("'ATHLETE'"), eq(newUserId))).thenReturn(1);
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("r.code"), eq(String.class), eq(newUserId)))
                .thenReturn(List.of("ATHLETE"));
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("p.code"), eq(String.class), eq(newUserId)))
                .thenReturn(List.of("ATHLETE_READ", "ANALYTICS_READ"));

        AuthResponse res = authService.register(new RegisterRequest(
                "new@leaguenex.local", "StrongPass@123", "New", "Athlete", null));

        verify(jdbcTemplate).update(
                org.mockito.ArgumentMatchers.contains("'ATHLETE'"),
                eq(newUserId)
        );
        assertThat(res.user().roles()).containsExactly("ATHLETE");
        assertThat(res.user().roles()).doesNotContain("SUPER_ADMIN");
    }

    @Test
    void failedLoginRecordsAttemptViaSeparateRecorderBeforeThrowing() {
        when(jdbcTemplate.queryForObject(
                org.mockito.ArgumentMatchers.contains("FROM login_attempts"),
                eq(Integer.class),
                eq("user@leaguenex.local"),
                eq("user@leaguenex.local"),
                eq("127.0.0.1"),
                eq("127.0.0.1")
        )).thenReturn(2);
        when(userRepository.findActiveByEmail("user@leaguenex.local")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("user@leaguenex.local", "Wrong@123", null), "127.0.0.1", "JUnit"))
                .isInstanceOf(UnauthorizedOperationException.class);

        verify(loginAttemptRecorder).record("user@leaguenex.local", null, "127.0.0.1", "JUnit", false, "INVALID_CREDENTIALS");
    }
}
