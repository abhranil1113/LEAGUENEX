package com.leaguenex.common.storage;

import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/files")
@Tag(name = "Presigned File Storage", description = "Presigned single/multipart uploads, completion, abort, and authorized download URLs")
public class PresignedUploadController {

    private final PresignedUploadService service;

    public PresignedUploadController(PresignedUploadService service) {
        this.service = service;
    }

    @PostMapping("/uploads/initiate")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> initiate(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.initiateUpload(
                String.valueOf(body.get("filename")),
                String.valueOf(body.get("mimeType")),
                Long.parseLong(String.valueOf(body.get("expectedSize"))),
                String.valueOf(body.get("ownerType")),
                UUID.fromString(String.valueOf(body.get("ownerId"))),
                body.get("checksumSha256") != null ? String.valueOf(body.get("checksumSha256")) : null
        )));
    }

    @GetMapping("/uploads/{uploadId}/parts/{partNumber}/url")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> partUrl(
            @PathVariable UUID uploadId,
            @PathVariable int partNumber) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPartUploadUrl(uploadId, partNumber)));
    }

    @PostMapping("/uploads/{uploadId}/complete")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> complete(
            @PathVariable UUID uploadId,
            @RequestBody(required = false) Map<String, Object> body) {
        Long actualSize = body != null && body.get("actualSize") != null ? Long.valueOf(String.valueOf(body.get("actualSize"))) : null;
        String etag = body != null && body.get("providerEtag") != null ? String.valueOf(body.get("providerEtag")) : null;
        return ResponseEntity.ok(ApiResponse.ok(service.completeUpload(uploadId, actualSize, etag)));
    }

    @PostMapping("/uploads/{uploadId}/abort")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> abort(@PathVariable UUID uploadId) {
        return ResponseEntity.ok(ApiResponse.ok(service.abortUpload(uploadId)));
    }

    @GetMapping("/{fileId}/download-url")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> downloadUrl(@PathVariable UUID fileId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getPresignedDownloadUrl(fileId)));
    }
}
