package com.leaguenex.standings.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.websocket.WebSocketEvents.StandingsUpdatedEvent;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.standings.dto.StandingsDtos.AthleteRankingResponse;
import com.leaguenex.standings.dto.StandingsDtos.RecalculateResponse;
import com.leaguenex.standings.dto.StandingsDtos.StandingRowResponse;
import com.leaguenex.standings.dto.StandingsDtos.TeamRankingResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StandingsService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public StandingsService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper
    ) {
        this(jdbcTemplate, scopedAccessService, objectMapper, null);
    }

    @Autowired
    public StandingsService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<StandingRowResponse> listStandings(UUID competitionId, UUID stageId, UUID groupId) {
        return jdbcTemplate.query(
                """
                SELECT cs.competition_id, cs.team_id, t.name AS team_name, ct.group_id,
                       cs.played, cs.won, cs.drawn, cs.lost, cs.points,
                       cs.score_for, cs.score_against, cs.score_difference, cs.net_run_rate,
                       cs.rank_position, cs.calculation_version, cs.updated_at, cs.source_max_verified_at
                FROM competition_standings cs
                JOIN competition_teams ct ON ct.competition_id = cs.competition_id AND ct.team_id = cs.team_id
                JOIN teams t ON t.id = cs.team_id
                WHERE (?::uuid IS NULL OR cs.competition_id = ?)
                  AND (?::uuid IS NULL OR ct.group_id = ?)
                  AND (?::uuid IS NULL OR EXISTS (
                        SELECT 1 FROM competition_groups cg WHERE cg.id = ct.group_id AND cg.stage_id = ?
                  ))
                ORDER BY cs.competition_id, cs.rank_position NULLS LAST, cs.points DESC, cs.score_difference DESC
                """,
                (rs, rowNum) -> new StandingRowResponse(
                        UUID.fromString(rs.getString("competition_id")),
                        UUID.fromString(rs.getString("team_id")),
                        rs.getString("team_name"),
                        rs.getString("group_id") != null ? UUID.fromString(rs.getString("group_id")) : null,
                        rs.getInt("played"),
                        rs.getInt("won"),
                        rs.getInt("drawn"),
                        rs.getInt("lost"),
                        rs.getBigDecimal("points"),
                        rs.getBigDecimal("score_for"),
                        rs.getBigDecimal("score_against"),
                        rs.getBigDecimal("score_difference"),
                        rs.getBigDecimal("net_run_rate"),
                        rs.getObject("rank_position", Integer.class),
                        rs.getLong("calculation_version"),
                        rs.getTimestamp("updated_at").toInstant(),
                        rs.getTimestamp("source_max_verified_at") != null ? rs.getTimestamp("source_max_verified_at").toInstant() : null
                ),
                competitionId, competitionId, groupId, groupId, stageId, stageId
        );
    }

    @Cacheable(value = "standings", key = "#competitionId")
    @Transactional(readOnly = true)
    public List<StandingRowResponse> getByCompetition(UUID competitionId) {
        Integer exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM competitions WHERE id = ?", Integer.class, competitionId);
        if (exists == null || exists == 0) {
            throw new ResourceNotFoundException("Competition not found");
        }
        return listStandings(competitionId, null, null);
    }

    @CacheEvict(value = "standings", key = "#competitionId")
    @Transactional
    public RecalculateResponse recalculate(Authentication auth, UUID competitionId, String idempotencyKey) {
        UUID actorId = scopedAccessService.currentUserId(auth);
        checkAndRecordIdempotency(actorId, idempotencyKey, "POST:/standings/" + competitionId + "/recalculate");
        requireCompetitionAccessAndLock(auth, competitionId);

        List<StandingRowResponse> computed = computeStandingsSnapshot(competitionId, null);

        Long maxVersion = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(calculation_version), 0) FROM competition_standings WHERE competition_id = ?",
                Long.class, competitionId);
        long nextVersion = (maxVersion != null ? maxVersion : 0L) + 1;

        jdbcTemplate.update("DELETE FROM competition_standings WHERE competition_id = ?", competitionId);
        for (StandingRowResponse row : computed) {
            jdbcTemplate.update(
                    """
                    INSERT INTO competition_standings (
                        competition_id, team_id, played, won, drawn, lost, points,
                        score_for, score_against, score_difference, net_run_rate,
                        rank_position, calculation_version, source_max_verified_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    competitionId, row.teamId(), row.played(), row.won(), row.drawn(), row.lost(),
                    row.points(), row.scoreFor(), row.scoreAgainst(), row.scoreDifference(), row.netRunRate(),
                    row.rankPosition(), nextVersion,
                    row.sourceMaxVerifiedAt() != null ? Timestamp.from(row.sourceMaxVerifiedAt()) : null
            );
        }

        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, 'STANDINGS_RECALCULATED', 'COMPETITION', ?)",
                actorId, competitionId
        );

        List<StandingRowResponse> persisted = listStandings(competitionId, null, null);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new StandingsUpdatedEvent(competitionId, nextVersion, persisted.size(), Instant.now()));
        }
        return new RecalculateResponse(competitionId, nextVersion, persisted.size(), persisted);
    }

    @Transactional(readOnly = true)
    public List<StandingRowResponse> getHistory(Authentication auth, UUID competitionId, Instant asOf) {
        requireCompetitionAccess(auth, competitionId);
        return computeStandingsSnapshot(competitionId, asOf);
    }

    @Transactional(readOnly = true)
    public PageResponse<AthleteRankingResponse> listAthleteRankings(
            UUID competitionId, String rankingType, Pageable pageable) {
        String type = rankingType != null ? rankingType.trim().toUpperCase() : null;
        String where = """
                FROM athlete_rankings ar
                JOIN athletes a ON a.id = ar.athlete_id
                WHERE (?::uuid IS NULL OR ar.competition_id = ?)
                  AND (?::text IS NULL OR ar.ranking_type = ?)
                """;
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + where, Long.class, competitionId, competitionId, type, type);
        long totalElements = total != null ? total : 0L;

        List<AthleteRankingResponse> content = jdbcTemplate.query(
                "SELECT ar.*, a.first_name, a.last_name " + where + " ORDER BY ar.competition_id, ar.ranking_type, ar.rank_position LIMIT ? OFFSET ?",
                (rs, rowNum) -> new AthleteRankingResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("competition_id")),
                        UUID.fromString(rs.getString("athlete_id")),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("ranking_type"),
                        rs.getInt("rank_position"),
                        rs.getBigDecimal("ranking_score"),
                        rs.getString("ranking_details"),
                        rs.getTimestamp("calculated_at").toInstant()
                ),
                competitionId, competitionId, type, type, pageable.getPageSize(), pageable.getOffset()
        );
        return PageResponse.from(new PageImpl<>(content, pageable, totalElements));
    }

    @Transactional(readOnly = true)
    public PageResponse<TeamRankingResponse> listTeamRankings(
            UUID competitionId, String rankingType, Pageable pageable) {
        String type = rankingType != null ? rankingType.trim().toUpperCase() : null;
        String where = """
                FROM team_rankings tr
                JOIN teams t ON t.id = tr.team_id
                WHERE (?::uuid IS NULL OR tr.competition_id = ?)
                  AND (?::text IS NULL OR tr.ranking_type = ?)
                """;
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + where, Long.class, competitionId, competitionId, type, type);
        long totalElements = total != null ? total : 0L;

        List<TeamRankingResponse> content = jdbcTemplate.query(
                "SELECT tr.*, t.name AS team_name " + where + " ORDER BY tr.competition_id, tr.ranking_type, tr.rank_position LIMIT ? OFFSET ?",
                (rs, rowNum) -> new TeamRankingResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("competition_id")),
                        UUID.fromString(rs.getString("team_id")),
                        rs.getString("team_name"),
                        rs.getString("ranking_type"),
                        rs.getInt("rank_position"),
                        rs.getBigDecimal("ranking_score"),
                        rs.getString("ranking_details"),
                        rs.getTimestamp("calculated_at").toInstant()
                ),
                competitionId, competitionId, type, type, pageable.getPageSize(), pageable.getOffset()
        );
        return PageResponse.from(new PageImpl<>(content, pageable, totalElements));
    }

    private List<StandingRowResponse> computeStandingsSnapshot(UUID competitionId, Instant asOf) {
        RulesetConfig rules = loadRulesetConfig(competitionId);

        List<Map<String, Object>> teams = jdbcTemplate.queryForList(
                """
                SELECT ct.team_id, t.name AS team_name, ct.group_id
                FROM competition_teams ct
                JOIN teams t ON t.id = ct.team_id
                WHERE ct.competition_id = ? AND ct.registration_status = 'APPROVED'
                """,
                competitionId
        );

        Map<UUID, TeamAccumulator> map = new LinkedHashMap<>();
        for (Map<String, Object> t : teams) {
            UUID teamId = (UUID) t.get("team_id");
            map.put(teamId, new TeamAccumulator(teamId, (String) t.get("team_name"), (UUID) t.get("group_id")));
        }

        List<Map<String, Object>> verifiedMatches = jdbcTemplate.queryForList(
                """
                SELECT f.home_team_id, f.away_team_id, mr.home_score, mr.away_score,
                       mr.result_type, mr.winner_team_id, mr.verified_at
                FROM match_results mr
                JOIN matches m ON m.id = mr.match_id
                JOIN fixtures f ON f.id = m.fixture_id
                WHERE mr.competition_id = ?
                  AND mr.verified_at IS NOT NULL
                  AND m.status <> 'VOID'
                  AND (?::timestamptz IS NULL OR mr.verified_at <= ?)
                ORDER BY mr.verified_at ASC
                """,
                competitionId,
                asOf != null ? Timestamp.from(asOf) : null,
                asOf != null ? Timestamp.from(asOf) : null
        );

        Instant maxVerifiedAt = null;
        for (Map<String, Object> mr : verifiedMatches) {
            UUID homeId = (UUID) mr.get("home_team_id");
            UUID awayId = (UUID) mr.get("away_team_id");
            BigDecimal homeScore = (BigDecimal) mr.get("home_score");
            BigDecimal awayScore = (BigDecimal) mr.get("away_score");
            String resultType = (String) mr.get("result_type");
            Instant verifiedAt = ((Timestamp) mr.get("verified_at")).toInstant();
            if (maxVerifiedAt == null || verifiedAt.isAfter(maxVerifiedAt)) {
                maxVerifiedAt = verifiedAt;
            }

            TeamAccumulator home = map.get(homeId);
            TeamAccumulator away = map.get(awayId);
            if (home == null || away == null) continue;

            home.played++;
            away.played++;
            home.scoreFor = home.scoreFor.add(homeScore);
            home.scoreAgainst = home.scoreAgainst.add(awayScore);
            away.scoreFor = away.scoreFor.add(awayScore);
            away.scoreAgainst = away.scoreAgainst.add(homeScore);

            switch (resultType) {
                case "HOME_WIN" -> {
                    home.won++;
                    away.lost++;
                    home.points = home.points.add(rules.pointsForWin);
                    away.points = away.points.add(rules.pointsForLoss);
                }
                case "AWAY_WIN" -> {
                    away.won++;
                    home.lost++;
                    away.points = away.points.add(rules.pointsForWin);
                    home.points = home.points.add(rules.pointsForLoss);
                }
                case "DRAW", "TIE", "NO_RESULT" -> {
                    home.drawn++;
                    away.drawn++;
                    BigDecimal drawPts = "NO_RESULT".equals(resultType) ? rules.pointsForNoResult : rules.pointsForDraw;
                    home.points = home.points.add(drawPts);
                    away.points = away.points.add(drawPts);
                }
                case "FORFEIT" -> {
                    UUID winnerId = (UUID) mr.get("winner_team_id");
                    if (homeId.equals(winnerId)) {
                        home.won++;
                        away.lost++;
                        home.points = home.points.add(rules.pointsForWin);
                        away.points = away.points.add(rules.pointsForLoss);
                    } else {
                        away.won++;
                        home.lost++;
                        away.points = away.points.add(rules.pointsForWin);
                        home.points = home.points.add(rules.pointsForLoss);
                    }
                }
                default -> {
                    // ABANDONED treated as draw/no-result points if counted
                    home.drawn++;
                    away.drawn++;
                    home.points = home.points.add(rules.pointsForNoResult);
                    away.points = away.points.add(rules.pointsForNoResult);
                }
            }
        }

        List<TeamAccumulator> sorted = new ArrayList<>(map.values());
        Comparator<TeamAccumulator> comparator = Comparator.comparing((TeamAccumulator a) -> a.points).reversed();
        for (String tb : rules.tieBreakers) {
            comparator = comparator.thenComparing(tieBreakerComparator(tb));
        }
        comparator = comparator.thenComparing(a -> a.teamId);
        sorted.sort(comparator);

        List<StandingRowResponse> result = new ArrayList<>(sorted.size());
        Instant now = Instant.now();
        for (int i = 0; i < sorted.size(); i++) {
            TeamAccumulator a = sorted.get(i);
            BigDecimal diff = a.scoreFor.subtract(a.scoreAgainst);
            BigDecimal nrr = "CRICKET".equals(rules.sportCode) && a.played > 0
                    ? diff.divide(BigDecimal.valueOf(a.played), 4, RoundingMode.HALF_UP)
                    : null;
            result.add(new StandingRowResponse(
                    competitionId, a.teamId, a.teamName, a.groupId,
                    a.played, a.won, a.drawn, a.lost, a.points,
                    a.scoreFor, a.scoreAgainst, diff, nrr,
                    i + 1, 1L, now, maxVerifiedAt
            ));
        }
        return result;
    }

    private Comparator<TeamAccumulator> tieBreakerComparator(String criterion) {
        return switch (criterion) {
            case "goal_difference", "point_difference", "net_run_rate" ->
                    Comparator.comparing((TeamAccumulator a) -> a.scoreFor.subtract(a.scoreAgainst)).reversed();
            case "goals_scored", "points_scored" ->
                    Comparator.comparing((TeamAccumulator a) -> a.scoreFor).reversed();
            case "wins" ->
                    Comparator.comparingInt((TeamAccumulator a) -> a.won).reversed();
            default -> Comparator.comparingInt((TeamAccumulator a) -> a.won).reversed();
        };
    }

    private RulesetConfig loadRulesetConfig(UUID competitionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT s.code AS sport_code, COALESCE(sr_comp.rules_config, sr_def.rules_config, '{}'::jsonb)::text AS rules_json
                FROM competitions c
                JOIN sports s ON s.id = c.sport_id
                LEFT JOIN sport_rulesets sr_comp ON sr_comp.id = c.ruleset_id
                LEFT JOIN sport_rulesets sr_def ON sr_def.sport_id = c.sport_id AND sr_def.is_active = TRUE
                WHERE c.id = ?
                LIMIT 1
                """,
                competitionId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Competition not found");

        String sportCode = (String) rows.getFirst().get("sport_code");
        String rulesJson = (String) rows.getFirst().get("rules_json");
        try {
            JsonNode node = objectMapper.readTree(rulesJson);
            BigDecimal win = decimalOr(node, "points_for_win", new BigDecimal("3"));
            BigDecimal draw = decimalOr(node, "points_for_draw", decimalOr(node, "points_for_tie", new BigDecimal("1")));
            BigDecimal noResult = decimalOr(node, "points_for_no_result", draw);
            BigDecimal loss = decimalOr(node, "points_for_loss", BigDecimal.ZERO);
            List<String> tieBreakers = new ArrayList<>();
            if (node.has("tie_breakers") && node.get("tie_breakers").isArray()) {
                for (JsonNode tb : node.get("tie_breakers")) {
                    tieBreakers.add(tb.asText());
                }
            } else {
                tieBreakers.add("goal_difference");
                tieBreakers.add("wins");
            }
            return new RulesetConfig(sportCode, win, draw, noResult, loss, tieBreakers);
        } catch (Exception ex) {
            return new RulesetConfig(sportCode, new BigDecimal("3"), new BigDecimal("1"), new BigDecimal("1"), BigDecimal.ZERO, List.of("goal_difference", "wins"));
        }
    }

    private BigDecimal decimalOr(JsonNode node, String field, BigDecimal fallback) {
        if (node.has(field) && !node.get(field).isNull() && node.get(field).isNumber()) {
            return node.get(field).decimalValue();
        }
        return fallback;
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

    private void requireCompetitionAccessAndLock(Authentication auth, UUID competitionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT c.league_id, l.organization_id
                FROM competitions c
                JOIN leagues l ON l.id = c.league_id
                WHERE c.id = ?
                FOR UPDATE OF c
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

    private record RulesetConfig(
            String sportCode,
            BigDecimal pointsForWin,
            BigDecimal pointsForDraw,
            BigDecimal pointsForNoResult,
            BigDecimal pointsForLoss,
            List<String> tieBreakers
    ) {}

    private static final class TeamAccumulator {
        final UUID teamId;
        final String teamName;
        final UUID groupId;
        int played = 0;
        int won = 0;
        int drawn = 0;
        int lost = 0;
        BigDecimal points = BigDecimal.ZERO;
        BigDecimal scoreFor = BigDecimal.ZERO;
        BigDecimal scoreAgainst = BigDecimal.ZERO;

        TeamAccumulator(UUID teamId, String teamName, UUID groupId) {
            this.teamId = teamId;
            this.teamName = teamName;
            this.groupId = groupId;
        }
    }
}
