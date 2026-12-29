package com.leaguenex.fanportal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.fanportal.application.AdvancedFanEngagementService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class FanModerationServiceTest {

    @Test
    void reportPostThrowsNotFoundWhenPostMissing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ScopedAccessService access = mock(ScopedAccessService.class);
        when(access.currentUserId()).thenReturn(UUID.randomUUID());
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(UUID.class))).thenReturn(0L);

        AdvancedFanEngagementService service = new AdvancedFanEngagementService(jdbc, access);
        assertThatThrownBy(() -> service.reportPost(UUID.randomUUID(), "SPAM", "spam"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reportPostThrowsConflictOnDuplicate() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ScopedAccessService access = mock(ScopedAccessService.class);
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        when(access.currentUserId()).thenReturn(userId);
        when(jdbc.queryForObject(eq("SELECT COUNT(*) FROM fan_community_posts WHERE id = ?"), eq(Long.class), eq(postId)))
                .thenReturn(1L);
        when(jdbc.queryForObject(eq("SELECT COUNT(*) FROM fan_post_reports WHERE post_id = ? AND reporter_user_id = ?"), eq(Long.class), eq(postId), eq(userId)))
                .thenReturn(1L);

        AdvancedFanEngagementService service = new AdvancedFanEngagementService(jdbc, access);
        assertThatThrownBy(() -> service.reportPost(postId, "SPAM", "dup"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void moderateReportRejectsUnauthorizedAndInvalidTransitions() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ScopedAccessService access = mock(ScopedAccessService.class);
        when(access.isSuperAdmin()).thenReturn(false);
        when(access.hasRole("LEAGUE_ADMIN")).thenReturn(false);

        AdvancedFanEngagementService service = new AdvancedFanEngagementService(jdbc, access);
        UUID reportId = UUID.randomUUID();
        assertThatThrownBy(() -> service.moderateReport(reportId, "RESOLVED", "ok"))
                .isInstanceOf(ForbiddenException.class);

        when(access.isSuperAdmin()).thenReturn(true);
        when(jdbc.queryForList(anyString(), eq(reportId))).thenReturn(List.of(Map.of("status", "RESOLVED")));
        assertThatThrownBy(() -> service.moderateReport(reportId, "UNDER_REVIEW", "reopen"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
