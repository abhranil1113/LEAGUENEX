package com.leaguenex.athlete.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AthleteQrIdentityService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final PasswordEncoder passwordEncoder;
    private final boolean qrEnabled;
    private final String qrIssuer;
    private final int qrExpiryDays;
    private final String qrPublicBaseUrl;
    private final int qrTokenLength;

    public AthleteQrIdentityService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            PasswordEncoder passwordEncoder,
            @Value("${leaguenex.qr.enabled:true}") boolean qrEnabled,
            @Value("${leaguenex.qr.issuer:LEAGUENEX}") String qrIssuer,
            @Value("${leaguenex.qr.token-expiry-days:365}") int qrExpiryDays,
            @Value("${leaguenex.qr.public-base-url:http://localhost:5177/athlete/verify}") String qrPublicBaseUrl,
            @Value("${leaguenex.qr.token-length:32}") int qrTokenLength) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.passwordEncoder = passwordEncoder;
        this.qrEnabled = qrEnabled;
        this.qrIssuer = qrIssuer;
        this.qrExpiryDays = qrExpiryDays;
        this.qrPublicBaseUrl = qrPublicBaseUrl;
        this.qrTokenLength = qrTokenLength;
    }

    /**
     * Club Admin provisions an athlete login account with a one-time temporary password
     * and password_reset_required = true.
     */
    @Transactional
    public Map<String, Object> provisionAthleteAccount(Authentication auth, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        UUID clubId = UUID.fromString(String.valueOf(body.get("clubId")));
        UUID athleteId = UUID.fromString(String.valueOf(body.get("athleteId")));
        String email = String.valueOf(body.get("email")).trim().toLowerCase();
        String tempPassword = String.valueOf(body.get("temporaryPassword"));

        if (tempPassword == null || tempPassword.length() < 8) {
            throw new BusinessRuleException("Temporary password must be at least 8 characters");
        }

        List<UUID> orgs = jdbcTemplate.queryForList("SELECT organization_id FROM clubs WHERE id = ?", UUID.class, clubId);
        if (orgs.isEmpty()) throw new ResourceNotFoundException("Club not found");
        scopedAccessService.requireClubAccess(auth, clubId, orgs.get(0));

        Long emailExists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE lower(email) = ?", Long.class, email);
        if (emailExists != null && emailExists > 0) {
            throw new ConflictException("An account with this email already exists");
        }

        List<Map<String, Object>> athletes = jdbcTemplate.queryForList(
                "SELECT id, first_name, last_name, user_id FROM athletes WHERE id = ?", athleteId);
        if (athletes.isEmpty()) throw new ResourceNotFoundException("Athlete not found");
        if (athletes.get(0).get("user_id") != null) {
            throw new ConflictException("Athlete already has a linked user account");
        }

        String hash = passwordEncoder.encode(tempPassword);
        Map<String, Object> user = jdbcTemplate.queryForMap(
                """
                INSERT INTO users (email, password_hash, first_name, last_name, status, password_reset_required, temp_password_expires_at)
                VALUES (?, ?, ?, ?, 'ACTIVE', TRUE, now() + interval '7 days')
                RETURNING id, email, first_name, last_name, password_reset_required
                """,
                email, hash, athletes.get(0).get("first_name"), athletes.get(0).get("last_name"));
        UUID newUserId = (UUID) user.get("id");

        jdbcTemplate.update(
                "INSERT INTO user_role_assignments (user_id, role_id) SELECT ?, id FROM roles WHERE code = 'ATHLETE' ON CONFLICT DO NOTHING",
                newUserId);
        jdbcTemplate.update("UPDATE athletes SET user_id = ?, updated_at = now() WHERE id = ?", newUserId, athleteId);
        jdbcTemplate.update(
                "INSERT INTO athlete_user_links (athlete_id, user_id, linked_by) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                athleteId, newUserId, actorId);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'ATHLETE_ACCOUNT_PROVISIONED', 'ATHLETE', ?, ?)",
                actorId, athleteId, orgs.get(0));
        return Map.of("user", user, "athleteId", athleteId, "clubId", clubId, "passwordResetRequired", true);
    }

    /**
     * Mandatory first-login password reset: invalidates temporary password and clears password_reset_required.
     */
    @Transactional
    public Map<String, Object> completeFirstLoginPasswordReset(Authentication auth, String newPassword) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (newPassword == null || newPassword.length() < 8) {
            throw new BusinessRuleException("New password must be at least 8 characters");
        }
        String hash = passwordEncoder.encode(newPassword);
        jdbcTemplate.update(
                "UPDATE users SET password_hash = ?, password_reset_required = FALSE, temp_password_expires_at = NULL, last_password_change_at = now(), updated_at = now() WHERE id = ?",
                hash, userId);
        return Map.of("passwordResetRequired", false, "updated", true);
    }

    /**
     * Athlete profile completion with server-calculated age from date_of_birth and masked Aadhaar/PAN.
     */
    @Transactional
    public Map<String, Object> completeProfile(Authentication auth, UUID athleteId, Map<String, Object> body) {
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        LocalDate dob = body.get("dateOfBirth") != null ? LocalDate.parse(String.valueOf(body.get("dateOfBirth"))) : null;
        if (dob == null) {
            Date existingDob = jdbcTemplate.queryForObject("SELECT date_of_birth FROM athletes WHERE id = ?", Date.class, athleteId);
            if (existingDob == null) throw new BusinessRuleException("dateOfBirth is required");
            dob = existingDob.toLocalDate();
        }
        int calculatedAge = Period.between(dob, LocalDate.now()).getYears();
        if (calculatedAge < 5 || calculatedAge > 80) {
            throw new BusinessRuleException("Invalid dateOfBirth for athlete");
        }

        BigDecimal height = body.get("heightCm") != null ? new BigDecimal(String.valueOf(body.get("heightCm"))) : null;
        BigDecimal weight = body.get("weightKg") != null ? new BigDecimal(String.valueOf(body.get("weightKg"))) : null;
        String aadhaarMasked = maskId(body.get("aadhaarNumber"), 4);
        String panMasked = maskId(body.get("panNumber"), 4);
        boolean consent = Boolean.TRUE.equals(body.get("healthConsent"));

        Map<String, Object> updated = jdbcTemplate.queryForMap(
                """
                UPDATE athletes
                SET date_of_birth = ?,
                    height_cm = COALESCE(?, height_cm),
                    weight_kg = COALESCE(?, weight_kg),
                    address_line = COALESCE(?, address_line),
                    emergency_contact_name = COALESCE(?, emergency_contact_name),
                    emergency_contact_phone = COALESCE(?, emergency_contact_phone),
                    health_conditions = COALESCE(?, health_conditions),
                    health_consent = ?,
                    aadhaar_masked = COALESCE(?, aadhaar_masked),
                    pan_masked = COALESCE(?, pan_masked),
                    profile_completed = TRUE,
                    updated_at = now()
                WHERE id = ?
                RETURNING id, first_name, last_name, date_of_birth, height_cm, weight_kg,
                          emergency_contact_name, emergency_contact_phone, aadhaar_masked, pan_masked,
                          profile_completed, profile_verified, account_status
                """,
                Date.valueOf(dob), height, weight, body.get("addressLine"),
                body.get("emergencyContactName"), body.get("emergencyContactPhone"),
                body.get("healthConditions"), consent, aadhaarMasked, panMasked, athleteId);
        Map<String, Object> res = new LinkedHashMap<>(updated);
        res.put("calculatedAge", calculatedAge);
        return res;
    }

    @Transactional
    public Map<String, Object> generateQrIdentity(Authentication auth, UUID athleteId) {
        if (!qrEnabled) throw new BusinessRuleException("QR identity generation is disabled");
        UUID actorId = scopedAccessService.currentUserId(auth);
        scopedAccessService.requireAthleteAccess(auth, athleteId);

        Map<String, Object> athlete = jdbcTemplate.queryForMap(
                "SELECT id, profile_completed, account_status FROM athletes WHERE id = ?", athleteId);
        if (!Boolean.TRUE.equals(athlete.get("profile_completed"))) {
            throw new BusinessRuleException("Athlete profile must be completed before generating QR identity");
        }
        if (!"ACTIVE".equals(athlete.get("account_status"))) {
            throw new BusinessRuleException("Cannot generate QR for suspended or banned athlete");
        }

        // Revoke previous active QR tokens for this athlete
        jdbcTemplate.update(
                "UPDATE athlete_qr_identities SET status = 'REVOKED', revoked_by = ?, revoked_at = now() WHERE athlete_id = ? AND status = 'ACTIVE'",
                actorId, athleteId);

        String token = generateOpaqueToken(qrTokenLength);
        Instant expiresAt = Instant.now().plus(qrExpiryDays, ChronoUnit.DAYS);
        Map<String, Object> qr = jdbcTemplate.queryForMap(
                "INSERT INTO athlete_qr_identities (athlete_id, qr_token, status, expires_at, issued_by) VALUES (?, ?, 'ACTIVE', ?, ?) RETURNING *",
                athleteId, token, Timestamp.from(expiresAt), actorId);
        Map<String, Object> out = new LinkedHashMap<>(qr);
        out.put("issuer", qrIssuer);
        out.put("verificationUrl", qrPublicBaseUrl + "/" + token);
        return out;
    }

    /**
     * Public minimal QR verification: NEVER exposes Aadhaar, PAN, health records, or private contact details.
     */
    @Transactional
    public Map<String, Object> verifyQrPublic(String qrToken) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT q.id AS qr_id, q.status AS qr_status, q.expires_at,
                       a.id AS athlete_id, a.first_name, a.last_name, a.account_status, a.profile_verified
                FROM athlete_qr_identities q
                JOIN athletes a ON a.id = q.athlete_id
                WHERE q.qr_token = ?
                """,
                qrToken);
        if (rows.isEmpty()) throw new ResourceNotFoundException("QR identity not found");
        Map<String, Object> r = rows.get(0);
        boolean valid = "ACTIVE".equals(r.get("qr_status"))
                && "ACTIVE".equals(r.get("account_status"))
                && ((Timestamp) r.get("expires_at")).toInstant().isAfter(Instant.now());

        jdbcTemplate.update(
                "INSERT INTO athlete_qr_scan_logs (qr_identity_id, athlete_id, scanner_role, outcome) VALUES (?, ?, 'PUBLIC', ?)",
                r.get("qr_id"), r.get("athlete_id"), valid ? "VERIFIED" : "INVALID_OR_SUSPENDED");

        return Map.of(
                "valid", valid,
                "issuer", qrIssuer,
                "athleteName", r.get("first_name") + " " + r.get("last_name"),
                "accountStatus", r.get("account_status"),
                "profileVerified", r.get("profile_verified"));
    }

    /**
     * Authenticated QR scan: enforces role/scope and logs scan; masks Aadhaar/PAN.
     */
    @Transactional
    public Map<String, Object> scanQrAuthenticated(Authentication auth, String qrToken) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT q.id AS qr_id, q.status AS qr_status, q.expires_at,
                       a.id AS athlete_id, a.first_name, a.last_name, a.date_of_birth,
                       a.height_cm, a.weight_kg, a.emergency_contact_name, a.emergency_contact_phone,
                       a.aadhaar_masked, a.pan_masked, a.account_status, a.profile_verified
                FROM athlete_qr_identities q
                JOIN athletes a ON a.id = q.athlete_id
                WHERE q.qr_token = ?
                """,
                qrToken);
        if (rows.isEmpty()) throw new ResourceNotFoundException("QR identity not found");
        Map<String, Object> r = rows.get(0);
        UUID athleteId = (UUID) r.get("athlete_id");
        scopedAccessService.requireAthleteAccess(auth, athleteId);

        jdbcTemplate.update(
                "INSERT INTO athlete_qr_scan_logs (qr_identity_id, athlete_id, scanned_by, scanner_role, outcome) VALUES (?, ?, ?, 'AUTHORIZED', 'GRANTED')",
                r.get("qr_id"), athleteId, actorId);
        return r;
    }

    @Transactional
    public Map<String, Object> revokeQr(Authentication auth, UUID athleteId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        int updated = jdbcTemplate.update(
                "UPDATE athlete_qr_identities SET status = 'REVOKED', revoked_by = ?, revoked_at = now() WHERE athlete_id = ? AND status = 'ACTIVE'",
                actorId, athleteId);
        return Map.of("athleteId", athleteId, "revokedCount", updated);
    }

    @Transactional
    public Map<String, Object> banOrSuspendAthlete(Authentication auth, UUID athleteId, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        UUID clubId = body.get("clubId") != null ? UUID.fromString(String.valueOf(body.get("clubId"))) : null;
        if (clubId != null) {
            List<UUID> orgs = jdbcTemplate.queryForList("SELECT organization_id FROM clubs WHERE id = ?", UUID.class, clubId);
            if (orgs.isEmpty()) throw new ResourceNotFoundException("Club not found");
            scopedAccessService.requireClubAccess(auth, clubId, orgs.get(0));
        } else if (!scopedAccessService.isSuperAdmin(actorId)) {
            throw new UnauthorizedOperationException("clubId is required for club-level ban");
        }

        String scope = String.valueOf(body.getOrDefault("banScope", "CLUB_BAN")).toUpperCase();
        String accountStatus = "ACCOUNT_SUSPENSION".equals(scope) ? "SUSPENDED" : "BANNED";
        jdbcTemplate.update("UPDATE athletes SET account_status = ?, updated_at = now() WHERE id = ?", accountStatus, athleteId);

        return jdbcTemplate.queryForMap(
                "INSERT INTO athlete_ban_history (athlete_id, club_id, ban_scope, reason, issued_by) VALUES (?, ?, ?, ?, ?) RETURNING *",
                athleteId, clubId, scope, String.valueOf(body.get("reason")), actorId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDisciplineSummary(Authentication auth, UUID athleteId) {
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        String accountStatus = jdbcTemplate.queryForObject(
                "SELECT account_status FROM athletes WHERE id = ?", String.class, athleteId);
        Long yellowCards = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM match_events WHERE athlete_id = ? AND event_type = 'YELLOW_CARD'", Long.class, athleteId);
        Long redCards = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM match_events WHERE athlete_id = ? AND event_type = 'RED_CARD'", Long.class, athleteId);
        Long activeSuspensions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suspensions WHERE athlete_id = ? AND status = 'ACTIVE'", Long.class, athleteId);
        boolean eligible = "ACTIVE".equals(accountStatus) && (activeSuspensions == null || activeSuspensions == 0);
        return Map.of(
                "athleteId", athleteId,
                "accountStatus", accountStatus != null ? accountStatus : "ACTIVE",
                "yellowCards", yellowCards != null ? yellowCards : 0L,
                "redCards", redCards != null ? redCards : 0L,
                "activeSuspensions", activeSuspensions != null ? activeSuspensions : 0L,
                "eligibleToPlay", eligible);
    }

    private String maskId(Object raw, int visibleLast) {
        if (raw == null) return null;
        String s = String.valueOf(raw).replaceAll("\\s+", "");
        if (s.isBlank()) return null;
        if (s.length() <= visibleLast) return "****";
        return "*".repeat(s.length() - visibleLast) + s.substring(s.length() - visibleLast);
    }

    private String generateOpaqueToken(int length) {
        byte[] bytes = new byte[Math.max(24, length)];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).substring(0, Math.min(64, Math.max(24, length)));
    }
}
