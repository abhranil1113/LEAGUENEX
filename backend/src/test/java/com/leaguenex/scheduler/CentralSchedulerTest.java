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
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.notification.infrastructure.NotificationRepository;
import com.leaguenex.scheduler.application.CentralSchedulerService;
import com.leaguenex.scheduler.application.CentralSchedulerService.ReminderEventRequest;
import com.leaguenex.scheduler.application.CentralSchedulerWorker;
import com.leaguenex.scheduler.application.NotificationTemplateRenderer;
import com.leaguenex.scheduler.application.NotificationTemplateRenderer.RenderedNotification;
import com.leaguenex.scheduler.application.SchedulerEventSynchronizer;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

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

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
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

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("MATCH_FIXTURE"))).thenReturn(List.of(
                Map.of("offset_minutes", 60, "reminder_label", "1 hour")
        ));
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), any(), any(), eq(2), anyInt(), any(), any(), any()))
                .thenReturn(1);

        int count = schedulerService.rescheduleEventReminders(new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, startAt, List.of(userId),
                Map.of("eventTitle", "Lions vs Tigers")));

        assertEquals(1, count);
        verify(jdbcTemplate).update(anyString(), eq("Event rescheduled"), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId));
    }

    @Test
    void reschedulingMatchFixtureDoesNotCancelRefereeAssignmentReminders() {
        UUID fixtureId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID refId = UUID.randomUUID();
        Instant startAt = Instant.now().plusSeconds(48 * 3600L);

        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("REFEREE_ASSIGNMENT"), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("MATCH_FIXTURE"))).thenReturn(List.of(
                Map.of("offset_minutes", 60, "reminder_label", "1 hour")));
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("REFEREE_ASSIGNMENT"))).thenReturn(List.of(
                Map.of("offset_minutes", 60, "reminder_label", "1 hour")));
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any(), any()))
                .thenReturn(1);

        schedulerService.rescheduleEventReminders(new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, startAt, List.of(userId), Map.of("eventTitle", "A vs B")));
        schedulerService.rescheduleEventReminders(new ReminderEventRequest(
                "REFEREE_ASSIGNMENT", "FIXTURE", fixtureId, orgId, startAt, List.of(refId), Map.of("eventTitle", "A vs B")));

        verify(jdbcTemplate).update(anyString(), eq("Event rescheduled"), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId));
        verify(jdbcTemplate).update(anyString(), eq("Event rescheduled"), eq("REFEREE_ASSIGNMENT"), eq("FIXTURE"), eq(fixtureId));
    }

    @Test
    void reconcileCancelsRemovedRecipientsAndAddsNewOnes() {
        UUID fixtureId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID keptUser = UUID.randomUUID();
        UUID newUser = UUID.randomUUID();
        Instant startAt = Instant.now().plusSeconds(48 * 3600L);

        when(jdbcTemplate.queryForList(anyString(), eq(Timestamp.class), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId)))
                .thenReturn(List.of(Timestamp.from(startAt)));
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("MATCH_FIXTURE"))).thenReturn(List.of(
                Map.of("offset_minutes", 60, "reminder_label", "1 hour")));
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), any(), any(), eq(1), anyInt(), any(), any(), any()))
                .thenReturn(1);

        int created = schedulerService.reconcileEventReminders(new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, startAt, List.of(keptUser, newUser), Map.of("eventTitle", "Derby")));

        assertEquals(2, created);
        verify(jdbcTemplate).update(anyString(), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId), eq(keptUser), eq(newUser));
    }

    @Test
    void retryJobThrowsWhenNotFailedOrCancelled() {
        UUID jobId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(true);
        when(jdbcTemplate.queryForList(eq("SELECT * FROM scheduled_jobs WHERE id = ?"), eq(jobId)))
                .thenReturn(List.of(Map.of("id", jobId, "organization_id", orgId, "status", "COMPLETED")));
        when(jdbcTemplate.queryForList(anyString(), eq(jobId))).thenReturn(
                List.of(Map.of("id", jobId, "organization_id", orgId, "status", "COMPLETED")),
                List.of());
        assertThrows(BusinessRuleException.class, () -> schedulerService.retryJob(auth, jobId));
    }

    @Test
    void deniesCrossOrganizationJobAccessAndGlobalRuleModification() {
        UUID jobId = UUID.randomUUID();
        UUID otherOrgId = UUID.randomUUID();
        UUID otherRecipient = UUID.randomUUID();
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(false);
        when(jdbcTemplate.queryForList(eq("SELECT * FROM scheduled_jobs WHERE id = ?"), eq(jobId)))
                .thenReturn(List.of(Map.of("id", jobId, "organization_id", otherOrgId, "recipient_user_id", otherRecipient)));
        org.mockito.Mockito.doThrow(new UnauthorizedOperationException("Access denied to organization"))
                .when(scopedAccessService).requireOrganizationAccess(auth, otherOrgId);

        assertThrows(UnauthorizedOperationException.class, () -> schedulerService.getJobDetails(auth, jobId));

        UUID ruleId = UUID.randomUUID();
        Map<String, Object> globalRule = new java.util.HashMap<>();
        globalRule.put("organization_id", null);
        when(jdbcTemplate.queryForList(eq("SELECT organization_id FROM reminder_rules WHERE id = ?"), eq(ruleId)))
                .thenReturn(List.of(globalRule));
        assertThrows(UnauthorizedOperationException.class,
                () -> schedulerService.updateReminderRule(auth, ruleId, Map.of("enabled", false)));
    }

    @Test
    void reconcileReschedulesWhenEventTimestampChanged() {
        UUID fixtureId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        Instant oldStart = Instant.now().plusSeconds(24 * 3600L);
        Instant newStart = Instant.now().plusSeconds(48 * 3600L);

        when(jdbcTemplate.queryForList(anyString(), eq(Timestamp.class), eq("FIXTURE"), eq(fixtureId)))
                .thenReturn(List.of(Timestamp.from(oldStart)));
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(orgId), eq("MATCH_FIXTURE"))).thenReturn(List.of(
                Map.of("offset_minutes", 60, "reminder_label", "1 hour")));
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), any(), any(), eq(2), anyInt(), any(), any(), any()))
                .thenReturn(1);

        int count = schedulerService.reconcileEventReminders(new ReminderEventRequest(
                "MATCH_FIXTURE", "FIXTURE", fixtureId, orgId, newStart, List.of(userId), Map.of("eventTitle", "Cup Final")));
        assertEquals(1, count);
        verify(jdbcTemplate).update(anyString(), eq("Event rescheduled"), eq("MATCH_FIXTURE"), eq("FIXTURE"), eq(fixtureId));
    }

    @Test
    void workerFencingSkipsNotificationWhenLeaseLost() {
        PlatformTransactionManager txMgr = mock(PlatformTransactionManager.class);
        when(txMgr.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        NotificationRepository notifRepo = mock(NotificationRepository.class);
        ApplicationEventPublisher pub = mock(ApplicationEventPublisher.class);
        CentralSchedulerWorker worker = new CentralSchedulerWorker(
                jdbcTemplate, txMgr, notifRepo, renderer, pub, new ObjectMapper(), false, false, false);

        UUID jobId = UUID.randomUUID();
        Map<String, Object> claimedJob = new java.util.HashMap<>();
        claimedJob.put("id", jobId);
        claimedJob.put("job_type", "MATCH_FIXTURE");
        claimedJob.put("aggregate_type", "FIXTURE");
        claimedJob.put("aggregate_id", UUID.randomUUID());
        claimedJob.put("recipient_user_id", userId);
        claimedJob.put("attempt_count", 0);
        claimedJob.put("max_attempts", 5);
        claimedJob.put("event_start_at", Timestamp.from(Instant.now().plusSeconds(3600)));

        when(jdbcTemplate.queryForList(anyString())).thenReturn(List.of(claimedJob));
        // renewLease returns 0 rows updated (lease was reclaimed by another worker)
        when(jdbcTemplate.update(anyString(), eq(60), eq(jobId), any(Timestamp.class), any(Timestamp.class))).thenReturn(0);

        worker.pollAndExecuteDueJobs();
        verify(notifRepo, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void synchronizerIsolatesWorkflowFailures() {
        PlatformTransactionManager txMgr = mock(PlatformTransactionManager.class);
        when(txMgr.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(jdbcTemplate.update(anyString())).thenThrow(new RuntimeException("Simulated DB error on first step"));
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class))).thenReturn(List.of());
        when(jdbcTemplate.queryForList(anyString())).thenReturn(List.of());

        SchedulerEventSynchronizer sync = new SchedulerEventSynchronizer(jdbcTemplate, schedulerService, txMgr);
        // Should not throw and should still execute subsequent workflows
        sync.syncUpcomingDomainDeadlines();
        verify(jdbcTemplate, org.mockito.Mockito.atLeastOnce()).queryForList(anyString(), eq(UUID.class));
    }

    @Test
    void workerSuppressesStaleJobsWhoseEventStartHasPassed() {
        PlatformTransactionManager txMgr = mock(PlatformTransactionManager.class);
        when(txMgr.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        NotificationRepository notifRepo = mock(NotificationRepository.class);
        ApplicationEventPublisher pub = mock(ApplicationEventPublisher.class);
        CentralSchedulerWorker worker = new CentralSchedulerWorker(
                jdbcTemplate, txMgr, notifRepo, renderer, pub, new ObjectMapper(), false, false, false);

        UUID jobId = UUID.randomUUID();
        UUID aggId = UUID.randomUUID();
        Map<String, Object> staleJob = new java.util.HashMap<>();
        staleJob.put("id", jobId);
        staleJob.put("job_type", "MATCH_FIXTURE");
        staleJob.put("aggregate_type", "FIXTURE");
        staleJob.put("aggregate_id", aggId);
        staleJob.put("recipient_user_id", userId);
        staleJob.put("attempt_count", 0);
        staleJob.put("max_attempts", 5);
        staleJob.put("event_start_at", Timestamp.from(Instant.now().minusSeconds(3600)));

        when(jdbcTemplate.queryForList(anyString())).thenReturn(List.of(staleJob));
        when(jdbcTemplate.update(anyString(), eq(60), eq(jobId), any(Timestamp.class), any(Timestamp.class))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(aggId))).thenReturn(List.of("SCHEDULED"));

        int processed = worker.pollAndExecuteDueJobs();
        assertEquals(1, processed);
        verify(jdbcTemplate).update(anyString(), eq("Event start time has already passed"), eq(jobId));
        verify(notifRepo, org.mockito.Mockito.never()).save(any());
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
