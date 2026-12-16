package com.leaguenex.match.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.websocket.WebSocketEvents.MatchLiveUpdateEvent;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.match.domain.Match;
import com.leaguenex.match.dto.MatchDtos.CreateMatchEventRequest;
import com.leaguenex.match.dto.MatchDtos.LineupPlayerEntry;
import com.leaguenex.match.dto.MatchDtos.MatchDetailResponse;
import com.leaguenex.match.dto.MatchDtos.MatchOfficialRequest;
import com.leaguenex.match.dto.MatchDtos.MatchResponse;
import com.leaguenex.match.dto.MatchDtos.MatchResultRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceAthleteStatsRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceLineupRequest;
import com.leaguenex.match.dto.MatchDtos.ReplaceTeamStatsRequest;
import com.leaguenex.match.dto.MatchDtos.StatEntry;
import com.leaguenex.match.dto.MatchDtos.UpdateLineupEntryRequest;
import com.leaguenex.match.infrastructure.MatchRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchService {

    private static final Set<String> LINEUP_ROLES = Set.of("STARTER", "SUBSTITUTE", "RESERVE");
    private static final Set<String> RESULT_TYPES = Set.of("HOME_WIN", "AWAY_WIN", "DRAW", "TIE", "NO_RESULT", "ABANDONED", "FORFEIT");
    private static final Set<String> WINNER_REQUIRED_TYPES = Set.of("HOME_WIN", "AWAY_WIN", "FORFEIT");

    private final MatchRepository matchRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public MatchService(
            MatchRepository matchRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this(matchRepository, scopedAccessService, jdbcTemplate, objectMapper, null);
    }

    @Autowired
    public MatchService(
            MatchRepository matchRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.matchRepository = matchRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<MatchResponse> list(
            Authentication auth,
            UUID competitionId,
            UUID fixtureId,
            String status,
            Instant from,
            Instant to,
            UUID teamId,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);

        String where = """
                FROM matches m
                JOIN fixtures f ON f.id = m.fixture_id
                JOIN competitions c ON c.id = m.competition_id
                JOIN leagues l ON l.id = c.league_id
                WHERE (?::uuid IS NULL OR m.competition_id = ?)
                  AND (?::uuid IS NULL OR m.fixture_id = ?)
                  AND (?::text IS NULL OR m.status = ?)
                  AND (?::timestamptz IS NULL OR f.scheduled_end >= ?)
                  AND (?::timestamptz IS NULL OR f.scheduled_start <= ?)
                  AND (?::uuid IS NULL OR f.home_team_id = ? OR f.away_team_id = ?)
                  AND (?::boolean = TRUE
                       OR EXISTS (SELECT 1 FROM league_memberships lm WHERE lm.league_id = l.id AND lm.user_id = ? AND lm.status = 'ACTIVE')
                       OR EXISTS (SELECT 1 FROM organization_memberships om WHERE om.organization_id = l.organization_id AND om.user_id = ? AND om.membership_status = 'ACTIVE')
                       OR EXISTS (SELECT 1 FROM user_role_assignments ura WHERE ura.user_id = ? AND (ura.expires_at IS NULL OR ura.expires_at > now())
                                  AND (ura.league_id = l.id OR ura.organization_id = l.organization_id)))
                """;

        Timestamp fromTs = from != null ? Timestamp.from(from) : null;
        Timestamp toTs = to != null ? Timestamp.from(to) : null;

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + where,
                Long.class,
                competitionId, competitionId, fixtureId, fixtureId, status, status,
                fromTs, fromTs, toTs, toTs, teamId, teamId, teamId,
                isSuperAdmin, userId, userId, userId
        );
        long totalElements = total != null ? total : 0L;

        List<MatchResponse> content = jdbcTemplate.query(
                "SELECT m.* " + where + " ORDER BY f.scheduled_start DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new MatchResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("fixture_id")),
                        UUID.fromString(rs.getString("competition_id")),
                        rs.getString("status"),
                        rs.getTimestamp("started_at") != null ? rs.getTimestamp("started_at").toInstant() : null,
                        rs.getTimestamp("ended_at") != null ? rs.getTimestamp("ended_at").toInstant() : null,
                        rs.getTimestamp("result_verified_at") != null ? rs.getTimestamp("result_verified_at").toInstant() : null,
                        rs.getString("result_verified_by") != null ? UUID.fromString(rs.getString("result_verified_by")) : null,
                        rs.getString("operations_metadata"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()
                ),
                competitionId, competitionId, fixtureId, fixtureId, status, status,
                fromTs, fromTs, toTs, toTs, teamId, teamId, teamId,
                isSuperAdmin, userId, userId, userId,
                pageable.getPageSize(), pageable.getOffset()
        );

        Page<MatchResponse> page = new PageImpl<>(content, pageable, totalElements);
        return PageResponse.from(page);
    }

    @Transactional
    public MatchResponse create(Authentication auth, UUID fixtureId, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/matches:" + fixtureId);

        List<Map<String, Object>> fixtures = jdbcTemplate.queryForList(
                "SELECT competition_id, status FROM fixtures WHERE id = ?", fixtureId);
        if (fixtures.isEmpty()) throw new ResourceNotFoundException("Fixture not found");

        UUID competitionId = (UUID) fixtures.getFirst().get("competition_id");
        String fixtureStatus = (String) fixtures.getFirst().get("status");
        requireCompetitionAccess(auth, competitionId);

        if ("CANCELLED".equals(fixtureStatus)) {
            throw new BusinessRuleException("Cannot create match for a CANCELLED fixture");
        }
        if (matchRepository.existsByFixtureId(fixtureId)) {
            throw new BusinessRuleException("A match already exists for this fixture");
        }

        Match match = new Match();
        match.setFixtureId(fixtureId);
        match.setCompetitionId(competitionId);
        match.setStatus("NOT_STARTED");
        match = matchRepository.save(match);

        writeAuditLog(userId, "MATCH_CREATED", match.getId());
        return toResponse(match);
    }

    @Transactional(readOnly = true)
    public MatchDetailResponse getDetail(Authentication auth, UUID matchId) {
        Match match = requireMatchWithAccess(auth, matchId);
        List<Map<String, Object>> officials = listOfficials(auth, matchId);
        List<Map<String, Object>> lineups = listLineups(auth, matchId);
        List<Map<String, Object>> events = listEvents(auth, matchId, null, null, null, null);
        List<Map<String, Object>> results = jdbcTemplate.queryForList(
                "SELECT * FROM match_results WHERE match_id = ?", matchId);
        return new MatchDetailResponse(
                toResponse(match),
                officials,
                lineups,
                events,
                results.isEmpty() ? null : results.getFirst()
        );
    }

    @Transactional
    public MatchResponse start(Authentication auth, UUID matchId) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (!"NOT_STARTED".equals(match.getStatus())) {
            throw new BusinessRuleException("Only NOT_STARTED matches can be started");
        }
        match.setStatus("IN_PROGRESS");
        match.setStartedAt(Instant.now());
        match = matchRepository.save(match);

        jdbcTemplate.update("UPDATE fixtures SET status = 'IN_PROGRESS', updated_at = now() WHERE id = ?", match.getFixtureId());
        writeAuditLog(scopedAccessService.currentUserId(auth), "MATCH_STARTED", matchId);
        return toResponse(match);
    }

    @Transactional
    public MatchResponse halftime(Authentication auth, UUID matchId) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (!"IN_PROGRESS".equals(match.getStatus())) {
            throw new BusinessRuleException("Only IN_PROGRESS matches can enter HALFTIME");
        }
        match.setStatus("HALFTIME");
        return toResponse(matchRepository.save(match));
    }

    @Transactional
    public MatchResponse resume(Authentication auth, UUID matchId) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (!Set.of("HALFTIME", "SUSPENDED").contains(match.getStatus())) {
            throw new BusinessRuleException("Only HALFTIME or SUSPENDED matches can be resumed");
        }
        match.setStatus("IN_PROGRESS");
        return toResponse(matchRepository.save(match));
    }

    @Transactional
    public MatchResponse suspend(Authentication auth, UUID matchId, String reason) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (!Set.of("IN_PROGRESS", "HALFTIME").contains(match.getStatus())) {
            throw new BusinessRuleException("Only IN_PROGRESS or HALFTIME matches can be suspended");
        }
        match.setStatus("SUSPENDED");
        match = matchRepository.save(match);
        writeAuditLog(scopedAccessService.currentUserId(auth), "MATCH_SUSPENDED", matchId);
        return toResponse(match);
    }

    @Transactional
    public MatchResponse complete(Authentication auth, UUID matchId, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "PATCH:/matches/" + matchId + "/complete");

        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (!Set.of("IN_PROGRESS", "HALFTIME", "SUSPENDED").contains(match.getStatus())) {
            throw new BusinessRuleException("Cannot complete match in status: " + match.getStatus());
        }
        match.setStatus("COMPLETED");
        match.setEndedAt(Instant.now());
        match = matchRepository.save(match);

        jdbcTemplate.update("UPDATE fixtures SET status = 'COMPLETED', updated_at = now() WHERE id = ?", match.getFixtureId());
        writeAuditLog(userId, "MATCH_COMPLETED", matchId);
        return toResponse(match);
    }

    @Transactional
    public MatchResponse abandon(Authentication auth, UUID matchId, String reason) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (Set.of("COMPLETED", "ABANDONED", "VOID").contains(match.getStatus())) {
            throw new BusinessRuleException("Cannot abandon match in status: " + match.getStatus());
        }
        match.setStatus("ABANDONED");
        match.setEndedAt(Instant.now());
        match = matchRepository.save(match);
        writeAuditLog(scopedAccessService.currentUserId(auth), "MATCH_ABANDONED", matchId);
        return toResponse(match);
    }

    @Transactional
    public MatchResponse voidMatch(Authentication auth, UUID matchId, String reason) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if ("VOID".equals(match.getStatus())) {
            throw new BusinessRuleException("Match is already VOID");
        }
        match.setStatus("VOID");
        match = matchRepository.save(match);
        writeAuditLog(scopedAccessService.currentUserId(auth), "MATCH_VOIDED", matchId);
        return toResponse(match);
    }

    // ── Officials ────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listOfficials(Authentication auth, UUID matchId) {
        requireMatchWithAccess(auth, matchId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM match_officials WHERE match_id = ? ORDER BY created_at", matchId);
    }

    @Transactional
    public Map<String, Object> addOfficial(Authentication auth, UUID matchId, MatchOfficialRequest req) {
        requireMatchWithAccess(auth, matchId);
        Integer userExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL", Integer.class, req.officialUserId());
        if (userExists == null || userExists == 0) {
            throw new ResourceNotFoundException("Official user not found");
        }
        String role = req.officialRole().trim().toUpperCase();
        Integer dup = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM match_officials WHERE match_id = ? AND official_user_id = ? AND official_role = ?",
                Integer.class, matchId, req.officialUserId(), role);
        if (dup != null && dup > 0) {
            throw new BusinessRuleException("Official already assigned to this match with role " + role);
        }
        return jdbcTemplate.queryForMap(
                "INSERT INTO match_officials (match_id, official_user_id, official_role) VALUES (?, ?, ?) RETURNING *",
                matchId, req.officialUserId(), role
        );
    }

    @Transactional
    public void removeOfficial(Authentication auth, UUID matchId, UUID officialId) {
        requireMatchWithAccess(auth, matchId);
        int deleted = jdbcTemplate.update("DELETE FROM match_officials WHERE id = ? AND match_id = ?", officialId, matchId);
        if (deleted == 0) throw new ResourceNotFoundException("Match official not found");
    }

    // ── 14.1 Lineups ─────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listLineups(Authentication auth, UUID matchId) {
        requireMatchWithAccess(auth, matchId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM match_lineups WHERE match_id = ? ORDER BY team_id, lineup_role, jersey_number NULLS LAST",
                matchId
        );
    }

    @Transactional
    public List<Map<String, Object>> replaceLineup(Authentication auth, UUID matchId, ReplaceLineupRequest req) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        requireTeamInFixture(match.getFixtureId(), req.teamId());

        Set<Integer> seenJerseys = new HashSet<>();
        Set<UUID> seenAthletes = new HashSet<>();
        for (LineupPlayerEntry entry : req.athletes()) {
            if (!seenAthletes.add(entry.athleteId())) {
                throw new BusinessRuleException("Duplicate athlete in lineup: " + entry.athleteId());
            }
            if (entry.jerseyNumber() != null && !seenJerseys.add(entry.jerseyNumber())) {
                throw new BusinessRuleException("Duplicate jersey number in lineup: " + entry.jerseyNumber());
            }
            Integer registered = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM athlete_registrations WHERE competition_id = ? AND team_id = ? AND athlete_id = ? AND status = 'APPROVED'",
                    Integer.class, match.getCompetitionId(), req.teamId(), entry.athleteId());
            if (registered == null || registered == 0) {
                throw new BusinessRuleException("Athlete " + entry.athleteId() + " is not APPROVED for this team in the competition");
            }
            Integer activeSuspensions = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM suspension_serving WHERE athlete_id = ? AND served = FALSE",
                    Integer.class, entry.athleteId());
            if (activeSuspensions != null && activeSuspensions > 0) {
                throw new BusinessRuleException("Athlete " + entry.athleteId() + " has an active unserved suspension");
            }
        }

        jdbcTemplate.update("DELETE FROM match_lineups WHERE match_id = ? AND team_id = ?", matchId, req.teamId());
        for (LineupPlayerEntry entry : req.athletes()) {
            String role = entry.lineupRole() != null ? entry.lineupRole().trim().toUpperCase() : "STARTER";
            if (!LINEUP_ROLES.contains(role)) {
                throw new BusinessRuleException("Invalid lineupRole: " + entry.lineupRole());
            }
            jdbcTemplate.update(
                    """
                    INSERT INTO match_lineups (match_id, competition_id, team_id, athlete_id, jersey_number, lineup_role, is_captain)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    matchId, match.getCompetitionId(), req.teamId(), entry.athleteId(),
                    entry.jerseyNumber(), role, entry.isCaptain()
            );
        }

        return jdbcTemplate.queryForList(
                "SELECT * FROM match_lineups WHERE match_id = ? AND team_id = ? ORDER BY lineup_role, jersey_number NULLS LAST",
                matchId, req.teamId()
        );
    }

    @Transactional
    public Map<String, Object> updateLineupEntry(
            Authentication auth, UUID matchId, UUID lineupId, UpdateLineupEntryRequest req) {
        requireMatchWithAccessForUpdate(auth, matchId);
        String role = req.lineupRole() != null ? req.lineupRole().trim().toUpperCase() : null;
        if (role != null && !LINEUP_ROLES.contains(role)) {
            throw new BusinessRuleException("Invalid lineupRole: " + req.lineupRole());
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE match_lineups
                SET jersey_number = COALESCE(?, jersey_number),
                    lineup_role = COALESCE(?, lineup_role),
                    is_captain = COALESCE(?, is_captain)
                WHERE id = ? AND match_id = ?
                RETURNING *
                """,
                req.jerseyNumber(), role, req.isCaptain(), lineupId, matchId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Lineup entry not found");
        return rows.getFirst();
    }

    // ── 14.2 Match Events ────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listEvents(
            Authentication auth,
            UUID matchId,
            String eventType,
            UUID teamId,
            UUID athleteId,
            Integer afterSequence
    ) {
        requireMatchWithAccess(auth, matchId);
        return jdbcTemplate.queryForList(
                """
                SELECT * FROM match_events
                WHERE match_id = ?
                  AND (?::text IS NULL OR event_type = ?)
                  AND (?::uuid IS NULL OR team_id = ?)
                  AND (?::uuid IS NULL OR athlete_id = ?)
                  AND (?::int IS NULL OR sequence_number > ?)
                ORDER BY sequence_number ASC
                """,
                matchId, eventType, eventType, teamId, teamId, athleteId, athleteId, afterSequence, afterSequence
        );
    }

    @Transactional
    public Map<String, Object> recordEvent(
            Authentication auth, UUID matchId, CreateMatchEventRequest req, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/matches/" + matchId + "/events:" + req.eventType() + ":" + req.elapsedSeconds());

        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        if (!Set.of("IN_PROGRESS", "HALFTIME").contains(match.getStatus())) {
            throw new BusinessRuleException("Match events can only be recorded while IN_PROGRESS or HALFTIME");
        }
        if (req.teamId() != null) {
            requireTeamInFixture(match.getFixtureId(), req.teamId());
        }
        String eventData = validateJsonObject(req.eventData());

        Integer nextSeq = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(sequence_number), 0) + 1 FROM match_events WHERE match_id = ?",
                Integer.class, matchId);
        int seq = nextSeq != null ? nextSeq : 1;

        Map<String, Object> created = jdbcTemplate.queryForMap(
                """
                INSERT INTO match_events (
                    match_id, competition_id, sequence_number, event_type, period_label,
                    elapsed_seconds, team_id, athlete_id, related_athlete_id, event_data, recorded_by
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                RETURNING *
                """,
                matchId, match.getCompetitionId(), seq, req.eventType().trim().toUpperCase(),
                req.periodLabel(), req.elapsedSeconds(), req.teamId(), req.athleteId(),
                req.relatedAthleteId(), eventData, userId
        );
        publishMatchUpdate(matchId, "MATCH_EVENT_RECORDED", created);
        return created;
    }

    @Transactional
    public Map<String, Object> reverseEvent(
            Authentication auth, UUID matchId, UUID eventId, String reason, String idempotencyKey) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "POST:/matches/" + matchId + "/events/" + eventId + "/reverse");

        requireMatchWithAccessForUpdate(auth, matchId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE match_events
                SET reversed_at = now(), reversed_by = ?, reversal_reason = ?
                WHERE id = ? AND match_id = ? AND reversed_at IS NULL
                RETURNING *
                """,
                userId, reason.trim(), eventId, matchId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Active match event not found or already reversed");
        }
        publishMatchUpdate(matchId, "MATCH_EVENT_REVERSED", rows.getFirst());
        return rows.getFirst();
    }

    // ── 14.3 Match Results ───────────────────────────────────────
    @Transactional(readOnly = true)
    public Map<String, Object> getResult(Authentication auth, UUID matchId) {
        requireMatchWithAccess(auth, matchId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM match_results WHERE match_id = ?", matchId);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Match result not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> submitOrUpdateResult(
            Authentication auth, UUID matchId, MatchResultRequest req, String idempotencyKey, boolean updateOnly) {
        UUID userId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(userId, idempotencyKey, "RESULT:/matches/" + matchId + ":" + req.homeScore() + ":" + req.awayScore());

        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        String resultType = normalizeResultType(req.resultType());
        validateWinnerConsistency(resultType, req.winnerTeamId(), match.getFixtureId());
        String detailsJson = validateJsonObject(req.resultDetails());

        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT id, verified_at FROM match_results WHERE match_id = ?", matchId);
        if (existing.isEmpty()) {
            if (updateOnly) {
                throw new ResourceNotFoundException("Match result not found");
            }
            Map<String, Object> inserted = jdbcTemplate.queryForMap(
                    """
                    INSERT INTO match_results (
                        match_id, competition_id, home_score, away_score, result_type,
                        winner_team_id, result_details, submitted_by
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                    RETURNING *
                    """,
                    matchId, match.getCompetitionId(), req.homeScore(), req.awayScore(),
                    resultType, req.winnerTeamId(), detailsJson, userId
            );
            publishMatchUpdate(matchId, "MATCH_RESULT_UPDATED", inserted);
            return inserted;
        }
        if (existing.getFirst().get("verified_at") != null) {
            throw new BusinessRuleException("Cannot modify an already verified match result");
        }
        Map<String, Object> updated = jdbcTemplate.queryForMap(
                """
                UPDATE match_results
                SET home_score = ?, away_score = ?, result_type = ?, winner_team_id = ?,
                    result_details = ?::jsonb, submitted_at = now(), submitted_by = ?
                WHERE match_id = ?
                RETURNING *
                """,
                req.homeScore(), req.awayScore(), resultType, req.winnerTeamId(), detailsJson, userId, matchId
        );
        publishMatchUpdate(matchId, "MATCH_RESULT_UPDATED", updated);
        return updated;
    }

    @Transactional
    public Map<String, Object> verifyResult(Authentication auth, UUID matchId, String idempotencyKey) {
        UUID verifierId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(verifierId, idempotencyKey, "PATCH:/matches/" + matchId + "/result/verify");

        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE match_results
                SET verified_at = now(), verified_by = ?
                WHERE match_id = ? AND verified_at IS NULL
                RETURNING *
                """,
                verifierId, matchId
        );
        if (rows.isEmpty()) {
            throw new BusinessRuleException("Match result not found or already verified");
        }
        match.setResultVerifiedAt(Instant.now());
        match.setResultVerifiedBy(verifierId);
        matchRepository.save(match);

        jdbcTemplate.update(
                """
                INSERT INTO outbox_events (aggregate_type, aggregate_id, event_type, payload)
                VALUES ('MATCH', ?, 'MatchResultVerifiedEvent', ?::jsonb)
                """,
                matchId, "{\"matchId\":\"" + matchId + "\",\"competitionId\":\"" + match.getCompetitionId() + "\"}"
        );
        writeAuditLog(verifierId, "MATCH_RESULT_VERIFIED", matchId);
        publishMatchUpdate(matchId, "MATCH_RESULT_VERIFIED", rows.getFirst());
        return rows.getFirst();
    }

    private void publishMatchUpdate(UUID matchId, String updateType, Map<String, Object> payload) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new MatchLiveUpdateEvent(matchId, updateType, payload));
        }
    }

    @Transactional
    public Map<String, Object> unverifyResult(Authentication auth, UUID matchId) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                "SELECT verified_at FROM match_results WHERE match_id = ?", matchId);
        if (existing.isEmpty() || existing.getFirst().get("verified_at") == null) {
            throw new BusinessRuleException("Match result is not verified");
        }
        Instant verifiedAt = ((Timestamp) existing.getFirst().get("verified_at")).toInstant();
        if (verifiedAt.plus(24, ChronoUnit.HOURS).isBefore(Instant.now())) {
            throw new BusinessRuleException("Unverify grace window (24h) has expired");
        }

        Map<String, Object> updated = jdbcTemplate.queryForMap(
                "UPDATE match_results SET verified_at = NULL, verified_by = NULL WHERE match_id = ? RETURNING *",
                matchId
        );
        match.setResultVerifiedAt(null);
        match.setResultVerifiedBy(null);
        matchRepository.save(match);

        writeAuditLog(actorId, "MATCH_RESULT_UNVERIFIED", matchId);
        return updated;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getReconciliation(Authentication auth, UUID matchId) {
        requireMatchWithAccess(auth, matchId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT match_id, reconciliation_status, reconciled_at FROM match_results WHERE match_id = ?",
                matchId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Match result not found");
        return rows.getFirst();
    }

    @Transactional
    public Map<String, Object> reconcileResult(Authentication auth, UUID matchId) {
        requireMatchWithAccessForUpdate(auth, matchId);
        Integer eventCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM match_events WHERE match_id = ? AND reversed_at IS NULL",
                Integer.class, matchId);
        String status = (eventCount != null && eventCount > 0) ? "MATCHED" : "MANUAL_REVIEW";

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE match_results
                SET reconciliation_status = ?, reconciled_at = now()
                WHERE match_id = ?
                RETURNING match_id, reconciliation_status, reconciled_at
                """,
                status, matchId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Match result not found");
        return rows.getFirst();
    }

    // ── 14.4 Match Statistics ────────────────────────────────────
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getTeamStatistics(Authentication auth, UUID matchId) {
        requireMatchWithAccess(auth, matchId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM match_statistics WHERE match_id = ? ORDER BY team_id, stat_type", matchId);
    }

    @Transactional
    public List<Map<String, Object>> replaceTeamStatistics(Authentication auth, UUID matchId, ReplaceTeamStatsRequest req) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        requireTeamInFixture(match.getFixtureId(), req.teamId());

        jdbcTemplate.update("DELETE FROM match_statistics WHERE match_id = ? AND team_id = ?", matchId, req.teamId());
        for (StatEntry s : req.stats()) {
            jdbcTemplate.update(
                    """
                    INSERT INTO match_statistics (match_id, competition_id, team_id, stat_type, stat_value, period_label)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    matchId, match.getCompetitionId(), req.teamId(),
                    s.statType().trim().toUpperCase(), s.statValue(), s.periodLabel()
            );
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM match_statistics WHERE match_id = ? AND team_id = ? ORDER BY stat_type",
                matchId, req.teamId()
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAthleteStatistics(Authentication auth, UUID matchId) {
        requireMatchWithAccess(auth, matchId);
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_match_statistics WHERE match_id = ? ORDER BY athlete_id, stat_type", matchId);
    }

    @Transactional
    public List<Map<String, Object>> replaceAthleteStatistics(
            Authentication auth, UUID matchId, ReplaceAthleteStatsRequest req) {
        Match match = requireMatchWithAccessForUpdate(auth, matchId);
        requireTeamInFixture(match.getFixtureId(), req.teamId());

        jdbcTemplate.update(
                "DELETE FROM athlete_match_statistics WHERE match_id = ? AND athlete_id = ? AND team_id = ?",
                matchId, req.athleteId(), req.teamId()
        );
        for (StatEntry s : req.stats()) {
            jdbcTemplate.update(
                    """
                    INSERT INTO athlete_match_statistics (match_id, competition_id, athlete_id, team_id, stat_type, stat_value, period_label)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    matchId, match.getCompetitionId(), req.athleteId(), req.teamId(),
                    s.statType().trim().toUpperCase(), s.statValue(), s.periodLabel()
            );
        }
        return jdbcTemplate.queryForList(
                "SELECT * FROM athlete_match_statistics WHERE match_id = ? AND athlete_id = ? ORDER BY stat_type",
                matchId, req.athleteId()
        );
    }

    private Match requireMatchWithAccess(Authentication auth, UUID matchId) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ResourceNotFoundException("Match not found"));
        requireCompetitionAccess(auth, match.getCompetitionId());
        return match;
    }

    private Match requireMatchWithAccessForUpdate(Authentication auth, UUID matchId) {
        Match match = matchRepository.findByIdForUpdate(matchId)
                .orElseThrow(() -> new ResourceNotFoundException("Match not found"));
        requireCompetitionAccess(auth, match.getCompetitionId());
        return match;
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

    private void requireTeamInFixture(UUID fixtureId, UUID teamId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fixtures WHERE id = ? AND (home_team_id = ? OR away_team_id = ?)",
                Integer.class, fixtureId, teamId, teamId);
        if (count == null || count == 0) {
            throw new BusinessRuleException("Team does not participate in this match's fixture");
        }
    }

    private String normalizeResultType(String resultType) {
        String rt = resultType.trim().toUpperCase();
        if (!RESULT_TYPES.contains(rt)) {
            throw new BusinessRuleException("Invalid resultType: " + resultType);
        }
        return rt;
    }

    private void validateWinnerConsistency(String resultType, UUID winnerTeamId, UUID fixtureId) {
        if (WINNER_REQUIRED_TYPES.contains(resultType)) {
            if (winnerTeamId == null) {
                throw new BusinessRuleException("winnerTeamId is required for resultType " + resultType);
            }
            requireTeamInFixture(fixtureId, winnerTeamId);
        } else if (winnerTeamId != null) {
            throw new BusinessRuleException("winnerTeamId must be null for resultType " + resultType);
        }
    }

    private String validateJsonObject(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return "{}";
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            if (!node.isObject()) throw new BusinessRuleException("JSON payload must be an object");
            return objectMapper.writeValueAsString(node);
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Invalid JSON payload");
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
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'MATCH', ?)",
                actorUserId, action, resourceId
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

    private MatchResponse toResponse(Match m) {
        return new MatchResponse(
                m.getId(), m.getFixtureId(), m.getCompetitionId(), m.getStatus(),
                m.getStartedAt(), m.getEndedAt(), m.getResultVerifiedAt(), m.getResultVerifiedBy(),
                m.getOperationsMetadata(), m.getCreatedAt(), m.getUpdatedAt()
        );
    }
}
