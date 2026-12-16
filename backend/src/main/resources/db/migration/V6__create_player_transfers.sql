-- NOTE: sport_id and transfer_window_id are added later in V14 via ALTER,
-- keeping V6 immutable per Flyway best practice.
CREATE TABLE player_transfers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    from_team_id    UUID NOT NULL REFERENCES teams(id) ON DELETE RESTRICT,
    to_team_id      UUID NOT NULL REFERENCES teams(id) ON DELETE RESTRICT,
    transfer_window VARCHAR(100),
    transfer_type   VARCHAR(20) NOT NULL DEFAULT 'PERMANENT'
                    CHECK (transfer_type IN ('PERMANENT', 'LOAN', 'FREE_AGENT', 'EMERGENCY')),
    status          VARCHAR(20) NOT NULL DEFAULT 'REQUESTED'
                    CHECK (status IN ('REQUESTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'CANCELLED', 'COMPLETED')),
    requested_by    UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    requested_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    reviewed_at     TIMESTAMPTZ,
    completed_at    TIMESTAMPTZ,
    proposed_start_date DATE,
    proposed_end_date   DATE,
    transfer_fee    NUMERIC(14,2) CHECK (transfer_fee IS NULL OR transfer_fee >= 0),
    currency        CHAR(3),
    notes           TEXT,
    CHECK (from_team_id <> to_team_id),
    CHECK (proposed_end_date IS NULL OR proposed_start_date IS NULL OR proposed_end_date >= proposed_start_date),
    CHECK (transfer_fee IS NULL OR currency IS NOT NULL)
);
CREATE UNIQUE INDEX uq_athlete_active_transfer ON player_transfers (athlete_id)
    WHERE status IN ('REQUESTED', 'UNDER_REVIEW', 'APPROVED');
CREATE INDEX idx_transfers_from_team ON player_transfers (from_team_id, status);
CREATE INDEX idx_transfers_to_team ON player_transfers (to_team_id, status);

CREATE TABLE transfer_approvals (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transfer_id     UUID NOT NULL REFERENCES player_transfers(id) ON DELETE CASCADE,
    action          VARCHAR(30) NOT NULL
                    CHECK (action IN ('SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'CANCELLED', 'COMPLETED', 'CHANGES_REQUESTED')),
    action_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    comments        TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_transfer_approvals_transfer ON transfer_approvals (transfer_id, created_at);
