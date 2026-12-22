package com.leaguenex.health.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AthleteHealthService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public AthleteHealthService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    private void requireStaffOrAdmin() {
        if (!scopedAccessService.isSuperAdmin()
                && !scopedAccessService.hasRole("CLUB_ADMIN")
                && !scopedAccessService.hasRole("COACH")) {
            throw new ForbiddenException("Only authorized medical/club staff or coaches can manage athlete health records");
        }
    }

    private void requireAthleteViewAccess(UUID athleteId) {
        if (scopedAccessService.isSuperAdmin()
                || scopedAccessService.hasRole("CLUB_ADMIN")
                || scopedAccessService.hasRole("COACH")) {
            return;
        }
        if (scopedAccessService.hasRole("ATHLETE")) {
            Long own = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM athlete_user_links WHERE athlete_id = ? AND user_id = ?",
                    Long.class, athleteId, currentUserId());
            if (own != null && own > 0) {
                return;
            }
        }
        throw new ForbiddenException("Unauthorized to view this athlete's health records");
    }

    @Transactional
    public Map<String, Object> recordAssessment(UUID athleteId, String fitnessStatus, String availabilityStatus,
                                                BigDecimal vo2Max, Integer restingHr, BigDecimal bodyFatPct,
                                                String physioReport, String notes) {
        requireStaffOrAdmin();
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO athlete_health_assessments
                (id, athlete_id, assessed_by, assessment_date, fitness_status, availability_status, vo2_max, resting_hr, body_fat_pct, physio_report, notes)
                VALUES (?, ?, ?, CURRENT_DATE, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, athleteId, currentUserId(),
                fitnessStatus != null ? fitnessStatus.toUpperCase() : "FIT",
                availabilityStatus != null ? availabilityStatus.toUpperCase() : "AVAILABLE",
                vo2Max, restingHr, bodyFatPct, physioReport, notes);
        return Map.of("id", id, "athleteId", athleteId, "fitnessStatus", fitnessStatus != null ? fitnessStatus : "FIT");
    }

    @Transactional
    public Map<String, Object> logTrainingLoad(UUID athleteId, LocalDate sessionDate, int durationMinutes, int intensityRpe, String notes) {
        requireStaffOrAdmin();
        if (intensityRpe < 1 || intensityRpe > 10 || durationMinutes <= 0) {
            throw new BadRequestException("Invalid training load duration or RPE (1-10)");
        }
        int loadAu = durationMinutes * intensityRpe;
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO athlete_training_loads (id, athlete_id, session_date, duration_minutes, intensity_rpe, training_load_au, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                id, athleteId, sessionDate != null ? sessionDate : LocalDate.now(), durationMinutes, intensityRpe, loadAu, notes);
        return Map.of("id", id, "athleteId", athleteId, "trainingLoadAu", loadAu);
    }

    @Transactional
    public Map<String, Object> recordInjury(UUID athleteId, String category, String severity, LocalDate injuryDate,
                                            LocalDate expectedRecoveryDate, String physioRecommendation) {
        requireStaffOrAdmin();
        String sev = severity == null ? "MODERATE" : severity.trim().toUpperCase();
        if (!Set.of("LOW", "MODERATE", "HIGH", "CRITICAL").contains(sev)) {
            throw new BadRequestException("Invalid injury severity: " + severity);
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO athlete_injuries
                (id, athlete_id, recorded_by, category, severity, injury_date, recovery_start_date, expected_recovery_date, physio_recommendation)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, athleteId, currentUserId(), category, sev,
                injuryDate != null ? injuryDate : LocalDate.now(),
                LocalDate.now(), expectedRecoveryDate, physioRecommendation);
        return Map.of("id", id, "athleteId", athleteId, "severity", sev);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAthleteHealthDashboard(UUID athleteId) {
        requireAthleteViewAccess(athleteId);
        List<Map<String, Object>> assessments = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_health_assessments WHERE athlete_id = ? ORDER BY assessment_date DESC LIMIT 20",
                athleteId);
        List<Map<String, Object>> loads = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_training_loads WHERE athlete_id = ? ORDER BY session_date DESC LIMIT 30",
                athleteId);
        List<Map<String, Object>> injuries = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_injuries WHERE athlete_id = ? ORDER BY injury_date DESC LIMIT 20",
                athleteId);

        Long weeklyLoad = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(training_load_au), 0) FROM athlete_training_loads WHERE athlete_id = ? AND session_date >= CURRENT_DATE - INTERVAL '7 days'",
                Long.class, athleteId);
        Long monthlyLoad = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(training_load_au), 0) FROM athlete_training_loads WHERE athlete_id = ? AND session_date >= CURRENT_DATE - INTERVAL '28 days'",
                Long.class, athleteId);

        long w = weeklyLoad != null ? weeklyLoad : 0L;
        long mAvg = monthlyLoad != null ? monthlyLoad / 4 : 0L;
        String riskLevel = "LOW";
        String explanation = "Training load is within normal range.";
        if (mAvg > 0 && w > mAvg * 1.5) {
            riskLevel = "HIGH";
            explanation = "Weekly training load (" + w + " AU) exceeds 150% of 4-week average (" + mAvg + " AU).";
        } else if (mAvg > 0 && w > mAvg * 1.2) {
            riskLevel = "MODERATE";
            explanation = "Weekly training load (" + w + " AU) is 20%+ above 4-week average (" + mAvg + " AU).";
        }

        return Map.of(
                "athleteId", athleteId,
                "assessments", assessments,
                "trainingLoads", loads,
                "injuries", injuries,
                "weeklyLoadAu", w,
                "monthlyLoadAu", monthlyLoad != null ? monthlyLoad : 0L,
                "injuryRiskIndicator", Map.of(
                        "level", riskLevel,
                        "explanation", explanation,
                        "disclaimer", "Workload indicator only — not a medical diagnosis."
                )
        );
    }
}
