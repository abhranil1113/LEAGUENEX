package com.leaguenex.fixture.infrastructure;

import com.leaguenex.fixture.domain.Fixture;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FixtureRepository extends JpaRepository<Fixture, UUID>, JpaSpecificationExecutor<Fixture> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Fixture f WHERE f.id = :id")
    Optional<Fixture> findByIdForUpdate(@Param("id") UUID id);
}
