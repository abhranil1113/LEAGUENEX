package com.leaguenex.competition.infrastructure;

import com.leaguenex.competition.domain.Competition;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompetitionRepository
        extends JpaRepository<Competition, UUID>, JpaSpecificationExecutor<Competition> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Competition c WHERE c.id = :id")
    Optional<Competition> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByLeagueIdAndSeasonIdAndName(UUID leagueId, UUID seasonId, String name);
    boolean existsByLeagueIdAndSeasonIdAndNameAndIdNot(UUID leagueId, UUID seasonId, String name, UUID id);
}
