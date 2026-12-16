package com.leaguenex.match.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "matches")
public class Match {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "fixture_id", nullable = false, unique = true)
    private UUID fixtureId;

    @Column(name = "competition_id", nullable = false)
    private UUID competitionId;

    @Column(nullable = false, length = 20)
    private String status = "NOT_STARTED";

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "result_verified_at")
    private Instant resultVerifiedAt;

    @Column(name = "result_verified_by")
    private UUID resultVerifiedBy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "operations_metadata", nullable = false, columnDefinition = "jsonb")
    private String operationsMetadata = "{}";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getFixtureId() { return fixtureId; }
    public void setFixtureId(UUID fixtureId) { this.fixtureId = fixtureId; }
    public UUID getCompetitionId() { return competitionId; }
    public void setCompetitionId(UUID competitionId) { this.competitionId = competitionId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
    public Instant getResultVerifiedAt() { return resultVerifiedAt; }
    public void setResultVerifiedAt(Instant resultVerifiedAt) { this.resultVerifiedAt = resultVerifiedAt; }
    public UUID getResultVerifiedBy() { return resultVerifiedBy; }
    public void setResultVerifiedBy(UUID resultVerifiedBy) { this.resultVerifiedBy = resultVerifiedBy; }
    public String getOperationsMetadata() { return operationsMetadata; }
    public void setOperationsMetadata(String operationsMetadata) { this.operationsMetadata = operationsMetadata; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
