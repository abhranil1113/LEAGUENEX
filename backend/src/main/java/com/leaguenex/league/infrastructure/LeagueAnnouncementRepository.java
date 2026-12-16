package com.leaguenex.league.infrastructure;

import com.leaguenex.league.domain.LeagueAnnouncement;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeagueAnnouncementRepository extends JpaRepository<LeagueAnnouncement, UUID> {
    Page<LeagueAnnouncement> findByLeagueId(UUID leagueId, Pageable pageable);
    Optional<LeagueAnnouncement> findByIdAndLeagueId(UUID id, UUID leagueId);
}
