package com.leaguenex.competition.infrastructure;

import com.leaguenex.competition.domain.CompetitionFormat;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompetitionFormatRepository
        extends JpaRepository<CompetitionFormat, UUID>, JpaSpecificationExecutor<CompetitionFormat> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cf FROM CompetitionFormat cf WHERE cf.id = :id")
    Optional<CompetitionFormat> findByIdForUpdate(@Param("id") UUID id);

    boolean existsBySportIdAndCode(UUID sportId, String code);
    boolean existsBySportIdAndCodeAndIdNot(UUID sportId, String code, UUID id);
}
