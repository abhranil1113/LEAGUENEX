package com.leaguenex.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.common.storage.FileService;
import com.leaguenex.common.storage.FileService.ScanStatusResponse;
import com.leaguenex.common.storage.FileStorageService;
import com.leaguenex.common.storage.FileUpload;
import com.leaguenex.common.storage.FileUploadRepository;
import com.leaguenex.common.storage.MalwareScanner;
import com.leaguenex.common.storage.MalwareScanner.ScanOutcome;
import com.leaguenex.common.storage.MalwareScanner.ScanResult;
import com.leaguenex.identity.application.ScopedAccessService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@ExtendWith(MockitoExtension.class)
class FileAuthorizationTest {

    @Mock
    private FileUploadRepository fileUploadRepository;
    @Mock
    private FileStorageService storageService;
    @Mock
    private ScopedAccessService scopedAccessService;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private MalwareScanner malwareScanner;

    private FileService fileService;
    private UUID callerId;
    private UUID otherUploaderId;
    private Authentication orgAdminAuth;

    @BeforeEach
    void setUp() {
        fileService = new FileService(
                fileUploadRepository, storageService, scopedAccessService, jdbcTemplate, malwareScanner, new ObjectMapper());
        callerId = UUID.randomUUID();
        otherUploaderId = UUID.randomUUID();
        orgAdminAuth = new UsernamePasswordAuthenticationToken(
                callerId.toString(), null, List.of(new SimpleGrantedAuthority("IDENTITY_MANAGE")));
    }

    @Test
    void identityManageDoesNotBypassCrossOrganizationFileAccess() {
        UUID fileId = UUID.randomUUID();
        UUID otherClubId = UUID.randomUUID();
        UUID otherOrgId = UUID.randomUUID();
        FileUpload entity = fileEntity(fileId, "CLUB", otherClubId, otherUploaderId, "CLEAN");

        when(fileUploadRepository.findById(fileId)).thenReturn(Optional.of(entity));
        when(scopedAccessService.currentUserId(orgAdminAuth)).thenReturn(callerId);
        when(scopedAccessService.isSuperAdmin(callerId)).thenReturn(false);
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), eq(otherClubId))).thenReturn(List.of(otherOrgId));
        doThrow(new UnauthorizedOperationException("Access denied"))
                .when(scopedAccessService).requireClubAccess(orgAdminAuth, otherClubId, otherOrgId);

        assertThatThrownBy(() -> fileService.getMetadata(orgAdminAuth, fileId))
                .isInstanceOf(UnauthorizedOperationException.class);
        assertThatThrownBy(() -> fileService.scan(orgAdminAuth, fileId))
                .isInstanceOf(UnauthorizedOperationException.class);
        assertThatThrownBy(() -> fileService.getScanStatus(orgAdminAuth, fileId))
                .isInstanceOf(UnauthorizedOperationException.class);
        assertThatThrownBy(() -> fileService.download(orgAdminAuth, fileId))
                .isInstanceOf(UnauthorizedOperationException.class);
        assertThatThrownBy(() -> fileService.delete(orgAdminAuth, fileId))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void sameOrganizationAuthorizedForAllSupportedOwnerTypes() {
        UUID orgId = UUID.randomUUID();
        UUID clubId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();
        UUID leagueId = UUID.randomUUID();
        UUID compId = UUID.randomUUID();
        UUID athleteId = UUID.randomUUID();
        UUID contractId = UUID.randomUUID();

        when(scopedAccessService.currentUserId(orgAdminAuth)).thenReturn(callerId);
        when(scopedAccessService.isSuperAdmin(callerId)).thenReturn(false);

        // ATHLETE_DOCUMENT
        UUID f1 = UUID.randomUUID();
        when(fileUploadRepository.findById(f1)).thenReturn(Optional.of(fileEntity(f1, "ATHLETE_DOCUMENT", athleteId, otherUploaderId, "CLEAN")));
        assertThat(fileService.getScanStatus(orgAdminAuth, f1).virusScanStatus()).isEqualTo("CLEAN");
        verify(scopedAccessService).requireAthleteAccess(orgAdminAuth, athleteId);

        // TEAM
        UUID f2 = UUID.randomUUID();
        when(fileUploadRepository.findById(f2)).thenReturn(Optional.of(fileEntity(f2, "TEAM", teamId, otherUploaderId, "CLEAN")));
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("FROM teams"), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        assertThat(fileService.getMetadata(orgAdminAuth, f2).fileId()).isEqualTo(f2);
        verify(scopedAccessService).requireTeamAccess(orgAdminAuth, teamId, clubId, orgId);

        // LEAGUE
        UUID f3 = UUID.randomUUID();
        when(fileUploadRepository.findById(f3)).thenReturn(Optional.of(fileEntity(f3, "LEAGUE", leagueId, otherUploaderId, "CLEAN")));
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("FROM leagues"), eq(UUID.class), eq(leagueId)))
                .thenReturn(List.of(orgId));
        assertThat(fileService.getMetadata(orgAdminAuth, f3).fileId()).isEqualTo(f3);
        verify(scopedAccessService).requireLeagueAccess(orgAdminAuth, leagueId, orgId);

        // COMPETITION
        UUID f4 = UUID.randomUUID();
        when(fileUploadRepository.findById(f4)).thenReturn(Optional.of(fileEntity(f4, "COMPETITION", compId, otherUploaderId, "CLEAN")));
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("FROM competitions"), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));
        assertThat(fileService.getMetadata(orgAdminAuth, f4).fileId()).isEqualTo(f4);

        // CONTRACT
        UUID f5 = UUID.randomUUID();
        when(fileUploadRepository.findById(f5)).thenReturn(Optional.of(fileEntity(f5, "CONTRACT", contractId, otherUploaderId, "CLEAN")));
        when(jdbcTemplate.queryForList(org.mockito.ArgumentMatchers.contains("FROM player_contracts"), eq(UUID.class), eq(contractId)))
                .thenReturn(List.of(athleteId));
        assertThat(fileService.getMetadata(orgAdminAuth, f5).fileId()).isEqualTo(f5);
    }

    @Test
    void uploadRejectsUnauthorizedOwnerIdAndDownloadRejectsSkippedStatus() {
        UUID foreignClubId = UUID.randomUUID();
        UUID foreignOrgId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "doc.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        when(scopedAccessService.currentUserId(orgAdminAuth)).thenReturn(callerId);
        when(scopedAccessService.isSuperAdmin(callerId)).thenReturn(false);
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), eq(foreignClubId))).thenReturn(List.of(foreignOrgId));
        doThrow(new UnauthorizedOperationException("Access denied"))
                .when(scopedAccessService).requireClubAccess(orgAdminAuth, foreignClubId, foreignOrgId);

        assertThatThrownBy(() -> fileService.upload(orgAdminAuth, file, "CLUB", foreignClubId, null))
                .isInstanceOf(UnauthorizedOperationException.class);

        UUID skippedFileId = UUID.randomUUID();
        when(fileUploadRepository.findById(skippedFileId))
                .thenReturn(Optional.of(fileEntity(skippedFileId, "GENERAL", null, callerId, "SKIPPED")));
        assertThatThrownBy(() -> fileService.download(orgAdminAuth, skippedFileId))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void uploaderCanScanCleanFile() {
        UUID fileId = UUID.randomUUID();
        FileUpload entity = fileEntity(fileId, "GENERAL", null, callerId, "PENDING");
        when(fileUploadRepository.findById(fileId)).thenReturn(Optional.of(entity));
        when(scopedAccessService.currentUserId(orgAdminAuth)).thenReturn(callerId);
        when(scopedAccessService.isSuperAdmin(callerId)).thenReturn(false);
        when(storageService.loadAsResource(entity.getStorageKey())).thenReturn(new ByteArrayResource("ok".getBytes(StandardCharsets.UTF_8)));
        when(malwareScanner.scan(any(byte[].class), eq("doc.txt"))).thenReturn(new ScanResult(ScanOutcome.CLEAN, "OK"));
        when(fileUploadRepository.save(any(FileUpload.class))).thenAnswer(inv -> inv.getArgument(0));

        ScanStatusResponse res = fileService.scan(orgAdminAuth, fileId);
        assertThat(res.virusScanStatus()).isEqualTo("CLEAN");
    }

    private FileUpload fileEntity(UUID id, String ownerType, UUID ownerId, UUID uploadedBy, String scanStatus) {
        FileUpload f = new FileUpload();
        f.setId(id);
        f.setOwnerType(ownerType);
        f.setOwnerId(ownerId);
        f.setUploadedBy(uploadedBy);
        f.setOriginalFilename("doc.txt");
        f.setStorageKey("general/" + id + "_doc.txt");
        f.setVirusScanStatus(scanStatus);
        return f;
    }
}
