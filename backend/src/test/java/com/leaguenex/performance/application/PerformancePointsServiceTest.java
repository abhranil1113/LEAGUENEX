package com.leaguenex.performance.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;

class PerformancePointsServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private PerformancePointsService service;
    private Authentication auth;
    private UUID userId;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        auth = mock(Authentication.class);
        userId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        service = new PerformancePointsService(jdbcTemplate, scopedAccessService, new ObjectMapper());
    }

    @Test
    void addRuleRejectsPublishedPolicy() {
        UUID policyId = UUID.randomUUID();
        when(jdbcTemplate.queryForList("SELECT status FROM athlete_scoring_policies WHERE id = ?", policyId))
                .thenReturn(List.of(Map.of("status", "PUBLISHED")));

        assertThrows(BusinessRuleException.class, () -> service.addRule(
                policyId, Map.of("metricCode", "RUNS", "achievementCode", "HALF_CENTURY", "pointsAwarded", 2)));
    }

    @Test
    void submitPerformanceRejectsAthleteOutsideTeamRoster() {
        UUID matchId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID athleteId = UUID.randomUUID();
        when(jdbcTemplate.queryForMap("SELECT competition_id, home_team_id, away_team_id FROM matches WHERE id = ?", matchId))
                .thenReturn(Map.of("competition_id", UUID.randomUUID(), "home_team_id", teamId, "away_team_id", UUID.randomUUID()));
        when(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM team_roster WHERE team_id = ? AND athlete_id = ?",
                Long.class, teamId, athleteId)).thenReturn(0L);

        assertThrows(BusinessRuleException.class, () -> service.submitPerformance(
                auth, matchId, Map.of("teamId", teamId.toString(), "athleteId", athleteId.toString())));
    }

    @Test
    void evaluateRulesAppliesHighestMilestoneForCenturyNotBoth() {
        List<Map<String, Object>> rules = List.of(
                Map.of("id", UUID.randomUUID(), "rule_group", "BATTING_MILESTONE", "metric_code", "RUNS",
                        "achievement_code", "HALF_CENTURY", "award_strategy", "HIGHEST_MILESTONE",
                        "threshold_value", new BigDecimal("50"), "points_awarded", new BigDecimal("2"), "enabled", true),
                Map.of("id", UUID.randomUUID(), "rule_group", "BATTING_MILESTONE", "metric_code", "RUNS",
                        "achievement_code", "CENTURY", "award_strategy", "HIGHEST_MILESTONE",
                        "threshold_value", new BigDecimal("100"), "points_awarded", new BigDecimal("5"), "enabled", true)
        );

        List<Map<String, Object>> centuryAwards = service.evaluateRules(rules, Map.of("RUNS", 112));
        assertEquals(1, centuryAwards.size());
        assertEquals("CENTURY", centuryAwards.get(0).get("achievementCode"));
        assertEquals(new BigDecimal("5"), centuryAwards.get(0).get("points"));

        List<Map<String, Object>> fiftyAwards = service.evaluateRules(rules, Map.of("RUNS", 64));
        assertEquals(1, fiftyAwards.size());
        assertEquals("HALF_CENTURY", fiftyAwards.get(0).get("achievementCode"));
        assertEquals(new BigDecimal("2"), fiftyAwards.get(0).get("points"));
    }

    @Test
    void evaluateRulesScoresGoalsAndAssistsIndependently() {
        List<Map<String, Object>> rules = List.of(
                Map.of("id", UUID.randomUUID(), "rule_group", "GOAL_SCORING", "metric_code", "GOALS",
                        "achievement_code", "GOAL", "award_strategy", "PER_EVENT",
                        "threshold_value", new BigDecimal("1"), "points_awarded", new BigDecimal("3"), "enabled", true),
                Map.of("id", UUID.randomUUID(), "rule_group", "PLAYMAKING", "metric_code", "ASSISTS",
                        "achievement_code", "ASSIST", "award_strategy", "PER_EVENT",
                        "threshold_value", new BigDecimal("1"), "points_awarded", new BigDecimal("2"), "enabled", true)
        );

        List<Map<String, Object>> awards = service.evaluateRules(rules, Map.of("GOALS", 2, "ASSISTS", 1));
        assertEquals(2, awards.size());
        assertEquals(new BigDecimal("6"), awards.get(0).get("points"));
        assertEquals(new BigDecimal("2"), awards.get(1).get("points"));
    }

    @Test
    void verifySubmissionThrowsConflictOnConcurrentUpdate() {
        UUID subId = UUID.randomUUID();
        when(jdbcTemplate.queryForMap("SELECT * FROM athlete_performance_submissions WHERE id = ?", subId))
                .thenReturn(Map.of("id", subId, "status", "SUBMITTED", "competition_id", UUID.randomUUID(),
                        "match_id", UUID.randomUUID(), "team_id", UUID.randomUUID(), "athlete_id", UUID.randomUUID(), "version", 1));
        when(jdbcTemplate.update(anyString(), eq(userId), eq(subId), eq(1))).thenReturn(0);

        assertThrows(ConflictException.class, () -> service.verifySubmission(auth, subId));
    }

    @Test
    void manualAdjustmentRequiresSuperAdminAndReason() {
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(false);
        assertThrows(UnauthorizedOperationException.class, () -> service.manualAdjustment(
                auth, Map.of("athleteId", UUID.randomUUID().toString(), "competitionId", UUID.randomUUID().toString(),
                        "points", 5, "reason", "Bonus")));

        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(true);
        assertThrows(BusinessRuleException.class, () -> service.manualAdjustment(
                auth, Map.of("athleteId", UUID.randomUUID().toString(), "competitionId", UUID.randomUUID().toString(),
                        "points", 5, "reason", "   ")));
    }
}
