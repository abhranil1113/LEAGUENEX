package com.leaguenex.athlete.application;

import com.leaguenex.athlete.domain.Athlete;
import com.leaguenex.athlete.dto.AthleteDtos.AthleteResponse;
import com.leaguenex.athlete.dto.AthleteDtos.CreateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.CreateSportProfileRequest;
import com.leaguenex.athlete.dto.AthleteDtos.SelfUpdateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UpdateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UpdateSportProfileRequest;
import com.leaguenex.athlete.dto.AthleteDtos.UserLinkResponse;
import com.leaguenex.athlete.dto.AthleteDtos.VerifyDocumentRequest;
import com.leaguenex.athlete.infrastructure.AthleteRepository;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AthleteService {

    private static final Set<String> GENDERS = Set.of("MALE", "FEMALE", "NON_BINARY", "UNSPECIFIED");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "INACTIVE", "SUSPENDED", "RETIRED");
    private static final Set<String> DOMINANT_SIDES = Set.of("LEFT", "RIGHT", "BOTH", "NOT_APPLICABLE");
    private static final Set<String> VERIFY_DECISIONS = Set.of("VERIFIED", "REJECTED");

    private final AthleteRepository athleteRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final Path storageRoot;

    public AthleteService(
            AthleteRepository athleteRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            @Value("${leaguenex.storage.path:./uploads}") String storagePath
    ) {
        this.athleteRepository = athleteRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.storageRoot = Path.of(storagePath).toAbsolutePath().normalize();
    }

    @Transactional
    public AthleteResponse create(CreateAthleteRequest req) {
        String first = req.firstName().trim();
        String last = req.lastName().trim();
        String email = req.email() != null ? req.email().trim().toLowerCase() : null;
        if (email != null && athleteRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessRuleException("An athlete with this email already exists");
        }
        if (req.dateOfBirth() != null && athleteRepository.existsByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(first, last, req.dateOfBirth())) {
            throw new BusinessRuleException("An athlete with the same name and date of birth already exists");
        }
        String gender = normalizeGender(req.gender());

        Athlete athlete = new Athlete();
        athlete.setFirstName(first);
        athlete.setLastName(last);
        athlete.setDisplayName(req.displayName() != null ? req.displayName().trim() : first + " " + last);
        athlete.setDateOfBirth(req.dateOfBirth());
        athlete.setGender(gender);
        athlete.setNationality(req.nationality());
        athlete.setEmail(email);
        athlete.setPhoneNumber(req.phoneNumber());
        athlete.setProfileImageUrl(req.profileImageUrl());
        athlete.setStatus("ACTIVE");
        return toResponse(athleteRepository.save(athlete));
    }

    @Transactional(readOnly = true)
    public PageResponse<AthleteResponse> list(
            Authentication auth,
            String status,
            UUID sportId,
            UUID teamId,
            UUID clubId,
            String nationality,
            String q,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        String nat = nationality != null ? nationality.toUpperCase() : null;
        String queryText = (q != null && !q.isBlank()) ? q.trim() : null;

        String whereClause = """
                WHERE (?::text IS NULL OR a.status = ?)
                  AND (?::text IS NULL OR a.nationality = ?)
                  AND (?::text IS NULL OR lower(a.first_name || ' ' || a.last_name) LIKE '%' || lower(?) || '%')
                  AND (?::uuid IS NULL OR EXISTS (
                        SELECT 1 FROM athlete_sport_profiles asp WHERE asp.athlete_id = a.id AND asp.sport_id = ?
                  ))
                  AND (?::uuid IS NULL OR EXISTS (
                        SELECT 1 FROM athlete_registrations ar WHERE ar.athlete_id = a.id AND ar.team_id = ? AND ar.status IN ('PENDING', 'APPROVED')
                  ))
                  AND (?::uuid IS NULL OR EXISTS (
                        SELECT 1 FROM athlete_registrations ar JOIN teams t ON t.id = ar.team_id
                        WHERE ar.athlete_id = a.id AND t.club_id = ? AND ar.status IN ('PENDING', 'APPROVED')
                  ))
                  AND (?::boolean = TRUE OR NOT EXISTS (
                        SELECT 1 FROM athlete_registrations ar WHERE ar.athlete_id = a.id AND ar.status IN ('PENDING', 'APPROVED')
                  ) OR EXISTS (
                        SELECT 1 FROM athlete_registrations ar
                        JOIN teams t ON t.id = ar.team_id
                        JOIN clubs c ON c.id = t.club_id
                        WHERE ar.athlete_id = a.id AND ar.status IN ('PENDING', 'APPROVED')
                          AND (
                            EXISTS (SELECT 1 FROM team_memberships tm WHERE tm.team_id = t.id AND tm.user_id = ? AND tm.status = 'ACTIVE')
                            OR EXISTS (SELECT 1 FROM club_memberships cm WHERE cm.club_id = c.id AND cm.user_id = ? AND cm.status = 'ACTIVE')
                            OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = c.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                          )
                  ))
                """;

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM athletes a " + whereClause,
                Long.class,
                status, status, nat, nat, queryText, queryText,
                sportId, sportId, teamId, teamId, clubId, clubId,
                isSuperAdmin, userId, userId, userId
        );
        long totalElements = total != null ? total : 0L;

        List<AthleteResponse> content = jdbcTemplate.query(
                "SELECT a.* FROM athletes a " + whereClause + " ORDER BY lower(a.last_name), lower(a.first_name) LIMIT ? OFFSET ?",
                (rs, rowNum) -> new AthleteResponse(
                        UUID.fromString(rs.getString("id")),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("display_name"),
                        rs.getDate("date_of_birth") != null ? rs.getDate("date_of_birth").toLocalDate() : null,
                        rs.getString("gender"),
                        rs.getString("nationality"),
                        rs.getString("email"),
                        rs.getString("phone_number"),
                        rs.getString("profile_image_url"),
                        rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()
                ),
                status, status, nat, nat, queryText, queryText,
                sportId, sportId, teamId, teamId, clubId, clubId,
                isSuperAdmin, userId, userId, userId,
                pageable.getPageSize(), pageable.getOffset()
        );

        Page<AthleteResponse> page = new PageImpl<>(content, pageable, totalElements);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AthleteResponse get(Authentication auth, UUID athleteId) {
        return toResponse(requireAthleteWithAccess(auth, athleteId));
    }

    @Transactional
    public AthleteResponse update(Authentication auth, UUID athleteId, UpdateAthleteRequest req) {
        Athlete athlete = requireAthleteWithAccess(auth, athleteId);
        String email = req.email() != null ? req.email().trim().toLowerCase() : null;
        if (email != null && athleteRepository.existsByEmailIgnoreCaseAndIdNot(email, athleteId)) {
            throw new BusinessRuleException("An athlete with this email already exists");
        }
        athlete.setFirstName(req.firstName().trim());
        athlete.setLastName(req.lastName().trim());
        athlete.setDisplayName(req.displayName() != null ? req.displayName().trim() : athlete.getDisplayName());
        athlete.setDateOfBirth(req.dateOfBirth());
        if (req.gender() != null) {
            athlete.setGender(normalizeGender(req.gender()));
        }
        athlete.setNationality(req.nationality());
        athlete.setEmail(email);
        athlete.setPhoneNumber(req.phoneNumber());
        athlete.setProfileImageUrl(req.profileImageUrl());
        return toResponse(athleteRepository.save(athlete));
    }

    @Transactional
    public AthleteResponse updateStatus(Authentication auth, UUID athleteId, String newStatus) {
        if (!STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid athlete status: " + newStatus);
        }
        Athlete athlete = requireAthleteWithAccess(auth, athleteId);
        athlete.setStatus(newStatus);
        return toResponse(athleteRepository.save(athlete));
    }

    @Transactional
    public void retire(Authentication auth, UUID athleteId) {
        Athlete athlete = requireAthleteWithAccess(auth, athleteId);
        athlete.setStatus("RETIRED");
        athleteRepository.save(athlete);
    }

    // ── Sport Profiles ───────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSportProfiles(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                """
                SELECT asp.*, s.code AS sport_code, s.name AS sport_name
                FROM athlete_sport_profiles asp
                JOIN sports s ON s.id = asp.sport_id
                WHERE asp.athlete_id = ?
                ORDER BY s.name
                """,
                athleteId
        );
    }

    @Transactional
    public Map<String, Object> createSportProfile(Authentication auth, UUID athleteId, CreateSportProfileRequest req) {
        requireAthleteWithAccess(auth, athleteId);
        requireActiveSportExists(req.sportId());
        String dominantSide = normalizeDominantSide(req.dominantSide());

        Integer dup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM athlete_sport_profiles WHERE athlete_id = ? AND sport_id = ?",
                Integer.class, athleteId, req.sportId());
        if (dup != null && dup > 0) {
            throw new BusinessRuleException("Sport profile already exists for this athlete and sport");
        }
        if (req.externalRegistrationNumber() != null && !req.externalRegistrationNumber().isBlank()) {
            Integer extDup = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM athlete_sport_profiles WHERE sport_id = ? AND external_registration_number = ?",
                    Integer.class, req.sportId(), req.externalRegistrationNumber().trim());
            if (extDup != null && extDup > 0) {
                throw new BusinessRuleException("External registration number already in use for this sport");
            }
        }

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO athlete_sport_profiles (
                    athlete_id, sport_id, external_registration_number, primary_position,
                    secondary_position, dominant_side, height_cm, weight_kg, sport_metadata
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, COALESCE(?::jsonb, '{}'::jsonb))
                RETURNING *
                """,
                athleteId, req.sportId(), req.externalRegistrationNumber(), req.primaryPosition(),
                req.secondaryPosition(), dominantSide, req.heightCm(), req.weightKg(), req.sportMetadata()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSportProfile(Authentication auth, UUID athleteId, String sportCode) {
        requireAthleteWithAccess(auth, athleteId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT asp.*, s.code AS sport_code, s.name AS sport_name
                FROM athlete_sport_profiles asp
                JOIN sports s ON s.id = asp.sport_id
                WHERE asp.athlete_id = ? AND s.code = ?
                """,
                athleteId, sportCode.toUpperCase()
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Sport profile not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> updateSportProfile(Authentication auth, UUID athleteId, String sportCode, UpdateSportProfileRequest req) {
        requireAthleteWithAccess(auth, athleteId);
        UUID sportId = findSportIdByCode(sportCode);
        String dominantSide = normalizeDominantSide(req.dominantSide());
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE athlete_sport_profiles
                SET external_registration_number = COALESCE(?, external_registration_number),
                    primary_position = COALESCE(?, primary_position),
                    secondary_position = COALESCE(?, secondary_position),
                    dominant_side = COALESCE(?, dominant_side),
                    height_cm = COALESCE(?, height_cm),
                    weight_kg = COALESCE(?, weight_kg),
                    sport_metadata = COALESCE(?::jsonb, sport_metadata),
                    updated_at = now()
                WHERE athlete_id = ? AND sport_id = ?
                RETURNING *
                """,
                req.externalRegistrationNumber(), req.primaryPosition(), req.secondaryPosition(),
                dominantSide, req.heightCm(), req.weightKg(), req.sportMetadata(),
                athleteId, sportId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Sport profile not found");
        return rows.getFirst();
    }

    @Transactional
    public void deleteSportProfile(Authentication auth, UUID athleteId, String sportCode) {
        requireAthleteWithAccess(auth, athleteId);
        UUID sportId = findSportIdByCode(sportCode);
        int deleted = jdbcTemplate.update(
                "DELETE FROM athlete_sport_profiles WHERE athlete_id = ? AND sport_id = ?",
                athleteId, sportId
        );
        if (deleted == 0) throw new ResourceNotFoundException("Sport profile not found");
    }

    // ── Documents ────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDocuments(
            Authentication auth,
            UUID athleteId,
            String verificationStatus,
            String documentType
    ) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                """
                SELECT * FROM athlete_documents
                WHERE athlete_id = ?
                  AND (?::text IS NULL OR verification_status = ?)
                  AND (?::text IS NULL OR document_type = ?)
                ORDER BY uploaded_at DESC
                """,
                athleteId, verificationStatus, verificationStatus, documentType, documentType
        );
    }

    @Transactional
    public Map<String, Object> uploadDocument(
            Authentication auth,
            UUID athleteId,
            MultipartFile file,
            String documentType,
            LocalDate issuedAt,
            LocalDate expiresAt
    ) {
        requireAthleteWithAccess(auth, athleteId);
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Uploaded file must not be empty");
        }
        if (documentType == null || documentType.isBlank()) {
            throw new BusinessRuleException("documentType is required");
        }
        if (issuedAt != null && expiresAt != null && expiresAt.isBefore(issuedAt)) {
            throw new BusinessRuleException("expiresAt must not be before issuedAt");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessRuleException("Failed to read uploaded file");
        }

        String originalFilename = file.getOriginalFilename() != null ? Path.of(file.getOriginalFilename()).getFileName().toString() : "document";
        String storageKey = "athletes/" + athleteId + "/" + UUID.randomUUID() + "_" + originalFilename.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path destination = storageRoot.resolve(storageKey).normalize();
        if (!destination.startsWith(storageRoot)) {
            throw new BusinessRuleException("Invalid storage path");
        }
        try {
            Files.createDirectories(destination.getParent());
            Files.write(destination, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist uploaded document", e);
        }

        UUID userId = scopedAccessService.currentUserId(auth);
        String checksum = sha256Hex(bytes);

        jdbcTemplate.update(
                """
                INSERT INTO file_uploads (owner_type, owner_id, storage_key, original_filename, mime_type, size_bytes, checksum_sha256, uploaded_by)
                VALUES ('ATHLETE_DOCUMENT', ?, ?, ?, ?, ?, ?, ?)
                """,
                athleteId, storageKey, originalFilename, file.getContentType(), (long) bytes.length, checksum, userId
        );

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO athlete_documents (athlete_id, document_type, storage_key, original_filename, mime_type, issued_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING *
                """,
                athleteId, documentType.trim().toUpperCase(), storageKey, originalFilename, file.getContentType(), issuedAt, expiresAt
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDocument(Authentication auth, UUID athleteId, UUID documentId) {
        requireAthleteWithAccess(auth, athleteId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM athlete_documents WHERE id = ? AND athlete_id = ?",
                documentId, athleteId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Athlete document not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> verifyDocument(Authentication auth, UUID athleteId, UUID documentId, VerifyDocumentRequest req) {
        requireAthleteWithAccess(auth, athleteId);
        String decision = req.decision().trim().toUpperCase();
        if (!VERIFY_DECISIONS.contains(decision)) {
            throw new BusinessRuleException("Verification decision must be VERIFIED or REJECTED");
        }
        if ("REJECTED".equals(decision) && (req.rejectionReason() == null || req.rejectionReason().isBlank())) {
            throw new BusinessRuleException("rejectionReason is required when rejecting a document");
        }
        UUID verifierId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE athlete_documents
                SET verification_status = ?,
                    verified_by = ?,
                    verified_at = now(),
                    rejection_reason = ?
                WHERE id = ? AND athlete_id = ?
                RETURNING *
                """,
                decision, verifierId, "REJECTED".equals(decision) ? req.rejectionReason().trim() : null, documentId, athleteId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Athlete document not found");
        return rows.getFirst();
    }

    @Transactional
    public void deleteDocument(Authentication auth, UUID athleteId, UUID documentId) {
        requireAthleteWithAccess(auth, athleteId);
        UUID userId = scopedAccessService.currentUserId(auth);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "DELETE FROM athlete_documents WHERE id = ? AND athlete_id = ? RETURNING *",
                documentId, athleteId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Athlete document not found");
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, 'ATHLETE_DOCUMENT_DELETED', 'ATHLETE_DOCUMENT', ?)",
                userId, documentId
        );
    }

    // ── User Link & Derived Views ────────────────────────────────
    @Transactional(readOnly = true)
    public UserLinkResponse getUserLink(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        List<UserLinkResponse> rows = jdbcTemplate.query(
                "SELECT athlete_id, user_id, linked_at, linked_by FROM athlete_user_links WHERE athlete_id = ?",
                (rs, rowNum) -> new UserLinkResponse(
                        UUID.fromString(rs.getString("athlete_id")),
                        UUID.fromString(rs.getString("user_id")),
                        rs.getTimestamp("linked_at").toInstant(),
                        rs.getString("linked_by") != null ? UUID.fromString(rs.getString("linked_by")) : null
                ),
                athleteId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("No user linked to this athlete");
        return rows.getFirst();
    }

    @Transactional
    public UserLinkResponse linkUser(Authentication auth, UUID athleteId, UUID targetUserId) {
        requireAthleteExists(athleteId);
        Integer userExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, targetUserId);
        if (userExists == null || userExists == 0) {
            throw new ResourceNotFoundException("User not found");
        }
        Integer existingLink = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM athlete_user_links WHERE athlete_id = ? OR user_id = ?",
                Integer.class, athleteId, targetUserId);
        if (existingLink != null && existingLink > 0) {
            throw new BusinessRuleException("Athlete or user is already linked");
        }
        UUID linkedBy = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "INSERT INTO athlete_user_links (athlete_id, user_id, linked_by) VALUES (?, ?, ?)",
                athleteId, targetUserId, linkedBy
        );
        return getUserLink(auth, athleteId);
    }

    @Transactional
    public void unlinkUser(UUID athleteId) {
        int deleted = jdbcTemplate.update("DELETE FROM athlete_user_links WHERE athlete_id = ?", athleteId);
        if (deleted == 0) throw new ResourceNotFoundException("No user linked to this athlete");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRegistrations(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_registrations WHERE athlete_id = ? ORDER BY submitted_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getContracts(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM player_contracts WHERE athlete_id = ? ORDER BY start_date DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTransfers(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM player_transfers WHERE athlete_id = ? ORDER BY requested_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getStatistics(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_competition_statistics WHERE athlete_id = ? ORDER BY updated_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMatchStatistics(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_match_statistics WHERE athlete_id = ? ORDER BY recorded_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRankings(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_rankings WHERE athlete_id = ? ORDER BY calculated_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getDisciplinaryCases(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM disciplinary_cases WHERE athlete_id = ? ORDER BY created_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getSuspensions(Authentication auth, UUID athleteId) {
        requireAthleteWithAccess(auth, athleteId);
        return jdbcTemplate.queryForList(
                """
                SELECT ss.*, da.action_type, da.suspension_matches, da.effective_from, da.effective_to
                FROM suspension_serving ss
                JOIN disciplinary_actions da ON da.id = ss.action_id
                WHERE ss.athlete_id = ?
                ORDER BY ss.created_at DESC
                """,
                athleteId
        );
    }

    // ── Self-Service (/me/athlete) ───────────────────────────────
    @Transactional(readOnly = true)
    public AthleteResponse getSelf(Authentication auth) {
        UUID athleteId = resolveSelfAthleteId(auth);
        return toResponse(athleteRepository.findById(athleteId)
                .orElseThrow(() -> new ResourceNotFoundException("Athlete not found")));
    }

    @Transactional
    public AthleteResponse updateSelf(Authentication auth, SelfUpdateAthleteRequest req) {
        UUID athleteId = resolveSelfAthleteId(auth);
        Athlete athlete = athleteRepository.findById(athleteId)
                .orElseThrow(() -> new ResourceNotFoundException("Athlete not found"));
        if (req.displayName() != null) athlete.setDisplayName(req.displayName().trim());
        if (req.phoneNumber() != null) athlete.setPhoneNumber(req.phoneNumber().trim());
        if (req.profileImageUrl() != null) athlete.setProfileImageUrl(req.profileImageUrl().trim());
        return toResponse(athleteRepository.save(athlete));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getSelfStatistics(Authentication auth) {
        UUID athleteId = resolveSelfAthleteId(auth);
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_competition_statistics WHERE athlete_id = ? ORDER BY updated_at DESC", athleteId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getSelfContracts(Authentication auth) {
        UUID athleteId = resolveSelfAthleteId(auth);
        return jdbcTemplate.queryForList(
                "SELECT * FROM player_contracts WHERE athlete_id = ? ORDER BY start_date DESC", athleteId);
    }

    private UUID resolveSelfAthleteId(Authentication auth) {
        UUID userId = scopedAccessService.currentUserId(auth);
        List<UUID> ids = jdbcTemplate.queryForList(
                "SELECT athlete_id FROM athlete_user_links WHERE user_id = ?", UUID.class, userId);
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("No athlete profile is linked to the current user");
        }
        return ids.getFirst();
    }

    private Athlete requireAthleteWithAccess(Authentication auth, UUID athleteId) {
        Athlete athlete = requireAthleteExists(athleteId);
        scopedAccessService.requireAthleteAccess(auth, athleteId);
        return athlete;
    }

    private Athlete requireAthleteExists(UUID athleteId) {
        return athleteRepository.findById(athleteId)
                .orElseThrow(() -> new ResourceNotFoundException("Athlete not found"));
    }

    private void requireActiveSportExists(UUID sportId) {
        List<Boolean> flags = jdbcTemplate.queryForList("SELECT is_active FROM sports WHERE id = ?", Boolean.class, sportId);
        if (flags.isEmpty()) throw new ResourceNotFoundException("Sport not found");
        if (!Boolean.TRUE.equals(flags.getFirst())) throw new BusinessRuleException("Sport is not active");
    }

    private UUID findSportIdByCode(String sportCode) {
        List<UUID> ids = jdbcTemplate.queryForList("SELECT id FROM sports WHERE code = ?", UUID.class, sportCode.toUpperCase());
        if (ids.isEmpty()) throw new ResourceNotFoundException("Sport not found: " + sportCode);
        return ids.getFirst();
    }

    private String normalizeGender(String gender) {
        if (gender == null || gender.isBlank()) return null;
        String g = gender.trim().toUpperCase();
        if (!GENDERS.contains(g)) throw new BusinessRuleException("Invalid gender: " + gender);
        return g;
    }

    private String normalizeDominantSide(String side) {
        if (side == null || side.isBlank()) return null;
        String s = side.trim().toUpperCase();
        if (!DOMINANT_SIDES.contains(s)) throw new BusinessRuleException("Invalid dominantSide: " + side);
        return s;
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

    private AthleteResponse toResponse(Athlete a) {
        return new AthleteResponse(
                a.getId(), a.getFirstName(), a.getLastName(), a.getDisplayName(),
                a.getDateOfBirth(), a.getGender(), a.getNationality(),
                a.getEmail(), a.getPhoneNumber(), a.getProfileImageUrl(),
                a.getStatus(), a.getCreatedAt(), a.getUpdatedAt()
        );
    }
}
