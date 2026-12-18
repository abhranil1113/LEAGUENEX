package com.leaguenex.platform.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.storage.FileService;
import com.leaguenex.common.storage.FileService.FileUploadResponse;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BatchTwoThreePlatformService {

    private static final Set<String> VALID_ENROLLMENT_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED", "COMPLETED");
    private static final Set<String> VALID_TRAVEL_STATUSES = Set.of("PLANNED", "APPROVED", "COMPLETED", "CANCELLED");
    private static final Set<String> VALID_VOLUNTEER_STATUSES = Set.of("ACTIVE", "INACTIVE");

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final FileService fileService;

    public BatchTwoThreePlatformService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            FileService fileService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.fileService = fileService;
    }

    // ── Academy ─────────────────────────────────────────────────────────────

    @Transactional
    public Map<String, Object> createEnrollmentEvaluation(
            Authentication auth, UUID enrollmentId, Map<String, Object> body) {
        UUID coachId = scopedAccessService.currentUserId(auth);
        List<UUID> existing = jdbcTemplate.queryForList(
                "SELECT id FROM academy_enrollments WHERE id = ?", UUID.class, enrollmentId);
        if (existing.isEmpty()) throw new ResourceNotFoundException("Academy enrollment not found");
        int score = ((Number) body.get("score")).intValue();
        if (score < 1 || score > 10) throw new BusinessRuleException("Evaluation score must be between 1 and 10");
        return jdbcTemplate.queryForMap(
                "INSERT INTO academy_evaluations (enrollment_id, coach_user_id, score, notes) VALUES (?, ?, ?, ?) RETURNING *",
                enrollmentId, coachId, score, body.get("notes"));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listEnrollmentEvaluations(UUID enrollmentId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM academy_evaluations WHERE enrollment_id = ? ORDER BY evaluated_at DESC", enrollmentId);
    }

    @Transactional
    public Map<String, Object> transitionEnrollmentStatus(UUID enrollmentId, String status) {
        String normalized = requireNonBlank(status, "status").toUpperCase();
        if (!VALID_ENROLLMENT_STATUSES.contains(normalized)) {
            throw new BusinessRuleException("Invalid enrollment status: " + normalized);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE academy_enrollments SET status = ? WHERE id = ? RETURNING *", normalized, enrollmentId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Academy enrollment not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> updateAcademyProgram(UUID programId, Map<String, Object> body) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE academy_programs
                SET name = COALESCE(?, name),
                    age_group = COALESCE(?, age_group),
                    curriculum = COALESCE(?, curriculum)
                WHERE id = ? RETURNING *
                """,
                body.get("name"), body.get("ageGroup"), body.get("curriculum"), programId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Academy program not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> archiveAcademyProgram(UUID programId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE academy_programs SET active = false WHERE id = ? RETURNING *", programId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Academy program not found");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAcademyCoaches(UUID programId) {
        return jdbcTemplate.queryForList(
                """
                SELECT ac.*, u.first_name, u.last_name, u.email
                FROM academy_coaches ac
                JOIN users u ON u.id = ac.user_id
                WHERE ac.program_id = ?
                ORDER BY ac.assigned_at DESC
                """,
                programId);
    }

    @Transactional
    public void removeAcademyCoach(UUID programId, UUID userId) {
        int deleted = jdbcTemplate.update(
                "DELETE FROM academy_coaches WHERE program_id = ? AND user_id = ?", programId, userId);
        if (deleted == 0) throw new ResourceNotFoundException("Academy coach assignment not found");
    }

    // ── Training & Fitness ──────────────────────────────────────────────────

    @Transactional
    public Map<String, Object> recordWorkload(Authentication auth, UUID athleteId, Map<String, Object> body) {
        UUID recorderId = scopedAccessService.currentUserId(auth);
        int rpe = ((Number) body.get("rpe")).intValue();
        int duration = ((Number) body.get("durationMinutes")).intValue();
        if (rpe < 1 || rpe > 10) throw new BusinessRuleException("RPE must be between 1 and 10");
        if (duration <= 0) throw new BusinessRuleException("durationMinutes must be positive");
        Integer distance = body.get("distanceMeters") != null ? ((Number) body.get("distanceMeters")).intValue() : null;
        return jdbcTemplate.queryForMap(
                "INSERT INTO training_workloads (athlete_id, recorded_by, rpe, duration_minutes, distance_meters) VALUES (?, ?, ?, ?, ?) RETURNING *",
                athleteId, recorderId, rpe, duration, distance);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAthleteWorkloads(UUID athleteId) {
        return jdbcTemplate.queryForList(
                "SELECT *, (rpe * duration_minutes) AS session_load FROM training_workloads WHERE athlete_id = ? ORDER BY recorded_at DESC LIMIT 50",
                athleteId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> calculateAthleteReadiness(UUID athleteId) {
        Double acuteLoad = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(rpe * duration_minutes), 0) FROM training_workloads WHERE athlete_id = ? AND recorded_at >= now() - interval '7 days'",
                Double.class, athleteId);
        Double chronicLoad = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(rpe * duration_minutes) / 4.0, 0) FROM training_workloads WHERE athlete_id = ? AND recorded_at >= now() - interval '28 days'",
                Double.class, athleteId);
        Long injuredCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM training_attendance WHERE athlete_id = ? AND status = 'INJURED' AND recorded_at >= now() - interval '14 days'",
                Long.class, athleteId);
        Long fitnessTestsCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fitness_tests WHERE athlete_id = ?", Long.class, athleteId);

        double acute = acuteLoad != null ? acuteLoad : 0.0;
        double chronic = chronicLoad != null ? chronicLoad : 0.0;
        double acwr = chronic > 0 ? acute / chronic : (acute > 0 ? 1.2 : 1.0);
        int injured = injuredCount != null ? injuredCount.intValue() : 0;

        int score = 90;
        if (acwr > 1.5) score -= 25;
        else if (acwr > 1.3) score -= 12;
        else if (acwr < 0.7 && acute > 0) score -= 10;
        score -= Math.min(40, injured * 20);
        score = Math.max(0, Math.min(100, score));

        String status = score >= 75 ? "READY" : (score >= 50 ? "MONITOR" : "FATIGUED_OR_INJURED");
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("athleteId", athleteId);
        res.put("readinessScore", score);
        res.put("readinessStatus", status);
        res.put("acuteLoad7d", Math.round(acute));
        res.put("chronicWeeklyLoad28d", Math.round(chronic));
        res.put("acuteChronicWorkloadRatio", BigDecimal.valueOf(acwr).setScale(2, RoundingMode.HALF_UP));
        res.put("recentInjuredSessions", injured);
        res.put("fitnessTestsRecorded", fitnessTestsCount != null ? fitnessTestsCount : 0L);
        return res;
    }

    @Transactional
    public Map<String, Object> updateTrainingSession(UUID sessionId, Map<String, Object> body) {
        Timestamp sessionDate = body.get("sessionDate") != null
                ? Timestamp.from(Instant.parse(String.valueOf(body.get("sessionDate")))) : null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE training_sessions
                SET title = COALESCE(?, title),
                    session_date = COALESCE(?, session_date),
                    location = COALESCE(?, location),
                    notes = COALESCE(?, notes)
                WHERE id = ? RETURNING *
                """,
                body.get("title"), sessionDate, body.get("location"), body.get("notes"), sessionId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Training session not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> cancelTrainingSession(UUID sessionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE training_sessions SET status = 'CANCELLED' WHERE id = ? RETURNING *", sessionId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Training session not found");
        return rows.get(0);
    }

    // ── Equipment ───────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listLowStockEquipment(int threshold) {
        int safeThreshold = Math.max(0, threshold);
        return jdbcTemplate.queryForList(
                "SELECT * FROM equipment_items WHERE quantity <= ? AND condition_status <> 'RETIRED' ORDER BY quantity ASC",
                safeThreshold);
    }

    @Transactional
    public Map<String, Object> assignEquipmentWithStock(Map<String, Object> body) {
        UUID itemId = UUID.fromString(String.valueOf(body.get("itemId")));
        int qty = body.get("quantity") != null ? ((Number) body.get("quantity")).intValue() : 1;
        if (qty <= 0) throw new BusinessRuleException("Assignment quantity must be positive");

        int updated = jdbcTemplate.update(
                "UPDATE equipment_items SET quantity = quantity - ? WHERE id = ? AND quantity >= ? AND condition_status <> 'RETIRED'",
                qty, itemId, qty);
        if (updated == 0) {
            throw new BusinessRuleException("Insufficient available equipment stock or item retired");
        }
        return jdbcTemplate.queryForMap(
                "INSERT INTO equipment_assignments (item_id, assigned_to_type, assigned_to_id, quantity) VALUES (?, ?, ?, ?) RETURNING *",
                itemId, String.valueOf(body.get("assignedToType")).toUpperCase(),
                UUID.fromString(String.valueOf(body.get("assignedToId"))), qty);
    }

    @Transactional
    public Map<String, Object> returnEquipmentWithStock(UUID assignmentId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE equipment_assignments SET returned_at = now() WHERE id = ? AND returned_at IS NULL RETURNING *",
                assignmentId);
        if (rows.isEmpty()) {
            throw new BusinessRuleException("Equipment assignment not found or already returned");
        }
        Map<String, Object> assignment = rows.get(0);
        jdbcTemplate.update(
                "UPDATE equipment_items SET quantity = quantity + ? WHERE id = ?",
                ((Number) assignment.get("quantity")).intValue(), assignment.get("item_id"));
        return assignment;
    }

    @Transactional
    public Map<String, Object> completeMaintenance(UUID maintenanceId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE equipment_maintenance SET completed = true WHERE id = ? RETURNING *", maintenanceId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Maintenance record not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> retireEquipmentItem(UUID itemId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE equipment_items SET condition_status = 'RETIRED' WHERE id = ? RETURNING *", itemId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Equipment item not found");
        return rows.get(0);
    }

    // ── Travel & Logistics ──────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getTravelCost(UUID planId) {
        List<UUID> ids = jdbcTemplate.queryForList("SELECT id FROM travel_plans WHERE id = ?", UUID.class, planId);
        if (ids.isEmpty()) throw new ResourceNotFoundException("Travel plan not found");
        BigDecimal accommodationCost = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(cost_amount), 0) FROM accommodation_bookings WHERE travel_plan_id = ?",
                BigDecimal.class, planId);
        BigDecimal transportCost = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(cost_amount), 0) FROM transport_bookings WHERE travel_plan_id = ?",
                BigDecimal.class, planId);
        BigDecimal acc = accommodationCost != null ? accommodationCost : BigDecimal.ZERO;
        BigDecimal tr = transportCost != null ? transportCost : BigDecimal.ZERO;
        return Map.of("planId", planId, "accommodationCost", acc, "transportCost", tr, "totalCost", acc.add(tr));
    }

    @Transactional
    public Map<String, Object> updateTravelPlan(UUID planId, Map<String, Object> body) {
        Timestamp dep = body.get("departureAt") != null
                ? Timestamp.from(Instant.parse(String.valueOf(body.get("departureAt")))) : null;
        Timestamp ret = body.get("returnAt") != null
                ? Timestamp.from(Instant.parse(String.valueOf(body.get("returnAt")))) : null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE travel_plans
                SET destination = COALESCE(?, destination),
                    departure_at = COALESCE(?, departure_at),
                    return_at = COALESCE(?, return_at)
                WHERE id = ? RETURNING *
                """,
                body.get("destination"), dep, ret, planId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Travel plan not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> updateTravelPlanStatus(UUID planId, String status) {
        String normalized = requireNonBlank(status, "status").toUpperCase();
        if (!VALID_TRAVEL_STATUSES.contains(normalized)) {
            throw new BusinessRuleException("Invalid travel status: " + normalized);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE travel_plans SET status = ? WHERE id = ? RETURNING *", normalized, planId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Travel plan not found");
        return rows.get(0);
    }

    // ── Volunteers ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getVolunteerHours(UUID volunteerId) {
        List<UUID> ids = jdbcTemplate.queryForList("SELECT id FROM volunteers WHERE id = ?", UUID.class, volunteerId);
        if (ids.isEmpty()) throw new ResourceNotFoundException("Volunteer not found");
        BigDecimal hours = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(hours_worked), 0) FROM volunteer_assignments WHERE volunteer_id = ?",
                BigDecimal.class, volunteerId);
        Long shiftsCompleted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM volunteer_assignments WHERE volunteer_id = ? AND attendance_status = 'COMPLETED'",
                Long.class, volunteerId);
        return Map.of("volunteerId", volunteerId,
                "totalHoursWorked", hours != null ? hours : BigDecimal.ZERO,
                "completedShifts", shiftsCompleted != null ? shiftsCompleted : 0L);
    }

    @Transactional
    public void removeVolunteerShiftAssignment(UUID shiftId, UUID volunteerId) {
        int deleted = jdbcTemplate.update(
                "DELETE FROM volunteer_assignments WHERE shift_id = ? AND volunteer_id = ?", shiftId, volunteerId);
        if (deleted == 0) throw new ResourceNotFoundException("Volunteer assignment not found");
    }

    @Transactional
    public Map<String, Object> checkOutVolunteerShift(UUID shiftId, UUID volunteerId, BigDecimal explicitHours) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT va.id, va.checked_in_at, vs.starts_at
                FROM volunteer_assignments va
                JOIN volunteer_shifts vs ON vs.id = va.shift_id
                WHERE va.shift_id = ? AND va.volunteer_id = ?
                """,
                shiftId, volunteerId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Volunteer assignment not found");
        Timestamp startRef = (Timestamp) rows.get(0).get("checked_in_at");
        if (startRef == null) startRef = (Timestamp) rows.get(0).get("starts_at");
        BigDecimal hours = explicitHours;
        if (hours == null && startRef != null) {
            long seconds = Math.max(0L, Instant.now().getEpochSecond() - startRef.toInstant().getEpochSecond());
            hours = BigDecimal.valueOf(seconds / 3600.0).setScale(2, RoundingMode.HALF_UP);
        }
        return jdbcTemplate.queryForMap(
                "UPDATE volunteer_assignments SET attendance_status = 'COMPLETED', checked_out_at = now(), hours_worked = COALESCE(?, hours_worked) WHERE shift_id = ? AND volunteer_id = ? RETURNING *",
                hours, shiftId, volunteerId);
    }

    @Transactional
    public Map<String, Object> updateVolunteerStatus(UUID volunteerId, String status) {
        String normalized = requireNonBlank(status, "status").toUpperCase();
        if (!VALID_VOLUNTEER_STATUSES.contains(normalized)) {
            throw new BusinessRuleException("Invalid volunteer status: " + normalized);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE volunteers SET status = ? WHERE id = ? RETURNING *", normalized, volunteerId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Volunteer not found");
        return rows.get(0);
    }

    // ── Referee Performance ─────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRefereeTrend(UUID refereeId) {
        return jdbcTemplate.queryForList(
                "SELECT id, match_id, overall_score, created_at FROM referee_evaluations WHERE referee_user_id = ? ORDER BY created_at ASC",
                refereeId);
    }

    @Transactional
    public Map<String, Object> updateRefereeEvaluation(UUID evaluationId, Map<String, Object> body) {
        BigDecimal score = body.get("overallScore") != null
                ? new BigDecimal(String.valueOf(body.get("overallScore"))) : null;
        if (score != null && (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(BigDecimal.TEN) > 0)) {
            throw new BusinessRuleException("overallScore must be between 0 and 10");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE referee_evaluations SET overall_score = COALESCE(?, overall_score), feedback = COALESCE(?, feedback) WHERE id = ? RETURNING *",
                score, body.get("feedback"), evaluationId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Referee evaluation not found");
        return rows.get(0);
    }

    // ── Fantasy Sports ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getFantasySquad(UUID teamId) {
        List<Map<String, Object>> teamRows = jdbcTemplate.queryForList(
                """
                SELECT ft.*, fl.budget_cap, fl.max_squad_size
                FROM fantasy_teams ft
                JOIN fantasy_leagues fl ON fl.id = ft.fantasy_league_id
                WHERE ft.id = ?
                """,
                teamId);
        if (teamRows.isEmpty()) throw new ResourceNotFoundException("Fantasy team not found");
        Map<String, Object> team = teamRows.get(0);
        List<Map<String, Object>> players = jdbcTemplate.queryForList(
                """
                SELECT ftp.*, a.first_name, a.last_name
                FROM fantasy_team_players ftp
                JOIN athletes a ON a.id = ftp.athlete_id
                WHERE ftp.fantasy_team_id = ?
                ORDER BY ftp.is_captain DESC, ftp.purchase_price DESC
                """,
                teamId);
        BigDecimal spent = BigDecimal.ZERO;
        for (Map<String, Object> p : players) {
            spent = spent.add((BigDecimal) p.get("purchase_price"));
        }
        BigDecimal budgetCap = (BigDecimal) team.get("budget_cap");
        return Map.of(
                "team", team,
                "players", players,
                "budgetSpent", spent,
                "remainingBudget", budgetCap.subtract(spent));
    }

    @Transactional
    public Map<String, Object> addFantasyPlayer(
            Authentication auth, UUID teamId, UUID athleteId, BigDecimal price, boolean isCaptain) {
        requireFantasyTeamOwner(auth, teamId);
        BigDecimal safePrice = price != null ? price : BigDecimal.TEN;
        if (safePrice.compareTo(BigDecimal.ZERO) < 0) throw new BusinessRuleException("Player price cannot be negative");

        Map<String, Object> teamMeta = jdbcTemplate.queryForMap(
                "SELECT fl.budget_cap, fl.max_squad_size FROM fantasy_teams ft JOIN fantasy_leagues fl ON fl.id = ft.fantasy_league_id WHERE ft.id = ?",
                teamId);
        int maxSize = ((Number) teamMeta.get("max_squad_size")).intValue();
        BigDecimal budgetCap = (BigDecimal) teamMeta.get("budget_cap");

        Long currentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fantasy_team_players WHERE fantasy_team_id = ?", Long.class, teamId);
        if (currentCount != null && currentCount >= maxSize) {
            throw new BusinessRuleException("Fantasy squad has reached max_squad_size (" + maxSize + ")");
        }
        BigDecimal spent = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(purchase_price), 0) FROM fantasy_team_players WHERE fantasy_team_id = ?",
                BigDecimal.class, teamId);
        if ((spent != null ? spent : BigDecimal.ZERO).add(safePrice).compareTo(budgetCap) > 0) {
            throw new BusinessRuleException("Adding player exceeds league budget_cap (" + budgetCap + ")");
        }
        if (isCaptain) {
            jdbcTemplate.update("UPDATE fantasy_team_players SET is_captain = false WHERE fantasy_team_id = ?", teamId);
        }
        return jdbcTemplate.queryForMap(
                "INSERT INTO fantasy_team_players (fantasy_team_id, athlete_id, is_captain, purchase_price) VALUES (?, ?, ?, ?) RETURNING *",
                teamId, athleteId, isCaptain, safePrice);
    }

    @Transactional
    public void removeFantasyPlayer(Authentication auth, UUID teamId, UUID athleteId) {
        requireFantasyTeamOwner(auth, teamId);
        int deleted = jdbcTemplate.update(
                "DELETE FROM fantasy_team_players WHERE fantasy_team_id = ? AND athlete_id = ?", teamId, athleteId);
        if (deleted == 0) throw new ResourceNotFoundException("Player not found in fantasy squad");
    }

    @Transactional
    public Map<String, Object> setFantasyCaptain(Authentication auth, UUID teamId, UUID athleteId) {
        requireFantasyTeamOwner(auth, teamId);
        jdbcTemplate.update("UPDATE fantasy_team_players SET is_captain = false WHERE fantasy_team_id = ?", teamId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE fantasy_team_players SET is_captain = true WHERE fantasy_team_id = ? AND athlete_id = ? RETURNING *",
                teamId, athleteId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Player not found in fantasy squad");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> scoreFantasyLeagueMatch(UUID leagueId, UUID matchId) {
        List<UUID> leagueCheck = jdbcTemplate.queryForList(
                "SELECT id FROM fantasy_leagues WHERE id = ?", UUID.class, leagueId);
        if (leagueCheck.isEmpty()) throw new ResourceNotFoundException("Fantasy league not found");

        List<Map<String, Object>> teams = jdbcTemplate.queryForList(
                "SELECT id FROM fantasy_teams WHERE fantasy_league_id = ?", leagueId);
        int scoredTeams = 0;
        for (Map<String, Object> team : teams) {
            UUID teamId = (UUID) team.get("id");
            BigDecimal points = jdbcTemplate.queryForObject(
                    """
                    SELECT COALESCE(SUM(
                        CASE WHEN ftp.is_captain THEN COALESCE(fsr.points_value, 1.0) * 2
                             ELSE COALESCE(fsr.points_value, 1.0) END
                    ), 0)
                    FROM fantasy_team_players ftp
                    JOIN match_events me ON me.athlete_id = ftp.athlete_id AND me.match_id = ?
                    JOIN matches m ON m.id = me.match_id
                    JOIN competitions comp ON comp.id = m.competition_id
                    JOIN leagues lg ON lg.id = comp.league_id
                    LEFT JOIN fantasy_scoring_rules fsr ON fsr.sport_id = lg.sport_id AND fsr.event_type = me.event_type
                    WHERE ftp.fantasy_team_id = ?
                    """,
                    BigDecimal.class, matchId, teamId);
            BigDecimal earned = points != null ? points : BigDecimal.ZERO;
            jdbcTemplate.update(
                    """
                    INSERT INTO fantasy_points (fantasy_team_id, match_id, points_earned)
                    VALUES (?, ?, ?)
                    ON CONFLICT (fantasy_team_id, match_id) DO UPDATE SET points_earned = EXCLUDED.points_earned, calculated_at = now()
                    """,
                    teamId, matchId, earned);
            jdbcTemplate.update(
                    "UPDATE fantasy_teams SET total_points = COALESCE((SELECT SUM(points_earned) FROM fantasy_points WHERE fantasy_team_id = ?), 0) WHERE id = ?",
                    teamId, teamId);
            scoredTeams++;
        }

        List<Map<String, Object>> ranked = jdbcTemplate.queryForList(
                "SELECT id, total_points FROM fantasy_teams WHERE fantasy_league_id = ? ORDER BY total_points DESC, created_at ASC",
                leagueId);
        int rank = 1;
        for (Map<String, Object> t : ranked) {
            jdbcTemplate.update(
                    """
                    INSERT INTO fantasy_leaderboards (fantasy_league_id, fantasy_team_id, rank_position, total_points)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT (fantasy_league_id, fantasy_team_id) DO UPDATE
                    SET rank_position = EXCLUDED.rank_position, total_points = EXCLUDED.total_points, updated_at = now()
                    """,
                    leagueId, t.get("id"), rank++, t.get("total_points"));
        }
        return Map.of("fantasyLeagueId", leagueId, "matchId", matchId, "teamsScored", scoredTeams);
    }

    // ── User & Athlete Enrichment ───────────────────────────────────────────

    @Transactional
    public Map<String, Object> uploadMyAvatar(
            Authentication auth, MultipartFile file, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        FileUploadResponse uploaded = fileService.upload(auth, file, "GENERAL", userId, idempotencyKey);
        String avatarUrl = "/api/v1/files/" + uploaded.fileId() + "/download";
        Map<String, Object> userRow = jdbcTemplate.queryForMap(
                "UPDATE users SET avatar_url = ?, updated_at = now() WHERE id = ? RETURNING id, email, first_name, last_name, avatar_url",
                avatarUrl, userId);
        Map<String, Object> res = new LinkedHashMap<>(userRow);
        res.put("file", uploaded);
        return res;
    }

    @Transactional
    public Map<String, Object> updateAthleteEmergencyContact(
            Authentication auth, UUID athleteId, Map<String, Object> body) {
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        String name = requireNonBlank(body.get("emergencyContactName"), "emergencyContactName");
        String phone = requireNonBlank(body.get("emergencyContactPhone"), "emergencyContactPhone");
        return jdbcTemplate.queryForMap(
                "UPDATE athletes SET emergency_contact_name = ?, emergency_contact_phone = ?, updated_at = now() WHERE id = ? RETURNING id, emergency_contact_name, emergency_contact_phone",
                name, phone, athleteId);
    }

    private void requireFantasyTeamOwner(Authentication auth, UUID teamId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<UUID> owners = jdbcTemplate.queryForList("SELECT user_id FROM fantasy_teams WHERE id = ?", UUID.class, teamId);
        if (owners.isEmpty()) throw new ResourceNotFoundException("Fantasy team not found");
        if (!owners.get(0).equals(userId) && !scopedAccessService.isSuperAdmin(userId)) {
            throw new UnauthorizedOperationException("Only the fantasy team owner can modify this squad");
        }
    }

    private String requireNonBlank(Object val, String field) {
        if (val == null || String.valueOf(val).isBlank()) {
            throw new BusinessRuleException(field + " is required");
        }
        return String.valueOf(val).trim();
    }
}
