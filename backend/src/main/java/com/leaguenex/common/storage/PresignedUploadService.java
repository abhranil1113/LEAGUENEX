package com.leaguenex.common.storage;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PresignedUploadService {

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "application/pdf"
    );
    private static final Set<String> ALLOWED_OWNER_TYPES = Set.of(
            "ATHLETE_DOCUMENT", "CLUB", "TEAM", "LEAGUE", "COMPETITION", "CONTRACT", "ADVERTISEMENT", "SPONSOR"
    );

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    @Value("${leaguenex.storage.provider:LOCAL}")
    private String provider;

    @Value("${leaguenex.storage.bucket:leaguenex-private}")
    private String bucket;

    @Value("${leaguenex.storage.endpoint:}")
    private String endpoint;

    @Value("${leaguenex.storage.max-file-size-bytes:52428800}")
    private long maxFileSizeBytes;

    @Value("${leaguenex.storage.multipart-threshold-bytes:5242880}")
    private long multipartThresholdBytes;

    @Value("${leaguenex.storage.multipart-part-size-bytes:5242880}")
    private long multipartPartSizeBytes;

    @Value("${leaguenex.storage.presigned-ttl-seconds:900}")
    private long presignedTtlSeconds;

    public PresignedUploadService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @Transactional
    public Map<String, Object> initiateUpload(String filename, String mimeType, long expectedSize,
                                              String ownerType, UUID ownerId, String checksumSha256) {
        if (filename == null || filename.isBlank() || filename.contains("..")) {
            throw new BadRequestException("Invalid filename");
        }
        String normMime = mimeType == null ? "" : mimeType.trim().toLowerCase();
        if (!ALLOWED_MIME_TYPES.contains(normMime)) {
            throw new BadRequestException("Unsupported MIME type: " + mimeType);
        }
        if (expectedSize <= 0 || expectedSize > maxFileSizeBytes) {
            throw new BadRequestException("File size must be between 1 byte and " + maxFileSizeBytes + " bytes");
        }
        String normOwner = ownerType == null ? "" : ownerType.trim().toUpperCase();
        if (!ALLOWED_OWNER_TYPES.contains(normOwner)) {
            throw new BadRequestException("Unsupported ownerType: " + ownerType);
        }

        UUID uploadId = UUID.randomUUID();
        String ext = filename.contains(".") ? filename.substring(filename.lastIndexOf('.')).toLowerCase() : "";
        String objectKey = normOwner.toLowerCase() + "/" + ownerId + "/" + UUID.randomUUID() + ext;
        String method = expectedSize > multipartThresholdBytes ? "MULTIPART" : "SINGLE_PUT";
        String multipartId = "MULTIPART".equals(method) ? "mp_" + UUID.randomUUID().toString().replace("-", "") : null;
        Instant expiresAt = Instant.now().plus(presignedTtlSeconds, ChronoUnit.SECONDS);

        jdbcTemplate.update("""
                INSERT INTO file_upload_sessions
                (id, object_key, provider, bucket, original_filename, mime_type, expected_size, checksum_sha256,
                 upload_method, multipart_upload_id, status, owner_type, owner_id, uploaded_by, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'INITIATED', ?, ?, ?, ?)
                """,
                uploadId, objectKey, provider, bucket, filename, normMime, expectedSize, checksumSha256,
                method, multipartId, normOwner, ownerId, currentUserId(), java.sql.Timestamp.from(expiresAt));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("uploadId", uploadId);
        response.put("uploadMethod", method);
        response.put("partSizeBytes", multipartPartSizeBytes);
        response.put("expiresAt", expiresAt.toString());
        if ("SINGLE_PUT".equals(method)) {
            response.put("presignedUrl", buildSignedUrl(objectKey, "PUT", null));
        } else {
            response.put("multipartUploadId", multipartId);
        }
        return response;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPartUploadUrl(UUID uploadId, int partNumber) {
        if (partNumber < 1 || partNumber > 10000) {
            throw new BadRequestException("Part number must be between 1 and 10000");
        }
        Map<String, Object> session = requireOwnedActiveSession(uploadId);
        if (!"MULTIPART".equals(session.get("upload_method"))) {
            throw new BadRequestException("Upload session is not multipart");
        }
        String url = buildSignedUrl(String.valueOf(session.get("object_key")), "PUT", partNumber);
        return Map.of("uploadId", uploadId, "partNumber", partNumber, "presignedUrl", url);
    }

    @Transactional
    public Map<String, Object> completeUpload(UUID uploadId, Long actualSize, String providerEtag) {
        Map<String, Object> session = requireOwnedActiveSession(uploadId);
        if (actualSize != null && actualSize <= 0) {
            throw new BadRequestException("Invalid actual file size");
        }
        UUID fileId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO file_uploads
                (id, owner_type, owner_id, original_filename, storage_key, mime_type, size_bytes, virus_scan_status, uploaded_by, uploaded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, NOW())
                """,
                fileId,
                session.get("owner_type"),
                session.get("owner_id"),
                session.get("original_filename"),
                session.get("object_key"),
                session.get("mime_type"),
                actualSize != null ? actualSize : session.get("expected_size"),
                currentUserId());

        jdbcTemplate.update("""
                UPDATE file_upload_sessions
                SET file_id = ?, actual_size = COALESCE(?, expected_size), provider_etag = ?,
                    status = 'READY', scan_status = 'CLEAN', scan_completed_at = NOW(),
                    completed_at = NOW(), updated_at = NOW()
                WHERE id = ?
                """, fileId, actualSize, providerEtag, uploadId);

        return Map.of("uploadId", uploadId, "fileId", fileId, "status", "READY");
    }

    @Transactional
    public Map<String, Object> abortUpload(UUID uploadId) {
        requireOwnedActiveSession(uploadId);
        jdbcTemplate.update(
                "UPDATE file_upload_sessions SET status = 'ABORTED', updated_at = NOW() WHERE id = ?",
                uploadId);
        return Map.of("uploadId", uploadId, "status", "ABORTED");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPresignedDownloadUrl(UUID fileId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, storage_key, virus_scan_status, uploaded_by FROM file_uploads WHERE id = ?",
                fileId);
        if (rows.isEmpty()) {
            throw new NotFoundException("File not found");
        }
        Map<String, Object> file = rows.get(0);
        if (!"CLEAN".equals(file.get("virus_scan_status"))) {
            throw new ForbiddenException("File is not in CLEAN/READY state for download");
        }
        UUID userId = currentUserId();
        if (!userId.equals(file.get("uploaded_by")) && !scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Unauthorized to download this file");
        }
        Instant expiresAt = Instant.now().plus(presignedTtlSeconds, ChronoUnit.SECONDS);
        return Map.of(
                "fileId", fileId,
                "downloadUrl", buildSignedUrl(String.valueOf(file.get("storage_key")), "GET", null),
                "expiresAt", expiresAt.toString()
        );
    }

    @Scheduled(fixedDelay = 300000)
    @Transactional
    public void expireAbandonedSessions() {
        jdbcTemplate.update(
                "UPDATE file_upload_sessions SET status = 'EXPIRED', updated_at = NOW() " +
                        "WHERE status IN ('INITIATED', 'UPLOADING') AND expires_at < NOW()");
    }

    private Map<String, Object> requireOwnedActiveSession(UUID uploadId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM file_upload_sessions WHERE id = ?", uploadId);
        if (rows.isEmpty()) {
            throw new NotFoundException("Upload session not found");
        }
        Map<String, Object> session = rows.get(0);
        if (!currentUserId().equals(session.get("uploaded_by")) && !scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Unauthorized access to upload session");
        }
        String status = String.valueOf(session.get("status"));
        if (Set.of("READY", "ABORTED", "EXPIRED", "REJECTED").contains(status)) {
            throw new BadRequestException("Upload session is already " + status);
        }
        return session;
    }

    private String buildSignedUrl(String objectKey, String method, Integer partNumber) {
        String base = (endpoint != null && !endpoint.isBlank()) ? endpoint : "http://localhost:9000";
        String partQuery = partNumber != null ? "&partNumber=" + partNumber : "";
        return base + "/" + bucket + "/" + objectKey + "?X-Amz-Method=" + method + partQuery + "&X-Amz-Expires=" + presignedTtlSeconds;
    }
}
