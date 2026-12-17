package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Cross-Cutting Enrichment & Analytics", description = "User profile/security/preferences, athlete physical/identity updates, and cross-module analytics")
public class CrossCuttingEnrichmentController {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public CrossCuttingEnrichmentController(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @PatchMapping("/users/me/profile")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMyProfile(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE users
                SET bio = COALESCE(?, bio),
                    avatar_url = COALESCE(?, avatar_url),
                    preferred_language = COALESCE(?, preferred_language),
                    updated_at = now()
                WHERE id = ?
                RETURNING id, email, first_name, last_name, bio, avatar_url, preferred_language
                """,
                body.get("bio"), body.get("avatarUrl"), body.get("preferredLanguage"), userId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PatchMapping("/users/me/security")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMySecurity(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Boolean twoFactor = body.get("twoFactorEnabled") != null ? Boolean.valueOf(String.valueOf(body.get("twoFactorEnabled"))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "UPDATE users SET two_factor_enabled = COALESCE(?, two_factor_enabled), updated_at = now() WHERE id = ? RETURNING id, two_factor_enabled",
                twoFactor, userId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @GetMapping("/users/me/preferences")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMyUserPreferences(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                "SELECT id, preferred_language, marketing_opt_in FROM users WHERE id = ?", userId)));
    }

    @PatchMapping("/athletes/{athleteId}/physical")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateAthletePhysical(
            @PathVariable UUID athleteId, @RequestBody Map<String, Object> body) {
        BigDecimal height = body.get("heightCm") != null ? new BigDecimal(String.valueOf(body.get("heightCm"))) : null;
        BigDecimal weight = body.get("weightKg") != null ? new BigDecimal(String.valueOf(body.get("weightKg"))) : null;
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE athletes
                SET height_cm = COALESCE(?, height_cm),
                    weight_kg = COALESCE(?, weight_kg),
                    dominant_hand_or_foot = COALESCE(?, dominant_hand_or_foot),
                    updated_at = now()
                WHERE id = ?
                RETURNING id, height_cm, weight_kg, dominant_hand_or_foot
                """,
                height, weight, body.get("dominantSide"), athleteId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @PatchMapping("/athletes/{athleteId}/identity")
    @PreAuthorize("hasAuthority('ATHLETE_WRITE')")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateAthleteIdentity(
            @PathVariable UUID athleteId, @RequestBody Map<String, Object> body) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE athletes
                SET nationality_code = COALESCE(?, nationality_code),
                    passport_number = COALESCE(?, passport_number),
                    emergency_contact_name = COALESCE(?, emergency_contact_name),
                    emergency_contact_phone = COALESCE(?, emergency_contact_phone),
                    updated_at = now()
                WHERE id = ?
                RETURNING id, nationality_code, passport_number, emergency_contact_name, emergency_contact_phone
                """,
                body.get("nationality"), body.get("passportNumber"),
                body.get("emergencyContactName"), body.get("emergencyContactPhone"), athleteId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    @GetMapping("/analytics/fan/engagement")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> fanEngagementAnalytics() {
        Long posts = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fan_posts", Long.class);
        Long likes = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fan_likes", Long.class);
        Long polls = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fan_polls", Long.class);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "totalPosts", posts != null ? posts : 0L,
                "totalLikes", likes != null ? likes : 0L,
                "totalPolls", polls != null ? polls : 0L
        )));
    }

    @GetMapping("/analytics/merch/sales")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> merchSalesAnalytics() {
        Long orders = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM merch_orders WHERE status <> 'CANCELLED'", Long.class);
        BigDecimal revenue = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0) FROM merch_orders WHERE status <> 'CANCELLED'", BigDecimal.class);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "totalOrders", orders != null ? orders : 0L,
                "totalRevenue", revenue != null ? revenue : BigDecimal.ZERO
        )));
    }

    @GetMapping("/analytics/finance/club/{clubId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> clubFinanceAnalytics(@PathVariable UUID clubId) {
        BigDecimal allocated = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(allocated_amount), 0) FROM budgets WHERE scope_id = ?", BigDecimal.class, clubId);
        BigDecimal spent = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE organization_id = ? AND status IN ('APPROVED', 'PAID')",
                BigDecimal.class, clubId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "clubId", clubId,
                "budgetAllocated", allocated != null ? allocated : BigDecimal.ZERO,
                "totalSpent", spent != null ? spent : BigDecimal.ZERO
        )));
    }

    @GetMapping("/analytics/academy/{programId}/progress")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> academyProgressAnalytics(@PathVariable UUID programId) {
        Long enrolled = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM academy_enrollments WHERE program_id = ?", Long.class, programId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "programId", programId,
                "enrolledAthletes", enrolled != null ? enrolled : 0L
        )));
    }
}
