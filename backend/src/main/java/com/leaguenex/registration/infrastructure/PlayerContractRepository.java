package com.leaguenex.registration.infrastructure;

import com.leaguenex.registration.domain.PlayerContract;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerContractRepository
        extends JpaRepository<PlayerContract, UUID>, JpaSpecificationExecutor<PlayerContract> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM PlayerContract c WHERE c.id = :id")
    Optional<PlayerContract> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByContractNumber(String contractNumber);
    boolean existsByContractNumberAndIdNot(String contractNumber, UUID id);
}
