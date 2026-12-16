package com.leaguenex.standings.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class StandingsDtos {

    private StandingsDtos() {}

    public record StandingRowResponse(
            UUID competitionId,
            UUID teamId,
            String teamName,
            UUID groupId,
            int played,
            int won,
            int drawn,
            int lost,
            BigDecimal points,
            BigDecimal scoreFor,
            BigDecimal scoreAgainst,
            BigDecimal scoreDifference,
            BigDecimal netRunRate,
            Integer rankPosition,
            long calculationVersion,
            Instant updatedAt,
            Instant sourceMaxVerifiedAt
    ) {}

    public record RecalculateResponse(
            UUID competitionId,
            long calculationVersion,
            int teamsRanked,
            List<StandingRowResponse> standings
    ) {}

    public record AthleteRankingResponse(
            UUID id,
            UUID competitionId,
            UUID athleteId,
            String firstName,
            String lastName,
            String rankingType,
            int rankPosition,
            BigDecimal rankingScore,
            String rankingDetails,
            Instant calculatedAt
    ) {}

    public record TeamRankingResponse(
            UUID id,
            UUID competitionId,
            UUID teamId,
            String teamName,
            String rankingType,
            int rankPosition,
            BigDecimal rankingScore,
            String rankingDetails,
            Instant calculatedAt
    ) {}
}
