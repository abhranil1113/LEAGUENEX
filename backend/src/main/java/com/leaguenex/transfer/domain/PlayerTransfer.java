package com.leaguenex.transfer.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "player_transfers")
public class PlayerTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "athlete_id", nullable = false)
    private UUID athleteId;

    @Column(name = "from_team_id", nullable = false)
    private UUID fromTeamId;

    @Column(name = "to_team_id", nullable = false)
    private UUID toTeamId;

    @Column(name = "sport_id", nullable = false)
    private UUID sportId;

    @Column(name = "transfer_window", length = 100)
    private String transferWindow;

    @Column(name = "transfer_window_id")
    private UUID transferWindowId;

    @Column(name = "transfer_type", nullable = false, length = 20)
    private String transferType = "PERMANENT";

    @Column(nullable = false, length = 20)
    private String status = "REQUESTED";

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "proposed_start_date")
    private LocalDate proposedStartDate;

    @Column(name = "proposed_end_date")
    private LocalDate proposedEndDate;

    @Column(name = "transfer_fee", precision = 14, scale = 2)
    private BigDecimal transferFee;

    @Column(length = 3)
    private String currency;

    @Column(columnDefinition = "text")
    private String notes;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getAthleteId() { return athleteId; }
    public void setAthleteId(UUID athleteId) { this.athleteId = athleteId; }
    public UUID getFromTeamId() { return fromTeamId; }
    public void setFromTeamId(UUID fromTeamId) { this.fromTeamId = fromTeamId; }
    public UUID getToTeamId() { return toTeamId; }
    public void setToTeamId(UUID toTeamId) { this.toTeamId = toTeamId; }
    public UUID getSportId() { return sportId; }
    public void setSportId(UUID sportId) { this.sportId = sportId; }
    public String getTransferWindow() { return transferWindow; }
    public void setTransferWindow(String transferWindow) { this.transferWindow = transferWindow; }
    public UUID getTransferWindowId() { return transferWindowId; }
    public void setTransferWindowId(UUID transferWindowId) { this.transferWindowId = transferWindowId; }
    public String getTransferType() { return transferType; }
    public void setTransferType(String transferType) { this.transferType = transferType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public UUID getRequestedBy() { return requestedBy; }
    public void setRequestedBy(UUID requestedBy) { this.requestedBy = requestedBy; }
    public UUID getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(UUID reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public LocalDate getProposedStartDate() { return proposedStartDate; }
    public void setProposedStartDate(LocalDate proposedStartDate) { this.proposedStartDate = proposedStartDate; }
    public LocalDate getProposedEndDate() { return proposedEndDate; }
    public void setProposedEndDate(LocalDate proposedEndDate) { this.proposedEndDate = proposedEndDate; }
    public BigDecimal getTransferFee() { return transferFee; }
    public void setTransferFee(BigDecimal transferFee) { this.transferFee = transferFee; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
