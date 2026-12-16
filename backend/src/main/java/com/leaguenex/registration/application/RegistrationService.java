package com.leaguenex.registration.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.registration.domain.AthleteRegistration;
import com.leaguenex.registration.dto.RegistrationDtos.BulkApproveFailure;
import com.leaguenex.registration.dto.RegistrationDtos.BulkApproveResponse;
import com.leaguenex.registration.dto.RegistrationDtos.CreateRegistrationRequest;
import com.leaguenex.registration.dto.RegistrationDtos.RegistrationApprovalResponse;
import com.leaguenex.registration.dto.RegistrationDtos.RegistrationResponse;
import com.leaguenex.registration.infrastructure.AthleteRegistrationRepository;
import jakarta.persistence.criteria.Predicate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
public class RegistrationService {

    private static final Set<String> ACTIVE_REG_STATUSES = Set.of("PENDING", "APPROVED");

    private final AthleteRegistrationRepository registrationRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public RegistrationService(
            AthleteRegistrationRepository registrationRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.registrationRepository = registrationRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> list(
            Authentication auth,
            UUID competitionId,
            UUID teamId,
            UUID athleteId,
            String status,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleTeamIds = isSuperAdmin ? List.of() : loadAccessibleTeamIds(userId);

        if (!isSuperAdmin && accessibleTeamIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<AthleteRegistration> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                predicates.add(root.get("teamId").in(accessibleTeamIds));
            }
            if (competitionId != null) predicates.add(cb.equal(root.get("competitionId"), competitionId));
            if (teamId != null) predicates.add(cb.equal(root.get("teamId"), teamId));
            if (athleteId != null) predicates.add(cb.equal(root.get("athleteId"), athleteId));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<RegistrationResponse> page = registrationRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public RegistrationResponse get(Authentication auth, UUID registrationId) {
        AthleteRegistration reg = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);
        return toResponse(reg);
    }

    @Transactional
    public RegistrationResponse create(Authentication auth, CreateRegistrationRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/registrations:" + req.competitionId() + ":" + req.teamId() + ":" + req.athleteId());

        requireTeamAccess(auth, req.teamId());
        requireApprovedCompetitionTeam(req.competitionId(), req.teamId());
        requireActiveAthlete(req.athleteId());

        if (registrationRepository.existsByCompetitionIdAndAthleteIdAndStatusIn(req.competitionId(), req.athleteId(), ACTIVE_REG_STATUSES)) {
            throw new BusinessRuleException("Athlete already has a pending or approved registration in this competition");
        }
        if (req.jerseyNumber() != null && registrationRepository.existsByCompetitionIdAndTeamIdAndJerseyNumberAndStatus(
                req.competitionId(), req.teamId(), req.jerseyNumber(), "APPROVED")) {
            throw new BusinessRuleException("Jersey number " + req.jerseyNumber() + " is already assigned in this team");
        }

        AthleteRegistration reg = new AthleteRegistration();
        reg.setCompetitionId(req.competitionId());
        reg.setTeamId(req.teamId());
        reg.setAthleteId(req.athleteId());
        reg.setJerseyNumber(req.jerseyNumber());
        reg.setStatus("PENDING");
        reg.setSubmittedBy(userId);
        reg = registrationRepository.save(reg);

        recordApprovalAction(reg.getId(), "SUBMITTED", userId, null);
        return toResponse(reg);
    }

    @Transactional
    public RegistrationResponse updateJerseyNumber(Authentication auth, UUID registrationId, Integer jerseyNumber) {
        AthleteRegistration reg = registrationRepository.findByIdForUpdate(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);
        if ("WITHDRAWN".equals(reg.getStatus()) || "REJECTED".equals(reg.getStatus()) || "EXPIRED".equals(reg.getStatus())) {
            throw new BusinessRuleException("Cannot update jersey number for registration in status: " + reg.getStatus());
        }
        if ("APPROVED".equals(reg.getStatus()) && registrationRepository.existsByCompetitionIdAndTeamIdAndJerseyNumberAndStatusAndIdNot(
                reg.getCompetitionId(), reg.getTeamId(), jerseyNumber, "APPROVED", reg.getId())) {
            throw new BusinessRuleException("Jersey number " + jerseyNumber + " is already assigned in this team");
        }
        reg.setJerseyNumber(jerseyNumber);
        return toResponse(registrationRepository.save(reg));
    }

    @Transactional
    public RegistrationResponse approve(Authentication auth, UUID registrationId, String idempotencyKey) {
        UUID reviewerId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(reviewerId, idempotencyKey, "POST:/registrations/" + registrationId + "/approve");

        AthleteRegistration reg = registrationRepository.findByIdForUpdate(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);

        if (!"PENDING".equals(reg.getStatus())) {
            throw new BusinessRuleException("Only PENDING registrations can be approved (current: " + reg.getStatus() + ")");
        }
        if (reg.getJerseyNumber() != null && registrationRepository.existsByCompetitionIdAndTeamIdAndJerseyNumberAndStatusAndIdNot(
                reg.getCompetitionId(), reg.getTeamId(), reg.getJerseyNumber(), "APPROVED", reg.getId())) {
            throw new BusinessRuleException("Jersey number " + reg.getJerseyNumber() + " is already assigned in this team");
        }

        reg.setStatus("APPROVED");
        reg.setReviewedBy(reviewerId);
        reg.setReviewedAt(Instant.now());
        reg = registrationRepository.save(reg);

        recordApprovalAction(reg.getId(), "APPROVED", reviewerId, null);
        return toResponse(reg);
    }

    @Transactional
    public RegistrationResponse reject(Authentication auth, UUID registrationId, String reason, String idempotencyKey) {
        UUID reviewerId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(reviewerId, idempotencyKey, "POST:/registrations/" + registrationId + "/reject:" + reason);

        AthleteRegistration reg = registrationRepository.findByIdForUpdate(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);

        if (!"PENDING".equals(reg.getStatus())) {
            throw new BusinessRuleException("Only PENDING registrations can be rejected (current: " + reg.getStatus() + ")");
        }

        reg.setStatus("REJECTED");
        reg.setReviewedBy(reviewerId);
        reg.setReviewedAt(Instant.now());
        reg.setReviewNote(reason.trim());
        reg = registrationRepository.save(reg);

        recordApprovalAction(reg.getId(), "REJECTED", reviewerId, reason.trim());
        return toResponse(reg);
    }

    @Transactional
    public RegistrationResponse requestChanges(Authentication auth, UUID registrationId, String comments) {
        UUID reviewerId = scopedAccessService.currentUserId(auth);
        AthleteRegistration reg = registrationRepository.findByIdForUpdate(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);

        if (!"PENDING".equals(reg.getStatus())) {
            throw new BusinessRuleException("Changes can only be requested for PENDING registrations");
        }

        reg.setReviewNote(comments.trim());
        reg = registrationRepository.save(reg);

        recordApprovalAction(reg.getId(), "CHANGES_REQUESTED", reviewerId, comments.trim());
        return toResponse(reg);
    }

    @Transactional
    public RegistrationResponse withdraw(Authentication auth, UUID registrationId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        AthleteRegistration reg = registrationRepository.findByIdForUpdate(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);

        if (!ACTIVE_REG_STATUSES.contains(reg.getStatus())) {
            throw new BusinessRuleException("Only PENDING or APPROVED registrations can be withdrawn");
        }

        reg.setStatus("WITHDRAWN");
        reg = registrationRepository.save(reg);

        recordApprovalAction(reg.getId(), "WITHDRAWN", userId, null);
        return toResponse(reg);
    }

    @Transactional(readOnly = true)
    public List<RegistrationApprovalResponse> getHistory(Authentication auth, UUID registrationId) {
        AthleteRegistration reg = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        requireRegistrationAccess(auth, reg);

        return jdbcTemplate.query(
                "SELECT id, registration_id, action, action_by, comments, created_at FROM registration_approvals WHERE registration_id = ? ORDER BY created_at ASC",
                (rs, rowNum) -> new RegistrationApprovalResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("registration_id")),
                        rs.getString("action"),
                        rs.getString("action_by") != null ? UUID.fromString(rs.getString("action_by")) : null,
                        rs.getString("comments"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                registrationId
        );
    }

    public BulkApproveResponse bulkApprove(Authentication auth, List<UUID> registrationIds) {
        List<RegistrationResponse> approved = new ArrayList<>();
        List<BulkApproveFailure> failed = new ArrayList<>();
        for (UUID id : registrationIds) {
            try {
                approved.add(approve(auth, id, null));
            } catch (RuntimeException ex) {
                failed.add(new BulkApproveFailure(id, ex.getMessage()));
            }
        }
        return new BulkApproveResponse(approved, failed);
    }

    private void requireRegistrationAccess(Authentication auth, AthleteRegistration reg) {
        requireTeamAccess(auth, reg.getTeamId());
    }

    private void requireTeamAccess(Authentication auth, UUID teamId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT t.club_id, c.organization_id
                FROM teams t
                JOIN clubs c ON c.id = t.club_id
                WHERE t.id = ?
                """,
                teamId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Team not found");
        }
        UUID clubId = (UUID) rows.getFirst().get("club_id");
        UUID orgId = (UUID) rows.getFirst().get("organization_id");
        scopedAccessService.requireTeamAccess(auth, teamId, clubId, orgId);
    }

    private void requireApprovedCompetitionTeam(UUID competitionId, UUID teamId) {
        List<String> statuses = jdbcTemplate.queryForList(
                "SELECT registration_status FROM competition_teams WHERE competition_id = ? AND team_id = ?",
                String.class,
                competitionId, teamId
        );
        if (statuses.isEmpty()) {
            throw new BusinessRuleException("Team is not registered in this competition");
        }
        if (!"APPROVED".equals(statuses.getFirst())) {
            throw new BusinessRuleException("Team competition registration is not APPROVED");
        }
    }

    private void requireActiveAthlete(UUID athleteId) {
        List<String> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM athletes WHERE id = ?", String.class, athleteId);
        if (statuses.isEmpty()) {
            throw new ResourceNotFoundException("Athlete not found");
        }
        if (!"ACTIVE".equals(statuses.getFirst())) {
            throw new BusinessRuleException("Athlete status is not ACTIVE: " + statuses.getFirst());
        }
    }

    private void recordApprovalAction(UUID registrationId, String action, UUID actionBy, String comments) {
        jdbcTemplate.update(
                "INSERT INTO registration_approvals (registration_id, action, action_by, comments) VALUES (?, ?, ?, ?)",
                registrationId, action, actionBy, comments
        );
    }

    private void checkAndRecordIdempotency(UUID userId, String key, String signature) {
        if (key == null || key.isBlank()) {
            return;
        }
        String hash = sha256(signature);
        List<String> existingHashes = jdbcTemplate.queryForList(
                "SELECT request_hash FROM api_idempotency_keys WHERE idempotency_key = ? AND expires_at > now()",
                String.class,
                key
        );
        if (!existingHashes.isEmpty()) {
            throw new BusinessRuleException("Duplicate request for Idempotency-Key: " + key);
        }
        jdbcTemplate.update(
                """
                INSERT INTO api_idempotency_keys (idempotency_key, user_id, request_hash, response_status, expires_at)
                VALUES (?, ?, ?, 200, now() + interval '24 hours')
                ON CONFLICT (idempotency_key) DO NOTHING
                """,
                key, userId, hash
        );
    }

    private List<UUID> loadAccessibleTeamIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT t.id
                FROM teams t
                JOIN clubs c ON c.id = t.club_id
                WHERE EXISTS (SELECT 1 FROM team_memberships tm WHERE tm.team_id = t.id AND tm.user_id = ? AND tm.status = 'ACTIVE')
                   OR EXISTS (SELECT 1 FROM club_memberships cm WHERE cm.club_id = c.id AND cm.user_id = ? AND cm.status = 'ACTIVE')
                   OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = c.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                   OR EXISTS (
                        SELECT 1 FROM user_role_assignments ura
                        WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now())
                          AND (ura.team_id = t.id OR ura.club_id = c.id OR ura.organization_id = c.organization_id)
                   )
                """,
                UUID.class,
                userId, userId, userId, userId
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

    private RegistrationResponse toResponse(AthleteRegistration r) {
        return new RegistrationResponse(
                r.getId(),
                r.getCompetitionId(),
                r.getTeamId(),
                r.getAthleteId(),
                r.getJerseyNumber(),
                r.getStatus(),
                r.getSubmittedBy(),
                r.getReviewedBy(),
                r.getSubmittedAt(),
                r.getReviewedAt(),
                r.getReviewNote()
        );
    }
}
