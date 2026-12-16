package com.leaguenex.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {}

    public static final String STRONG_PASSWORD_REGEX =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,128}$";
    public static final String STRONG_PASSWORD_MESSAGE =
            "Password must be 8-128 characters and include uppercase, lowercase, digit, and special character";

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 128)
            @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MESSAGE) String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Size(max = 30) String phoneNumber
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            String deviceLabel
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record LogoutRequest(@NotBlank String refreshToken) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 128)
            @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MESSAGE) String newPassword
    ) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 128)
            @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MESSAGE) String newPassword
    ) {}

    public record UpdateProfileRequest(
            @Size(max = 100) String firstName,
            @Size(max = 100) String lastName,
            @Size(max = 30) String phoneNumber
    ) {}

    public record UserSummary(
            UUID id,
            String email,
            String firstName,
            String lastName,
            String phoneNumber,
            String status,
            List<String> roles,
            Instant lastLoginAt
    ) {}

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            UserSummary user
    ) {}

    public record SessionResponse(
            UUID id,
            String deviceLabel,
            Instant createdAt,
            Instant expiresAt
    ) {}

    public record UserPreferencesDto(
            String locale,
            String timezone,
            boolean notificationEmail,
            boolean notificationInApp,
            Map<String, Object> notificationTypes,
            String theme
    ) {}
}
