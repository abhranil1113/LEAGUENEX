package com.leaguenex.registration.infrastructure;

import com.leaguenex.registration.domain.AthleteRegistration;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AthleteRegistrationRepository
        extends JpaRepository<AthleteRegistration, UUID>, JpaSpecificationExecutor<AthleteRegistration> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM AthleteRegistration r WHERE r.id = :id")
    Optional<AthleteRegistration> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByCompetitionIdAndAthleteIdAndStatusIn(UUID competitionId, UUID athleteId, Collection<String> statuses);

    boolean existsByCompetitionIdAndTeamIdAndJerseyNumberAndStatusAndIdNot(
            UUID competitionId, UUID teamId, Integer jerseyNumber, String status, UUID id);

    boolean existsByCompetitionIdAndTeamIdAndJerseyNumberAndStatus(
            UUID competitionId, UUID teamId, Integer jerseyNumber, String status);
}
