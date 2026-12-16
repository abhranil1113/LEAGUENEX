package com.leaguenex.identity.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.identity.application.AuthService;
import com.leaguenex.identity.dto.AuthDtos.AuthResponse;
import com.leaguenex.identity.dto.AuthDtos.ChangePasswordRequest;
import com.leaguenex.identity.dto.AuthDtos.ForgotPasswordRequest;
import com.leaguenex.identity.dto.AuthDtos.LoginRequest;
import com.leaguenex.identity.dto.AuthDtos.LogoutRequest;
import com.leaguenex.identity.dto.AuthDtos.RefreshRequest;
import com.leaguenex.identity.dto.AuthDtos.RegisterRequest;
import com.leaguenex.identity.dto.AuthDtos.ResetPasswordRequest;
import com.leaguenex.identity.dto.AuthDtos.SessionResponse;
import com.leaguenex.identity.dto.AuthDtos.UpdateProfileRequest;
import com.leaguenex.identity.dto.AuthDtos.UserPreferencesDto;
import com.leaguenex.identity.dto.AuthDtos.UserSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Email/password signup, login, refresh, sessions, and preferences")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @SecurityRequirements
    @Operation(summary = "Register user", description = "Creates an active user account and returns access + refresh tokens")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse auth = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                .body(ApiResponse.ok("Registration successful", auth));
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Login", description = "Authenticates email/password with rate limiting and issues JWT + refresh token")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String ip = httpRequest.getRemoteAddr();
        String userAgent = httpRequest.getHeader("User-Agent");
        AuthResponse auth = authService.login(request, ip, userAgent);
        return ResponseEntity.ok()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                .body(ApiResponse.ok(auth));
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Refresh access token", description = "Rotates refresh token atomically with reuse detection")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(@Valid @RequestBody RefreshRequest request) {
        AuthResponse auth = authService.refresh(request.refreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.accessToken())
                .body(ApiResponse.ok(auth));
    }

    @PostMapping("/logout")
    @SecurityRequirements
    @Operation(summary = "Logout", description = "Revokes the supplied refresh token")
    public ApiResponse<Void> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request.refreshToken());
        return ApiResponse.okMessage("Logged out");
    }

    @PostMapping("/forgot-password")
    @SecurityRequirements
    @Operation(summary = "Request password reset", description = "Generates an out-of-band password reset token without enumerating accounts")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
        authService.forgotPassword(request.email(), httpRequest.getRemoteAddr());
        return ApiResponse.okMessage("If the email exists, a reset token has been generated");
    }

    @PostMapping("/reset-password")
    @SecurityRequirements
    @Operation(summary = "Reset password", description = "Consumes a valid reset token atomically and revokes all active sessions")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request.token(), request.newPassword());
        return ApiResponse.okMessage("Password reset successful");
    }

    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(Authentication auth, @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(UUID.fromString(auth.getName()), request);
        return ApiResponse.okMessage("Password changed");
    }

    @GetMapping("/me")
    public ApiResponse<UserSummary> me(Authentication auth) {
        return ApiResponse.ok(authService.getProfile(UUID.fromString(auth.getName())));
    }

    @PatchMapping("/me")
    public ApiResponse<UserSummary> updateMe(Authentication auth, @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok(authService.updateProfile(UUID.fromString(auth.getName()), request));
    }

    @GetMapping("/sessions")
    public ApiResponse<List<SessionResponse>> sessions(Authentication auth) {
        return ApiResponse.ok(authService.listSessions(UUID.fromString(auth.getName())));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> revokeSession(Authentication auth, @PathVariable UUID sessionId) {
        authService.revokeSession(UUID.fromString(auth.getName()), sessionId);
        return ApiResponse.okMessage("Session revoked");
    }

    @DeleteMapping("/sessions")
    public ApiResponse<Void> revokeAllSessions(Authentication auth) {
        authService.revokeAllSessions(UUID.fromString(auth.getName()));
        return ApiResponse.okMessage("All sessions revoked");
    }

    @GetMapping("/me/preferences")
    public ApiResponse<UserPreferencesDto> getPreferences(Authentication auth) {
        return ApiResponse.ok(authService.getPreferences(UUID.fromString(auth.getName())));
    }

    @PutMapping("/me/preferences")
    public ApiResponse<UserPreferencesDto> updatePreferences(Authentication auth, @RequestBody UserPreferencesDto request) {
        return ApiResponse.ok(authService.updatePreferences(UUID.fromString(auth.getName()), request));
    }
}
