package com.leaguenex.league.infrastructure;

import com.leaguenex.league.domain.TransferWindow;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferWindowRepository extends JpaRepository<TransferWindow, UUID> {
    Page<TransferWindow> findByLeagueId(UUID leagueId, Pageable pageable);
    Optional<TransferWindow> findByIdAndLeagueId(UUID id, UUID leagueId);
    boolean existsByLeagueIdAndSeasonIdAndName(UUID leagueId, UUID seasonId, String name);
    boolean existsByLeagueIdAndSeasonIdAndNameAndIdNot(UUID leagueId, UUID seasonId, String name, UUID id);
}
