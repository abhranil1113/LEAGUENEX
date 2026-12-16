package com.leaguenex.discipline.infrastructure;

import com.leaguenex.discipline.domain.DisciplinaryCase;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DisciplinaryCaseRepository
        extends JpaRepository<DisciplinaryCase, UUID>, JpaSpecificationExecutor<DisciplinaryCase> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT dc FROM DisciplinaryCase dc WHERE dc.id = :id")
    Optional<DisciplinaryCase> findByIdForUpdate(@Param("id") UUID id);
}
