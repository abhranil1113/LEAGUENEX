package com.leaguenex.competition.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.competition.domain.Competition;
import com.leaguenex.competition.dto.CompetitionDtos.CompetitionResponse;
import com.leaguenex.competition.dto.CompetitionDtos.CreateCompetitionRequest;
import com.leaguenex.competition.dto.CompetitionDtos.EnrollTeamRequest;
import com.leaguenex.competition.dto.CompetitionDtos.GroupRequest;
import com.leaguenex.competition.dto.CompetitionDtos.StageRequest;
import com.leaguenex.competition.dto.CompetitionDtos.UpdateCompetitionRequest;
import com.leaguenex.competition.infrastructure.CompetitionRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import jakarta.persistence.criteria.Predicate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompetitionService {

    private static final Set<String> COMPETITION_TYPES = Set.of("LEAGUE", "CUP", "TOURNAMENT", "FRIENDLY", "CHAMPIONSHIP");
    private static final Set<String> FORMATS = Set.of("ROUND_ROBIN", "KNOCKOUT", "GROUP_AND_KNOCKOUT", "BEST_OF_SERIES", "CUSTOM");
    private static final Set<String> STAGE_TYPES = Set.of(
            "LEAGUE", "GROUP", "ROUND_OF_32", "ROUND_OF_16", "QUARTER_FINAL", "SEMI_FINAL", "FINAL", "PLACEMENT", "CUSTOM"
    );
    private static final Map<String, Set<String>> COMP_TRANSITIONS = Map.of(
            "DRAFT", Set.of("REGISTRATION_OPEN", "SCHEDULED", "CANCELLED"),
            "REGISTRATION_OPEN", Set.of("SCHEDULED", "IN_PROGRESS", "CANCELLED"),
            "SCHEDULED", Set.of("IN_PROGRESS", "CANCELLED"),
            "IN_PROGRESS", Set.of("COMPLETED", "CANCELLED"),
            "COMPLETED", Set.of(),
            "CANCELLED", Set.of()
    );
    private static final Map<String, Set<String>> STAGE_TRANSITIONS = Map.of(
            "PENDING", Set.of("IN_PROGRESS", "CANCELLED"),
            "IN_PROGRESS", Set.of("COMPLETED", "CANCELLED"),
            "COMPLETED", Set.of(),
            "CANCELLED", Set.of()
    );

    private final CompetitionRepository competitionRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public CompetitionService(
            CompetitionRepository competitionRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.competitionRepository = competitionRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    // ── 11.1 Core Competition ────────────────────────────────────
    @Transactional(readOnly = true)
    public PageResponse<CompetitionResponse> list(
            Authentication auth,
            UUID leagueId,
            UUID seasonId,
            UUID sportId,
            String status,
            String format,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleLeagueIds = isSuperAdmin ? List.of() : loadAccessibleLeagueIds(userId);

        if (!isSuperAdmin && accessibleLeagueIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<Competition> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) predicates.add(root.get("leagueId").in(accessibleLeagueIds));
            if (leagueId != null) predicates.add(cb.equal(root.get("leagueId"), leagueId));
            if (seasonId != null) predicates.add(cb.equal(root.get("seasonId"), seasonId));
            if (sportId != null) predicates.add(cb.equal(root.get("sportId"), sportId));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            if (format != null && !format.isBlank()) predicates.add(cb.equal(root.get("format"), format.toUpperCase()));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<CompetitionResponse> page = competitionRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public CompetitionResponse create(Authentication auth, CreateCompetitionRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/competitions:" + req.leagueId() + ":" + req.seasonId() + ":" + req.name());

        Map<String, Object> league = loadLeague(req.leagueId());
        UUID orgId = (UUID) league.get("organization_id");
        UUID sportId = (UUID) league.get("sport_id");
        scopedAccessService.requireLeagueAccess(auth, req.leagueId(), orgId);

        requireSeasonInLeague(req.seasonId(), req.leagueId());
        String compType = normalizeCompType(req.competitionType());
        String format = normalizeFormat(req.format());
        validateDates(req.startDate(), req.endDate());
        validateRulesetAndFormat(sportId, req.rulesetId(), req.formatId());
        String configJson = validateJsonObject(req.configuration());

        String name = req.name().trim();
        if (competitionRepository.existsByLeagueIdAndSeasonIdAndName(req.leagueId(), req.seasonId(), name)) {
            throw new BusinessRuleException("Competition name already exists in this league and season: " + name);
        }

        Competition comp = new Competition();
        comp.setLeagueId(req.leagueId());
        comp.setSeasonId(req.seasonId());
        comp.setSportId(sportId);
        comp.setName(name);
        comp.setCompetitionType(compType);
        comp.setFormat(format);
        comp.setRulesetId(req.rulesetId());
        comp.setFormatId(req.formatId());
        comp.setStatus("DRAFT");
        comp.setStartDate(req.startDate());
        comp.setEndDate(req.endDate());
        comp.setConfiguration(configJson);
        comp.setCreatedBy(userId);
        comp = competitionRepository.save(comp);

        writeAuditLog(userId, "COMPETITION_CREATED", comp.getId());
        return toResponse(comp);
    }

    @Transactional(readOnly = true)
    public CompetitionResponse get(Authentication auth, UUID competitionId) {
        return toResponse(requireCompetitionWithAccess(auth, competitionId));
    }

    @Transactional
    public CompetitionResponse update(Authentication auth, UUID competitionId, UpdateCompetitionRequest req) {
        Competition comp = requireCompetitionWithAccessForUpdate(auth, competitionId);
        String compType = normalizeCompType(req.competitionType());
        String format = normalizeFormat(req.format());
        validateDates(req.startDate(), req.endDate());
        validateRulesetAndFormat(comp.getSportId(), req.rulesetId(), req.formatId());
        String configJson = validateJsonObject(req.configuration());

        String name = req.name().trim();
        if (competitionRepository.existsByLeagueIdAndSeasonIdAndNameAndIdNot(comp.getLeagueId(), comp.getSeasonId(), name, competitionId)) {
            throw new BusinessRuleException("Competition name already exists in this league and season: " + name);
        }

        comp.setName(name);
        comp.setCompetitionType(compType);
        comp.setFormat(format);
        comp.setRulesetId(req.rulesetId());
        comp.setFormatId(req.formatId());
        comp.setStartDate(req.startDate());
        comp.setEndDate(req.endDate());
        comp.setConfiguration(configJson);
        return toResponse(competitionRepository.save(comp));
    }

    @Transactional
    public CompetitionResponse updateStatus(Authentication auth, UUID competitionId, String newStatus) {
        Competition comp = requireCompetitionWithAccessForUpdate(auth, competitionId);
        Set<String> allowed = COMP_TRANSITIONS.getOrDefault(comp.getStatus(), Set.of());
        if (!allowed.contains(newStatus)) {
            throw new BusinessRuleException("Invalid competition status transition from " + comp.getStatus() + " to " + newStatus);
        }
        comp.setStatus(newStatus);
        comp = competitionRepository.save(comp);
        writeAuditLog(scopedAccessService.currentUserId(auth), "COMPETITION_STATUS_" + newStatus, comp.getId());
        return toResponse(comp);
    }

    @Transactional
    public void delete(Authentication auth, UUID competitionId) {
        Competition comp = requireCompetitionWithAccessForUpdate(auth, competitionId);
        if (!"DRAFT".equals(comp.getStatus())) {
            throw new BusinessRuleException("Only DRAFT competitions can be deleted");
        }
        competitionRepository.delete(comp);
    }

    // ── 11.2 Stages ──────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStages(Authentication auth, UUID competitionId) {
        requireCompetitionWithAccess(auth, competitionId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM competition_stages WHERE competition_id = ? ORDER BY sequence_number ASC",
                competitionId
        );
    }

    @Transactional
    public Map<String, Object> createStage(Authentication auth, UUID competitionId, StageRequest req) {
        requireCompetitionWithAccess(auth, competitionId);
        String stageType = normalizeStageType(req.stageType());
        String configJson = validateJsonObject(req.configuration());
        Integer seqDup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_stages WHERE competition_id = ? AND sequence_number = ?",
                Integer.class, competitionId, req.sequenceNumber());
        if (seqDup != null && seqDup > 0) {
            throw new BusinessRuleException("Stage sequenceNumber already exists in competition: " + req.sequenceNumber());
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO competition_stages (competition_id, name, stage_type, sequence_number, configuration)
                VALUES (?, ?, ?, ?, ?::jsonb)
                RETURNING *
                """,
                competitionId, req.name().trim(), stageType, req.sequenceNumber(), configJson
        );
    }

    @Transactional
    public Map<String, Object> updateStage(Authentication auth, UUID competitionId, UUID stageId, StageRequest req) {
        requireCompetitionWithAccess(auth, competitionId);
        String stageType = normalizeStageType(req.stageType());
        String configJson = validateJsonObject(req.configuration());
        Integer seqDup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_stages WHERE competition_id = ? AND sequence_number = ? AND id <> ?",
                Integer.class, competitionId, req.sequenceNumber(), stageId);
        if (seqDup != null && seqDup > 0) {
            throw new BusinessRuleException("Stage sequenceNumber already exists in competition: " + req.sequenceNumber());
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE competition_stages
                SET name = ?, stage_type = ?, sequence_number = ?, configuration = ?::jsonb
                WHERE id = ? AND competition_id = ?
                RETURNING *
                """,
                req.name().trim(), stageType, req.sequenceNumber(), configJson, stageId, competitionId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition stage not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> updateStageStatus(Authentication auth, UUID competitionId, UUID stageId, String newStatus) {
        requireCompetitionWithAccess(auth, competitionId);
        List<String> current = jdbcTemplate.queryForList(
                "SELECT status FROM competition_stages WHERE id = ? AND competition_id = ?",
                String.class, stageId, competitionId);
        if (current.isEmpty()) throw new ResourceNotFoundException("Competition stage not found");
        Set<String> allowed = STAGE_TRANSITIONS.getOrDefault(current.getFirst(), Set.of());
        if (!allowed.contains(newStatus)) {
            throw new BusinessRuleException("Invalid stage status transition from " + current.getFirst() + " to " + newStatus);
        }
        return jdbcTemplate.queryForMap(
                "UPDATE competition_stages SET status = ? WHERE id = ? AND competition_id = ? RETURNING *",
                newStatus, stageId, competitionId
        );
    }

    @Transactional
    public void deleteStage(Authentication auth, UUID competitionId, UUID stageId) {
        requireCompetitionWithAccess(auth, competitionId);
        int deleted = jdbcTemplate.update("DELETE FROM competition_stages WHERE id = ? AND competition_id = ?", stageId, competitionId);
        if (deleted == 0) throw new ResourceNotFoundException("Competition stage not found");
    }

    // ── 11.3 Groups ──────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listGroups(Authentication auth, UUID competitionId, UUID stageId) {
        requireCompetitionWithAccess(auth, competitionId);
        requireStageInCompetition(stageId, competitionId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM competition_groups WHERE competition_id = ? AND stage_id = ? ORDER BY sequence_number NULLS LAST, name",
                competitionId, stageId
        );
    }

    @Transactional
    public Map<String, Object> createGroup(Authentication auth, UUID competitionId, UUID stageId, GroupRequest req) {
        requireCompetitionWithAccess(auth, competitionId);
        requireStageInCompetition(stageId, competitionId);
        String name = req.name().trim();
        Integer dup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_groups WHERE competition_id = ? AND stage_id = ? AND name = ?",
                Integer.class, competitionId, stageId, name);
        if (dup != null && dup > 0) {
            throw new BusinessRuleException("Group name already exists in stage: " + name);
        }
        return jdbcTemplate.queryForMap(
                """
                INSERT INTO competition_groups (competition_id, stage_id, name, sequence_number)
                VALUES (?, ?, ?, ?)
                RETURNING *
                """,
                competitionId, stageId, name, req.sequenceNumber()
        );
    }

    @Transactional
    public Map<String, Object> updateGroup(Authentication auth, UUID competitionId, UUID stageId, UUID groupId, GroupRequest req) {
        requireCompetitionWithAccess(auth, competitionId);
        String name = req.name().trim();
        Integer dup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_groups WHERE competition_id = ? AND stage_id = ? AND name = ? AND id <> ?",
                Integer.class, competitionId, stageId, name, groupId);
        if (dup != null && dup > 0) {
            throw new BusinessRuleException("Group name already exists in stage: " + name);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE competition_groups
                SET name = ?, sequence_number = ?
                WHERE id = ? AND stage_id = ? AND competition_id = ?
                RETURNING *
                """,
                name, req.sequenceNumber(), groupId, stageId, competitionId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition group not found");
        return rows.getFirst();
    }

    @Transactional
    public void deleteGroup(Authentication auth, UUID competitionId, UUID stageId, UUID groupId) {
        requireCompetitionWithAccess(auth, competitionId);
        int deleted = jdbcTemplate.update(
                "DELETE FROM competition_groups WHERE id = ? AND stage_id = ? AND competition_id = ?",
                groupId, stageId, competitionId
        );
        if (deleted == 0) throw new ResourceNotFoundException("Competition group not found");
    }

    // ── 11.4 Competition Teams ───────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTeams(Authentication auth, UUID competitionId) {
        requireCompetitionWithAccess(auth, competitionId);
        return jdbcTemplate.queryForList(
                """
                SELECT ct.*, t.name AS team_name, t.club_id
                FROM competition_teams ct
                JOIN teams t ON t.id = ct.team_id
                WHERE ct.competition_id = ?
                ORDER BY ct.seed_number NULLS LAST, t.name
                """,
                competitionId
        );
    }

    @Transactional
    public Map<String, Object> enrollTeam(Authentication auth, UUID competitionId, EnrollTeamRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/competitions/" + competitionId + "/teams:" + req.teamId());

        Competition comp = requireCompetitionWithAccess(auth, competitionId);
        List<Map<String, Object>> teams = jdbcTemplate.queryForList(
                "SELECT sport_id, status FROM teams WHERE id = ?", req.teamId());
        if (teams.isEmpty()) throw new ResourceNotFoundException("Team not found");
        UUID teamSportId = (UUID) teams.getFirst().get("sport_id");
        if (!comp.getSportId().equals(teamSportId)) {
            throw new BusinessRuleException("Team sport does not match competition sport");
        }
        if (req.groupId() != null) {
            requireGroupInCompetition(req.groupId(), competitionId);
        }
        Integer dup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_teams WHERE competition_id = ? AND team_id = ?",
                Integer.class, competitionId, req.teamId());
        if (dup != null && dup > 0) {
            throw new BusinessRuleException("Team is already enrolled in this competition");
        }

        return jdbcTemplate.queryForMap(
                """
                INSERT INTO competition_teams (competition_id, team_id, sport_id, group_id, registration_status, seed_number)
                VALUES (?, ?, ?, ?, 'PENDING', ?)
                RETURNING *
                """,
                competitionId, req.teamId(), comp.getSportId(), req.groupId(), req.seedNumber()
        );
    }

    @Transactional
    public Map<String, Object> approveTeam(Authentication auth, UUID competitionId, UUID teamId) {
        UUID verifierId = scopedAccessService.currentUserId(auth);
        requireCompetitionWithAccess(auth, competitionId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE competition_teams
                SET registration_status = 'APPROVED',
                    eligibility_verified_at = now(),
                    eligibility_verified_by = ?
                WHERE competition_id = ? AND team_id = ?
                RETURNING *
                """,
                verifierId, competitionId, teamId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition team not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> rejectTeam(Authentication auth, UUID competitionId, UUID teamId) {
        requireCompetitionWithAccess(auth, competitionId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE competition_teams
                SET registration_status = 'REJECTED'
                WHERE competition_id = ? AND team_id = ?
                RETURNING *
                """,
                competitionId, teamId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition team not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> updateTeamSeed(Authentication auth, UUID competitionId, UUID teamId, Integer seedNumber) {
        requireCompetitionWithAccess(auth, competitionId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE competition_teams SET seed_number = ? WHERE competition_id = ? AND team_id = ? RETURNING *",
                seedNumber, competitionId, teamId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition team not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> assignTeamGroup(Authentication auth, UUID competitionId, UUID teamId, UUID groupId) {
        requireCompetitionWithAccess(auth, competitionId);
        if (groupId != null) {
            requireGroupInCompetition(groupId, competitionId);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "UPDATE competition_teams SET group_id = ? WHERE competition_id = ? AND team_id = ? RETURNING *",
                groupId, competitionId, teamId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition team not found");
        return rows.getFirst();
    }

    @Transactional
    public void withdrawTeam(Authentication auth, UUID competitionId, UUID teamId) {
        requireCompetitionWithAccess(auth, competitionId);
        int updated = jdbcTemplate.update(
                "UPDATE competition_teams SET registration_status = 'WITHDRAWN' WHERE competition_id = ? AND team_id = ?",
                competitionId, teamId
        );
        if (updated == 0) throw new ResourceNotFoundException("Competition team not found");
    }

    private Competition requireCompetitionWithAccess(Authentication auth, UUID competitionId) {
        Competition comp = competitionRepository.findById(competitionId)
                .orElseThrow(() -> new ResourceNotFoundException("Competition not found"));
        Map<String, Object> league = loadLeague(comp.getLeagueId());
        scopedAccessService.requireLeagueAccess(auth, comp.getLeagueId(), (UUID) league.get("organization_id"));
        return comp;
    }

    private Competition requireCompetitionWithAccessForUpdate(Authentication auth, UUID competitionId) {
        Competition comp = competitionRepository.findByIdForUpdate(competitionId)
                .orElseThrow(() -> new ResourceNotFoundException("Competition not found"));
        Map<String, Object> league = loadLeague(comp.getLeagueId());
        scopedAccessService.requireLeagueAccess(auth, comp.getLeagueId(), (UUID) league.get("organization_id"));
        return comp;
    }

    private Map<String, Object> loadLeague(UUID leagueId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT organization_id, sport_id FROM leagues WHERE id = ?", leagueId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("League not found");
        return rows.getFirst();
    }

    private void requireSeasonInLeague(UUID seasonId, UUID leagueId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seasons WHERE id = ? AND league_id = ?",
                Integer.class, seasonId, leagueId);
        if (count == null || count == 0) {
            throw new BusinessRuleException("Season does not belong to the specified league");
        }
    }

    private void requireStageInCompetition(UUID stageId, UUID competitionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_stages WHERE id = ? AND competition_id = ?",
                Integer.class, stageId, competitionId);
        if (count == null || count == 0) {
            throw new ResourceNotFoundException("Competition stage not found");
        }
    }

    private void requireGroupInCompetition(UUID groupId, UUID competitionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM competition_groups WHERE id = ? AND competition_id = ?",
                Integer.class, groupId, competitionId);
        if (count == null || count == 0) {
            throw new BusinessRuleException("Group does not belong to the specified competition");
        }
    }

    private void validateRulesetAndFormat(UUID sportId, UUID rulesetId, UUID formatId) {
        if (rulesetId != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sport_rulesets WHERE id = ? AND sport_id = ?",
                    Integer.class, rulesetId, sportId);
            if (count == null || count == 0) {
                throw new BusinessRuleException("Ruleset does not belong to the competition sport");
            }
        }
        if (formatId != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM competition_formats WHERE id = ? AND sport_id = ? AND is_active = TRUE",
                    Integer.class, formatId, sportId);
            if (count == null || count == 0) {
                throw new BusinessRuleException("Competition format is inactive or incompatible with competition sport");
            }
        }
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new BusinessRuleException("Competition endDate must not be before startDate");
        }
    }

    private String normalizeCompType(String type) {
        String t = type != null ? type.trim().toUpperCase() : "LEAGUE";
        if (!COMPETITION_TYPES.contains(t)) throw new BusinessRuleException("Invalid competitionType: " + type);
        return t;
    }

    private String normalizeFormat(String format) {
        String f = format.trim().toUpperCase();
        if (!FORMATS.contains(f)) throw new BusinessRuleException("Invalid format: " + format);
        return f;
    }

    private String normalizeStageType(String stageType) {
        String s = stageType.trim().toUpperCase();
        if (!STAGE_TYPES.contains(s)) throw new BusinessRuleException("Invalid stageType: " + stageType);
        return s;
    }

    private String validateJsonObject(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return "{}";
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            if (!node.isObject()) throw new BusinessRuleException("configuration must be a JSON object");
            return objectMapper.writeValueAsString(node);
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Invalid JSON configuration");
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
                key, userId, sha256(signature)
        );
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'COMPETITION', ?)",
                actorUserId, action, resourceId
        );
    }

    private List<UUID> loadAccessibleLeagueIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT l.id
                FROM leagues l
                WHERE EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                   OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                   OR EXISTS (
                        SELECT 1 FROM user_role_assignments ura
                        WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now())
                          AND (ura.league_id = l.id OR ura.organization_id = l.organization_id)
                   )
                """,
                UUID.class,
                userId, userId, userId
        );
    }

    private String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private CompetitionResponse toResponse(Competition c) {
        return new CompetitionResponse(
                c.getId(), c.getLeagueId(), c.getSeasonId(), c.getSportId(), c.getName(),
                c.getCompetitionType(), c.getFormat(), c.getRulesetId(), c.getFormatId(),
                c.getStatus(), c.getStartDate(), c.getEndDate(), c.getConfiguration(),
                c.getCreatedBy(), c.getCreatedAt(), c.getUpdatedAt()
        );
    }
}
