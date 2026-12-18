package com.leaguenex.integrity.application;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchIntegrityService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public MatchIntegrityService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @Transactional
    public Map<String, Object> reportIncident(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID matchId = UUID.fromString(String.valueOf(body.get("matchId")));
        UUID competitionId = jdbcTemplate.queryForObject(
                "SELECT competition_id FROM matches WHERE id = ?", UUID.class, matchId);
        Integer minuteMark = body.get("minuteMark") != null ? ((Number) body.get("minuteMark")).intValue() : null;
        return jdbcTemplate.queryForMap(
                "INSERT INTO match_incidents (match_id, competition_id, reported_by, incident_type, minute_mark, description, on_field_decision) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING *",
                matchId, competitionId, userId, String.valueOf(body.get("incidentType")).toUpperCase(),
                minuteMark, String.valueOf(body.get("description")), String.valueOf(body.get("onFieldDecision")));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getIncident(UUID id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM match_incidents WHERE id = ?", id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Match incident not found");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listIncidents(UUID matchId, UUID competitionId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM match_incidents WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (matchId != null) {
            sql.append(" AND match_id = ?");
            params.add(matchId);
        }
        if (competitionId != null) {
            sql.append(" AND competition_id = ?");
            params.add(competitionId);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 100");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> openReview(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        UUID incidentId = UUID.fromString(String.valueOf(body.get("incidentId")));
        Map<String, Object> inc = getIncident(incidentId);
        UUID matchId = (UUID) inc.get("match_id");
        Instant deadline = Instant.now().plus(48, ChronoUnit.HOURS);

        Map<String, Object> review = jdbcTemplate.queryForMap(
                "INSERT INTO match_review_cases (incident_id, match_id, requested_by, status, appeal_deadline) VALUES (?, ?, ?, 'REVIEW_REQUESTED', ?) RETURNING *",
                incidentId, matchId, userId, Timestamp.from(deadline));
        appendHistory((UUID) review.get("id"), userId, "REVIEW_REQUESTED", "Review case opened");
        return review;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getReview(UUID id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM match_review_cases WHERE id = ?", id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Review case not found");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listReviews(UUID matchId, String status) {
        StringBuilder sql = new StringBuilder("SELECT * FROM match_review_cases WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (matchId != null) {
            sql.append(" AND match_id = ?");
            params.add(matchId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            params.add(status.toUpperCase());
        }
        sql.append(" ORDER BY created_at DESC LIMIT 100");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> assignReviewer(Authentication auth, UUID reviewId, UUID reviewerUserId, String role) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> review = getReview(reviewId);
        int version = ((Number) review.get("version")).intValue();

        Map<String, Object> assignment = jdbcTemplate.queryForMap(
                "INSERT INTO match_review_assignments (review_case_id, reviewer_user_id, role) VALUES (?, ?, ?) ON CONFLICT (review_case_id, reviewer_user_id) DO UPDATE SET role = EXCLUDED.role RETURNING *",
                reviewId, reviewerUserId, role != null ? role : "INDEPENDENT_REVIEWER");
        transitionReviewState(reviewId, version, "REVIEW_ASSIGNED", null, null);
        appendHistory(reviewId, actorId, "REVIEW_ASSIGNED", "Assigned reviewer " + reviewerUserId);
        return assignment;
    }

    @Transactional
    public Map<String, Object> submitEvidence(Authentication auth, UUID reviewId, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> review = getReview(reviewId);
        int version = ((Number) review.get("version")).intValue();
        UUID fileUploadId = body.get("fileUploadId") != null ? UUID.fromString(String.valueOf(body.get("fileUploadId"))) : null;

        Map<String, Object> ev = jdbcTemplate.queryForMap(
                "INSERT INTO match_review_evidence (review_case_id, file_upload_id, submitted_by, evidence_type, notes) VALUES (?, ?, ?, ?, ?) RETURNING *",
                reviewId, fileUploadId, actorId, String.valueOf(body.getOrDefault("evidenceType", "VIDEO")).toUpperCase(), body.get("notes"));
        transitionReviewState(reviewId, version, "EVIDENCE_SUBMITTED", null, null);
        appendHistory(reviewId, actorId, "EVIDENCE_SUBMITTED", "Evidence attached");
        return ev;
    }

    @Transactional
    public Map<String, Object> submitOpinion(Authentication auth, UUID reviewId, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> review = getReview(reviewId);
        int version = ((Number) review.get("version")).intValue();
        String outcome = String.valueOf(body.get("recommendedOutcome")).toUpperCase();
        if (!"CONFIRM".equals(outcome) && !"OVERTURN".equals(outcome)) {
            throw new BusinessRuleException("recommendedOutcome must be CONFIRM or OVERTURN");
        }
        Map<String, Object> op = jdbcTemplate.queryForMap(
                "INSERT INTO match_review_opinions (review_case_id, reviewer_user_id, recommended_outcome, rationale) VALUES (?, ?, ?, ?) RETURNING *",
                reviewId, actorId, outcome, String.valueOf(body.get("rationale")));
        transitionReviewState(reviewId, version, "REVIEW_IN_PROGRESS", null, null);
        appendHistory(reviewId, actorId, "REVIEW_IN_PROGRESS", "Opinion recorded: " + outcome);
        return op;
    }

    @Transactional
    public Map<String, Object> recordDecision(Authentication auth, UUID reviewId, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> review = getReview(reviewId);
        int version = ((Number) review.get("version")).intValue();
        boolean overturn = Boolean.TRUE.equals(body.get("overturn"))
                || "OVERTURNED".equalsIgnoreCase(String.valueOf(body.get("decision")));
        String nextStatus = overturn ? "DECISION_OVERTURNED" : "DECISION_CONFIRMED";
        String finalDecision = String.valueOf(body.getOrDefault("finalDecision", nextStatus));
        String notes = body.get("notes") != null ? String.valueOf(body.get("notes")) : null;

        Map<String, Object> updated = transitionReviewState(reviewId, version, nextStatus, finalDecision, notes);
        appendHistory(reviewId, actorId, nextStatus, notes != null ? notes : finalDecision);
        return updated;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getHistory(UUID reviewId) {
        return jdbcTemplate.queryForList(
                "SELECT * FROM match_decision_history WHERE review_case_id = ? ORDER BY created_at ASC", reviewId);
    }

    @Transactional
    public Map<String, Object> createAppeal(Authentication auth, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        UUID reviewId = UUID.fromString(String.valueOf(body.get("reviewCaseId")));
        Map<String, Object> review = getReview(reviewId);
        Timestamp deadline = (Timestamp) review.get("appeal_deadline");
        if (deadline != null && deadline.toInstant().isBefore(Instant.now())) {
            throw new BusinessRuleException("Appeal deadline has passed");
        }
        Map<String, Object> appeal = jdbcTemplate.queryForMap(
                "INSERT INTO match_appeals (review_case_id, submitted_by, grounds) VALUES (?, ?, ?) RETURNING *",
                reviewId, actorId, String.valueOf(body.get("grounds")));
        appendHistory(reviewId, actorId, "APPEAL_SUBMITTED", String.valueOf(body.get("grounds")));
        return appeal;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAppeal(UUID appealId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM match_appeals WHERE id = ?", appealId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Match appeal not found");
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> reconcileMatchResult(Authentication auth, UUID reviewId, Map<String, Object> body) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Map<String, Object> review = getReview(reviewId);
        if (!"DECISION_OVERTURNED".equals(review.get("status"))) {
            throw new BusinessRuleException("Only DECISION_OVERTURNED review cases can reconcile match results");
        }
        UUID matchId = (UUID) review.get("match_id");
        int homeScore = ((Number) body.get("homeScore")).intValue();
        int awayScore = ((Number) body.get("awayScore")).intValue();
        if (homeScore < 0 || awayScore < 0) throw new BusinessRuleException("Scores cannot be negative");

        jdbcTemplate.update(
                "UPDATE match_results SET home_score = ?, away_score = ?, updated_at = now() WHERE match_id = ?",
                homeScore, awayScore, matchId);
        int version = ((Number) review.get("version")).intValue();
        Map<String, Object> updated = transitionReviewState(
                reviewId, version, "MATCH_STATE_RECONCILED", "Result adjusted to " + homeScore + "-" + awayScore, null);
        appendHistory(reviewId, actorId, "MATCH_STATE_RECONCILED", "Official match score reconciled to " + homeScore + "-" + awayScore);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, 'MATCH_RESULT_RECONCILED', 'MATCH', ?)",
                actorId, matchId);
        return updated;
    }

    private Map<String, Object> transitionReviewState(
            UUID reviewId, int expectedVersion, String newStatus, String finalDecision, String notes) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE match_review_cases
                SET status = ?,
                    final_decision = COALESCE(?, final_decision),
                    decision_notes = COALESCE(?, decision_notes),
                    version = version + 1,
                    updated_at = now()
                WHERE id = ? AND version = ?
                RETURNING *
                """,
                newStatus, finalDecision, notes, reviewId, expectedVersion);
        if (rows.isEmpty()) {
            throw new ConflictException("Review case was modified concurrently");
        }
        return rows.get(0);
    }

    private void appendHistory(UUID reviewId, UUID actorId, String eventState, String notes) {
        jdbcTemplate.update(
                "INSERT INTO match_decision_history (review_case_id, actor_user_id, event_state, notes) VALUES (?, ?, ?, ?)",
                reviewId, actorId, eventState, notes);
    }
}
