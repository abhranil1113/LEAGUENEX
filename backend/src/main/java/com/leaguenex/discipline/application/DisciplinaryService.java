package com.leaguenex.discipline.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.discipline.domain.DisciplinaryCase;
import com.leaguenex.discipline.dto.DisciplinaryDtos.ActionRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.AppealDecisionRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.AppealRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseResponse;
import com.leaguenex.discipline.dto.DisciplinaryDtos.RefereeReportRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.ServeSuspensionRequest;
import com.leaguenex.discipline.infrastructure.DisciplinaryCaseRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DisciplinaryService {

    private static final Set<String> SUBJECT_TYPES = Set.of("ATHLETE", "TEAM", "CLUB");
    private static final Set<String> CASE_STATUSES = Set.of("OPEN", "UNDER_INVESTIGATION", "DECIDED", "APPEALED", "CLOSED", "DISMISSED");
    private static final Set<String> ACTION_TYPES = Set.of("WARNING", "FINE", "SUSPENSION", "POINTS_DEDUCTION", "DISQUALIFICATION", "OTHER");
    private static final Set<String> APPEAL_DECISIONS = Set.of("UNDER_REVIEW", "UPHELD", "PARTIALLY_UPHELD", "OVERTURNED", "WITHDRAWN");
    private static final Set<String> REPORT_TYPES = Set.of("PRE_MATCH", "POST_MATCH", "INCIDENT", "ABANDONMENT");

    private final DisciplinaryCaseRepository caseRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public DisciplinaryService(
            DisciplinaryCaseRepository caseRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.caseRepository = caseRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    // ── 16.1 Cases ───────────────────────────────────────────────
    @Transactional(readOnly = true)
    public PageResponse<CaseResponse> listCases(
            Authentication auth,
            UUID competitionId,
            String subjectType,
            String status,
            UUID athleteId,
            UUID teamId,
            UUID clubId,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleCompetitionIds = isSuperAdmin ? List.of() : loadAccessibleCompetitionIds(userId);

        Specification<DisciplinaryCase> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                if (accessibleCompetitionIds.isEmpty()) {
                    predicates.add(cb.isNull(root.get("competitionId")));
                } else {
                    predicates.add(cb.or(
                            cb.isNull(root.get("competitionId")),
                            root.get("competitionId").in(accessibleCompetitionIds)
                    ));
                }
            }
            if (competitionId != null) predicates.add(cb.equal(root.get("competitionId"), competitionId));
            if (subjectType != null && !subjectType.isBlank()) predicates.add(cb.equal(root.get("subjectType"), subjectType.toUpperCase()));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            if (athleteId != null) predicates.add(cb.equal(root.get("athleteId"), athleteId));
            if (teamId != null) predicates.add(cb.equal(root.get("teamId"), teamId));
            if (clubId != null) predicates.add(cb.equal(root.get("clubId"), clubId));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<CaseResponse> page = caseRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public CaseResponse createCase(Authentication auth, CaseRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/discipline/cases:" + req.subjectType() + ":" + req.title());

        if (req.competitionId() != null) {
            requireCompetitionAccess(auth, req.competitionId());
        }
        String subjectType = validateSubject(req.subjectType(), req.athleteId(), req.teamId(), req.clubId());

        DisciplinaryCase dc = new DisciplinaryCase();
        dc.setCompetitionId(req.competitionId());
        dc.setMatchId(req.matchId());
        dc.setSubjectType(subjectType);
        dc.setAthleteId(req.athleteId());
        dc.setTeamId(req.teamId());
        dc.setClubId(req.clubId());
        dc.setTitle(req.title().trim());
        dc.setDescription(req.description().trim());
        dc.setIncidentAt(req.incidentAt());
        dc.setStatus("OPEN");
        dc.setReportedBy(userId);
        dc = caseRepository.save(dc);

        writeAuditLog(userId, "DISCIPLINARY_CASE_CREATED", dc.getId());
        return toResponse(dc);
    }

    @Transactional(readOnly = true)
    public CaseResponse getCase(Authentication auth, UUID caseId) {
        return toResponse(requireCaseWithAccess(auth, caseId));
    }

    @Transactional
    public CaseResponse updateCase(Authentication auth, UUID caseId, CaseRequest req) {
        DisciplinaryCase dc = requireCaseWithAccessForUpdate(auth, caseId);
        String subjectType = validateSubject(req.subjectType(), req.athleteId(), req.teamId(), req.clubId());
        dc.setCompetitionId(req.competitionId());
        dc.setMatchId(req.matchId());
        dc.setSubjectType(subjectType);
        dc.setAthleteId(req.athleteId());
        dc.setTeamId(req.teamId());
        dc.setClubId(req.clubId());
        dc.setTitle(req.title().trim());
        dc.setDescription(req.description().trim());
        dc.setIncidentAt(req.incidentAt());
        return toResponse(caseRepository.save(dc));
    }

    @Transactional
    public CaseResponse updateCaseStatus(Authentication auth, UUID caseId, String newStatus) {
        if (!CASE_STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid disciplinary case status: " + newStatus);
        }
        DisciplinaryCase dc = requireCaseWithAccessForUpdate(auth, caseId);
        dc.setStatus(newStatus);
        return toResponse(caseRepository.save(dc));
    }

    @Transactional
    public CaseResponse assignCase(Authentication auth, UUID caseId, UUID assignedTo) {
        DisciplinaryCase dc = requireCaseWithAccessForUpdate(auth, caseId);
        Integer userExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, assignedTo);
        if (userExists == null || userExists == 0) {
            throw new ResourceNotFoundException("Assignee user not found");
        }
        dc.setAssignedTo(assignedTo);
        return toResponse(caseRepository.save(dc));
    }

    // ── 16.2 Actions ─────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listActions(Authentication auth, UUID caseId) {
        requireCaseWithAccess(auth, caseId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM disciplinary_actions WHERE case_id = ? ORDER BY issued_at DESC", caseId);
    }

    @Transactional
    public Map<String, Object> createAction(Authentication auth, UUID caseId, ActionRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/discipline/cases/" + caseId + "/actions:" + req.actionType());

        DisciplinaryCase dc = requireCaseWithAccessForUpdate(auth, caseId);
        String actionType = validateActionFields(req);

        Map<String, Object> created = jdbcTemplate.queryForMap(
                """
                INSERT INTO disciplinary_actions (
                    case_id, action_type, description, suspension_matches, fine_amount, currency,
                    effective_from, effective_to, issued_by
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING *
                """,
                caseId, actionType, req.description().trim(), req.suspensionMatches(),
                req.fineAmount(), req.currency(), req.effectiveFrom(), req.effectiveTo(), userId
        );

        if ("OPEN".equals(dc.getStatus()) || "UNDER_INVESTIGATION".equals(dc.getStatus())) {
            dc.setStatus("DECIDED");
            caseRepository.save(dc);
        }
        writeAuditLog(userId, "DISCIPLINARY_ACTION_ISSUED", (UUID) created.get("id"));
        return created;
    }

    @Transactional
    public Map<String, Object> updateAction(Authentication auth, UUID actionId, ActionRequest req) {
        UUID caseId = findCaseIdForAction(actionId);
        requireCaseWithAccessForUpdate(auth, caseId);
        String actionType = validateActionFields(req);

        return jdbcTemplate.queryForMap(
                """
                UPDATE disciplinary_actions
                SET action_type = ?, description = ?, suspension_matches = ?, fine_amount = ?,
                    currency = ?, effective_from = ?, effective_to = ?
                WHERE id = ?
                RETURNING *
                """,
                actionType, req.description().trim(), req.suspensionMatches(), req.fineAmount(),
                req.currency(), req.effectiveFrom(), req.effectiveTo(), actionId
        );
    }

    @Transactional
    public void deleteAction(Authentication auth, UUID actionId) {
        UUID caseId = findCaseIdForAction(actionId);
        requireCaseWithAccessForUpdate(auth, caseId);
        Integer servingCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suspension_serving WHERE action_id = ?", Integer.class, actionId);
        if (servingCount != null && servingCount > 0) {
            throw new BusinessRuleException("Cannot delete disciplinary action with existing suspension_serving records");
        }
        jdbcTemplate.update("DELETE FROM disciplinary_actions WHERE id = ?", actionId);
    }

    // ── 16.3 Suspension Serving ──────────────────────────────────
    @Transactional(readOnly = true)
    public Map<String, Object> getActionSuspensions(Authentication auth, UUID actionId) {
        UUID caseId = findCaseIdForAction(actionId);
        requireCaseWithAccess(auth, caseId);

        Integer totalMatches = jdbcTemplate.queryForObject(
                "SELECT suspension_matches FROM disciplinary_actions WHERE id = ?", Integer.class, actionId);
        List<Map<String, Object>> records = jdbcTemplate.queryForList(
                "SELECT * FROM suspension_serving WHERE action_id = ? ORDER BY created_at", actionId);
        long servedCount = records.stream().filter(r -> Boolean.TRUE.equals(r.get("served"))).count();
        long remaining = totalMatches != null ? Math.max(0, totalMatches - servedCount) : 0;

        return Map.of(
                "actionId", actionId,
                "totalSuspensionMatches", totalMatches != null ? totalMatches : 0,
                "servedMatches", servedCount,
                "remainingMatches", remaining,
                "records", records
        );
    }

    @Transactional
    public Map<String, Object> serveSuspension(Authentication auth, UUID actionId, ServeSuspensionRequest req) {
        UUID caseId = findCaseIdForAction(actionId);
        requireCaseWithAccessForUpdate(auth, caseId);

        List<Map<String, Object>> actions = jdbcTemplate.queryForList(
                "SELECT action_type, suspension_matches FROM disciplinary_actions WHERE id = ?", actionId);
        if (actions.isEmpty() || !"SUSPENSION".equals(actions.getFirst().get("action_type"))) {
            throw new BusinessRuleException("Action is not a SUSPENSION");
        }
        Integer maxMatches = (Integer) actions.getFirst().get("suspension_matches");
        Integer alreadyServed = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suspension_serving WHERE action_id = ? AND served = TRUE",
                Integer.class, actionId);
        if (maxMatches != null && alreadyServed != null && alreadyServed >= maxMatches) {
            throw new BusinessRuleException("Suspension has already been fully served");
        }

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO suspension_serving (action_id, match_id, athlete_id, served, served_at)
                VALUES (?, ?, ?, TRUE, now())
                ON CONFLICT (action_id, match_id) DO UPDATE SET served = TRUE, served_at = now()
                RETURNING *
                """,
                actionId, req.matchId(), req.athleteId()
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getActiveSuspensionsForAthlete(Authentication auth, UUID athleteId) {
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                """
                SELECT da.id AS action_id, da.case_id, da.suspension_matches, da.effective_from, da.effective_to,
                       COALESCE((SELECT COUNT(*) FROM suspension_serving ss WHERE ss.action_id = da.id AND ss.served = TRUE), 0) AS served_count
                FROM disciplinary_actions da
                JOIN disciplinary_cases dc ON dc.id = da.case_id
                WHERE dc.athlete_id = ?
                  AND da.action_type = 'SUSPENSION'
                  AND COALESCE((SELECT COUNT(*) FROM suspension_serving ss WHERE ss.action_id = da.id AND ss.served = TRUE), 0) < COALESCE(da.suspension_matches, 0)
                """,
                athleteId
        );
    }

    // ── 16.4 Appeals ─────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAppeals(Authentication auth, UUID caseId) {
        requireCaseWithAccess(auth, caseId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM disciplinary_appeals WHERE case_id = ? ORDER BY submitted_at DESC", caseId);
    }

    @Transactional
    public Map<String, Object> submitAppeal(Authentication auth, UUID caseId, AppealRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/discipline/cases/" + caseId + "/appeals");

        DisciplinaryCase dc = requireCaseWithAccessForUpdate(auth, caseId);
        if (req.actionId() != null) {
            Integer belongs = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM disciplinary_actions WHERE id = ? AND case_id = ?",
                    Integer.class, req.actionId(), caseId);
            if (belongs == null || belongs == 0) {
                throw new BusinessRuleException("Action does not belong to this disciplinary case");
            }
        }
        Map<String, Object> appeal = jdbcTemplate.queryForMap(
                """
                INSERT INTO disciplinary_appeals (case_id, action_id, submitted_by, grounds, status)
                VALUES (?, ?, ?, ?, 'SUBMITTED')
                RETURNING *
                """,
                caseId, req.actionId(), userId, req.grounds().trim()
        );
        dc.setStatus("APPEALED");
        caseRepository.save(dc);
        return appeal;
    }

    @Transactional
    public Map<String, Object> decideAppeal(Authentication auth, UUID appealId, AppealDecisionRequest req) {
        UUID userId = scopedAccessService.currentUserId(auth);
        String status = req.status().trim().toUpperCase();
        if (!APPEAL_DECISIONS.contains(status)) {
            throw new BusinessRuleException("Invalid appeal decision status: " + req.status());
        }
        List<UUID> caseIds = jdbcTemplate.queryForList(
                "SELECT case_id FROM disciplinary_appeals WHERE id = ?", UUID.class, appealId);
        if (caseIds.isEmpty()) throw new ResourceNotFoundException("Disciplinary appeal not found");
        requireCaseWithAccessForUpdate(auth, caseIds.getFirst());

        return jdbcTemplate.queryForMap(
                """
                UPDATE disciplinary_appeals
                SET status = ?, decision = ?, decided_by = ?, decided_at = now()
                WHERE id = ?
                RETURNING *
                """,
                status, req.decision().trim(), userId, appealId
        );
    }

    // ── 16.5 Referee Reports ─────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRefereeReports(Authentication auth, UUID matchId) {
        requireMatchAccess(auth, matchId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM referee_match_reports WHERE match_id = ? ORDER BY submitted_at DESC", matchId);
    }

    @Transactional
    public Map<String, Object> createRefereeReport(
            Authentication auth, UUID matchId, RefereeReportRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/matches/" + matchId + "/referee-reports:" + req.reportType());
        requireMatchAccess(auth, matchId);

        String reportType = req.reportType() != null ? req.reportType().trim().toUpperCase() : "POST_MATCH";
        if (!REPORT_TYPES.contains(reportType)) {
            throw new BusinessRuleException("Invalid referee reportType: " + req.reportType());
        }
        String incidentsJson = validateJsonArray(req.incidents());
        Integer dup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM referee_match_reports WHERE match_id = ? AND official_user_id = ? AND report_type = ?",
                Integer.class, matchId, userId, reportType);
        if (dup != null && dup > 0) {
            throw new BusinessRuleException("Official has already submitted a " + reportType + " report for this match");
        }

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO referee_match_reports (match_id, official_user_id, report_type, summary, incidents)
                VALUES (?, ?, ?, ?, ?::jsonb)
                RETURNING *
                """,
                matchId, userId, reportType, req.summary().trim(), incidentsJson
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRefereeReport(Authentication auth, UUID reportId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM referee_match_reports WHERE id = ?", reportId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Referee report not found");
        requireMatchAccess(auth, (UUID) rows.getFirst().get("match_id"));
        return rows.getFirst();
    }

    @Transactional
    public CaseResponse createCaseFromReport(Authentication auth, UUID reportId, CaseRequest req) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> report = getRefereeReport(auth, reportId);
        if (report.get("related_case_id") != null) {
            throw new BusinessRuleException("A disciplinary case is already linked to this referee report");
        }
        UUID matchId = (UUID) report.get("match_id");
        UUID compId = jdbcTemplate.queryForObject("SELECT competition_id FROM matches WHERE id = ?", UUID.class, matchId);
        CaseRequest enriched = new CaseRequest(
                req.competitionId() != null ? req.competitionId() : compId,
                matchId,
                req.subjectType(),
                req.athleteId(),
                req.teamId(),
                req.clubId(),
                req.title(),
                req.description(),
                req.incidentAt()
        );
        CaseResponse created = createCase(auth, enriched, null);
        jdbcTemplate.update("UPDATE referee_match_reports SET related_case_id = ? WHERE id = ?", created.id(), reportId);
        writeAuditLog(userId, "CASE_SPAWNED_FROM_REFEREE_REPORT", created.id());
        return created;
    }

    private String validateSubject(String subjectTypeRaw, UUID athleteId, UUID teamId, UUID clubId) {
        String st = subjectTypeRaw.trim().toUpperCase();
        if (!SUBJECT_TYPES.contains(st)) {
            throw new BusinessRuleException("Invalid subjectType: " + subjectTypeRaw);
        }
        boolean valid = switch (st) {
            case "ATHLETE" -> athleteId != null && teamId == null && clubId == null;
            case "TEAM" -> athleteId == null && teamId != null && clubId == null;
            case "CLUB" -> athleteId == null && teamId == null && clubId != null;
            default -> false;
        };
        if (!valid) {
            throw new BusinessRuleException("Exactly one matching subject ID (athleteId, teamId, or clubId) must be provided for subjectType " + st);
        }
        return st;
    }

    private String validateActionFields(ActionRequest req) {
        String type = req.actionType().trim().toUpperCase();
        if (!ACTION_TYPES.contains(type)) {
            throw new BusinessRuleException("Invalid actionType: " + req.actionType());
        }
        if ("SUSPENSION".equals(type) && (req.suspensionMatches() == null || req.suspensionMatches() <= 0)) {
            throw new BusinessRuleException("suspensionMatches must be positive for SUSPENSION action");
        }
        if ("FINE".equals(type) && (req.fineAmount() == null || req.fineAmount().compareTo(BigDecimal.ZERO) <= 0 || req.currency() == null)) {
            throw new BusinessRuleException("fineAmount (> 0) and currency are required for FINE action");
        }
        if (req.effectiveFrom() != null && req.effectiveTo() != null && req.effectiveTo().isBefore(req.effectiveFrom())) {
            throw new BusinessRuleException("effectiveTo must not be before effectiveFrom");
        }
        return type;
    }

    private UUID findCaseIdForAction(UUID actionId) {
        List<UUID> ids = jdbcTemplate.queryForList(
                "SELECT case_id FROM disciplinary_actions WHERE id = ?", UUID.class, actionId);
        if (ids.isEmpty()) throw new ResourceNotFoundException("Disciplinary action not found");
        return ids.getFirst();
    }

    private DisciplinaryCase requireCaseWithAccess(Authentication auth, UUID caseId) {
        DisciplinaryCase dc = caseRepository.findById(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("Disciplinary case not found"));
        if (dc.getCompetitionId() != null) {
            requireCompetitionAccess(auth, dc.getCompetitionId());
        }
        return dc;
    }

    private DisciplinaryCase requireCaseWithAccessForUpdate(Authentication auth, UUID caseId) {
        DisciplinaryCase dc = caseRepository.findByIdForUpdate(caseId)
                .orElseThrow(() -> new ResourceNotFoundException("Disciplinary case not found"));
        if (dc.getCompetitionId() != null) {
            requireCompetitionAccess(auth, dc.getCompetitionId());
        }
        return dc;
    }

    private void requireMatchAccess(Authentication auth, UUID matchId) {
        List<UUID> compIds = jdbcTemplate.queryForList("SELECT competition_id FROM matches WHERE id = ?", UUID.class, matchId);
        if (compIds.isEmpty()) throw new ResourceNotFoundException("Match not found");
        requireCompetitionAccess(auth, compIds.getFirst());
    }

    private void requireCompetitionAccess(Authentication auth, UUID competitionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT c.league_id, l.organization_id
                FROM competitions c
                JOIN leagues l ON l.id = c.league_id
                WHERE c.id = ?
                """,
                competitionId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition not found");
        scopedAccessService.requireLeagueAccess(
                auth,
                (UUID) rows.getFirst().get("league_id"),
                (UUID) rows.getFirst().get("organization_id")
        );
    }

    private String validateJsonArray(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return "[]";
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            if (!node.isArray()) throw new BusinessRuleException("incidents must be a JSON array");
            return objectMapper.writeValueAsString(node);
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Invalid JSON in incidents");
        }
    }

    private void checkAndRecordIdempotency(UUID userId, String key, String signature) {
        if (key == null || key.isBlank()) return;
        List<String> existing = jdbcTemplate.queryForList(
                "SELECT request_hash FROM api_idempotency_keys WHERE idempotency_key = ? AND expires_at > now()",
                String.class, key);
        if (!existing.isEmpty()) {
            throw new BusinessRuleException("Duplicate request for Idempotency-Key: " + key);
        }
        jdbcTemplate.update(
                """
                INSERT INTO api_idempotency_keys (idempotency_key, user_id, request_hash, response_status, expires_at)
                VALUES (?, ?, ?, 200, now() + interval '24 hours')
                ON CONFLICT (idempotency_key) DO NOTHING
                """,
                key, userId, sha256(signature)
        );
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'DISCIPLINE', ?)",
                actorUserId, action, resourceId
        );
    }

    private List<UUID> loadAccessibleCompetitionIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT c.id
                FROM competitions c
                JOIN leagues l ON l.id = c.league_id
                WHERE EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                   OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                   OR EXISTS (
                        SELECT 1 FROM user_role_assignments ura
                        WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now())
                          AND (ura.league_id = l.id OR ura.organization_id = l.organization_id)
                   )
                """,
                UUID.class,
                userId, userId, userId
        );
    }

    private String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private CaseResponse toResponse(DisciplinaryCase dc) {
        return new CaseResponse(
                dc.getId(), dc.getCompetitionId(), dc.getMatchId(), dc.getSubjectType(),
                dc.getAthleteId(), dc.getTeamId(), dc.getClubId(), dc.getTitle(),
                dc.getDescription(), dc.getIncidentAt(), dc.getStatus(),
                dc.getReportedBy(), dc.getAssignedTo(), dc.getCreatedAt(), dc.getUpdatedAt()
        );
    }
}
