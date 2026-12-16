package com.leaguenex.registration.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.registration.domain.PlayerContract;
import com.leaguenex.registration.dto.ContractDtos.ContractDocumentResponse;
import com.leaguenex.registration.dto.ContractDtos.ContractResponse;
import com.leaguenex.registration.dto.ContractDtos.CreateContractRequest;
import com.leaguenex.registration.dto.ContractDtos.UpdateContractRequest;
import com.leaguenex.registration.infrastructure.PlayerContractRepository;
import jakarta.persistence.criteria.Predicate;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ContractService {

    private final PlayerContractRepository contractRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final Path storageRoot;

    public ContractService(
            PlayerContractRepository contractRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            @Value("${leaguenex.storage.path:./uploads}") String storagePath
    ) {
        this.contractRepository = contractRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.storageRoot = Path.of(storagePath).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public PageResponse<ContractResponse> list(
            Authentication auth,
            UUID athleteId,
            UUID teamId,
            String status,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleTeamIds = isSuperAdmin ? List.of() : loadAccessibleTeamIds(userId);

        if (!isSuperAdmin && accessibleTeamIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<PlayerContract> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                predicates.add(root.get("teamId").in(accessibleTeamIds));
            }
            if (athleteId != null) predicates.add(cb.equal(root.get("athleteId"), athleteId));
            if (teamId != null) predicates.add(cb.equal(root.get("teamId"), teamId));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("contractStatus"), status));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<ContractResponse> page = contractRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public ContractResponse get(Authentication auth, UUID contractId) {
        PlayerContract contract = contractRepository.findById(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract not found"));
        requireTeamAccess(auth, contract.getTeamId());
        return toResponse(contract);
    }

    @Transactional
    public ContractResponse create(Authentication auth, CreateContractRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/contracts:" + req.contractNumber());

        requireTeamAccess(auth, req.teamId());
        requireActiveAthlete(req.athleteId());
        validateDates(req.startDate(), req.endDate());
        validateCompensation(req.compensationAmount(), req.currency());

        String number = req.contractNumber().trim();
        if (contractRepository.existsByContractNumber(number)) {
            throw new BusinessRuleException("Contract number already exists: " + number);
        }

        PlayerContract contract = new PlayerContract();
        contract.setAthleteId(req.athleteId());
        contract.setTeamId(req.teamId());
        contract.setContractNumber(number);
        contract.setStartDate(req.startDate());
        contract.setEndDate(req.endDate());
        contract.setContractStatus("DRAFT");
        contract.setCompensationAmount(req.compensationAmount());
        contract.setCurrency(req.currency());
        contract.setCreatedBy(userId);
        contract = contractRepository.save(contract);

        writeAuditLog(userId, "CONTRACT_CREATED", contract.getId());
        return toResponse(contract);
    }

    @Transactional
    public ContractResponse update(Authentication auth, UUID contractId, UpdateContractRequest req) {
        PlayerContract contract = contractRepository.findByIdForUpdate(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract not found"));
        requireTeamAccess(auth, contract.getTeamId());

        if (!"DRAFT".equals(contract.getContractStatus())) {
            throw new BusinessRuleException("Only DRAFT contracts can be updated");
        }
        validateDates(req.startDate(), req.endDate());
        validateCompensation(req.compensationAmount(), req.currency());

        String number = req.contractNumber().trim();
        if (contractRepository.existsByContractNumberAndIdNot(number, contractId)) {
            throw new BusinessRuleException("Contract number already exists: " + number);
        }

        contract.setContractNumber(number);
        contract.setStartDate(req.startDate());
        contract.setEndDate(req.endDate());
        contract.setCompensationAmount(req.compensationAmount());
        contract.setCurrency(req.currency());
        return toResponse(contractRepository.save(contract));
    }

    @Transactional
    public ContractResponse activate(Authentication auth, UUID contractId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        PlayerContract contract = contractRepository.findByIdForUpdate(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract not found"));
        requireTeamAccess(auth, contract.getTeamId());

        if (!"DRAFT".equals(contract.getContractStatus())) {
            throw new BusinessRuleException("Only DRAFT contracts can be activated (current: " + contract.getContractStatus() + ")");
        }

        Integer overlapping = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM player_contracts
                WHERE athlete_id = ?
                  AND id <> ?
                  AND contract_status = 'ACTIVE'
                  AND (?::date IS NULL OR start_date <= ?)
                  AND (end_date IS NULL OR end_date >= ?)
                """,
                Integer.class,
                contract.getAthleteId(), contract.getId(),
                contract.getEndDate(), contract.getEndDate(), contract.getStartDate()
        );
        if (overlapping != null && overlapping > 0) {
            throw new BusinessRuleException("Athlete already has an overlapping ACTIVE contract");
        }

        contract.setContractStatus("ACTIVE");
        contract = contractRepository.save(contract);
        writeAuditLog(userId, "CONTRACT_ACTIVATED", contract.getId());
        return toResponse(contract);
    }

    @Transactional
    public ContractResponse terminate(Authentication auth, UUID contractId, String reason) {
        UUID userId = scopedAccessService.currentUserId(auth);
        PlayerContract contract = contractRepository.findByIdForUpdate(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract not found"));
        requireTeamAccess(auth, contract.getTeamId());

        if (!"ACTIVE".equals(contract.getContractStatus())) {
            throw new BusinessRuleException("Only ACTIVE contracts can be terminated (current: " + contract.getContractStatus() + ")");
        }

        contract.setContractStatus("TERMINATED");
        LocalDate today = LocalDate.now();
        if (contract.getEndDate() == null || contract.getEndDate().isAfter(today)) {
            if (!today.isBefore(contract.getStartDate())) {
                contract.setEndDate(today);
            }
        }
        contract = contractRepository.save(contract);
        writeAuditLog(userId, "CONTRACT_TERMINATED", contract.getId());
        return toResponse(contract);
    }

    @Transactional
    public ContractDocumentResponse uploadDocument(Authentication auth, UUID contractId, MultipartFile file) {
        UUID userId = scopedAccessService.currentUserId(auth);
        PlayerContract contract = contractRepository.findByIdForUpdate(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract not found"));
        requireTeamAccess(auth, contract.getTeamId());

        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Uploaded file must not be empty");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessRuleException("Failed to read uploaded file");
        }

        String originalFilename = file.getOriginalFilename() != null
                ? Path.of(file.getOriginalFilename()).getFileName().toString()
                : "contract.pdf";
        String storageKey = "contracts/" + contractId + "/" + UUID.randomUUID() + "_" + originalFilename.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path destination = storageRoot.resolve(storageKey).normalize();
        if (!destination.startsWith(storageRoot)) {
            throw new BusinessRuleException("Invalid storage path");
        }
        try {
            Files.createDirectories(destination.getParent());
            Files.write(destination, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist contract document", e);
        }

        String checksum = sha256(bytes);
        jdbcTemplate.update(
                """
                INSERT INTO file_uploads (owner_type, owner_id, storage_key, original_filename, mime_type, size_bytes, checksum_sha256, uploaded_by)
                VALUES ('PLAYER_CONTRACT', ?, ?, ?, ?, ?, ?, ?)
                """,
                contractId, storageKey, originalFilename, file.getContentType(), (long) bytes.length, checksum, userId
        );

        contract.setDocumentStorageKey(storageKey);
        contractRepository.save(contract);
        writeAuditLog(userId, "CONTRACT_DOCUMENT_UPLOADED", contractId);

        return getDocument(auth, contractId);
    }

    @Transactional(readOnly = true)
    public ContractDocumentResponse getDocument(Authentication auth, UUID contractId) {
        PlayerContract contract = contractRepository.findById(contractId)
                .orElseThrow(() -> new ResourceNotFoundException("Contract not found"));
        requireTeamAccess(auth, contract.getTeamId());

        if (contract.getDocumentStorageKey() == null) {
            throw new ResourceNotFoundException("No document attached to this contract");
        }

        List<ContractDocumentResponse> rows = jdbcTemplate.query(
                """
                SELECT storage_key, original_filename, mime_type, size_bytes, checksum_sha256, uploaded_at
                FROM file_uploads
                WHERE storage_key = ?
                """,
                (rs, rowNum) -> new ContractDocumentResponse(
                        contractId,
                        rs.getString("storage_key"),
                        rs.getString("original_filename"),
                        rs.getString("mime_type"),
                        rs.getObject("size_bytes", Long.class),
                        rs.getString("checksum_sha256"),
                        rs.getTimestamp("uploaded_at").toInstant()
                ),
                contract.getDocumentStorageKey()
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Contract document metadata not found");
        }
        return rows.getFirst();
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

    private void requireActiveAthlete(UUID athleteId) {
        List<String> statuses = jdbcTemplate.queryForList("SELECT status FROM athletes WHERE id = ?", String.class, athleteId);
        if (statuses.isEmpty()) throw new ResourceNotFoundException("Athlete not found");
        if (!"ACTIVE".equals(statuses.getFirst())) {
            throw new BusinessRuleException("Athlete status is not ACTIVE: " + statuses.getFirst());
        }
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessRuleException("Contract endDate must not be before startDate");
        }
    }

    private void validateCompensation(BigDecimal amount, String currency) {
        if (amount != null && (currency == null || currency.isBlank())) {
            throw new BusinessRuleException("currency is required when compensationAmount is provided");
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
                key, userId, sha256(signature.getBytes(StandardCharsets.UTF_8))
        );
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'PLAYER_CONTRACT', ?)",
                actorUserId, action, resourceId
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

    private String sha256(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private ContractResponse toResponse(PlayerContract c) {
        return new ContractResponse(
                c.getId(), c.getAthleteId(), c.getTeamId(), c.getContractNumber(),
                c.getStartDate(), c.getEndDate(), c.getContractStatus(),
                c.getCompensationAmount(), c.getCurrency(), c.getDocumentStorageKey(),
                c.getCreatedBy(), c.getCreatedAt(), c.getUpdatedAt()
        );
    }
}
