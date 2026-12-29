-- LEAGUENEX V50: Advanced Squad & Roster Management (Squad Rules & Roster Change Requests)

CREATE TABLE IF NOT EXISTS competition_squad_rules (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id        UUID NOT NULL UNIQUE REFERENCES competitions(id) ON DELETE CASCADE,
    min_squad_size        INTEGER NOT NULL DEFAULT 11 CHECK (min_squad_size >= 1),
    max_squad_size        INTEGER NOT NULL DEFAULT 30 CHECK (max_squad_size >= min_squad_size),
    registration_deadline TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS roster_change_requests (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id      UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    athlete_id   UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    change_type  VARCHAR(30) NOT NULL CHECK (change_type IN ('ADD', 'REMOVE', 'POSITION_CHANGE')),
    reason       TEXT NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED')),
    requested_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reviewed_by  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_roster_changes_team_status ON roster_change_requests (team_id, status);
