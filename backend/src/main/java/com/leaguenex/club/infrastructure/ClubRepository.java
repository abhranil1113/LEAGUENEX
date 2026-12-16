package com.leaguenex.club.infrastructure;

import com.leaguenex.club.domain.Club;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ClubRepository extends JpaRepository<Club, UUID>, JpaSpecificationExecutor<Club> {
    boolean existsByOrganizationIdAndSlug(UUID organizationId, String slug);
    boolean existsByOrganizationIdAndSlugAndIdNot(UUID organizationId, String slug, UUID id);
}
