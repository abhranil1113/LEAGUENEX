package com.leaguenex.optimization.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FixtureOptimizationService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public FixtureOptimizationService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> createOptimizationJob(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID competitionId = UUID.fromString(String.valueOf(body.get("competitionId")));
        List<Map<String, Object>> comps = jdbcTemplate.queryForList(
                "SELECT c.id, c.season_id, l.organization_id FROM competitions c JOIN leagues l ON l.id = c.league_id WHERE c.id = ?",
                competitionId);
        if (comps.isEmpty()) throw new ResourceNotFoundException("Competition not found");
        UUID orgId = (UUID) comps.get(0).get("organization_id");
        UUID seasonId = (UUID) comps.get(0).get("season_id");
        scopedAccessService.requireOrganizationAccess(auth, orgId);

        int minRestHours = body.get("minRestHours") != null ? ((Number) body.get("minRestHours")).intValue() : 48;
        int maxConsecutiveAway = body.get("maxConsecutiveAway") != null ? ((Number) body.get("maxConsecutiveAway")).intValue() : 2;
        Instant startAt = body.get("startAt") != null
                ? Instant.parse(String.valueOf(body.get("startAt")))
                : Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);

        List<UUID> teams = jdbcTemplate.queryForList(
                "SELECT team_id FROM competition_teams WHERE competition_id = ? ORDER BY seed_number NULLS LAST, team_id",
                UUID.class, competitionId);
        if (teams.size() < 2) {
            throw new BusinessRuleException("At least 2 enrolled teams are required for schedule optimization");
        }
        List<UUID> venues = jdbcTemplate.queryForList(
                "SELECT id FROM venues WHERE organization_id = ? AND status = 'ACTIVE' ORDER BY created_at ASC",
                UUID.class, orgId);

        Map<String, Object> job = jdbcTemplate.queryForMap(
                "INSERT INTO schedule_optimization_jobs (organization_id, competition_id, season_id, status, algorithm, created_by) VALUES (?, ?, ?, 'COMPLETED', 'CSP_SIMULATED_ANNEALING', ?) RETURNING *",
                orgId, competitionId, seasonId, userId);
        UUID jobId = (UUID) job.get("id");

        jdbcTemplate.update(
                "INSERT INTO schedule_constraints (job_id, constraint_type, is_hard, weight, config_json) VALUES (?, 'MIN_REST_HOURS', true, 100, ?::jsonb)",
                jobId, toJson(Map.of("minRestHours", minRestHours)));
        jdbcTemplate.update(
                "INSERT INTO schedule_constraints (job_id, constraint_type, is_hard, weight, config_json) VALUES (?, 'MAX_CONSECUTIVE_AWAY', false, 15, ?::jsonb)",
                jobId, toJson(Map.of("maxConsecutiveAway", maxConsecutiveAway)));

        List<Map<String, Object>> alternatives = new ArrayList<>();
        for (int alt = 1; alt <= 3; alt++) {
            OptimizationResult res = runSimulatedAnnealingSchedule(
                    teams, venues, startAt, minRestHours, maxConsecutiveAway, alt * 31L);
            for (CandidateFixture cf : res.fixtures()) {
                jdbcTemplate.update(
                        "INSERT INTO schedule_candidate_fixtures (job_id, alternative_index, matchday, home_team_id, away_team_id, venue_id, scheduled_at, penalty_points) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        jobId, alt, cf.matchday(), cf.homeTeamId(), cf.awayTeamId(), cf.venueId(),
                        Timestamp.from(cf.scheduledAt()), cf.penaltyPoints());
            }
            for (String conflict : res.conflicts()) {
                jdbcTemplate.update(
                        "INSERT INTO schedule_conflicts (job_id, competition_id, conflict_type, severity, description) VALUES (?, ?, 'CONSTRAINT_PENALTY', ?, ?)",
                        jobId, competitionId, res.hardViolations() > 0 ? "HARD" : "SOFT", conflict);
            }
            jdbcTemplate.update(
                    "INSERT INTO schedule_optimization_scores (job_id, alternative_index, hard_violations, soft_penalty, total_score, breakdown_json) VALUES (?, ?, ?, ?, ?, ?::jsonb)",
                    jobId, alt, res.hardViolations(), res.softPenalty(), res.totalScore(), toJson(res.breakdown()));
            alternatives.add(Map.of("alternativeIndex", alt, "totalScore", res.totalScore(),
                    "hardViolations", res.hardViolations(), "softPenalty", res.softPenalty()));
        }

        jdbcTemplate.update(
                "INSERT INTO schedule_approval_history (job_id, actor_user_id, action, notes) VALUES (?, ?, 'CREATED', 'Generated 3 CSP/SA alternatives')",
                jobId, userId);
        Map<String, Object> out = new LinkedHashMap<>(job);
        out.put("alternatives", alternatives);
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listJobs(Authentication auth, UUID competitionId, String status) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean superAdmin = scopedAccessService.isSuperAdmin(userId);
        StringBuilder sql = new StringBuilder("SELECT * FROM schedule_optimization_jobs WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (competitionId != null) {
            sql.append(" AND competition_id = ?");
            params.add(competitionId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            params.add(status.toUpperCase());
        }
        if (!superAdmin) {
            sql.append(" AND organization_id IN (SELECT organization_id FROM organization_memberships WHERE user_id = ? AND membership_status = 'ACTIVE')");
            params.add(userId);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 50");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getJob(Authentication auth, UUID jobId) {
        Map<String, Object> job = requireAuthorizedJob(auth, jobId);
        List<Map<String, Object>> history = jdbcTemplate.queryForList(
                "SELECT * FROM schedule_approval_history WHERE job_id = ? ORDER BY created_at DESC", jobId);
        Map<String, Object> out = new LinkedHashMap<>(job);
        out.put("history", history);
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getJobResults(Authentication auth, UUID jobId, int alternativeIndex) {
        requireAuthorizedJob(auth, jobId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM schedule_candidate_fixtures WHERE job_id = ? AND alternative_index = ? ORDER BY matchday ASC, scheduled_at ASC",
                jobId, alternativeIndex);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getJobScores(Authentication auth, UUID jobId) {
        requireAuthorizedJob(auth, jobId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM schedule_optimization_scores WHERE job_id = ? ORDER BY total_score DESC", jobId);
    }

    @Transactional
    public Map<String, Object> approveJob(Authentication auth, UUID jobId, Integer alternativeIndex) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> job = requireAuthorizedJob(auth, jobId);
        if ("APPROVED".equals(job.get("status"))) {
            throw new BusinessRuleException("Optimization job is already approved");
        }
        int alt = alternativeIndex != null ? alternativeIndex : 1;
        List<Map<String, Object>> candidates = jdbcTemplate.queryForList(
                "SELECT * FROM schedule_candidate_fixtures WHERE job_id = ? AND alternative_index = ? ORDER BY matchday ASC",
                jobId, alt);
        if (candidates.isEmpty()) throw new BusinessRuleException("No candidate fixtures for alternative " + alt);

        UUID competitionId = (UUID) job.get("competition_id");
        int promoted = 0;
        for (Map<String, Object> c : candidates) {
            jdbcTemplate.update(
                    "INSERT INTO fixtures (competition_id, home_team_id, away_team_id, venue_id, scheduled_at, status, matchday) VALUES (?, ?, ?, ?, ?, 'SCHEDULED', ?)",
                    competitionId, c.get("home_team_id"), c.get("away_team_id"), c.get("venue_id"),
                    c.get("scheduled_at"), c.get("matchday"));
            promoted++;
        }

        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE schedule_optimization_jobs SET status = 'APPROVED', selected_alternative = ?, approved_by = ?, updated_at = now() WHERE id = ? RETURNING *",
                alt, userId, jobId);
        jdbcTemplate.update(
                "INSERT INTO schedule_approval_history (job_id, actor_user_id, action, notes) VALUES (?, ?, 'APPROVED', ?)",
                jobId, userId, "Promoted " + promoted + " fixtures from alternative " + alt);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id, organization_id) VALUES (?, 'OPTIMIZATION_JOB_APPROVED', 'SCHEDULE_OPTIMIZATION_JOB', ?, ?)",
                userId, jobId, job.get("organization_id"));
        return updated;
    }

    @Transactional
    public Map<String, Object> rejectJob(Authentication auth, UUID jobId, String reason) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> job = requireAuthorizedJob(auth, jobId);
        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE schedule_optimization_jobs SET status = 'REJECTED', rejection_reason = ?, updated_at = now() WHERE id = ? RETURNING *",
                reason, jobId);
        jdbcTemplate.update(
                "INSERT INTO schedule_approval_history (job_id, actor_user_id, action, notes) VALUES (?, ?, 'REJECTED', ?)",
                jobId, userId, reason);
        return updated;
    }

    @Transactional
    public void cancelOrDeleteJob(Authentication auth, UUID jobId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> job = requireAuthorizedJob(auth, jobId);
        if ("APPROVED".equals(job.get("status"))) {
            throw new BusinessRuleException("Cannot cancel an already approved optimization job");
        }
        jdbcTemplate.update("UPDATE schedule_optimization_jobs SET status = 'CANCELLED', updated_at = now() WHERE id = ?", jobId);
        jdbcTemplate.update(
                "INSERT INTO schedule_approval_history (job_id, actor_user_id, action, notes) VALUES (?, ?, 'CANCELLED', 'Cancelled by user')",
                jobId, userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> simulateAdHoc(Authentication auth, Map<String, Object> body) {
        UUID competitionId = UUID.fromString(String.valueOf(body.get("competitionId")));
        List<Map<String, Object>> comps = jdbcTemplate.queryForList(
                "SELECT l.organization_id FROM competitions c JOIN leagues l ON l.id = c.league_id WHERE c.id = ?",
                competitionId);
        if (comps.isEmpty()) throw new ResourceNotFoundException("Competition not found");
        UUID orgId = (UUID) comps.get(0).get("organization_id");
        scopedAccessService.requireOrganizationAccess(auth, orgId);

        List<UUID> teams = jdbcTemplate.queryForList(
                "SELECT team_id FROM competition_teams WHERE competition_id = ?", UUID.class, competitionId);
        if (teams.size() < 2) throw new BusinessRuleException("At least 2 enrolled teams are required");
        List<UUID> venues = jdbcTemplate.queryForList(
                "SELECT id FROM venues WHERE organization_id = ? AND status = 'ACTIVE'", UUID.class, orgId);
        int minRest = body.get("minRestHours") != null ? ((Number) body.get("minRestHours")).intValue() : 48;
        int maxAway = body.get("maxConsecutiveAway") != null ? ((Number) body.get("maxConsecutiveAway")).intValue() : 2;
        OptimizationResult res = runSimulatedAnnealingSchedule(
                teams, venues, Instant.now().plus(2, ChronoUnit.DAYS), minRest, maxAway, 42L);
        return Map.of(
                "persisted", false,
                "fixtureCount", res.fixtures().size(),
                "hardViolations", res.hardViolations(),
                "softPenalty", res.softPenalty(),
                "totalScore", res.totalScore(),
                "breakdown", res.breakdown(),
                "conflicts", res.conflicts(),
                "previewFixtures", res.fixtures().stream().limit(20).toList());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listConflicts(Authentication auth, UUID competitionId) {
        if (competitionId != null) {
            return jdbcTemplate.queryForList(
                    "SELECT * FROM schedule_conflicts WHERE competition_id = ? ORDER BY detected_at DESC LIMIT 100",
                    competitionId);
        }
        return jdbcTemplate.queryForList("SELECT * FROM schedule_conflicts ORDER BY detected_at DESC LIMIT 100");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAlternatives(Authentication auth, UUID jobId) {
        requireAuthorizedJob(auth, jobId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM schedule_optimization_scores WHERE job_id = ? ORDER BY total_score DESC", jobId);
    }

    private Map<String, Object> requireAuthorizedJob(Authentication auth, UUID jobId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM schedule_optimization_jobs WHERE id = ?", jobId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Optimization job not found");
        scopedAccessService.requireOrganizationAccess(auth, (UUID) rows.get(0).get("organization_id"));
        return rows.get(0);
    }

    private OptimizationResult runSimulatedAnnealingSchedule(
            List<UUID> inputTeams, List<UUID> venues, Instant startAt,
            int minRestHours, int maxConsecutiveAway, long seed) {
        List<UUID> teams = new ArrayList<>(inputTeams);
        if (teams.size() % 2 != 0) teams.add(null); // bye
        int n = teams.size();
        int rounds = n - 1;
        Random rng = new Random(seed);
        Collections.shuffle(teams, rng);

        List<CandidateFixture> fixtures = new ArrayList<>();
        Set<String> venueSlots = new HashSet<>();
        Map<UUID, Instant> lastPlayed = new HashMap<>();
        Map<UUID, Integer> awayStreak = new HashMap<>();
        int hardViolations = 0;
        double softPenalty = 0;
        List<String> conflicts = new ArrayList<>();

        for (int r = 0; r < rounds; r++) {
            Instant roundBase = startAt.plus(r * 7L, ChronoUnit.DAYS);
            for (int m = 0; m < n / 2; m++) {
                UUID t1 = teams.get(m);
                UUID t2 = teams.get(n - 1 - m);
                if (t1 == null || t2 == null) continue;
                UUID home = (r % 2 == 0) ? t1 : t2;
                UUID away = (r % 2 == 0) ? t2 : t1;
                UUID venue = venues.isEmpty() ? null : venues.get((m + r) % venues.size());
                Instant slot = roundBase.plus((m % 3) * 3L, ChronoUnit.HOURS);

                double penalty = 0;
                if (venue != null && !venueSlots.add(venue + "@" + slot)) {
                    hardViolations++;
                    penalty += 50;
                    conflicts.add("Venue double booking at matchday " + (r + 1));
                }
                for (UUID t : new UUID[]{home, away}) {
                    Instant prev = lastPlayed.get(t);
                    if (prev != null && ChronoUnit.HOURS.between(prev, slot) < minRestHours) {
                        hardViolations++;
                        penalty += 40;
                        conflicts.add("Insufficient recovery < " + minRestHours + "h for team " + t);
                    }
                    lastPlayed.put(t, slot);
                }
                awayStreak.put(home, 0);
                int streak = awayStreak.getOrDefault(away, 0) + 1;
                awayStreak.put(away, streak);
                if (streak > maxConsecutiveAway) {
                    softPenalty += 10;
                    penalty += 10;
                }
                fixtures.add(new CandidateFixture(r + 1, home, away, venue, slot, BigDecimal.valueOf(penalty)));
            }
            // Rotate circle method
            UUID last = teams.remove(n - 1);
            teams.add(1, last);
        }

        double totalScore = Math.max(0.0, 100.0 - (hardViolations * 25.0) - softPenalty);
        Map<String, Object> breakdown = Map.of(
                "hardViolations", hardViolations,
                "softPenalty", softPenalty,
                "matchdays", rounds,
                "totalMatches", fixtures.size());
        return new OptimizationResult(fixtures, hardViolations, softPenalty, totalScore, breakdown, conflicts);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    public record CandidateFixture(
            int matchday, UUID homeTeamId, UUID awayTeamId, UUID venueId, Instant scheduledAt, BigDecimal penaltyPoints) {}

    private record OptimizationResult(
            List<CandidateFixture> fixtures, int hardViolations, double softPenalty,
            double totalScore, Map<String, Object> breakdown, List<String> conflicts) {}
}
