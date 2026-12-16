package com.leaguenex.club.infrastructure;

import com.leaguenex.club.domain.Team;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, UUID> {
    Page<Team> findByClubId(UUID clubId, Pageable pageable);
    boolean existsByClubIdAndSportIdAndName(UUID clubId, UUID sportId, String name);
    boolean existsByClubIdAndSportIdAndNameAndIdNot(UUID clubId, UUID sportId, String name, UUID id);
}
