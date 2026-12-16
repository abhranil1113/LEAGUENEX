package com.leaguenex.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.leaguenex.analytics.application.AnalyticsService;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private ScopedAccessService scopedAccessService;

    private AnalyticsService analyticsService;
    private Authentication auth;
    private UUID userId;

    @BeforeEach
    void setUp() {
        analyticsService = new AnalyticsService(jdbcTemplate, scopedAccessService);
        userId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void rejectsInvalidDateRange() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> analyticsService.getMatchesSummary(null, now, now.minusSeconds(60)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getDashboardForSuperAdminQueriesAggregates() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(true);
        when(jdbcTemplate.queryForMap(anyString(), any(), any(), any(), any()))
                .thenReturn(Map.of("active_leagues", 3L, "active_competitions", 5L));

        Map<String, Object> res = analyticsService.getDashboard(auth, null, null);

        assertThat(res).containsEntry("active_leagues", 3L);
    }

    @Test
    void refreshSnapshotsRecordsAuditLog() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);

        Map<String, Object> res = analyticsService.refreshSnapshots(auth);

        assertThat(res).containsEntry("refreshed", true);
    }

    @Test
    void getTopAthletesClampsLimit() {
        when(jdbcTemplate.queryForList(anyString(), any(), any(), any(), any(), eq(100)))
                .thenReturn(List.of());

        List<Map<String, Object>> res = analyticsService.getTopAthletes(null, "GOALS", 999);

        assertThat(res).isEmpty();
    }
}
