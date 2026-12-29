package com.leaguenex.club.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClubOperationsExtensionService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;

    public ClubOperationsExtensionService(JdbcTemplate jdbcTemplate, ScopedAccessService scopedAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
    }

    @Transactional
    public Map<String, Object> createStaffProfile(UUID clubId, Map<String, Object> body) {
        scopedAccessService.requireClubAccess(clubId);
        String fullName = String.valueOf(body.getOrDefault("fullName", "")).trim();
        String designation = String.valueOf(body.getOrDefault("designation", "")).trim();
        if (fullName.isEmpty() || designation.isEmpty()) {
            throw new BadRequestException("fullName and designation are required");
        }
        UUID id = UUID.randomUUID();
        String dept = String.valueOf(body.getOrDefault("department", "ADMINISTRATION")).toUpperCase();
        jdbcTemplate.update(
                "INSERT INTO club_staff_directory (id, club_id, full_name, department, designation, contact_phone, contact_email) VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, clubId, fullName, dept, designation, body.get("contactPhone"), body.get("contactEmail"));
        return Map.of("id", id, "clubId", clubId, "fullName", fullName, "department", dept);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStaffProfiles(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM club_staff_directory WHERE club_id = ? ORDER BY created_at DESC", clubId);
    }

    @Transactional
    public Map<String, Object> submitComplianceDocument(UUID clubId, Map<String, Object> body) {
        scopedAccessService.requireClubAccess(clubId);
        String title = String.valueOf(body.getOrDefault("documentTitle", "")).trim();
        String category = String.valueOf(body.getOrDefault("category", "REGISTRATION")).toUpperCase();
        if (title.isEmpty()) throw new BadRequestException("documentTitle is required");
        UUID id = UUID.randomUUID();
        UUID fileId = body.get("fileUploadId") != null ? UUID.fromString(String.valueOf(body.get("fileUploadId"))) : null;
        jdbcTemplate.update(
                "INSERT INTO club_compliance_documents (id, club_id, category, document_title, file_upload_id) VALUES (?, ?, ?, ?, ?)",
                id, clubId, category, title, fileId);
        return Map.of("id", id, "clubId", clubId, "verificationStatus", "PENDING");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listComplianceDocuments(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM club_compliance_documents WHERE club_id = ? ORDER BY created_at DESC", clubId);
    }

    @Transactional
    public Map<String, Object> reviewComplianceDocument(UUID documentId, String status, String remarks) {
        scopedAccessService.requireLeagueOrSuperAdmin();
        String norm = status == null ? "" : status.trim().toUpperCase();
        if (!Set.of("UNDER_REVIEW", "VERIFIED", "REJECTED", "REQUIRES_RENEWAL").contains(norm)) {
            throw new BadRequestException("Invalid verification status: " + status);
        }
        jdbcTemplate.update(
                "UPDATE club_compliance_documents SET verification_status = ?, reviewer_remarks = ? WHERE id = ?",
                norm, remarks, documentId);
        return Map.of("id", documentId, "verificationStatus", norm);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getClubFinancialSummary(UUID clubId) {
        scopedAccessService.requireClubAccess(clubId);
        return jdbcTemplate.queryForMap(
                """
                SELECT COALESCE(SUM(amount) FILTER (WHERE entry_type = 'CREDIT'), 0) AS total_income,
                       COALESCE(SUM(amount) FILTER (WHERE entry_type = 'DEBIT'), 0) AS total_expenses,
                       COUNT(*) AS total_entries
                FROM financial_ledger_entries
                WHERE club_id = ?
                """, clubId);
    }
}
