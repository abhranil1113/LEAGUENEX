package com.leaguenex.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.storage.FileService;
import com.leaguenex.common.storage.FileService.FileUploadResponse;
import com.leaguenex.common.storage.FileStorageService;
import com.leaguenex.common.storage.FileUpload;
import com.leaguenex.common.storage.FileUploadRepository;
import com.leaguenex.common.storage.LocalFileStorageService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class FileServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private FileUploadRepository fileUploadRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private FileStorageService storageService;
    private FileService fileService;
    private Authentication auth;
    private UUID userId;

    @BeforeEach
    void setUp() {
        storageService = new LocalFileStorageService(tempDir.toString());
        fileService = new FileService(fileUploadRepository, storageService, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void uploadValidPdfSucceeds() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "passport.pdf", "application/pdf", "%PDF-1.4\ncontent".getBytes());
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(fileUploadRepository.save(any(FileUpload.class))).thenAnswer(inv -> {
            FileUpload f = inv.getArgument(0);
            f.setId(UUID.randomUUID());
            return f;
        });

        FileUploadResponse res = fileService.upload(auth, file, "ATHLETE_DOCUMENT", UUID.randomUUID(), null);

        assertThat(res.mimeType()).isEqualTo("application/pdf");
        assertThat(res.virusScanStatus()).isEqualTo("PENDING");
    }

    @Test
    void uploadRejectsFakePdfExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "malware.pdf", "application/pdf", "not-a-pdf-header".getBytes());
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);

        assertThatThrownBy(() -> fileService.upload(auth, file, "GENERAL", null, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void uploadRejectsDisallowedExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "script.sh", "text/x-sh", "#!/bin/sh".getBytes());
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);

        assertThatThrownBy(() -> fileService.upload(auth, file, "GENERAL", null, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getMetadataRejectsUnauthorizedUser() {
        UUID fileId = UUID.randomUUID();
        FileUpload entity = new FileUpload();
        entity.setId(fileId);
        entity.setOwnerType("GENERAL");
        entity.setUploadedBy(UUID.randomUUID());
        when(fileUploadRepository.findById(fileId)).thenReturn(Optional.of(entity));
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(scopedAccessService.isSuperAdmin(userId)).thenReturn(false);

        assertThatThrownBy(() -> fileService.getMetadata(auth, fileId))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void storageServiceBlocksPathTraversal() {
        assertThatThrownBy(() -> storageService.loadAsResource("../../etc/passwd"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
