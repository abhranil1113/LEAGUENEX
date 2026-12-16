package com.leaguenex.transfer.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.websocket.WebSocketEvents.TransferStatusChangedEvent;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.transfer.domain.PlayerTransfer;
import com.leaguenex.transfer.dto.TransferDtos.CreateTransferRequest;
import com.leaguenex.transfer.dto.TransferDtos.TransferApprovalResponse;
import com.leaguenex.transfer.dto.TransferDtos.TransferHistoryResponse;
import com.leaguenex.transfer.dto.TransferDtos.TransferResponse;
import com.leaguenex.transfer.infrastructure.PlayerTransferRepository;
import jakarta.persistence.criteria.Predicate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

    private static final Set<String> TRANSFER_TYPES = Set.of("PERMANENT", "LOAN", "FREE_AGENT", "EMERGENCY");
    private static final Set<String> ACTIVE_TRANSFER_STATUSES = Set.of("REQUESTED", "UNDER_REVIEW", "APPROVED");

    private final PlayerTransferRepository transferRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public TransferService(
            PlayerTransferRepository transferRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this(transferRepository, scopedAccessService, jdbcTemplate, null);
    }

    @Autowired
    public TransferService(
            PlayerTransferRepository transferRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ApplicationEventPublisher eventPublisher
    ) {
        this.transferRepository = transferRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransferResponse> list(
            Authentication auth,
            String status,
            UUID athleteId,
            UUID fromTeamId,
            UUID toTeamId,
            UUID sportId,
            UUID windowId,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleTeamIds = isSuperAdmin ? List.of() : loadAccessibleTeamIds(userId);

        if (!isSuperAdmin && accessibleTeamIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<PlayerTransfer> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                predicates.add(cb.or(
                        root.get("fromTeamId").in(accessibleTeamIds),
                        root.get("toTeamId").in(accessibleTeamIds)
                ));
            }
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            if (athleteId != null) predicates.add(cb.equal(root.get("athleteId"), athleteId));
            if (fromTeamId != null) predicates.add(cb.equal(root.get("fromTeamId"), fromTeamId));
            if (toTeamId != null) predicates.add(cb.equal(root.get("toTeamId"), toTeamId));
            if (sportId != null) predicates.add(cb.equal(root.get("sportId"), sportId));
            if (windowId != null) predicates.add(cb.equal(root.get("transferWindowId"), windowId));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<TransferResponse> page = transferRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public TransferResponse get(Authentication auth, UUID transferId) {
        PlayerTransfer transfer = transferRepository.findById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse create(Authentication auth, CreateTransferRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/transfers:" + req.athleteId() + ":" + req.fromTeamId() + ":" + req.toTeamId());

        if (req.fromTeamId().equals(req.toTeamId())) {
            throw new BusinessRuleException("fromTeamId and toTeamId must be different");
        }
        String transferType = normalizeTransferType(req.transferType());
        if (req.proposedStartDate() != null && req.proposedEndDate() != null
                && req.proposedEndDate().isBefore(req.proposedStartDate())) {
            throw new BusinessRuleException("proposedEndDate must not be before proposedStartDate");
        }
        if (req.transferFee() != null && (req.currency() == null || req.currency().isBlank())) {
            throw new BusinessRuleException("currency is required when transferFee is provided");
        }

        Map<String, Object> fromTeam = loadTeamWithOrg(req.fromTeamId());
        Map<String, Object> toTeam = loadTeamWithOrg(req.toTeamId());
        UUID fromSportId = (UUID) fromTeam.get("sport_id");
        UUID toSportId = (UUID) toTeam.get("sport_id");
        if (!fromSportId.equals(toSportId)) {
            throw new BusinessRuleException("Cross-sport transfers are not permitted");
        }

        boolean hasFromAccess = hasTeamAccess(auth, req.fromTeamId(), (UUID) fromTeam.get("club_id"), (UUID) fromTeam.get("organization_id"));
        boolean hasToAccess = hasTeamAccess(auth, req.toTeamId(), (UUID) toTeam.get("club_id"), (UUID) toTeam.get("organization_id"));
        if (!hasFromAccess && !hasToAccess) {
            throw new UnauthorizedOperationException("Access denied to source and destination teams");
        }

        requireActiveAthlete(req.athleteId());
        if (transferRepository.existsByAthleteIdAndStatusIn(req.athleteId(), ACTIVE_TRANSFER_STATUSES)) {
            throw new BusinessRuleException("Athlete already has an active transfer in progress");
        }
        if (req.transferWindowId() != null) {
            validateTransferWindow(req.transferWindowId(), transferType);
        }

        PlayerTransfer transfer = new PlayerTransfer();
        transfer.setAthleteId(req.athleteId());
        transfer.setFromTeamId(req.fromTeamId());
        transfer.setToTeamId(req.toTeamId());
        transfer.setSportId(fromSportId);
        transfer.setTransferWindowId(req.transferWindowId());
        transfer.setTransferType(transferType);
        transfer.setStatus("REQUESTED");
        transfer.setRequestedBy(userId);
        transfer.setProposedStartDate(req.proposedStartDate());
        transfer.setProposedEndDate(req.proposedEndDate());
        transfer.setTransferFee(req.transferFee());
        transfer.setCurrency(req.currency());
        transfer.setNotes(req.notes());
        transfer = transferRepository.save(transfer);

        recordApproval(transfer.getId(), "SUBMITTED", userId, null);
        recordHistory(transfer.getId(), null, "REQUESTED", "Transfer requested", userId);
        writeAuditLog(userId, "TRANSFER_REQUESTED", transfer.getId());
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse submit(Authentication auth, UUID transferId, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/transfers/" + transferId + "/submit");

        PlayerTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        if (!"REQUESTED".equals(transfer.getStatus())) {
            throw new BusinessRuleException("Only REQUESTED transfers can be submitted (current: " + transfer.getStatus() + ")");
        }
        transfer.setStatus("UNDER_REVIEW");
        transfer = transferRepository.save(transfer);

        recordApproval(transfer.getId(), "UNDER_REVIEW", userId, null);
        recordHistory(transfer.getId(), "REQUESTED", "UNDER_REVIEW", "Submitted for review", userId);
        publishTransferStatus(transfer);
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse approve(Authentication auth, UUID transferId, String idempotencyKey) {
        UUID reviewerId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(reviewerId, idempotencyKey, "POST:/transfers/" + transferId + "/approve");

        PlayerTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        if (!"UNDER_REVIEW".equals(transfer.getStatus())) {
            throw new BusinessRuleException("Only UNDER_REVIEW transfers can be approved (current: " + transfer.getStatus() + ")");
        }
        transfer.setStatus("APPROVED");
        transfer.setReviewedBy(reviewerId);
        transfer.setReviewedAt(Instant.now());
        transfer = transferRepository.save(transfer);

        recordApproval(transfer.getId(), "APPROVED", reviewerId, null);
        recordHistory(transfer.getId(), "UNDER_REVIEW", "APPROVED", "Transfer approved", reviewerId);
        writeAuditLog(reviewerId, "TRANSFER_APPROVED", transfer.getId());
        publishTransferStatus(transfer);
        return toResponse(transfer);
    }

    private void publishTransferStatus(PlayerTransfer transfer) {
        if (eventPublisher == null) {
            return;
        }
        List<UUID> recipients = jdbcTemplate.queryForList(
                """
                SELECT DISTINCT tm.user_id
                FROM team_memberships tm
                WHERE tm.status = 'ACTIVE' AND tm.team_id IN (?, ?)
                """,
                UUID.class,
                transfer.getFromTeamId(),
                transfer.getToTeamId()
        );
        if (!recipients.isEmpty()) {
            eventPublisher.publishEvent(new TransferStatusChangedEvent(
                    recipients,
                    transfer.getId(),
                    transfer.getAthleteId(),
                    transfer.getFromTeamId(),
                    transfer.getToTeamId(),
                    transfer.getStatus(),
                    Instant.now()
            ));
        }
    }

    @Transactional
    public TransferResponse reject(Authentication auth, UUID transferId, String reason, String idempotencyKey) {
        UUID reviewerId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(reviewerId, idempotencyKey, "POST:/transfers/" + transferId + "/reject:" + reason);

        PlayerTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        if (!"UNDER_REVIEW".equals(transfer.getStatus())) {
            throw new BusinessRuleException("Only UNDER_REVIEW transfers can be rejected (current: " + transfer.getStatus() + ")");
        }
        transfer.setStatus("REJECTED");
        transfer.setReviewedBy(reviewerId);
        transfer.setReviewedAt(Instant.now());
        transfer.setNotes(reason.trim());
        transfer = transferRepository.save(transfer);

        recordApproval(transfer.getId(), "REJECTED", reviewerId, reason.trim());
        recordHistory(transfer.getId(), "UNDER_REVIEW", "REJECTED", reason.trim(), reviewerId);
        writeAuditLog(reviewerId, "TRANSFER_REJECTED", transfer.getId());
        publishTransferStatus(transfer);
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse complete(Authentication auth, UUID transferId, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(actorId, idempotencyKey, "POST:/transfers/" + transferId + "/complete");

        PlayerTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        if (!"APPROVED".equals(transfer.getStatus())) {
            throw new BusinessRuleException("Only APPROVED transfers can be completed (current: " + transfer.getStatus() + ")");
        }

        LocalDate effectiveStart = transfer.getProposedStartDate() != null ? transfer.getProposedStartDate() : LocalDate.now();

        // 1. Close active contracts with from_team
        jdbcTemplate.update(
                """
                UPDATE player_contracts
                SET contract_status = 'TERMINATED',
                    end_date = CASE WHEN start_date <= ? THEN ? ELSE start_date END,
                    updated_at = now()
                WHERE athlete_id = ? AND team_id = ? AND contract_status = 'ACTIVE'
                """,
                effectiveStart, effectiveStart, transfer.getAthleteId(), transfer.getFromTeamId()
        );

        // 2. Open new active contract with to_team
        String contractNumber = "TRF-" + transfer.getId().toString().substring(0, 8).toUpperCase() + "-" + System.currentTimeMillis();
        jdbcTemplate.update(
                """
                INSERT INTO player_contracts (athlete_id, team_id, contract_number, start_date, end_date, contract_status, created_by)
                VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?)
                """,
                transfer.getAthleteId(), transfer.getToTeamId(), contractNumber,
                effectiveStart, transfer.getProposedEndDate(), actorId
        );

        // 3. Withdraw active registrations on from_team
        jdbcTemplate.update(
                """
                UPDATE athlete_registrations
                SET status = 'WITHDRAWN', review_note = 'Withdrawn via completed transfer'
                WHERE athlete_id = ? AND team_id = ? AND status IN ('PENDING', 'APPROVED')
                """,
                transfer.getAthleteId(), transfer.getFromTeamId()
        );

        transfer.setStatus("COMPLETED");
        transfer.setCompletedAt(Instant.now());
        transfer = transferRepository.save(transfer);

        recordApproval(transfer.getId(), "COMPLETED", actorId, null);
        recordHistory(transfer.getId(), "APPROVED", "COMPLETED", "Transfer completed", actorId);
        writeAuditLog(actorId, "TRANSFER_COMPLETED", transfer.getId());
        publishTransferStatus(transfer);
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse cancel(Authentication auth, UUID transferId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        PlayerTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        String previousStatus = transfer.getStatus();
        if (!ACTIVE_TRANSFER_STATUSES.contains(previousStatus)) {
            throw new BusinessRuleException("Cannot cancel transfer in status: " + previousStatus);
        }
        transfer.setStatus("CANCELLED");
        transfer = transferRepository.save(transfer);

        recordApproval(transfer.getId(), "CANCELLED", actorId, null);
        recordHistory(transfer.getId(), previousStatus, "CANCELLED", "Transfer cancelled", actorId);
        writeAuditLog(actorId, "TRANSFER_CANCELLED", transfer.getId());
        publishTransferStatus(transfer);
        return toResponse(transfer);
    }

    @Transactional(readOnly = true)
    public List<TransferHistoryResponse> getHistory(Authentication auth, UUID transferId) {
        PlayerTransfer transfer = transferRepository.findById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        return jdbcTemplate.query(
                "SELECT id, transfer_id, from_status, to_status, reason, changed_by, changed_at FROM transfer_history WHERE transfer_id = ? ORDER BY changed_at DESC",
                (rs, rowNum) -> new TransferHistoryResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("transfer_id")),
                        rs.getString("from_status"),
                        rs.getString("to_status"),
                        rs.getString("reason"),
                        rs.getString("changed_by") != null ? UUID.fromString(rs.getString("changed_by")) : null,
                        rs.getTimestamp("changed_at").toInstant()
                ),
                transferId
        );
    }

    @Transactional(readOnly = true)
    public List<TransferApprovalResponse> getApprovals(Authentication auth, UUID transferId) {
        PlayerTransfer transfer = transferRepository.findById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer not found"));
        requireEitherTeamAccess(auth, transfer);

        return jdbcTemplate.query(
                "SELECT id, transfer_id, action, action_by, comments, created_at FROM transfer_approvals WHERE transfer_id = ? ORDER BY created_at ASC",
                (rs, rowNum) -> new TransferApprovalResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("transfer_id")),
                        rs.getString("action"),
                        rs.getString("action_by") != null ? UUID.fromString(rs.getString("action_by")) : null,
                        rs.getString("comments"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                transferId
        );
    }

    private void requireEitherTeamAccess(Authentication auth, PlayerTransfer transfer) {
        Map<String, Object> fromTeam = loadTeamWithOrg(transfer.getFromTeamId());
        Map<String, Object> toTeam = loadTeamWithOrg(transfer.getToTeamId());
        boolean hasFrom = hasTeamAccess(auth, transfer.getFromTeamId(), (UUID) fromTeam.get("club_id"), (UUID) fromTeam.get("organization_id"));
        boolean hasTo = hasTeamAccess(auth, transfer.getToTeamId(), (UUID) toTeam.get("club_id"), (UUID) toTeam.get("organization_id"));
        if (!hasFrom && !hasTo) {
            throw new UnauthorizedOperationException("Access denied to transfer");
        }
    }

    private boolean hasTeamAccess(Authentication auth, UUID teamId, UUID clubId, UUID orgId) {
        try {
            scopedAccessService.requireTeamAccess(auth, teamId, clubId, orgId);
            return true;
        } catch (UnauthorizedOperationException ex) {
            return false;
        }
    }

    private Map<String, Object> loadTeamWithOrg(UUID teamId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT t.sport_id, t.club_id, t.status, c.organization_id
                FROM teams t
                JOIN clubs c ON c.id = t.club_id
                WHERE t.id = ?
                """,
                teamId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Team not found: " + teamId);
        return rows.getFirst();
    }

    private void requireActiveAthlete(UUID athleteId) {
        List<String> statuses = jdbcTemplate.queryForList("SELECT status FROM athletes WHERE id = ?", String.class, athleteId);
        if (statuses.isEmpty()) throw new ResourceNotFoundException("Athlete not found");
        if (!"ACTIVE".equals(statuses.getFirst())) {
            throw new BusinessRuleException("Athlete status is not ACTIVE: " + statuses.getFirst());
        }
    }

    private void validateTransferWindow(UUID windowId, String transferType) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT is_active, starts_at, ends_at FROM transfer_windows WHERE id = ?", windowId);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Transfer window not found");
        }
        Map<String, Object> w = rows.getFirst();
        if (!Boolean.TRUE.equals(w.get("is_active"))) {
            throw new BusinessRuleException("Transfer window is not active");
        }
        Instant now = Instant.now();
        Instant startsAt = ((java.sql.Timestamp) w.get("starts_at")).toInstant();
        Instant endsAt = ((java.sql.Timestamp) w.get("ends_at")).toInstant();
        if (!"EMERGENCY".equals(transferType) && (now.isBefore(startsAt) || now.isAfter(endsAt))) {
            throw new BusinessRuleException("Transfer window is currently closed");
        }
    }

    private String normalizeTransferType(String type) {
        String t = type != null ? type.trim().toUpperCase() : "PERMANENT";
        if (!TRANSFER_TYPES.contains(t)) {
            throw new BusinessRuleException("Invalid transferType: " + type);
        }
        return t;
    }

    private void recordApproval(UUID transferId, String action, UUID actionBy, String comments) {
        jdbcTemplate.update(
                "INSERT INTO transfer_approvals (transfer_id, action, action_by, comments) VALUES (?, ?, ?, ?)",
                transferId, action, actionBy, comments
        );
    }

    private void recordHistory(UUID transferId, String fromStatus, String toStatus, String reason, UUID changedBy) {
        jdbcTemplate.update(
                "INSERT INTO transfer_history (transfer_id, from_status, to_status, reason, changed_by) VALUES (?, ?, ?, ?, ?)",
                transferId, fromStatus, toStatus, reason, changedBy
        );
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'PLAYER_TRANSFER', ?)",
                actorUserId, action, resourceId
        );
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

    private TransferResponse toResponse(PlayerTransfer t) {
        return new TransferResponse(
                t.getId(), t.getAthleteId(), t.getFromTeamId(), t.getToTeamId(),
                t.getSportId(), t.getTransferWindowId(), t.getTransferType(), t.getStatus(),
                t.getRequestedBy(), t.getReviewedBy(), t.getRequestedAt(), t.getReviewedAt(),
                t.getCompletedAt(), t.getProposedStartDate(), t.getProposedEndDate(),
                t.getTransferFee(), t.getCurrency(), t.getNotes()
        );
    }
}
