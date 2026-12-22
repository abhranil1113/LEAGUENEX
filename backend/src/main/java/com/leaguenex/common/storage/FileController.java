package com.leaguenex.common.storage;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.storage.FileService.DownloadableFile;
import com.leaguenex.common.storage.FileService.FileUploadResponse;
import com.leaguenex.common.storage.FileService.ScanStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
@Tag(name = "Files", description = "Secure file upload, metadata retrieval, download, deletion, and scan status")
public class FileController {

    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload file", description = "Validates file extension/content, stores file via FileStorageService, and persists file_uploads metadata")
    public ApiResponse<FileUploadResponse> upload(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestParam("file") MultipartFile file,
            @RequestParam("ownerType") String ownerType,
            @RequestParam(value = "ownerId", required = false) UUID ownerId
    ) {
        return ApiResponse.ok("File uploaded", fileService.upload(auth, file, ownerType, ownerId, idempotencyKey));
    }

    @GetMapping("/{fileId}")
    @Operation(summary = "Get file metadata", description = "Retrieves file metadata if the current user owns or has access to the file")
    public ApiResponse<FileUploadResponse> getMetadata(Authentication auth, @PathVariable UUID fileId) {
        return ApiResponse.ok(fileService.getMetadata(auth, fileId));
    }

    @GetMapping("/{fileId}/download")
    @Operation(summary = "Download file", description = "Streams file content with safe headers if authorized and not INFECTED")
    public ResponseEntity<Resource> download(Authentication auth, @PathVariable UUID fileId) {
        DownloadableFile downloaded = fileService.download(auth, fileId);
        String filename = downloaded.metadata().getOriginalFilename() != null
                ? downloaded.metadata().getOriginalFilename()
                : "download";
        String mimeType = downloaded.metadata().getMimeType() != null
                ? downloaded.metadata().getMimeType()
                : MediaType.APPLICATION_OCTET_STREAM_VALUE;

        org.springframework.http.ContentDisposition disposition = org.springframework.http.ContentDisposition
                .attachment()
                .filename(filename, java.nio.charset.StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mimeType))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(downloaded.resource());
    }

    @DeleteMapping("/{fileId}")
    @Operation(summary = "Delete file", description = "Deletes file metadata and underlying stored object")
    public ApiResponse<Void> delete(Authentication auth, @PathVariable UUID fileId) {
        fileService.delete(auth, fileId);
        return ApiResponse.okMessage("File deleted");
    }

    @PostMapping("/{fileId}/scan")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Scan file", description = "Performs content signature scan and updates virus_scan_status")
    public ApiResponse<ScanStatusResponse> scan(Authentication auth, @PathVariable UUID fileId) {
        return ApiResponse.ok(fileService.scan(auth, fileId));
    }

    @GetMapping("/{fileId}/scan-status")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    @Operation(summary = "Get file scan status", description = "Returns virus_scan_status and virus_scanned_at")
    public ApiResponse<ScanStatusResponse> getScanStatus(Authentication auth, @PathVariable UUID fileId) {
        return ApiResponse.ok(fileService.getScanStatus(auth, fileId));
    }
}
