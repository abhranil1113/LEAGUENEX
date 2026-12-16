package com.leaguenex.league.infrastructure;

import com.leaguenex.league.domain.Season;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeasonRepository extends JpaRepository<Season, UUID> {
    Page<Season> findByLeagueId(UUID leagueId, Pageable pageable);
    Optional<Season> findByIdAndLeagueId(UUID id, UUID leagueId);
    boolean existsByLeagueIdAndName(UUID leagueId, String name);
    boolean existsByLeagueIdAndNameAndIdNot(UUID leagueId, String name, UUID id);
}
