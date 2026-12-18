package com.leaguenex.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.scheduler.application.CentralSchedulerService;
import com.leaguenex.scheduler.application.CentralSchedulerService.ReminderEventRequest;
import com.leaguenex.scheduler.application.NotificationTemplateRenderer;
import com.leaguenex.scheduler.application.NotificationTemplateRenderer.RenderedNotification;
import java.sql.Time;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class CentralSchedulerTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private CentralSchedulerService schedulerService;
    private NotificationTemplateRenderer renderer;
    private Authentication auth;
    private UUID userId;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        auth = mock(Authentication.class);
        userId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        schedulerService = new CentralSchedulerService(jdbcTemplate, scopedAccessService, new ObjectMapper());
        renderer = new NotificationTemplateRenderer();
    }

    @Test
    void schedulesRemindersAt24h1hAnd10mForMultipleRecipients() {
        UUID fixtureId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        Instant startAt = Instant.now().plusSeconds(48 * 3600L);

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("MATCH_FIXTURE"))).thenReturn(List.of(
                Map.of("offset_minutes", 1440, "reminder_label", "24 hours"),
                Map.of("offset_minutes", 60, "reminder_label", "1 hour"),
                Map.of("offset_minutes", 10, "reminder_label", "10 minutes")
        ));
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any(), any()))
                .thenReturn(1);

        int count = schedulerService.scheduleEventReminders(new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, startAt, List.of(u1, u2),
                Map.of("eventTitle", "Lions vs Tigers", "venue", "National Stadium")));

        assertEquals(6, count);
        verify(jdbcTemplate, times(6)).update(
                anyString(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any(), any());
    }

    @Test
    void rescheduleCancelsPendingJobsAndIncrementsVersion() {
        UUID fixtureId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        Instant startAt = Instant.now().plusSeconds(48 * 3600L);

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("MATCH_FIXTURE"))).thenReturn(List.of(
                Map.of("offset_minutes", 60, "reminder_label", "1 hour")
        ));
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), any(), any(), eq(2), anyInt(), any(), any(), any()))
                .thenReturn(1);

        int count = schedulerService.rescheduleEventReminders(new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, startAt, List.of(userId),
                Map.of("eventTitle", "Lions vs Tigers")));

        assertEquals(1, count);
        verify(jdbcTemplate).update(anyString(), eq("Event rescheduled"), eq("FIXTURE"), eq(fixtureId));
    }

    @Test
    void retryJobThrowsWhenNotFailedOrCancelled() {
        UUID jobId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(anyString(), eq(jobId))).thenReturn(List.of());
        assertThrows(BusinessRuleException.class, () -> schedulerService.retryJob(auth, jobId));
    }

    @Test
    void templateRendererHandlesTimezoneAndDaylightSavingTransition() {
        // 2026-06-15T18:00:00Z is 14:00 EDT (UTC-4) in America/New_York
        Instant summerUtc = Instant.parse("2026-06-15T18:00:00Z");
        RenderedNotification summer = renderer.render(
                "Match Reminder",
                "{eventTitle} at {eventDate} {eventTime} ({venue}) in {reminderOffset}",
                "/matches",
                summerUtc, "America/New_York", "1 hour", "Alex",
                Map.of("eventTitle", "Derby", "venue", "Arena A"));
        assertTrue(summer.message().contains("2026-06-15 14:00 EDT"));

        // 2026-01-15T18:00:00Z is 13:00 EST (UTC-5) in America/New_York
        Instant winterUtc = Instant.parse("2026-01-15T18:00:00Z");
        RenderedNotification winter = renderer.render(
                "Match Reminder",
                "{eventTitle} at {eventDate} {eventTime}",
                "/matches",
                winterUtc, "America/New_York", "1 hour", "Alex",
                Map.of("eventTitle", "Derby"));
        assertTrue(winter.message().contains("2026-01-15 13:00 EST"));
    }

    @Test
    void quietHoursEvaluatesOvernightWindowCorrectly() {
        Time start = Time.valueOf("22:00:00");
        Time end = Time.valueOf("07:00:00");
        assertTrue(renderer.isWithinQuietHours(Instant.parse("2026-06-15T23:30:00Z"), "UTC", start, end));
        assertTrue(renderer.isWithinQuietHours(Instant.parse("2026-06-15T05:30:00Z"), "UTC", start, end));
        assertFalse(renderer.isWithinQuietHours(Instant.parse("2026-06-15T12:00:00Z"), "UTC", start, end));
    }
}
