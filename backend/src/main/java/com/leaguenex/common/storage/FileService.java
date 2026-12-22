package com.leaguenex.common.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ConflictException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.storage.MalwareScanner.ScanOutcome;
import com.leaguenex.common.storage.MalwareScanner.ScanResult;
import com.leaguenex.identity.application.ScopedAccessService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileService {

    private static final long MAX_BYTES = 10L * 1024 * 1024; // 10 MB
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg", "webp", "txt", "csv");
    private static final Map<String, String> EXTENSION_TO_MIME = Map.of(
            "pdf", "application/pdf",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "txt", "text/plain",
            "csv", "text/csv"
    );

    private final FileUploadRepository fileUploadRepository;
    private final FileStorageService storageService;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final MalwareScanner malwareScanner;
    private final ObjectMapper objectMapper;

    public FileService(
            FileUploadRepository fileUploadRepository,
            FileStorageService storageService,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this(fileUploadRepository, storageService, scopedAccessService, jdbcTemplate,
                new UnavailableMalwareScanner(), new ObjectMapper());
    }

    @Autowired
    public FileService(
            FileUploadRepository fileUploadRepository,
            FileStorageService storageService,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            MalwareScanner malwareScanner,
            ObjectMapper objectMapper
    ) {
        this.fileUploadRepository = fileUploadRepository;
        this.storageService = storageService;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.malwareScanner = malwareScanner;
        this.objectMapper = objectMapper;
    }

    public record FileUploadResponse(
            UUID fileId,
            String ownerType,
            UUID ownerId,
            String storageKey,
            String originalFilename,
            String mimeType,
            Long sizeBytes,
            String checksumSha256,
            String virusScanStatus,
            Instant virusScannedAt,
            UUID uploadedBy,
            Instant uploadedAt
    ) {}

    public record ScanStatusResponse(
            UUID fileId,
            String virusScanStatus,
            Instant virusScannedAt
    ) {}

    public record DownloadableFile(FileUpload metadata, Resource resource) {}

    @Transactional
    public FileUploadResponse upload(
            Authentication auth,
            MultipartFile file,
            String ownerType,
            UUID ownerId,
            String idempotencyKey
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (ownerType == null || ownerType.isBlank()) {
            throw new BusinessRuleException("ownerType is required");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Uploaded file must not be empty");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessRuleException("File exceeds maximum allowed size of 10MB");
        }

        String rawFilename = file.getOriginalFilename() != null
                ? Path.of(file.getOriginalFilename()).getFileName().toString()
                : "upload.bin";
        String ext = extractExtension(rawFilename);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessRuleException("Unsupported file extension: " + ext);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessRuleException("Failed to read uploaded file");
        }
        String detectedMime = detectAndVerifyMime(ext, bytes);
        String normalizedOwnerType = ownerType.trim().toUpperCase();
        validateAndAuthorizeOwnerTarget(auth, normalizedOwnerType, ownerId);
        String requestHash = sha256Hex(("POST:/files:" + normalizedOwnerType + ":" + ownerId + ":" + rawFilename + ":" + sha256Hex(bytes)).getBytes(StandardCharsets.UTF_8));
        FileUploadResponse existing = checkExistingIdempotency(idempotencyKey, requestHash);
        if (existing != null) {
            return existing;
        }

        String sanitizedName = rawFilename.replaceAll("[^a-zA-Z0-9._-]", "_");
        String storageKey = normalizedOwnerType.toLowerCase() + "/" + (ownerId != null ? ownerId : "general")
                + "/" + UUID.randomUUID() + "_" + sanitizedName;

        storageService.store(storageKey, bytes);

        try {
            FileUpload entity = new FileUpload();
            entity.setOwnerType(normalizedOwnerType);
            entity.setOwnerId(ownerId);
            entity.setStorageKey(storageKey);
            entity.setOriginalFilename(rawFilename);
            entity.setMimeType(detectedMime);
            entity.setSizeBytes((long) bytes.length);
            entity.setChecksumSha256(sha256Hex(bytes));
            entity.setVirusScanStatus("PENDING");
            entity.setUploadedBy(userId);
            entity = fileUploadRepository.save(entity);

            FileUploadResponse response = toResponse(entity);
            recordIdempotency(userId, idempotencyKey, requestHash, response);
            writeAuditLog(userId, "FILE_UPLOADED", entity.getId());
            return response;
        } catch (RuntimeException ex) {
            storageService.delete(storageKey);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public FileUploadResponse getMetadata(Authentication auth, UUID fileId) {
        FileUpload entity = requireAuthorizedFile(auth, fileId);
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public DownloadableFile download(Authentication auth, UUID fileId) {
        FileUpload entity = requireAuthorizedFile(auth, fileId);
        if ("INFECTED".equals(entity.getVirusScanStatus())) {
            throw new BusinessRuleException("File failed malware scan and cannot be downloaded");
        }
        if (!"CLEAN".equals(entity.getVirusScanStatus())) {
            throw new BusinessRuleException("File has not passed malware scan and cannot be downloaded");
        }
        Resource resource = storageService.loadAsResource(entity.getStorageKey());
        return new DownloadableFile(entity, resource);
    }

    @Transactional
    public void delete(Authentication auth, UUID fileId) {
        FileUpload entity = requireAuthorizedFile(auth, fileId);
        UUID userId = scopedAccessService.currentUserId(auth);
        String storageKey = entity.getStorageKey();
        fileUploadRepository.delete(entity);
        storageService.delete(storageKey);
        writeAuditLog(userId, "FILE_DELETED", fileId);
    }

    @Transactional
    public ScanStatusResponse scan(Authentication auth, UUID fileId) {
        FileUpload entity = requireAuthorizedFile(auth, fileId);
        Resource resource = storageService.loadAsResource(entity.getStorageKey());
        byte[] bytes;
        try (java.io.InputStream input = resource.getInputStream()) {
            bytes = input.readAllBytes();
        } catch (IOException ex) {
            throw new BusinessRuleException("Unable to read stored file for scanning");
        }

        ScanResult result = malwareScanner.scan(bytes, entity.getOriginalFilename());
        if (result.outcome() == ScanOutcome.CLEAN) {
            entity.setVirusScanStatus("CLEAN");
            entity.setVirusScannedAt(Instant.now());
        } else if (result.outcome() == ScanOutcome.INFECTED) {
            entity.setVirusScanStatus("INFECTED");
            entity.setVirusScannedAt(Instant.now());
        } else {
            entity.setVirusScanStatus("PENDING");
        }
        entity = fileUploadRepository.save(entity);
        writeAuditLog(scopedAccessService.currentUserId(auth), "FILE_SCANNED_" + entity.getVirusScanStatus(), fileId);
        return new ScanStatusResponse(entity.getId(), entity.getVirusScanStatus(), entity.getVirusScannedAt());
    }

    @Transactional(readOnly = true)
    public ScanStatusResponse getScanStatus(Authentication auth, UUID fileId) {
        FileUpload entity = requireAuthorizedFile(auth, fileId);
        return new ScanStatusResponse(entity.getId(), entity.getVirusScanStatus(), entity.getVirusScannedAt());
    }

    private FileUpload requireAuthorizedFile(Authentication auth, UUID fileId) {
        FileUpload entity = fileUploadRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId) || userId.equals(entity.getUploadedBy())) {
            return entity;
        }
        authorizeOwnerScope(auth, entity.getOwnerType(), entity.getOwnerId());
        return entity;
    }

    private void validateAndAuthorizeOwnerTarget(Authentication auth, String ownerType, UUID ownerId) {
        if ("GENERAL".equals(ownerType)) {
            return;
        }
        if (!Set.of("ATHLETE_DOCUMENT", "CLUB", "TEAM", "LEAGUE", "COMPETITION", "CONTRACT").contains(ownerType)) {
            throw new BusinessRuleException("Unsupported file ownerType: " + ownerType);
        }
        if (ownerId == null) {
            throw new BusinessRuleException("ownerId is required for ownerType " + ownerType);
        }
        authorizeOwnerScope(auth, ownerType, ownerId);
    }

    private void authorizeOwnerScope(Authentication auth, String ownerType, UUID ownerId) {
        UUID userId = scopedAccessService.currentUserId(auth);
        if (scopedAccessService.isSuperAdmin(userId)) {
            return;
        }
        if ("ATHLETE_DOCUMENT".equals(ownerType) && ownerId != null) {
            scopedAccessService.requireAthleteAccess(auth, ownerId);
            return;
        }
        if ("CLUB".equals(ownerType) && ownerId != null) {
            List<UUID> orgIds = jdbcTemplate.queryForList("SELECT organization_id FROM clubs WHERE id = ?", UUID.class, ownerId);
            if (orgIds.isEmpty()) {
                throw new ResourceNotFoundException("Club not found: " + ownerId);
            }
            scopedAccessService.requireClubAccess(auth, ownerId, orgIds.getFirst());
            return;
        }
        if ("TEAM".equals(ownerType) && ownerId != null) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT t.club_id, c.organization_id FROM teams t JOIN clubs c ON c.id = t.club_id WHERE t.id = ?",
                    ownerId);
            if (rows.isEmpty()) {
                throw new ResourceNotFoundException("Team not found: " + ownerId);
            }
            scopedAccessService.requireTeamAccess(auth, ownerId,
                    (UUID) rows.getFirst().get("club_id"), (UUID) rows.getFirst().get("organization_id"));
            return;
        }
        if ("LEAGUE".equals(ownerType) && ownerId != null) {
            List<UUID> orgIds = jdbcTemplate.queryForList("SELECT organization_id FROM leagues WHERE id = ?", UUID.class, ownerId);
            if (orgIds.isEmpty()) {
                throw new ResourceNotFoundException("League not found: " + ownerId);
            }
            scopedAccessService.requireLeagueAccess(auth, ownerId, orgIds.getFirst());
            return;
        }
        if ("COMPETITION".equals(ownerType) && ownerId != null) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT l.id AS league_id, l.organization_id FROM competitions c JOIN leagues l ON l.id = c.league_id WHERE c.id = ?",
                    ownerId);
            if (rows.isEmpty()) {
                throw new ResourceNotFoundException("Competition not found: " + ownerId);
            }
            scopedAccessService.requireLeagueAccess(auth,
                    (UUID) rows.getFirst().get("league_id"), (UUID) rows.getFirst().get("organization_id"));
            return;
        }
        if ("CONTRACT".equals(ownerType) && ownerId != null) {
            List<UUID> athleteIds = jdbcTemplate.queryForList("SELECT athlete_id FROM player_contracts WHERE id = ?", UUID.class, ownerId);
            if (athleteIds.isEmpty()) {
                throw new ResourceNotFoundException("Contract not found: " + ownerId);
            }
            scopedAccessService.requireAthleteAccess(auth, athleteIds.getFirst());
            return;
        }
        throw new UnauthorizedOperationException("Access denied to file");
    }

    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            throw new BusinessRuleException("File must have a valid extension");
        }
        return filename.substring(dot + 1).toLowerCase();
    }

    private String detectAndVerifyMime(String ext, byte[] bytes) {
        if ("pdf".equals(ext) && !(bytes.length >= 4 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F')) {
            throw new BusinessRuleException("File content does not match PDF signature");
        }
        if ("png".equals(ext) && !(bytes.length >= 4 && bytes[0] == (byte) 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G')) {
            throw new BusinessRuleException("File content does not match PNG signature");
        }
        if (("jpg".equals(ext) || "jpeg".equals(ext)) && !(bytes.length >= 2 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8)) {
            throw new BusinessRuleException("File content does not match JPEG signature");
        }
        return EXTENSION_TO_MIME.getOrDefault(ext, "application/octet-stream");
    }

    private FileUploadResponse checkExistingIdempotency(String key, String requestHash) {
        if (key == null || key.isBlank()) return null;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT request_hash, response_body::text AS response_body FROM api_idempotency_keys WHERE idempotency_key = ? AND expires_at > now()",
                key);
        if (rows.isEmpty()) return null;
        String storedHash = (String) rows.getFirst().get("request_hash");
        if (!requestHash.equals(storedHash)) {
            throw new ConflictException("Idempotency-Key reused with a different request payload");
        }
        String bodyJson = (String) rows.getFirst().get("response_body");
        if (bodyJson != null && !bodyJson.isBlank()) {
            try {
                return objectMapper.readValue(bodyJson, FileUploadResponse.class);
            } catch (Exception ignored) {
                // Fall through if stored response body cannot be deserialized
            }
        }
        throw new ConflictException("Duplicate request in progress for Idempotency-Key: " + key);
    }

    private void recordIdempotency(UUID userId, String key, String requestHash, FileUploadResponse response) {
        if (key == null || key.isBlank()) return;
        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(response);
        } catch (Exception ex) {
            jsonBody = null;
        }
        jdbcTemplate.update(
                """
                INSERT INTO api_idempotency_keys (idempotency_key, user_id, request_hash, response_status, response_body, expires_at)
                VALUES (?, ?, ?, 201, ?::jsonb, now() + interval '24 hours')
                ON CONFLICT (idempotency_key) DO NOTHING
                """,
                key, userId, requestHash, jsonBody
        );
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'FILE_UPLOAD', ?)",
                actorUserId, action, resourceId
        );
    }

    private String sha256Hex(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private FileUploadResponse toResponse(FileUpload f) {
        return new FileUploadResponse(
                f.getId(), f.getOwnerType(), f.getOwnerId(), f.getStorageKey(),
                f.getOriginalFilename(), f.getMimeType(), f.getSizeBytes(),
                f.getChecksumSha256(), f.getVirusScanStatus(), f.getVirusScannedAt(),
                f.getUploadedBy(), f.getUploadedAt()
        );
    }
}
