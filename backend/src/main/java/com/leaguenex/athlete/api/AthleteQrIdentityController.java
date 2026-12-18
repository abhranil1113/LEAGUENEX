package com.leaguenex.athlete.api;

import com.leaguenex.athlete.application.AthleteQrIdentityService;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/athletes")
@Tag(name = "Athlete Provisioning & QR Identity", description = "Club-admin athlete provisioning, first-login reset, profile completion, QR identity, and banning")
public class AthleteQrIdentityController {

    private final AthleteQrIdentityService service;

    public AthleteQrIdentityController(AthleteQrIdentityService service) {
        this.service = service;
    }

    @PostMapping("/provision-account")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> provisionAccount(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.provisionAthleteAccount(auth, body)));
    }

    @PostMapping("/me/complete-password-reset")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeFirstLoginReset(
            Authentication auth, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.completeFirstLoginPasswordReset(auth, body.get("newPassword"))));
    }

    @PutMapping("/{athleteId}/complete-profile")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> completeProfile(
            Authentication auth, @PathVariable UUID athleteId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.completeProfile(auth, athleteId, body)));
    }

    @PostMapping("/{athleteId}/qr/generate")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateQr(
            Authentication auth, @PathVariable UUID athleteId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.generateQrIdentity(auth, athleteId)));
    }

    @GetMapping("/qr/verify/{qrToken}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyQrPublic(@PathVariable String qrToken) {
        return ResponseEntity.ok(ApiResponse.ok(service.verifyQrPublic(qrToken)));
    }

    @GetMapping("/qr/scan/{qrToken}")
    @PreAuthorize("hasAuthority('ATHLETE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> scanQrAuthenticated(
            Authentication auth, @PathVariable String qrToken) {
        return ResponseEntity.ok(ApiResponse.ok(service.scanQrAuthenticated(auth, qrToken)));
    }

    @PostMapping("/{athleteId}/qr/revoke")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> revokeQr(
            Authentication auth, @PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(service.revokeQr(auth, athleteId)));
    }

    @PostMapping("/{athleteId}/ban")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> banAthlete(
            Authentication auth, @PathVariable UUID athleteId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.banOrSuspendAthlete(auth, athleteId, body)));
    }

    @GetMapping("/{athleteId}/discipline-summary")
    @PreAuthorize("hasAuthority('ATHLETE_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDisciplineSummary(
            Authentication auth, @PathVariable UUID athleteId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getDisciplineSummary(auth, athleteId)));
    }
}
