package com.leaguenex.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.AuthService;
import com.leaguenex.identity.domain.RefreshToken;
import com.leaguenex.identity.domain.User;
import com.leaguenex.identity.dto.AuthDtos.AuthResponse;
import com.leaguenex.identity.dto.AuthDtos.LoginRequest;
import com.leaguenex.identity.dto.AuthDtos.RegisterRequest;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.identity.infrastructure.RefreshTokenRepository;
import com.leaguenex.identity.infrastructure.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private com.leaguenex.identity.application.PasswordResetTokenDelivery passwordResetTokenDelivery;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("test-secret-key-at-least-32-bytes-long-for-hmac-sha256", 900_000L);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtService,
                jdbcTemplate,
                passwordResetTokenDelivery,
                604_800_000L
        );
    }

    @Test
    void registerHashesPasswordAndIssuesTokens() {
        RegisterRequest req = new RegisterRequest("User@Example.com", "StrongPass123", "Alex", "Morgan", null);
        when(userRepository.existsActiveByEmail("user@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jdbcTemplate.queryForList(anyString(), org.mockito.ArgumentMatchers.eq(String.class), any()))
                .thenReturn(List.of());

        AuthResponse res = authService.register(req);

        assertThat(res.accessToken()).isNotBlank();
        assertThat(res.refreshToken()).isNotBlank();
        assertThat(res.user().email()).isEqualTo("user@example.com");
        assertThat(res.user().status()).isEqualTo("ACTIVE");
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest req = new RegisterRequest("dup@example.com", "StrongPass123", "Alex", "Morgan", null);
        when(userRepository.existsActiveByEmail("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void loginRejectsInvalidPassword() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("user@example.com");
        user.setPasswordHash(passwordEncoder.encode("CorrectPass123"));
        user.setStatus("ACTIVE");
        when(userRepository.findActiveByEmail("user@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("user@example.com", "WrongPass", null), "127.0.0.1", "JUnit"))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void refreshRotatesToken() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setEmail("user@example.com");
        user.setFirstName("Alex");
        user.setLastName("Morgan");
        user.setStatus("ACTIVE");

        RefreshToken existing = new RefreshToken();
        existing.setUserId(userId);
        existing.setExpiresAt(Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(existing))
                .thenReturn(Optional.of(new RefreshToken()));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), org.mockito.ArgumentMatchers.eq(String.class), any()))
                .thenReturn(List.of("ATHLETE"));

        AuthResponse res = authService.refresh("raw-refresh-token");

        assertThat(res.accessToken()).isNotBlank();
        assertThat(existing.getRevokedAt()).isNotNull();
    }
}
