package com.leaguenex.transfer.infrastructure;

import com.leaguenex.transfer.domain.PlayerTransfer;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerTransferRepository
        extends JpaRepository<PlayerTransfer, UUID>, JpaSpecificationExecutor<PlayerTransfer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PlayerTransfer t WHERE t.id = :id")
    Optional<PlayerTransfer> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByAthleteIdAndStatusIn(UUID athleteId, Collection<String> statuses);
}
