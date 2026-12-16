-- Adds structured transfer windows, cross-sport validation, and a
-- state-transition ledger distinct from transfer_approvals.

CREATE TABLE transfer_windows (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id   UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    season_id   UUID REFERENCES seasons(id) ON DELETE CASCADE,
    name        VARCHAR(120) NOT NULL,
    window_type VARCHAR(20) NOT NULL DEFAULT 'PERMANENT'
                CHECK (window_type IN ('PERMANENT', 'LOAN', 'EMERGENCY', 'FREE_AGENT')),
    starts_at   TIMESTAMPTZ NOT NULL,
    ends_at     TIMESTAMPTZ NOT NULL,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at),
    UNIQUE (league_id, season_id, name)
);
CREATE INDEX idx_transfer_windows_lookup ON transfer_windows (league_id, starts_at, ends_at)
    WHERE is_active = TRUE;

-- Add sport_id to player_transfers, backfill from team, and enforce same-sport FKs.
ALTER TABLE player_transfers ADD COLUMN sport_id UUID REFERENCES sports(id) ON DELETE RESTRICT;
UPDATE player_transfers pt
   SET sport_id = t.sport_id
  FROM teams t
 WHERE t.id = pt.from_team_id;
ALTER TABLE player_transfers ALTER COLUMN sport_id SET NOT NULL;

ALTER TABLE player_transfers
    ADD CONSTRAINT fk_transfers_from_team_sport
        FOREIGN KEY (from_team_id, sport_id)
        REFERENCES teams(id, sport_id) ON DELETE RESTRICT;
ALTER TABLE player_transfers
    ADD CONSTRAINT fk_transfers_to_team_sport
        FOREIGN KEY (to_team_id, sport_id)
        REFERENCES teams(id, sport_id) ON DELETE RESTRICT;
CREATE INDEX idx_transfers_sport ON player_transfers (sport_id, status);

-- Replace free-text transfer_window with FK
ALTER TABLE player_transfers
    ADD COLUMN transfer_window_id UUID REFERENCES transfer_windows(id) ON DELETE SET NULL;
CREATE INDEX idx_transfers_window ON player_transfers (transfer_window_id);

-- transfer_history: one row per state transition (system-level ledger).
-- transfer_approvals remains the human-action ledger.
CREATE TABLE transfer_history (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transfer_id  UUID NOT NULL REFERENCES player_transfers(id) ON DELETE CASCADE,
    from_status  VARCHAR(20),
    to_status    VARCHAR(20) NOT NULL,
    reason       TEXT,
    changed_by   UUID REFERENCES users(id) ON DELETE SET NULL,
    changed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    metadata     JSONB NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX idx_transfer_history_transfer ON transfer_history (transfer_id, changed_at DESC);
