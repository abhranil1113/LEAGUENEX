package com.leaguenex.league.infrastructure;

import com.leaguenex.league.domain.League;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface LeagueRepository extends JpaRepository<League, UUID>, JpaSpecificationExecutor<League> {
    boolean existsByOrganizationIdAndSlug(UUID organizationId, String slug);
    boolean existsByOrganizationIdAndSlugAndIdNot(UUID organizationId, String slug, UUID id);
}
