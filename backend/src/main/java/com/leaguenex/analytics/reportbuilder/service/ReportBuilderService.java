package com.leaguenex.analytics.reportbuilder.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Metadata-driven BI & Custom Report Builder engine.
 * Enforces strict dataset/column allowlists, parameterized queries, and CSV formula-injection protection.
 */
@Service
public class ReportBuilderService {

    private static final Map<String, Map<String, Object>> DATASETS = Map.of(
            "COMPETITION_STANDINGS", Map.of(
                    "id", "COMPETITION_STANDINGS",
                    "name", "Competition Standings",
                    "description", "Team standings, points, wins, draws, losses, and goal difference",
                    "dimensions", List.of("team_id", "competition_id"),
                    "metrics", List.of("played", "won", "drawn", "lost", "goals_for", "goals_against", "points")
            ),
            "ATHLETE_RANKINGS", Map.of(
                    "id", "ATHLETE_RANKINGS",
                    "name", "Athlete Rankings",
                    "description", "Athlete performance points and competition rankings",
                    "dimensions", List.of("athlete_id", "competition_id"),
                    "metrics", List.of("rank_position", "total_points")
            ),
            "MATCH_RESULTS", Map.of(
                    "id", "MATCH_RESULTS",
                    "name", "Verified Match Results",
                    "description", "Completed and verified match scores",
                    "dimensions", List.of("match_id"),
                    "metrics", List.of("home_score", "away_score")
            ),
            "LEAGUE_ANALYTICS", Map.of("id", "LEAGUE_ANALYTICS", "name", "League Analytics", "description", "Leagues overview", "dimensions", List.of("id", "name", "status"), "metrics", List.of("id")),
            "COMPETITION_ANALYTICS", Map.of("id", "COMPETITION_ANALYTICS", "name", "Competition Analytics", "description", "Competitions overview", "dimensions", List.of("id", "name", "status"), "metrics", List.of("id")),
            "CLUB_ANALYTICS", Map.of("id", "CLUB_ANALYTICS", "name", "Club Analytics", "description", "Clubs overview", "dimensions", List.of("id", "name", "status"), "metrics", List.of("id")),
            "TEAM_ANALYTICS", Map.of("id", "TEAM_ANALYTICS", "name", "Team Analytics", "description", "Teams overview", "dimensions", List.of("id", "name"), "metrics", List.of("id")),
            "ATHLETE_ANALYTICS", Map.of("id", "ATHLETE_ANALYTICS", "name", "Athlete Analytics", "description", "Athletes overview", "dimensions", List.of("id", "first_name", "last_name"), "metrics", List.of("id")),
            "TRANSFER_ANALYTICS", Map.of("id", "TRANSFER_ANALYTICS", "name", "Transfer Analytics", "description", "Transfer requests and fees", "dimensions", List.of("id", "status"), "metrics", List.of("transfer_fee")),
            "FINANCIAL_ANALYTICS", Map.of("id", "FINANCIAL_ANALYTICS", "name", "Financial Analytics", "description", "Financial ledger entries", "dimensions", List.of("id", "entry_type"), "metrics", List.of("amount")),
            "TICKETING_ANALYTICS", Map.of("id", "TICKETING_ANALYTICS", "name", "Ticketing Analytics", "description", "Ticket bookings and revenue", "dimensions", List.of("id", "booking_status"), "metrics", List.of("total_amount")),
            "FAN_ENGAGEMENT_ANALYTICS", Map.of("id", "FAN_ENGAGEMENT_ANALYTICS", "name", "Fan Engagement Analytics", "description", "Fan polls and engagement", "dimensions", List.of("id", "title", "status"), "metrics", List.of("id")),
            "TRAINING_ANALYTICS", Map.of("id", "TRAINING_ANALYTICS", "name", "Training Analytics", "description", "Training sessions", "dimensions", List.of("id", "title", "status"), "metrics", List.of("id")),
            "ATHLETE_HEALTH_ANALYTICS", Map.of("id", "ATHLETE_HEALTH_ANALYTICS", "name", "Athlete Health Analytics", "description", "Health assessments", "dimensions", List.of("id", "fitness_status", "availability_status"), "metrics", List.of("vo2_max", "resting_hr")),
            "SPONSORSHIP_ANALYTICS", Map.of("id", "SPONSORSHIP_ANALYTICS", "name", "Sponsorship Analytics", "description", "Sponsorship contracts", "dimensions", List.of("id", "status"), "metrics", List.of("contract_value")),
            "SPORTS_OPS_ANALYTICS", Map.of("id", "SPORTS_OPS_ANALYTICS", "name", "Sports Operations Analytics", "description", "Venue bookings", "dimensions", List.of("id", "status"), "metrics", List.of("id"))
    );

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public ReportBuilderService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> listDatasets() {
        return new ArrayList<>(DATASETS.values());
    }

    @Transactional
    public Map<String, Object> createReport(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String name = String.valueOf(body.getOrDefault("name", "")).trim();
        String datasetId = String.valueOf(body.getOrDefault("datasetId", "")).trim().toUpperCase();
        if (name.isEmpty() || !DATASETS.containsKey(datasetId)) {
            throw new BadRequestException("Valid report name and supported datasetId are required");
        }
        String chartType = String.valueOf(body.getOrDefault("chartType", "TABLE")).toUpperCase();
        String visibility = String.valueOf(body.getOrDefault("visibility", "PRIVATE")).toUpperCase();
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                """
                INSERT INTO custom_reports
                (id, name, description, dataset_id, dimensions_json, metrics_json, filters_json, sorting_json, calculated_fields_json, chart_type, visibility, created_by)
                VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?)
                """,
                id, name, body.get("description"), datasetId,
                toJson(body.getOrDefault("dimensions", List.of())),
                toJson(body.getOrDefault("metrics", List.of())),
                toJson(body.getOrDefault("filters", List.of())),
                toJson(body.getOrDefault("sorting", List.of())),
                toJson(body.getOrDefault("calculatedFields", List.of())),
                chartType, visibility, userId);
        return getReport(auth, id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listReports(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) {
            return jdbcTemplate.queryForList("SELECT * FROM custom_reports ORDER BY updated_at DESC LIMIT 100");
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM custom_reports WHERE created_by = ? ORDER BY updated_at DESC LIMIT 100",
                userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getReport(Authentication auth, UUID reportId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM custom_reports WHERE id = ?", reportId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Report not found");
        }
        Map<String, Object> report = rows.get(0);
        if (!scopedAccessService.isSuperAdmin(userId) && !userId.equals(report.get("created_by"))) {
            throw new com.leaguenex.common.exception.ForbiddenException("Access denied to this report");
        }
        return report;
    }

    @Transactional
    public Map<String, Object> updateReport(Authentication auth, UUID reportId, Map<String, Object> body) {
        Map<String, Object> existing = getReport(auth, reportId);
        UUID userId = scopedAccessService.currentUserId(auth);
        if (!scopedAccessService.isSuperAdmin(userId) && !userId.equals(existing.get("created_by"))) {
            throw new com.leaguenex.common.exception.ForbiddenException("Only the report owner or SUPER_ADMIN can update");
        }
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : String.valueOf(existing.get("name"));
        String datasetId = body.get("datasetId") != null ? String.valueOf(body.get("datasetId")).trim().toUpperCase() : String.valueOf(existing.get("dataset_id"));
        if (name.isEmpty() || !DATASETS.containsKey(datasetId)) {
            throw new BadRequestException("Valid report name and supported datasetId are required");
        }
        String chartType = body.get("chartType") != null ? String.valueOf(body.get("chartType")).toUpperCase() : String.valueOf(existing.get("chart_type"));
        String visibility = body.get("visibility") != null ? String.valueOf(body.get("visibility")).toUpperCase() : String.valueOf(existing.get("visibility"));
        jdbcTemplate.update(
                """
                UPDATE custom_reports
                SET name = ?, description = COALESCE(?, description), dataset_id = ?,
                    dimensions_json = COALESCE(?::jsonb, dimensions_json),
                    metrics_json = COALESCE(?::jsonb, metrics_json),
                    filters_json = COALESCE(?::jsonb, filters_json),
                    sorting_json = COALESCE(?::jsonb, sorting_json),
                    calculated_fields_json = COALESCE(?::jsonb, calculated_fields_json),
                    chart_type = ?, visibility = ?, updated_at = now()
                WHERE id = ?
                """,
                name, body.get("description"), datasetId,
                body.containsKey("dimensions") ? toJson(body.get("dimensions")) : null,
                body.containsKey("metrics") ? toJson(body.get("metrics")) : null,
                body.containsKey("filters") ? toJson(body.get("filters")) : null,
                body.containsKey("sorting") ? toJson(body.get("sorting")) : null,
                body.containsKey("calculatedFields") ? toJson(body.get("calculatedFields")) : null,
                chartType, visibility, reportId);
        return getReport(auth, reportId);
    }

    @Transactional
    public Map<String, Object> duplicateReport(Authentication auth, UUID reportId) {
        Map<String, Object> existing = getReport(auth, reportId);
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID newId = UUID.randomUUID();
        jdbcTemplate.update(
                """
                INSERT INTO custom_reports
                (id, name, description, dataset_id, dimensions_json, metrics_json, filters_json, sorting_json, calculated_fields_json, chart_type, visibility, created_by)
                SELECT ?, name || ' (Copy)', description, dataset_id, dimensions_json, metrics_json, filters_json, sorting_json, calculated_fields_json, chart_type, 'PRIVATE', ?
                FROM custom_reports WHERE id = ?
                """,
                newId, userId, reportId);
        return getReport(auth, newId);
    }

    @Transactional
    public void deleteReport(Authentication auth, UUID reportId) {
        Map<String, Object> report = getReport(auth, reportId);
        UUID userId = scopedAccessService.currentUserId(auth);
        if (!scopedAccessService.isSuperAdmin(userId) && !userId.equals(report.get("created_by"))) {
            throw new com.leaguenex.common.exception.ForbiddenException("Only the report owner or SUPER_ADMIN can delete");
        }
        jdbcTemplate.update("DELETE FROM custom_reports WHERE id = ?", reportId);
    }

    @Transactional
    public Map<String, Object> executeReport(Authentication auth, UUID reportId, int limit) {
        Map<String, Object> report = getReport(auth, reportId);
        String datasetId = String.valueOf(report.get("dataset_id"));
        List<Map<String, Object>> data = runSafeDatasetQuery(auth, datasetId, limit);
        UUID execId = UUID.randomUUID();
        jdbcTemplate.update(
                """
                INSERT INTO report_executions (id, report_id, trigger_type, requested_by, status, row_count, export_format, started_at, completed_at)
                VALUES (?, ?, 'MANUAL', ?, 'COMPLETED', ?, 'JSON', ?, ?)
                """,
                execId, reportId, scopedAccessService.currentUserId(auth), data.size(), Instant.now(), Instant.now());
        return Map.of("executionId", execId, "report", report, "rows", data, "rowCount", data.size());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> runSafeDatasetQuery(Authentication auth, String datasetId, int limit) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (!scopedAccessService.isSuperAdmin(userId) && Set.of("ATHLETE_HEALTH_ANALYTICS", "FINANCIAL_ANALYTICS").contains(datasetId)) {
            throw new com.leaguenex.common.exception.ForbiddenException("Restricted dataset requires SUPER_ADMIN access");
        }
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return switch (datasetId) {
            case "COMPETITION_STANDINGS" -> jdbcTemplate.queryForList(
                    "SELECT team_id, competition_id, played, won, drawn, lost, goals_for, goals_against, points FROM standings ORDER BY points DESC LIMIT ?",
                    safeLimit);
            case "ATHLETE_RANKINGS" -> jdbcTemplate.queryForList(
                    "SELECT athlete_id, competition_id, rank_position, total_points FROM athlete_rankings ORDER BY rank_position ASC LIMIT ?",
                    safeLimit);
            case "MATCH_RESULTS" -> jdbcTemplate.queryForList(
                    "SELECT match_id, home_score, away_score, verified_at FROM match_results WHERE verified_at IS NOT NULL ORDER BY verified_at DESC LIMIT ?",
                    safeLimit);
            case "LEAGUE_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, name, status, created_at FROM leagues ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "COMPETITION_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, name, status, created_at FROM competitions ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "CLUB_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, name, status, created_at FROM clubs ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "TEAM_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, name, created_at FROM teams ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "ATHLETE_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, first_name, last_name, created_at FROM athletes ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "TRANSFER_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, status, transfer_fee, created_at FROM transfers ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "FINANCIAL_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, entry_type, amount, created_at FROM financial_ledger_entries ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "TICKETING_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, booking_status, total_amount, created_at FROM ticket_bookings ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "FAN_ENGAGEMENT_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, title, status, created_at FROM fan_polls ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "TRAINING_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, title, status, created_at FROM training_sessions ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "ATHLETE_HEALTH_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, fitness_status, availability_status, vo2_max, resting_hr, assessment_date FROM athlete_health_assessments ORDER BY assessment_date DESC LIMIT ?", safeLimit);
            case "SPONSORSHIP_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, status, contract_value, created_at FROM sponsorship_contracts ORDER BY created_at DESC LIMIT ?", safeLimit);
            case "SPORTS_OPS_ANALYTICS" -> jdbcTemplate.queryForList("SELECT id, status, created_at FROM venue_bookings ORDER BY created_at DESC LIMIT ?", safeLimit);
            default -> throw new BadRequestException("Unsupported dataset: " + datasetId);
        };
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(Authentication auth, UUID reportId) {
        Map<String, Object> report = getReport(auth, reportId);
        List<Map<String, Object>> rows = runSafeDatasetQuery(auth, String.valueOf(report.get("dataset_id")), 500);
        if (rows.isEmpty()) {
            return "No data\n".getBytes(StandardCharsets.UTF_8);
        }
        StringBuilder sb = new StringBuilder();
        List<String> cols = new ArrayList<>(rows.get(0).keySet());
        sb.append(String.join(",", cols)).append("\n");
        for (Map<String, Object> row : rows) {
            List<String> vals = new ArrayList<>();
            for (String col : cols) {
                vals.add(escapeCsv(row.get(col)));
            }
            sb.append(String.join(",", vals)).append("\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional
    public Map<String, Object> createSchedule(Authentication auth, UUID reportId, Map<String, Object> body) {
        getReport(auth, reportId);
        UUID id = UUID.randomUUID();
        String frequency = String.valueOf(body.getOrDefault("frequency", "WEEKLY")).toUpperCase();
        String exportFormat = String.valueOf(body.getOrDefault("exportFormat", "CSV")).toUpperCase();
        jdbcTemplate.update(
                """
                INSERT INTO report_schedules (id, report_id, frequency, cron_expression, timezone, recipients_json, export_format, created_by)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                """,
                id, reportId, frequency, body.get("cronExpression"),
                String.valueOf(body.getOrDefault("timezone", "UTC")),
                toJson(body.getOrDefault("recipients", List.of())),
                exportFormat, scopedAccessService.currentUserId(auth));
        return Map.of("id", id, "reportId", reportId, "frequency", frequency, "exportFormat", exportFormat);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSchedules(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) {
            return jdbcTemplate.queryForList("SELECT * FROM report_schedules ORDER BY created_at DESC LIMIT 100");
        }
        return jdbcTemplate.queryForList("SELECT * FROM report_schedules WHERE created_by = ? ORDER BY created_at DESC LIMIT 100", userId);
    }

    public Map<String, Object> compareLeagues(Authentication auth, List<UUID> leagueIds) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (leagueIds == null || leagueIds.isEmpty()) {
            throw new BadRequestException("At least one leagueId is required");
        }
        if (!scopedAccessService.isSuperAdmin(userId)) {
            Set<UUID> allowed = scopedAccessService.authorizedLeagueIds();
            if (!allowed.containsAll(leagueIds)) {
                throw new com.leaguenex.common.exception.ForbiddenException("Unauthorized league in comparison");
            }
        }
        String placeholders = String.join(",", Collections.nCopies(leagueIds.size(), "?"));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT l.id AS league_id, l.name AS league_name, COUNT(DISTINCT c.id) AS competitions " +
                        "FROM leagues l LEFT JOIN competitions c ON c.league_id = l.id " +
                        "WHERE l.id IN (" + placeholders + ") GROUP BY l.id, l.name",
                leagueIds.toArray());
        return Map.of("leagues", rows, "count", rows.size());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> forecastAttendance(Authentication auth, UUID venueId) {
        scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> history = jdbcTemplate.queryForList(
                """
                SELECT tb.match_id, COUNT(tbs.id) AS seats_sold
                FROM ticket_bookings tb
                JOIN ticket_booking_seats tbs ON tbs.booking_id = tb.id
                JOIN matches m ON m.id = tb.match_id
                JOIN fixtures f ON f.id = m.fixture_id
                WHERE tb.booking_status = 'CONFIRMED' AND f.venue_id = ?
                GROUP BY tb.match_id
                ORDER BY MAX(tb.created_at) DESC
                LIMIT 20
                """, venueId);
        if (history.size() < 3) {
            return Map.of("venueId", venueId, "insufficientData", true, "sampleSize", history.size(), "method", "baseline-moving-average-v1");
        }
        double avg = history.stream().mapToLong(r -> ((Number) r.get("seats_sold")).longValue()).average().orElse(0.0);
        return Map.of("venueId", venueId, "insufficientData", false, "sampleSize", history.size(),
                "predictedAttendance", Math.round(avg), "method", "baseline-moving-average-v1");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> compareClubs(Authentication auth, List<UUID> clubIds) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (clubIds == null || clubIds.isEmpty()) {
            throw new BadRequestException("At least one clubId is required");
        }
        if (!scopedAccessService.isSuperAdmin(userId)) {
            for (UUID cid : clubIds) {
                scopedAccessService.requireClubAccess(cid);
            }
        }
        String placeholders = String.join(",", Collections.nCopies(clubIds.size(), "?"));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT c.id AS club_id, c.name AS club_name,
                       COALESCE(SUM(s.played), 0) AS played,
                       COALESCE(SUM(s.won), 0) AS won,
                       COALESCE(SUM(s.drawn), 0) AS drawn,
                       COALESCE(SUM(s.lost), 0) AS lost,
                       COALESCE(SUM(s.points), 0) AS points
                FROM clubs c
                LEFT JOIN teams t ON t.club_id = c.id
                LEFT JOIN standings s ON s.team_id = t.id
                WHERE c.id IN (%s)
                GROUP BY c.id, c.name
                """.formatted(placeholders), clubIds.toArray());
        return Map.of("clubs", rows, "count", rows.size());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> detectAnomalies(Authentication auth, UUID leagueId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (!scopedAccessService.isSuperAdmin(userId) && !scopedAccessService.authorizedLeagueIds().contains(leagueId)) {
            throw new com.leaguenex.common.exception.ForbiddenException("Unauthorized league for anomaly detection");
        }
        List<Map<String, Object>> anomalies = new ArrayList<>();
        Integer criticalIncidents = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM matchday_incidents WHERE league_id = ? AND severity = 'CRITICAL' AND status <> 'CLOSED'",
                Integer.class, leagueId);
        if (criticalIncidents != null && criticalIncidents >= 3) {
            anomalies.add(Map.of("type", "INCIDENT_SPIKE", "severity", "HIGH",
                    "description", criticalIncidents + " open critical matchday incidents detected"));
        }
        return anomalies;
    }

    public Double evaluateFormula(String expression, Map<String, Object> row) {
        if (expression == null || expression.isBlank() || expression.length() > 120) {
            throw new BadRequestException("Invalid formula expression");
        }
        return new FormulaParser(expression, row).parse();
    }

    private final class FormulaParser {
        private final String src;
        private final Map<String, Object> row;
        private int pos = 0;

        FormulaParser(String src, Map<String, Object> row) {
            this.src = src;
            this.row = row;
        }

        double parse() {
            double val = parseExpression();
            skipWhitespace();
            if (pos < src.length()) {
                throw new BadRequestException("Unexpected character in formula at position " + pos);
            }
            return val;
        }

        private double parseExpression() {
            double left = parseTerm();
            while (true) {
                skipWhitespace();
                if (match('+')) left += parseTerm();
                else if (match('-')) left -= parseTerm();
                else return left;
            }
        }

        private double parseTerm() {
            double left = parseFactor();
            while (true) {
                skipWhitespace();
                if (match('*')) left *= parseFactor();
                else if (match('/')) {
                    double right = parseFactor();
                    left = (right == 0.0) ? 0.0 : left / right;
                } else return left;
            }
        }

        private double parseFactor() {
            skipWhitespace();
            if (match('(')) {
                double val = parseExpression();
                skipWhitespace();
                if (!match(')')) throw new BadRequestException("Missing closing parenthesis in formula");
                return val;
            }
            int start = pos;
            while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || src.charAt(pos) == '_' || src.charAt(pos) == '.')) {
                pos++;
            }
            if (start == pos) {
                throw new BadRequestException("Expected number or field name in formula at position " + pos);
            }
            String token = src.substring(start, pos);
            try {
                return Double.parseDouble(token);
            } catch (NumberFormatException ignored) {
                if (row == null || !row.containsKey(token)) {
                    throw new BadRequestException("Unknown field in formula: " + token);
                }
                return toDouble(row.get(token));
            }
        }

        private void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
        }

        private boolean match(char c) {
            if (pos < src.length() && src.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }
    }

    private double toDouble(Object val) {
        if (val instanceof Number n) return n.doubleValue();
        try {
            return val == null ? 0.0 : Double.parseDouble(String.valueOf(val));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String escapeCsv(Object raw) {
        if (raw == null) return "";
        String s = String.valueOf(raw);
        String trimmed = s.stripLeading();
        if (!trimmed.isEmpty() && ("=+-@\t\r".indexOf(trimmed.charAt(0)) >= 0)) {
            s = "'" + s; // CSV formula injection protection even after leading whitespace
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BadRequestException("Invalid JSON configuration");
        }
    }
}
