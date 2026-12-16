package com.leaguenex.sports.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sports")
public class SportController {

    private final JdbcTemplate jdbcTemplate;

    public SportController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record SportRequest(@NotBlank String code, @NotBlank String name, String description, Boolean isActive) {}
    public record SportPatchRequest(String name, String description, Boolean isActive) {}
    public record RulesetRequest(
            @NotBlank String version,
            @NotBlank String name,
            String rulesConfig,
            LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> listSports() {
        return ApiResponse.ok(jdbcTemplate.queryForList("SELECT * FROM sports ORDER BY name"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ApiResponse<Map<String, Object>> createSport(@Valid @RequestBody SportRequest req) {
        return ApiResponse.ok(jdbcTemplate.queryForMap(
                "INSERT INTO sports (code, name, description, is_active) VALUES (?, ?, ?, COALESCE(?, TRUE)) RETURNING *",
                req.code().toUpperCase(), req.name(), req.description(), req.isActive()
        ));
    }

    @GetMapping("/{sportCode}")
    public ApiResponse<Map<String, Object>> getSport(@PathVariable String sportCode) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM sports WHERE code = ?", sportCode.toUpperCase());
        if (rows.isEmpty()) throw new ResourceNotFoundException("Sport not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @PatchMapping("/{sportCode}")
    @PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
    public ApiResponse<Map<String, Object>> updateSport(@PathVariable String sportCode, @RequestBody SportPatchRequest req) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE sports
                SET name = COALESCE(?, name),
                    description = COALESCE(?, description),
                    is_active = COALESCE(?, is_active)
                WHERE code = ?
                RETURNING *
                """,
                req.name(), req.description(), req.isActive(), sportCode.toUpperCase()
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Sport not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @GetMapping("/{sportCode}/rulesets")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<List<Map<String, Object>>> listRulesets(@PathVariable String sportCode) {
        return ApiResponse.ok(jdbcTemplate.queryForList(
                """
                SELECT sr.* FROM sport_rulesets sr
                JOIN sports s ON s.id = sr.sport_id
                WHERE s.code = ?
                ORDER BY sr.created_at DESC
                """,
                sportCode.toUpperCase()
        ));
    }

    @GetMapping("/{sportCode}/rulesets/{rulesetId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<Map<String, Object>> getRuleset(@PathVariable String sportCode, @PathVariable UUID rulesetId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                SELECT sr.* FROM sport_rulesets sr
                JOIN sports s ON s.id = sr.sport_id
                WHERE s.code = ? AND sr.id = ?
                """,
                sportCode.toUpperCase(), rulesetId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Ruleset not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @PostMapping("/{sportCode}/rulesets")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Map<String, Object>> createRuleset(@PathVariable String sportCode, @Valid @RequestBody RulesetRequest req) {
        UUID sportId = findSportId(sportCode);
        return ApiResponse.ok(jdbcTemplate.queryForMap(
                """
                INSERT INTO sport_rulesets (sport_id, version, name, rules_config, effective_from, effective_to)
                VALUES (?, ?, ?, COALESCE(?::jsonb, '{}'::jsonb), ?, ?)
                RETURNING *
                """,
                sportId, req.version(), req.name(), req.rulesConfig(), req.effectiveFrom(), req.effectiveTo()
        ));
    }

    @PutMapping("/{sportCode}/rulesets/{rulesetId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ApiResponse<Map<String, Object>> updateRuleset(
            @PathVariable String sportCode,
            @PathVariable UUID rulesetId,
            @Valid @RequestBody RulesetRequest req
    ) {
        UUID sportId = findSportId(sportCode);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                """
                UPDATE sport_rulesets
                SET version = ?, name = ?, rules_config = COALESCE(?::jsonb, rules_config),
                    effective_from = ?, effective_to = ?
                WHERE id = ? AND sport_id = ?
                RETURNING *
                """,
                req.version(), req.name(), req.rulesConfig(), req.effectiveFrom(), req.effectiveTo(), rulesetId, sportId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Ruleset not found");
        return ApiResponse.ok(rows.getFirst());
    }

    @PatchMapping("/{sportCode}/rulesets/{rulesetId}/activate")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Transactional
    public ApiResponse<Void> activateRuleset(@PathVariable String sportCode, @PathVariable UUID rulesetId) {
        UUID sportId = findSportId(sportCode);
        jdbcTemplate.update("UPDATE sport_rulesets SET is_active = FALSE WHERE sport_id = ?", sportId);
        int updated = jdbcTemplate.update("UPDATE sport_rulesets SET is_active = TRUE WHERE id = ? AND sport_id = ?", rulesetId, sportId);
        if (updated == 0) throw new ResourceNotFoundException("Ruleset not found");
        return ApiResponse.okMessage("Ruleset activated");
    }

    @GetMapping("/{sportCode}/positions")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    public ApiResponse<List<String>> listPositions(@PathVariable String sportCode) {
        List<String> positions = switch (sportCode.toUpperCase()) {
            case "CRICKET" -> List.of("BATTER", "BOWLER", "ALL_ROUNDER", "WICKET_KEEPER");
            case "FOOTBALL" -> List.of("GOALKEEPER", "DEFENDER", "MIDFIELDER", "FORWARD");
            case "BASKETBALL" -> List.of("POINT_GUARD", "SHOOTING_GUARD", "SMALL_FORWARD", "POWER_FORWARD", "CENTER");
            default -> List.of();
        };
        return ApiResponse.ok(positions);
    }

    private UUID findSportId(String sportCode) {
        List<UUID> ids = jdbcTemplate.queryForList("SELECT id FROM sports WHERE code = ?", UUID.class, sportCode.toUpperCase());
        if (ids.isEmpty()) throw new ResourceNotFoundException("Sport not found");
        return ids.getFirst();
    }
}
