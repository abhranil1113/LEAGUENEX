package com.leaguenex.platform.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.storage.FileService;
import com.leaguenex.common.storage.FileService.FileUploadResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;

class BatchPlatformServicesTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private FileService fileService;
    private Authentication auth;
    private BatchOnePlatformService batchOneService;
    private BatchTwoThreePlatformService batchTwoThreeService;
    private UUID userId;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        fileService = mock(FileService.class);
        auth = mock(Authentication.class);
        userId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        batchOneService = new BatchOnePlatformService(jdbcTemplate, scopedAccessService, fileService, new ObjectMapper());
        batchTwoThreeService = new BatchTwoThreePlatformService(jdbcTemplate, scopedAccessService, fileService);
    }

    @Test
    void adjustVariantStockRejectsNegativeResult() {
        UUID variantId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), eq(variantId))).thenReturn(List.of(orgId));
        assertThrows(BusinessRuleException.class,
                () -> batchOneService.adjustVariantStock(auth, variantId, Map.of("stockQuantity", -1)));
    }

    @Test
    void refundOrderRejectsAlreadyRefundedOrder() {
        UUID orderId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(eq("SELECT * FROM merch_orders WHERE id = ?"), eq(orderId)))
                .thenReturn(List.of(Map.of("id", orderId, "status", "REFUNDED")));
        assertThrows(BusinessRuleException.class,
                () -> batchOneService.refundOrder(auth, orderId, "duplicate", null));
    }

    @Test
    void scheduleSalaryCreatesScheduledStatusNeverPaid() {
        UUID orgId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID salaryId = UUID.randomUUID();
        when(jdbcTemplate.queryForMap(anyString(), eq(orgId), eq(recipientId), eq("2026-12"), any(BigDecimal.class)))
                .thenReturn(Map.of("id", salaryId, "status", "SCHEDULED", "amount", new BigDecimal("50000")));

        Map<String, Object> result = batchOneService.scheduleSalaryPayment(
                auth,
                Map.of("organizationId", orgId.toString(), "recipientUserId", recipientId.toString(),
                        "periodLabel", "2026-12", "amount", 50000),
                null);
        assertEquals("SCHEDULED", result.get("status"));
        verify(scopedAccessService).requireOrganizationAccess(auth, orgId);
    }

    @Test
    void payExpenseRequiresApprovedStatus() {
        UUID expenseId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(eq("SELECT * FROM expenses WHERE id = ?"), eq(expenseId)))
                .thenReturn(List.of(Map.of("id", expenseId, "organization_id", orgId, "status", "PENDING")));
        assertThrows(BusinessRuleException.class,
                () -> batchOneService.payExpense(auth, expenseId, null));
    }

    @Test
    void uploadMultipartMediaAssetDelegatesToFileService() {
        UUID targetId = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "highlight.png", "image/png", new byte[]{1, 2, 3});
        FileUploadResponse uploaded = new FileUploadResponse(
                fileId, "CLUB", targetId, "key", "highlight.png", "image/png", 3L, "abc", "CLEAN", Instant.now(), userId, Instant.now());
        when(fileService.upload(auth, file, "CLUB", targetId, null)).thenReturn(uploaded);
        when(jdbcTemplate.queryForMap(anyString(), eq(fileId), eq(userId), eq("CLUB"), eq(targetId), eq("IMAGE"), eq("Match Photo")))
                .thenReturn(Map.of("id", UUID.randomUUID(), "file_upload_id", fileId));

        Map<String, Object> res = batchOneService.uploadMultipartMediaAsset(
                auth, file, "CLUB", targetId, "IMAGE", "Match Photo", null);
        assertEquals(fileId, res.get("file_upload_id"));
    }

    @Test
    void academyEvaluationRejectsOutOfRangeScore() {
        UUID enrollmentId = UUID.randomUUID();
        when(jdbcTemplate.queryForList(eq("SELECT id FROM academy_enrollments WHERE id = ?"), eq(UUID.class), eq(enrollmentId)))
                .thenReturn(List.of(enrollmentId));
        assertThrows(BusinessRuleException.class,
                () -> batchTwoThreeService.createEnrollmentEvaluation(auth, enrollmentId, Map.of("score", 11)));
    }

    @Test
    void calculateAthleteReadinessReturnsBoundedScore() {
        UUID athleteId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(Double.class), eq(athleteId))).thenReturn(400.0, 350.0);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq(athleteId))).thenReturn(0L, 2L);

        Map<String, Object> readiness = batchTwoThreeService.calculateAthleteReadiness(athleteId);
        assertEquals("READY", readiness.get("readinessStatus"));
        assertEquals(90, readiness.get("readinessScore"));
    }

    @Test
    void assignEquipmentFailsWhenInsufficientStock() {
        when(jdbcTemplate.update(anyString(), eq(5), any(UUID.class), eq(5))).thenReturn(0);
        assertThrows(BusinessRuleException.class,
                () -> batchTwoThreeService.assignEquipmentWithStock(Map.of(
                        "itemId", UUID.randomUUID().toString(),
                        "assignedToType", "TEAM",
                        "assignedToId", UUID.randomUUID().toString(),
                        "quantity", 5)));
    }

    @Test
    void addFantasyPlayerRejectsNonOwner() {
        UUID teamId = UUID.randomUUID();
        UUID otherOwner = UUID.randomUUID();
        when(jdbcTemplate.queryForList(eq("SELECT user_id FROM fantasy_teams WHERE id = ?"), eq(UUID.class), eq(teamId)))
                .thenReturn(List.of(otherOwner));
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(false);

        assertThrows(UnauthorizedOperationException.class,
                () -> batchTwoThreeService.addFantasyPlayer(auth, teamId, UUID.randomUUID(), BigDecimal.TEN, false));
    }
}
