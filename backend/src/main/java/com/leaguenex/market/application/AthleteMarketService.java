package com.leaguenex.market.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.sql.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AthleteMarketService {

    private final JdbcTemplate jdbcTemplate;
    private final ScopedAccessService scopedAccessService;
    private final ObjectMapper objectMapper;

    public AthleteMarketService(
            JdbcTemplate jdbcTemplate,
            ScopedAccessService scopedAccessService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.scopedAccessService = scopedAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCareerTimeline(UUID athleteId) {
        List<Map<String, Object>> contracts = jdbcTemplate.queryForList(
                "SELECT pc.*, c.name AS club_name FROM player_contracts pc JOIN clubs c ON c.id = pc.club_id WHERE pc.athlete_id = ? ORDER BY pc.start_date DESC",
                athleteId);
        List<Map<String, Object>> transfers = jdbcTemplate.queryForList(
                "SELECT * FROM player_transfers WHERE athlete_id = ? ORDER BY created_at DESC", athleteId);
        return Map.of("athleteId", athleteId, "contracts", contracts, "transfers", transfers);
    }

    @Transactional
    public Map<String, Object> getExplainableValuation(UUID athleteId) {
        List<Map<String, Object>> stats = jdbcTemplate.queryForList(
                "SELECT COALESCE(SUM(matches_played), 0) AS matches, COALESCE(SUM(goals_or_points), 0) AS goals, COALESCE(SUM(assists), 0) AS assists FROM athlete_competition_statistics WHERE athlete_id = ?",
                athleteId);
        long matches = ((Number) stats.get(0).get("matches")).longValue();
        long goals = ((Number) stats.get(0).get("goals")).longValue();
        long assists = ((Number) stats.get(0).get("assists")).longValue();

        BigDecimal base = BigDecimal.valueOf(250000);
        BigDecimal perf = BigDecimal.valueOf(goals * 25000L + assists * 15000L + matches * 5000L);
        BigDecimal estimated = base.add(perf);
        List<String> factors = List.of(
                "Base market baseline: 250000 INR",
                "Verified competition output: " + goals + " goals/pts, " + assists + " assists in " + matches + " matches",
                "Explainable model estimate (not a guaranteed market price)");

        return jdbcTemplate.queryForMap(
                "INSERT INTO athlete_market_valuations (athlete_id, estimated_value, factors_json) VALUES (?, ?, ?::jsonb) RETURNING *",
                athleteId, estimated, toJson(factors));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getContractExpiryAlerts(UUID athleteId) {
        return jdbcTemplate.queryForList(
                "SELECT id, club_id, end_date, status FROM player_contracts WHERE athlete_id = ? AND status = 'ACTIVE' AND end_date <= current_date + interval '60 days' ORDER BY end_date ASC",
                athleteId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSalaryComparison(UUID athleteId) {
        List<Map<String, Object>> mySalaries = jdbcTemplate.queryForList(
                "SELECT salary_amount, currency, start_date, end_date FROM player_contracts WHERE athlete_id = ? ORDER BY start_date DESC",
                athleteId);
        BigDecimal marketAvg = jdbcTemplate.queryForObject(
                "SELECT COALESCE(AVG(salary_amount), 0) FROM player_contracts WHERE status = 'ACTIVE'", BigDecimal.class);
        return Map.of("athleteId", athleteId, "contracts", mySalaries,
                "activeMarketAverage", marketAvg != null ? marketAvg : BigDecimal.ZERO);
    }

    @Transactional
    public Map<String, Object> createContractProposal(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO contract_renewal_proposals (contract_id, athlete_id, club_id, proposed_salary, proposed_end_date, proposed_by) VALUES (?, ?, ?, ?, ?, ?) RETURNING *",
                body.get("contractId") != null ? UUID.fromString(String.valueOf(body.get("contractId"))) : null,
                UUID.fromString(String.valueOf(body.get("athleteId"))),
                UUID.fromString(String.valueOf(body.get("clubId"))),
                new BigDecimal(String.valueOf(body.get("proposedSalary"))),
                Date.valueOf(String.valueOf(body.get("proposedEndDate"))),
                userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getContractProposal(UUID id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM contract_renewal_proposals WHERE id = ?", id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Contract proposal not found");
        return rows.get(0);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> checkTransferEligibility(Map<String, Object> body) {
        UUID athleteId = UUID.fromString(String.valueOf(body.get("athleteId")));
        UUID leagueId = body.get("leagueId") != null ? UUID.fromString(String.valueOf(body.get("leagueId"))) : null;

        List<String> blockers = new ArrayList<>();
        Long activeSuspensions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suspensions WHERE athlete_id = ? AND status = 'ACTIVE'", Long.class, athleteId);
        if (activeSuspensions != null && activeSuspensions > 0) {
            blockers.add("Athlete has " + activeSuspensions + " active disciplinary suspension(s)");
        }
        if (leagueId != null) {
            Long openWindows = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM transfer_windows WHERE league_id = ? AND now() BETWEEN starts_at AND ends_at",
                    Long.class, leagueId);
            if (openWindows == null || openWindows == 0) {
                blockers.add("No active transfer window open for target league");
            }
        }
        Long activeContracts = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM player_contracts WHERE athlete_id = ? AND status = 'ACTIVE'", Long.class, athleteId);
        return Map.of(
                "athleteId", athleteId,
                "eligible", blockers.isEmpty(),
                "activeContracts", activeContracts != null ? activeContracts : 0L,
                "blockers", blockers);
    }

    @Transactional
    public Map<String, Object> createNegotiation(Authentication auth, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        return jdbcTemplate.queryForMap(
                "INSERT INTO transfer_negotiations (athlete_id, from_club_id, to_club_id, initiated_by) VALUES (?, ?, ?, ?) RETURNING *",
                UUID.fromString(String.valueOf(body.get("athleteId"))),
                body.get("fromClubId") != null ? UUID.fromString(String.valueOf(body.get("fromClubId"))) : null,
                UUID.fromString(String.valueOf(body.get("toClubId"))),
                userId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getNegotiation(UUID id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM transfer_negotiations WHERE id = ?", id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("Transfer negotiation not found");
        List<Map<String, Object>> offers = jdbcTemplate.queryForList(
                "SELECT * FROM transfer_offers WHERE negotiation_id = ? ORDER BY created_at DESC", id);
        return Map.of("negotiation", rows.get(0), "offers", offers);
    }

    @Transactional
    public Map<String, Object> submitOffer(Authentication auth, UUID negotiationId, Map<String, Object> body) {
        UUID userId = scopedAccessService.currentUserId(auth);
        Map<String, Object> offer = jdbcTemplate.queryForMap(
                "INSERT INTO transfer_offers (negotiation_id, offered_by_club_id, transfer_fee, proposed_salary) VALUES (?, ?, ?, ?) RETURNING *",
                negotiationId,
                UUID.fromString(String.valueOf(body.get("offeredByClubId"))),
                new BigDecimal(String.valueOf(body.get("transferFee"))),
                new BigDecimal(String.valueOf(body.get("proposedSalary"))));
        jdbcTemplate.update(
                "INSERT INTO transfer_offer_history (offer_id, actor_user_id, action, notes) VALUES (?, ?, 'OFFER_SUBMITTED', ?)",
                offer.get("id"), userId, body.get("notes"));
        return offer;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDemandAnalytics(UUID athleteId) {
        Long shortlists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM scouting_shortlist_items WHERE athlete_id = ?", Long.class, athleteId);
        Long negotiations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transfer_negotiations WHERE athlete_id = ? AND status = 'OPEN'", Long.class, athleteId);
        return Map.of(
                "athleteId", athleteId,
                "shortlistAppearances", shortlists != null ? shortlists : 0L,
                "openNegotiations", negotiations != null ? negotiations : 0L);
    }

    @Transactional
    public Map<String, Object> registerAgent(Map<String, Object> body) {
        BigDecimal comm = body.get("commissionPercent") != null
                ? new BigDecimal(String.valueOf(body.get("commissionPercent"))) : BigDecimal.valueOf(5.0);
        return jdbcTemplate.queryForMap(
                "INSERT INTO athlete_agent_relationships (athlete_id, agent_user_id, commission_percent) VALUES (?, ?, ?) ON CONFLICT (athlete_id, agent_user_id) DO UPDATE SET commission_percent = EXCLUDED.commission_percent, active = true RETURNING *",
                UUID.fromString(String.valueOf(body.get("athleteId"))),
                UUID.fromString(String.valueOf(body.get("agentUserId"))),
                comm);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAgentAthletes(UUID agentUserId) {
        return jdbcTemplate.queryForList(
                "SELECT aar.*, a.first_name, a.last_name FROM athlete_agent_relationships aar JOIN athletes a ON a.id = aar.athlete_id WHERE aar.agent_user_id = ? AND aar.active = true",
                agentUserId);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }
}
