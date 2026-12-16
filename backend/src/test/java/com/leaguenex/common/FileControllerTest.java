package com.leaguenex.common;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.storage.FileController;
import com.leaguenex.common.storage.FileService;
import com.leaguenex.common.storage.FileService.FileUploadResponse;
import com.leaguenex.common.storage.FileService.ScanStatusResponse;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(FileController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class FileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FileService fileService;

    @Test
    void uploadRequiresAuthentication() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", "%PDF-1.4".getBytes());
        mockMvc.perform(multipart("/api/v1/files").file(file).param("ownerType", "GENERAL"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser
    void uploadSucceeds() throws Exception {
        UUID fileId = UUID.randomUUID();
        FileUploadResponse res = new FileUploadResponse(
                fileId, "GENERAL", null, "general/key.pdf", "doc.pdf",
                "application/pdf", 8L, "abc", "PENDING", null, UUID.randomUUID(), Instant.now());
        when(fileService.upload(any(), any(), eq("GENERAL"), any(), any())).thenReturn(res);

        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", "%PDF-1.4".getBytes());
        mockMvc.perform(multipart("/api/v1/files").file(file).param("ownerType", "GENERAL"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fileId").value(fileId.toString()));
    }

    @Test
    @WithMockUser
    void getMetadataReturns403WhenUnauthorized() throws Exception {
        UUID fileId = UUID.randomUUID();
        when(fileService.getMetadata(any(), eq(fileId))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/files/{fileId}", fileId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void scanFileSucceeds() throws Exception {
        UUID fileId = UUID.randomUUID();
        when(fileService.scan(any(), eq(fileId)))
                .thenReturn(new ScanStatusResponse(fileId, "CLEAN", Instant.now()));

        mockMvc.perform(post("/api/v1/files/{fileId}/scan", fileId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.virusScanStatus").value("CLEAN"));
    }
}
