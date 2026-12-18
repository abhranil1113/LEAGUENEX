package com.leaguenex.training.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TrainingAttendanceService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    @Value("${leaguenex.attendance.threshold-pct:80.0}")
    private double attendanceThresholdPct;

    public TrainingAttendanceService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    // ==================== CLUB HOLIDAYS (CLUB_ADMIN) ====================

    @Transactional
    public Map<String, Object> addClubHoliday(UUID clubId, LocalDate holidayDate, String title, String reason, boolean recurring) {
        scopedAccessService.requireClubAccess(clubId);
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only CLUB_ADMIN can manage club holidays");
        }
        UUID id = UUID.randomUUID();
        try {
            jdbcTemplate.update("""
                    INSERT INTO club_holidays (id, club_id, holiday_date, title, reason, is_recurring, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, id, clubId, holidayDate, title, reason, recurring, currentUserId());
        } catch (DataIntegrityViolationException ex) {
            throw new BadRequestException("Holiday already exists on " + holidayDate);
        }
        return Map.of("id", id, "clubId", clubId, "holidayDate", holidayDate, "title", title);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listClubHolidays(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM club_holidays WHERE club_id = ? ORDER BY holiday_date ASC", clubId);
    }

    @Transactional
    public void deleteClubHoliday(UUID clubId, UUID holidayId) {
        scopedAccessService.requireClubAccess(clubId);
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only CLUB_ADMIN can delete club holidays");
        }
        jdbcTemplate.update("DELETE FROM club_holidays WHERE id = ? AND club_id = ?", holidayId, clubId);
    }

    // ==================== TRAINING SESSIONS (COACH) ====================

    @Transactional
    public Map<String, Object> createTrainingSession(UUID clubId, UUID teamId, LocalDate sessionDate,
                                                     LocalTime startTime, LocalTime endTime,
                                                     String trainingType, String description, String location,
                                                     List<UUID> athleteIds) {
        scopedAccessService.requireClubAccess(clubId);
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("COACH")) {
            throw new ForbiddenException("Only COACH can schedule training sessions");
        }
        if (sessionDate.isBefore(LocalDate.now())) {
            throw new BadRequestException("Cannot schedule training session in the past");
        }
        Long holidayCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM club_holidays WHERE club_id = ? AND holiday_date = ?",
                Long.class, clubId, sessionDate);
        if (holidayCount != null && holidayCount > 0) {
            throw new BadRequestException("Cannot schedule training on a club holiday (" + sessionDate + ")");
        }
        UUID sessionId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO club_training_sessions
                (id, club_id, team_id, coach_id, session_date, start_time, end_time, training_type, description, location, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SCHEDULED')
                """, sessionId, clubId, teamId, currentUserId(), sessionDate, startTime, endTime, trainingType, description, location);

        if (athleteIds != null) {
            for (UUID athleteId : athleteIds) {
                jdbcTemplate.update(
                        "INSERT INTO club_training_session_athletes (session_id, athlete_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                        sessionId, athleteId);
            }
        }
        return Map.of("id", sessionId, "clubId", clubId, "sessionDate", sessionDate, "status", "SCHEDULED");
    }

    @Transactional
    public Map<String, Object> cancelTrainingSession(UUID sessionId, String reason) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("COACH")) {
            throw new ForbiddenException("Only COACH can cancel training sessions");
        }
        int updated = jdbcTemplate.update(
                "UPDATE club_training_sessions SET status = 'CANCELLED', cancel_reason = ?, updated_at = NOW() WHERE id = ?",
                reason, sessionId);
        if (updated == 0) {
            throw new NotFoundException("Training session not found");
        }
        return Map.of("id", sessionId, "status", "CANCELLED");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listClubTrainingSessions(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM club_training_sessions WHERE club_id = ? ORDER BY session_date DESC, start_time ASC",
                clubId);
    }

    // ==================== ATHLETE ATTENDANCE & 80% THRESHOLD ====================

    @Transactional
    public Map<String, Object> markAthleteAttendance(UUID sessionId, UUID athleteId, String status, String remarks) {
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("COACH")) {
            throw new ForbiddenException("Only COACH can mark athlete attendance");
        }
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("PRESENT", "ABSENT", "LATE", "EXCUSED").contains(norm)) {
            throw new BadRequestException("Invalid attendance status: " + status);
        }
        List<Map<String, Object>> sessions = jdbcTemplate.queryForList(
                "SELECT session_date, status FROM club_training_sessions WHERE id = ?", sessionId);
        if (sessions.isEmpty()) {
            throw new NotFoundException("Training session not found");
        }
        if ("CANCELLED".equals(sessions.get(0).get("status"))) {
            throw new BadRequestException("Cannot mark attendance for a cancelled session");
        }
        try {
            UUID id = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO athlete_training_attendance
                    (id, session_id, athlete_id, coach_id, attendance_date, status, check_in_time, remarks)
                    VALUES (?, ?, ?, ?, ?, ?, NOW(), ?)
                    """, id, sessionId, athleteId, currentUserId(), sessions.get(0).get("session_date"), norm, remarks);
            return Map.of("id", id, "sessionId", sessionId, "athleteId", athleteId, "status", norm);
        } catch (DataIntegrityViolationException ex) {
            throw new BadRequestException("Attendance already recorded for this athlete and session");
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAthleteAttendanceSummary(UUID athleteId) {
        Map<String, Object> counts = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) FILTER (WHERE COALESCE(a.status, '') <> 'EXCUSED') AS total_sessions,
                    COUNT(*) FILTER (WHERE a.status IN ('PRESENT', 'LATE')) AS present_sessions,
                    COUNT(*) FILTER (WHERE a.status = 'ABSENT' OR a.id IS NULL) AS absent_sessions,
                    COUNT(*) FILTER (WHERE a.status = 'EXCUSED') AS excused_sessions
                FROM club_training_session_athletes sa
                JOIN club_training_sessions s ON s.id = sa.session_id
                LEFT JOIN club_holidays h ON h.club_id = s.club_id AND h.holiday_date = s.session_date
                LEFT JOIN athlete_training_attendance a ON a.session_id = s.id AND a.athlete_id = sa.athlete_id
                WHERE sa.athlete_id = ? AND s.status <> 'CANCELLED' AND h.id IS NULL
                """, athleteId);

        long total = ((Number) counts.get("total_sessions")).longValue();
        long present = ((Number) counts.get("present_sessions")).longValue();
        double pct = total == 0 ? 100.0 : BigDecimal.valueOf((present * 100.0) / total)
                .setScale(2, RoundingMode.HALF_UP).doubleValue();

        Map<String, Object> res = new LinkedHashMap<>(counts);
        res.put("attendancePercentage", pct);
        res.put("thresholdPercentage", attendanceThresholdPct);
        res.put("belowThreshold", pct < attendanceThresholdPct);
        return res;
    }

    // ==================== COACH ATTENDANCE (CLUB_ADMIN) ====================

    @Transactional
    public Map<String, Object> markCoachAttendance(UUID clubId, UUID coachId, LocalDate date, String status, String remarks) {
        scopedAccessService.requireClubAccess(clubId);
        if (!scopedAccessService.isSuperAdmin() && !scopedAccessService.hasRole("CLUB_ADMIN")) {
            throw new ForbiddenException("Only CLUB_ADMIN can mark coach attendance");
        }
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("PRESENT", "ABSENT", "APPROVED_LEAVE").contains(norm)) {
            throw new BadRequestException("Invalid coach attendance status: " + status);
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO coach_attendance (id, club_id, coach_id, attendance_date, status, remarks, marked_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (club_id, coach_id, attendance_date) DO UPDATE
                SET status = EXCLUDED.status, remarks = EXCLUDED.remarks, marked_by = EXCLUDED.marked_by, updated_at = NOW()
                """, id, clubId, coachId, date != null ? date : LocalDate.now(), norm, remarks, currentUserId());
        return Map.of("clubId", clubId, "coachId", coachId, "status", norm);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getCoachAttendanceHistory(UUID clubId, UUID coachId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM coach_attendance WHERE club_id = ? AND coach_id = ? ORDER BY attendance_date DESC LIMIT 60",
                clubId, coachId);
    }

    // ==================== MONTHLY CRON REPORT (ASIA/KOLKATA) ====================

    @Scheduled(cron = "0 55 23 L * ?", zone = "Asia/Kolkata")
    @Transactional
    public void generateMonthlyAttendanceReports() {
        String month = YearMonth.now(ZoneId.of("Asia/Kolkata")).toString();
        jdbcTemplate.update("""
                INSERT INTO monthly_attendance_reports
                (id, club_id, user_id, user_type, report_month, total_sessions, present_sessions, absent_sessions, excused_sessions, attendance_pct, below_threshold, delivery_status)
                SELECT
                    gen_random_uuid(),
                    s.club_id,
                    ath.user_id,
                    'ATHLETE',
                    ?,
                    COUNT(*),
                    COUNT(*) FILTER (WHERE a.status IN ('PRESENT', 'LATE')),
                    COUNT(*) FILTER (WHERE a.status = 'ABSENT'),
                    COUNT(*) FILTER (WHERE a.status = 'EXCUSED'),
                    ROUND((COUNT(*) FILTER (WHERE a.status IN ('PRESENT', 'LATE')) * 100.0) / GREATEST(COUNT(*), 1), 2),
                    (COUNT(*) FILTER (WHERE a.status IN ('PRESENT', 'LATE')) * 100.0) / GREATEST(COUNT(*), 1) < ?,
                    'GENERATED'
                FROM club_training_session_athletes sa
                JOIN club_training_sessions s ON s.id = sa.session_id
                JOIN athletes ath ON ath.id = sa.athlete_id
                LEFT JOIN club_holidays h ON h.club_id = s.club_id AND h.holiday_date = s.session_date
                LEFT JOIN athlete_training_attendance a ON a.session_id = s.id AND a.athlete_id = sa.athlete_id
                WHERE to_char(s.session_date, 'YYYY-MM') = ? AND s.status <> 'CANCELLED' AND h.id IS NULL
                  AND ath.user_id IS NOT NULL AND COALESCE(a.status, '') <> 'EXCUSED'
                GROUP BY s.club_id, ath.user_id
                ON CONFLICT (club_id, user_id, user_type, report_month) DO NOTHING
                """, month, attendanceThresholdPct, month);

        jdbcTemplate.update("""
                INSERT INTO monthly_attendance_reports
                (id, club_id, user_id, user_type, report_month, total_sessions, present_sessions, absent_sessions, excused_sessions, attendance_pct, below_threshold, delivery_status)
                SELECT
                    gen_random_uuid(),
                    ca.club_id,
                    ca.coach_id,
                    'COACH',
                    ?,
                    COUNT(*),
                    COUNT(*) FILTER (WHERE ca.status = 'PRESENT'),
                    COUNT(*) FILTER (WHERE ca.status = 'ABSENT'),
                    COUNT(*) FILTER (WHERE ca.status = 'APPROVED_LEAVE'),
                    ROUND((COUNT(*) FILTER (WHERE ca.status = 'PRESENT') * 100.0) / GREATEST(COUNT(*), 1), 2),
                    (COUNT(*) FILTER (WHERE ca.status = 'PRESENT') * 100.0) / GREATEST(COUNT(*), 1) < ?,
                    'GENERATED'
                FROM coach_attendance ca
                WHERE to_char(ca.attendance_date, 'YYYY-MM') = ?
                GROUP BY ca.club_id, ca.coach_id
                ON CONFLICT (club_id, user_id, user_type, report_month) DO NOTHING
                """, month, attendanceThresholdPct, month);

        dispatchPendingReportNotifications(month);
    }

    @Transactional
    public void dispatchPendingReportNotifications(String month) {
        List<Map<String, Object>> pending = jdbcTemplate.queryForList(
                "SELECT id, user_id, user_type, attendance_pct, below_threshold FROM monthly_attendance_reports " +
                        "WHERE report_month = ? AND delivery_status IN ('GENERATED', 'FAILED')",
                month);
        for (Map<String, Object> r : pending) {
            try {
                String title = "Monthly " + r.get("user_type") + " Attendance Report (" + month + ")";
                String body = "Your attendance for " + month + " is " + r.get("attendance_pct") + "%"
                        + (Boolean.TRUE.equals(r.get("below_threshold")) ? " (Below 80% threshold)" : "");
                jdbcTemplate.update("""
                        INSERT INTO notifications (id, user_id, type, title, message, is_read, created_at)
                        VALUES (?, ?, 'ATTENDANCE_REPORT', ?, ?, FALSE, NOW())
                        """, UUID.randomUUID(), r.get("user_id"), title, body);
                jdbcTemplate.update("UPDATE monthly_attendance_reports SET delivery_status = 'SENT' WHERE id = ?", r.get("id"));
            } catch (Exception ex) {
                jdbcTemplate.update("UPDATE monthly_attendance_reports SET delivery_status = 'FAILED' WHERE id = ?", r.get("id"));
            }
        }
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMonthlyReports(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        if (scopedAccessService.isSuperAdmin() || scopedAccessService.hasRole("CLUB_ADMIN")) {
            return jdbcTemplate.queryForList(
                    "SELECT * FROM monthly_attendance_reports WHERE club_id = ? ORDER BY report_month DESC, created_at DESC LIMIT 100",
                    clubId);
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM monthly_attendance_reports WHERE club_id = ? AND user_id = ? ORDER BY report_month DESC, created_at DESC LIMIT 100",
                clubId, currentUserId());
    }
}
