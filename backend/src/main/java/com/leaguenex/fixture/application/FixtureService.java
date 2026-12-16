package com.leaguenex.fixture.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.fixture.domain.Fixture;
import com.leaguenex.fixture.dto.FixtureDtos.AssignOfficialRequest;
import com.leaguenex.fixture.dto.FixtureDtos.CheckConflictsRequest;
import com.leaguenex.fixture.dto.FixtureDtos.ConflictCheckResponse;
import com.leaguenex.fixture.dto.FixtureDtos.CreateFixtureRequest;
import com.leaguenex.fixture.dto.FixtureDtos.FixtureOfficialResponse;
import com.leaguenex.fixture.dto.FixtureDtos.FixtureResponse;
import com.leaguenex.fixture.dto.FixtureDtos.GenerateFixturesRequest;
import com.leaguenex.fixture.dto.FixtureDtos.RescheduleRequest;
import com.leaguenex.fixture.dto.FixtureDtos.ScheduleRequest;
import com.leaguenex.fixture.dto.FixtureDtos.UpdateFixtureRequest;
import com.leaguenex.fixture.infrastructure.FixtureRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import jakarta.persistence.criteria.Predicate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
public class FixtureService {

    private static final Set<String> INITIAL_STATUSES = Set.of("DRAFT", "SCHEDULED");
    private static final Set<String> EDITABLE_STATUSES = Set.of("DRAFT", "SCHEDULED");
    private static final Set<String> OFFICIAL_STATUSES = Set.of("ASSIGNED", "ACCEPTED", "DECLINED", "REPLACED");
    private static final Set<String> ALGORITHMS = Set.of("ROUND_ROBIN", "KNOCKOUT", "GROUP_AND_KNOCKOUT");

    private final FixtureRepository fixtureRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public FixtureService(
            FixtureRepository fixtureRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.fixtureRepository = fixtureRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<FixtureResponse> list(
            Authentication auth,
            UUID competitionId,
            UUID stageId,
            UUID groupId,
            UUID teamId,
            UUID venueId,
            String status,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleCompetitionIds = isSuperAdmin ? List.of() : loadAccessibleCompetitionIds(userId);

        if (!isSuperAdmin && accessibleCompetitionIds.isEmpty()) {
            return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0, true);
        }

        Specification<Fixture> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) predicates.add(root.get("competitionId").in(accessibleCompetitionIds));
            if (competitionId != null) predicates.add(cb.equal(root.get("competitionId"), competitionId));
            if (stageId != null) predicates.add(cb.equal(root.get("stageId"), stageId));
            if (groupId != null) predicates.add(cb.equal(root.get("groupId"), groupId));
            if (teamId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("homeTeamId"), teamId),
                        cb.equal(root.get("awayTeamId"), teamId)
                ));
            }
            if (venueId != null) predicates.add(cb.equal(root.get("venueId"), venueId));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("scheduledEnd"), from));
            if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("scheduledStart"), to));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<FixtureResponse> page = fixtureRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public FixtureResponse get(Authentication auth, UUID fixtureId) {
        return toResponse(requireFixtureWithAccess(auth, fixtureId));
    }

    @Transactional
    public FixtureResponse create(Authentication auth, CreateFixtureRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/fixtures:" + req.competitionId() + ":" + req.homeTeamId() + ":" + req.awayTeamId() + ":" + req.scheduledStart());

        requireCompetitionAccess(auth, req.competitionId());
        validateTimeRange(req.scheduledStart(), req.scheduledEnd());
        validateTeams(req.competitionId(), req.homeTeamId(), req.awayTeamId());
        validateStageAndGroup(req.competitionId(), req.stageId(), req.groupId());

        String status = req.status() != null ? req.status().trim().toUpperCase() : "SCHEDULED";
        if (!INITIAL_STATUSES.contains(status)) {
            throw new BusinessRuleException("Initial fixture status must be DRAFT or SCHEDULED");
        }
        if ("SCHEDULED".equals(status)) {
            validateNoConflicts(req.venueId(), req.homeTeamId(), req.awayTeamId(), req.scheduledStart(), req.scheduledEnd(), null);
        }

        Fixture fixture = new Fixture();
        fixture.setCompetitionId(req.competitionId());
        fixture.setStageId(req.stageId());
        fixture.setGroupId(req.groupId());
        fixture.setHomeTeamId(req.homeTeamId());
        fixture.setAwayTeamId(req.awayTeamId());
        fixture.setVenueId(req.venueId());
        fixture.setRoundNumber(req.roundNumber());
        fixture.setLegNumber(req.legNumber());
        fixture.setScheduledStart(req.scheduledStart());
        fixture.setScheduledEnd(req.scheduledEnd());
        fixture.setStatus(status);
        fixture.setCreatedBy(userId);
        fixture = fixtureRepository.save(fixture);

        writeAuditLog(userId, "FIXTURE_CREATED", fixture.getId());
        return toResponse(fixture);
    }

    @Transactional
    public List<FixtureResponse> generate(Authentication auth, GenerateFixturesRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/fixtures/generate:" + req.competitionId() + ":" + req.algorithm());

        requireCompetitionAccess(auth, req.competitionId());
        String algo = req.algorithm().trim().toUpperCase();
        if (!ALGORITHMS.contains(algo)) {
            throw new BusinessRuleException("Unsupported fixture generation algorithm: " + req.algorithm());
        }

        List<UUID> teamIds = jdbcTemplate.queryForList(
                "SELECT team_id FROM competition_teams WHERE competition_id = ? AND registration_status = 'APPROVED' ORDER BY seed_number NULLS LAST, registered_at",
                UUID.class, req.competitionId()
        );
        if (teamIds.size() < 2) {
            throw new BusinessRuleException("At least 2 approved teams are required to generate fixtures");
        }

        Instant baseStart = req.startAt() != null ? req.startAt() : Instant.now().plus(1, ChronoUnit.DAYS);
        int durationMin = req.matchDurationMinutes() != null ? req.matchDurationMinutes() : 120;
        int intervalHours = req.intervalHours() != null ? req.intervalHours() : 24;

        List<Fixture> generated = new ArrayList<>();
        if ("KNOCKOUT".equals(algo)) {
            for (int i = 0; i + 1 < teamIds.size(); i += 2) {
                Instant slotStart = baseStart.plus((long) (i / 2) * intervalHours, ChronoUnit.HOURS);
                generated.add(buildDraftFixture(req.competitionId(), teamIds.get(i), teamIds.get(i + 1),
                        req.venueId(), 1, slotStart, slotStart.plus(durationMin, ChronoUnit.MINUTES), userId));
            }
        } else {
            // Standard circle-method round-robin scheduling
            List<UUID> rotation = new ArrayList<>(teamIds);
            if (rotation.size() % 2 != 0) {
                rotation.add(null);
            }
            int n = rotation.size();
            int rounds = n - 1;
            int slotIndex = 0;
            for (int r = 0; r < rounds; r++) {
                for (int i = 0; i < n / 2; i++) {
                    UUID home = rotation.get(i);
                    UUID away = rotation.get(n - 1 - i);
                    if (home != null && away != null) {
                        Instant slotStart = baseStart.plus((long) slotIndex * intervalHours, ChronoUnit.HOURS);
                        generated.add(buildDraftFixture(req.competitionId(), home, away,
                                req.venueId(), r + 1, slotStart, slotStart.plus(durationMin, ChronoUnit.MINUTES), userId));
                        slotIndex++;
                    }
                }
                UUID last = rotation.removeLast();
                rotation.add(1, last);
            }
        }

        List<Fixture> saved = fixtureRepository.saveAll(generated);
        writeAuditLog(userId, "FIXTURES_GENERATED", req.competitionId());
        return saved.stream().map(this::toResponse).toList();
    }

    @Transactional
    public FixtureResponse update(Authentication auth, UUID fixtureId, UpdateFixtureRequest req) {
        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        if (!EDITABLE_STATUSES.contains(fixture.getStatus())) {
            throw new BusinessRuleException("Only DRAFT or SCHEDULED fixtures can be updated");
        }
        validateTimeRange(req.scheduledStart(), req.scheduledEnd());
        validateTeams(fixture.getCompetitionId(), req.homeTeamId(), req.awayTeamId());
        validateStageAndGroup(fixture.getCompetitionId(), req.stageId(), req.groupId());

        if ("SCHEDULED".equals(fixture.getStatus())) {
            validateNoConflicts(req.venueId(), req.homeTeamId(), req.awayTeamId(), req.scheduledStart(), req.scheduledEnd(), fixtureId);
        }

        fixture.setStageId(req.stageId());
        fixture.setGroupId(req.groupId());
        fixture.setHomeTeamId(req.homeTeamId());
        fixture.setAwayTeamId(req.awayTeamId());
        fixture.setVenueId(req.venueId());
        fixture.setRoundNumber(req.roundNumber());
        fixture.setLegNumber(req.legNumber());
        fixture.setScheduledStart(req.scheduledStart());
        fixture.setScheduledEnd(req.scheduledEnd());
        return toResponse(fixtureRepository.save(fixture));
    }

    @Transactional
    public FixtureResponse schedule(Authentication auth, UUID fixtureId, ScheduleRequest req) {
        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        if (!Set.of("DRAFT", "SCHEDULED", "POSTPONED").contains(fixture.getStatus())) {
            throw new BusinessRuleException("Cannot schedule fixture in status: " + fixture.getStatus());
        }
        validateTimeRange(req.scheduledStart(), req.scheduledEnd());
        validateNoConflicts(req.venueId(), fixture.getHomeTeamId(), fixture.getAwayTeamId(), req.scheduledStart(), req.scheduledEnd(), fixtureId);

        fixture.setVenueId(req.venueId());
        fixture.setScheduledStart(req.scheduledStart());
        fixture.setScheduledEnd(req.scheduledEnd());
        fixture.setStatus("SCHEDULED");
        return toResponse(fixtureRepository.save(fixture));
    }

    @Transactional
    public FixtureResponse confirm(Authentication auth, UUID fixtureId) {
        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        if (!Set.of("DRAFT", "SCHEDULED").contains(fixture.getStatus())) {
            throw new BusinessRuleException("Only DRAFT or SCHEDULED fixtures can be confirmed");
        }
        validateNoConflicts(fixture.getVenueId(), fixture.getHomeTeamId(), fixture.getAwayTeamId(),
                fixture.getScheduledStart(), fixture.getScheduledEnd(), fixtureId);

        fixture.setStatus("CONFIRMED");
        fixture = fixtureRepository.save(fixture);
        writeAuditLog(scopedAccessService.currentUserId(auth), "FIXTURE_CONFIRMED", fixtureId);
        return toResponse(fixture);
    }

    @Transactional
    public FixtureResponse postpone(Authentication auth, UUID fixtureId, String reason) {
        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        if (!Set.of("SCHEDULED", "CONFIRMED").contains(fixture.getStatus())) {
            throw new BusinessRuleException("Only SCHEDULED or CONFIRMED fixtures can be postponed");
        }
        fixture.setStatus("POSTPONED");
        fixture.setRescheduleReason(reason.trim());
        fixture = fixtureRepository.save(fixture);
        writeAuditLog(scopedAccessService.currentUserId(auth), "FIXTURE_POSTPONED", fixtureId);
        return toResponse(fixture);
    }

    @Transactional
    public FixtureResponse cancel(Authentication auth, UUID fixtureId, String reason) {
        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        if ("COMPLETED".equals(fixture.getStatus()) || "CANCELLED".equals(fixture.getStatus())) {
            throw new BusinessRuleException("Cannot cancel fixture in status: " + fixture.getStatus());
        }
        fixture.setStatus("CANCELLED");
        fixture.setRescheduleReason(reason.trim());
        fixture = fixtureRepository.save(fixture);
        writeAuditLog(scopedAccessService.currentUserId(auth), "FIXTURE_CANCELLED", fixtureId);
        return toResponse(fixture);
    }

    @Transactional
    public FixtureResponse reschedule(Authentication auth, UUID fixtureId, RescheduleRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/fixtures/" + fixtureId + "/reschedule:" + req.scheduledStart());

        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        if ("COMPLETED".equals(fixture.getStatus()) || "CANCELLED".equals(fixture.getStatus())) {
            throw new BusinessRuleException("Cannot reschedule fixture in status: " + fixture.getStatus());
        }
        validateTimeRange(req.scheduledStart(), req.scheduledEnd());
        validateNoConflicts(req.venueId(), fixture.getHomeTeamId(), fixture.getAwayTeamId(), req.scheduledStart(), req.scheduledEnd(), fixtureId);

        fixture.setVenueId(req.venueId());
        fixture.setScheduledStart(req.scheduledStart());
        fixture.setScheduledEnd(req.scheduledEnd());
        fixture.setStatus("SCHEDULED");
        fixture.setRescheduleReason(req.reason().trim());
        fixture = fixtureRepository.save(fixture);

        writeAuditLog(userId, "FIXTURE_RESCHEDULED", fixtureId);
        return toResponse(fixture);
    }

    // ── Officials ────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<FixtureOfficialResponse> listOfficials(Authentication auth, UUID fixtureId) {
        requireFixtureWithAccess(auth, fixtureId);
        return jdbcTemplate.query(
                "SELECT id, fixture_id, official_user_id, official_role, assignment_status, assigned_at FROM fixture_officials WHERE fixture_id = ? ORDER BY assigned_at",
                (rs, rowNum) -> new FixtureOfficialResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("fixture_id")),
                        UUID.fromString(rs.getString("official_user_id")),
                        rs.getString("official_role"),
                        rs.getString("assignment_status"),
                        rs.getTimestamp("assigned_at").toInstant()
                ),
                fixtureId
        );
    }

    @Transactional
    public FixtureOfficialResponse assignOfficial(Authentication auth, UUID fixtureId, AssignOfficialRequest req) {
        Fixture fixture = requireFixtureWithAccessForUpdate(auth, fixtureId);
        Integer userExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, req.officialUserId());
        if (userExists == null || userExists == 0) {
            throw new ResourceNotFoundException("Official user not found");
        }
        String role = req.officialRole().trim().toUpperCase();
        Integer duplicate = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fixture_officials WHERE fixture_id = ? AND official_user_id = ? AND official_role = ?",
                Integer.class, fixtureId, req.officialUserId(), role);
        if (duplicate != null && duplicate > 0) {
            throw new BusinessRuleException("Official is already assigned to this fixture with role " + role);
        }

        Integer overlappingOfficial = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM fixture_officials fo
                JOIN fixtures f ON f.id = fo.fixture_id
                WHERE fo.official_user_id = ?
                  AND fo.fixture_id <> ?
                  AND fo.assignment_status IN ('ASSIGNED', 'ACCEPTED')
                  AND f.status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS')
                  AND f.scheduled_start < ? AND f.scheduled_end > ?
                """,
                Integer.class,
                req.officialUserId(), fixtureId, Timestamp.from(fixture.getScheduledEnd()), Timestamp.from(fixture.getScheduledStart())
        );
        if (overlappingOfficial != null && overlappingOfficial > 0) {
            throw new BusinessRuleException("Official has a conflicting fixture assignment during this time window");
        }

        return jdbcTemplate.queryForObject(
                """
                INSERT INTO fixture_officials (fixture_id, official_user_id, official_role, assignment_status)
                VALUES (?, ?, ?, 'ASSIGNED')
                RETURNING id, fixture_id, official_user_id, official_role, assignment_status, assigned_at
                """,
                (rs, rowNum) -> new FixtureOfficialResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("fixture_id")),
                        UUID.fromString(rs.getString("official_user_id")),
                        rs.getString("official_role"),
                        rs.getString("assignment_status"),
                        rs.getTimestamp("assigned_at").toInstant()
                ),
                fixtureId, req.officialUserId(), role
        );
    }

    @Transactional
    public FixtureOfficialResponse updateOfficialStatus(
            Authentication auth, UUID fixtureId, UUID assignmentId, String assignmentStatus) {
        requireFixtureWithAccess(auth, fixtureId);
        String status = assignmentStatus.trim().toUpperCase();
        if (!OFFICIAL_STATUSES.contains(status)) {
            throw new BusinessRuleException("Invalid official assignmentStatus: " + assignmentStatus);
        }
        List<FixtureOfficialResponse> rows = jdbcTemplate.query(
                """
                UPDATE fixture_officials
                SET assignment_status = ?
                WHERE id = ? AND fixture_id = ?
                RETURNING id, fixture_id, official_user_id, official_role, assignment_status, assigned_at
                """,
                (rs, rowNum) -> new FixtureOfficialResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("fixture_id")),
                        UUID.fromString(rs.getString("official_user_id")),
                        rs.getString("official_role"),
                        rs.getString("assignment_status"),
                        rs.getTimestamp("assigned_at").toInstant()
                ),
                status, assignmentId, fixtureId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Fixture official assignment not found");
        return rows.getFirst();
    }

    @Transactional
    public void removeOfficial(Authentication auth, UUID fixtureId, UUID assignmentId) {
        requireFixtureWithAccess(auth, fixtureId);
        int deleted = jdbcTemplate.update(
                "DELETE FROM fixture_officials WHERE id = ? AND fixture_id = ?",
                assignmentId, fixtureId
        );
        if (deleted == 0) throw new ResourceNotFoundException("Fixture official assignment not found");
    }

    @Transactional(readOnly = true)
    public ConflictCheckResponse checkConflicts(CheckConflictsRequest req) {
        validateTimeRange(req.scheduledStart(), req.scheduledEnd());
        List<UUID> conflicting = findConflictingVenueFixtures(
                req.venueId(), req.scheduledStart(), req.scheduledEnd(), req.excludeFixtureId());
        boolean blocked = isVenueBlocked(req.venueId(), req.scheduledStart(), req.scheduledEnd());
        return new ConflictCheckResponse(!conflicting.isEmpty() || blocked, conflicting, blocked);
    }

    private void validateNoConflicts(
            UUID venueId, UUID homeTeamId, UUID awayTeamId, Instant start, Instant end, UUID excludeFixtureId) {
        if (venueId != null) {
            if (isVenueBlocked(venueId, start, end)) {
                throw new BusinessRuleException("Venue is blocked or under maintenance during the requested time");
            }
            List<UUID> venueConflicts = findConflictingVenueFixtures(venueId, start, end, excludeFixtureId);
            if (!venueConflicts.isEmpty()) {
                throw new BusinessRuleException("Venue already has an overlapping fixture");
            }
        }
        Integer teamConflicts = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM fixtures
                WHERE (?::uuid IS NULL OR id <> ?)
                  AND status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS')
                  AND (home_team_id IN (?, ?) OR away_team_id IN (?, ?))
                  AND scheduled_start < ? AND scheduled_end > ?
                """,
                Integer.class,
                excludeFixtureId, excludeFixtureId,
                homeTeamId, awayTeamId, homeTeamId, awayTeamId,
                Timestamp.from(end), Timestamp.from(start)
        );
        if (teamConflicts != null && teamConflicts > 0) {
            throw new BusinessRuleException("One or both teams already have an overlapping fixture");
        }
    }

    private List<UUID> findConflictingVenueFixtures(UUID venueId, Instant start, Instant end, UUID excludeId) {
        return jdbcTemplate.queryForList(
                """
                SELECT id FROM fixtures
                WHERE venue_id = ?
                  AND (?::uuid IS NULL OR id <> ?)
                  AND status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS')
                  AND scheduled_start < ? AND scheduled_end > ?
                """,
                UUID.class,
                venueId, excludeId, excludeId, Timestamp.from(end), Timestamp.from(start)
        );
    }

    private boolean isVenueBlocked(UUID venueId, Instant start, Instant end) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM venue_availability
                WHERE venue_id = ?
                  AND availability_status IN ('BLOCKED', 'MAINTENANCE')
                  AND starts_at < ? AND ends_at > ?
                """,
                Integer.class,
                venueId, Timestamp.from(end), Timestamp.from(start)
        );
        return count != null && count > 0;
    }

    private Fixture buildDraftFixture(
            UUID competitionId, UUID homeTeamId, UUID awayTeamId, UUID venueId,
            int roundNumber, Instant start, Instant end, UUID createdBy) {
        Fixture f = new Fixture();
        f.setCompetitionId(competitionId);
        f.setHomeTeamId(homeTeamId);
        f.setAwayTeamId(awayTeamId);
        f.setVenueId(venueId);
        f.setRoundNumber(roundNumber);
        f.setScheduledStart(start);
        f.setScheduledEnd(end);
        f.setStatus("DRAFT");
        f.setCreatedBy(createdBy);
        return f;
    }

    private Fixture requireFixtureWithAccess(Authentication auth, UUID fixtureId) {
        Fixture fixture = fixtureRepository.findById(fixtureId)
                .orElseThrow(() -> new ResourceNotFoundException("Fixture not found"));
        requireCompetitionAccess(auth, fixture.getCompetitionId());
        return fixture;
    }

    private Fixture requireFixtureWithAccessForUpdate(Authentication auth, UUID fixtureId) {
        Fixture fixture = fixtureRepository.findByIdForUpdate(fixtureId)
                .orElseThrow(() -> new ResourceNotFoundException("Fixture not found"));
        requireCompetitionAccess(auth, fixture.getCompetitionId());
        return fixture;
    }

    private void requireCompetitionAccess(Authentication auth, UUID competitionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT c.league_id, l.organization_id
                FROM competitions c
                JOIN leagues l ON l.id = c.league_id
                WHERE c.id = ?
                """,
                competitionId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition not found");
        scopedAccessService.requireLeagueAccess(
                auth,
                (UUID) rows.getFirst().get("league_id"),
                (UUID) rows.getFirst().get("organization_id")
        );
    }

    private void validateTeams(UUID competitionId, UUID homeTeamId, UUID awayTeamId) {
        if (homeTeamId.equals(awayTeamId)) {
            throw new BusinessRuleException("homeTeamId and awayTeamId must be different");
        }
        Integer approvedCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM competition_teams
                WHERE competition_id = ? AND team_id IN (?, ?) AND registration_status = 'APPROVED'
                """,
                Integer.class,
                competitionId, homeTeamId, awayTeamId
        );
        if (approvedCount == null || approvedCount < 2) {
            throw new BusinessRuleException("Both home and away teams must be APPROVED in this competition");
        }
    }

    private void validateStageAndGroup(UUID competitionId, UUID stageId, UUID groupId) {
        if (stageId != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM competition_stages WHERE id = ? AND competition_id = ?",
                    Integer.class, stageId, competitionId);
            if (count == null || count == 0) {
                throw new BusinessRuleException("Stage does not belong to the specified competition");
            }
        }
        if (groupId != null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM competition_groups WHERE id = ? AND competition_id = ?",
                    Integer.class, groupId, competitionId);
            if (count == null || count == 0) {
                throw new BusinessRuleException("Group does not belong to the specified competition");
            }
        }
    }

    private void validateTimeRange(Instant start, Instant end) {
        if (!end.isAfter(start)) {
            throw new BusinessRuleException("scheduledEnd must be after scheduledStart");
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
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'FIXTURE', ?)",
                actorUserId, action, resourceId
        );
    }

    private List<UUID> loadAccessibleCompetitionIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT c.id
                FROM competitions c
                JOIN leagues l ON l.id = c.league_id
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

    private FixtureResponse toResponse(Fixture f) {
        return new FixtureResponse(
                f.getId(), f.getCompetitionId(), f.getStageId(), f.getGroupId(),
                f.getHomeTeamId(), f.getAwayTeamId(), f.getVenueId(),
                f.getRoundNumber(), f.getLegNumber(), f.getScheduledStart(), f.getScheduledEnd(),
                f.getStatus(), f.getRescheduleReason(), f.getCreatedBy(), f.getCreatedAt(), f.getUpdatedAt()
        );
    }
}
