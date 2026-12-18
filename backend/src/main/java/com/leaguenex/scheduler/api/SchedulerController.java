package com.leaguenex.scheduler.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.scheduler.application.CentralSchedulerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.sql.Time;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Central Scheduler & Preferences", description = "Centralized cron jobs, reminder rules, templates, user schedule, and notification preferences")
public class SchedulerController {

    private final CentralSchedulerService schedulerService;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final boolean mailEnabled;
    private final boolean pushEnabled;
    private final boolean smsEnabled;

    public SchedulerController(
            CentralSchedulerService schedulerService,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            @Value("${leaguenex.mail.enabled:false}") boolean mailEnabled,
            @Value("${leaguenex.push.enabled:false}") boolean pushEnabled,
            @Value("${leaguenex.sms.enabled:false}") boolean smsEnabled) {
        this.schedulerService = schedulerService;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.mailEnabled = mailEnabled;
        this.pushEnabled = pushEnabled;
        this.smsEnabled = smsEnabled;
    }

    // ── Admin Scheduler ─────────────────────────────────────────────────────

    @GetMapping("/admin/scheduler/summary")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary(
            Authentication auth, @RequestParam(required = false) UUID organizationId) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.getSummary(auth, organizationId)));
    }

    @GetMapping("/admin/scheduler/jobs")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listJobs(
            Authentication auth,
            @RequestParam(required = false) String jobType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                schedulerService.listJobs(auth, jobType, status, organizationId, page, size)));
    }

    @GetMapping("/admin/scheduler/jobs/{jobId}")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getJobDetails(
            Authentication auth, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.getJobDetails(auth, jobId)));
    }

    @PostMapping("/admin/scheduler/jobs/{jobId}/retry")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> retryJob(
            Authentication auth, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.retryJob(auth, jobId)));
    }

    @PostMapping("/admin/scheduler/jobs/{jobId}/cancel")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> cancelJob(
            Authentication auth, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.cancelJob(auth, jobId)));
    }

    @GetMapping("/admin/scheduler/channels")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getChannelStatus() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "IN_APP", true,
                "EMAIL", mailEnabled,
                "PUSH", pushEnabled,
                "SMS", smsEnabled)));
    }

    // ── Reminder Rules & Templates ──────────────────────────────────────────

    @GetMapping("/admin/scheduler/rules")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listRules(
            Authentication auth,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) UUID organizationId) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.listReminderRules(auth, eventType, organizationId)));
    }

    @PostMapping("/admin/scheduler/rules")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createRule(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(schedulerService.createReminderRule(auth, body)));
    }

    @PutMapping("/admin/scheduler/rules/{ruleId}")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRule(
            Authentication auth, @PathVariable UUID ruleId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.updateReminderRule(auth, ruleId, body)));
    }

    @DeleteMapping("/admin/scheduler/rules/{ruleId}")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Void>> deleteRule(Authentication auth, @PathVariable UUID ruleId) {
        schedulerService.deleteReminderRule(auth, ruleId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/admin/scheduler/templates")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE') or hasAuthority('LEAGUE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTemplates() {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.listTemplates()));
    }

    @PutMapping("/admin/scheduler/templates/{templateId}")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateTemplate(
            Authentication auth, @PathVariable UUID templateId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.updateTemplate(auth, templateId, body)));
    }

    // ── User Upcoming Schedule & Notification Preferences ───────────────────

    @GetMapping("/scheduler/my-schedule")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMySchedule(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.getMyUpcomingSchedule(auth)));
    }

    @GetMapping("/scheduler/my-reminders")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMyReminders(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.ok(schedulerService.getMyUpcomingReminders(auth)));
    }

    @GetMapping("/notifications/preferences")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNotificationPreferences(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "INSERT INTO user_preferences (user_id) VALUES (?) ON CONFLICT (user_id) DO NOTHING", userId);
        return ResponseEntity.ok(ApiResponse.ok(jdbcTemplate.queryForMap(
                """
                SELECT user_id, locale, timezone, notification_email, notification_in_app,
                       notification_push, notification_sms, notification_types::text AS notification_types,
                       quiet_hours_start, quiet_hours_end, theme
                FROM user_preferences WHERE user_id = ?
                """,
                userId)));
    }

    @PutMapping("/notifications/preferences")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateNotificationPreferences(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "INSERT INTO user_preferences (user_id) VALUES (?) ON CONFLICT (user_id) DO NOTHING", userId);

        Boolean email = boolOpt(body.get("notificationEmail"));
        Boolean inApp = boolOpt(body.get("notificationInApp"));
        Boolean push = boolOpt(body.get("notificationPush"));
        Boolean sms = boolOpt(body.get("notificationSms"));
        Time quietStart = timeOpt(body.get("quietHoursStart"));
        Time quietEnd = timeOpt(body.get("quietHoursEnd"));
        String typesJson = null;
        if (body.get("notificationTypes") != null) {
            try {
                typesJson = objectMapper.writeValueAsString(body.get("notificationTypes"));
            } catch (Exception ignored) {
            }
        }

        Map<String, Object> row = jdbcTemplate.queryForMap(
                """
                UPDATE user_preferences
                SET timezone = COALESCE(?, timezone),
                    locale = COALESCE(?, locale),
                    notification_email = COALESCE(?, notification_email),
                    notification_in_app = COALESCE(?, notification_in_app),
                    notification_push = COALESCE(?, notification_push),
                    notification_sms = COALESCE(?, notification_sms),
                    notification_types = COALESCE(?::jsonb, notification_types),
                    quiet_hours_start = COALESCE(?, quiet_hours_start),
                    quiet_hours_end = COALESCE(?, quiet_hours_end),
                    updated_at = now()
                WHERE user_id = ?
                RETURNING user_id, locale, timezone, notification_email, notification_in_app,
                          notification_push, notification_sms, notification_types::text AS notification_types,
                          quiet_hours_start, quiet_hours_end, theme
                """,
                body.get("timezone"), body.get("locale"), email, inApp, push, sms,
                typesJson, quietStart, quietEnd, userId);
        return ResponseEntity.ok(ApiResponse.ok(row));
    }

    private Boolean boolOpt(Object v) {
        return v != null ? Boolean.valueOf(String.valueOf(v)) : null;
    }

    private Time timeOpt(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        String s = String.valueOf(v).trim();
        if (s.length() == 5) s = s + ":00";
        return Time.valueOf(s);
    }
}
