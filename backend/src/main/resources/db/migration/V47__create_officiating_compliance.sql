-- LEAGUENEX V47: Advanced Officiating & Compliance (Conflict Declarations & Appeal Deadline Rules)

CREATE TABLE IF NOT EXISTS referee_conflict_declarations (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id          UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    referee_user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    club_id            UUID REFERENCES clubs(id) ON DELETE CASCADE,
    conflict_type      VARCHAR(40) NOT NULL DEFAULT 'CLUB_AFFILIATION',
    description        TEXT NOT NULL,
    severity           VARCHAR(20) NOT NULL DEFAULT 'HIGH' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    review_status      VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (review_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    reviewed_by        UUID REFERENCES users(id) ON DELETE SET NULL,
    resolution_remarks TEXT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_ref_conflicts_league_ref ON referee_conflict_declarations (league_id, referee_user_id);

CREATE TABLE IF NOT EXISTS appeal_deadline_rules (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id        UUID NOT NULL UNIQUE REFERENCES competitions(id) ON DELETE CASCADE,
    appeal_window_days    INTEGER NOT NULL DEFAULT 7 CHECK (appeal_window_days >= 1 AND appeal_window_days <= 90),
    reminder_hours_before INTEGER NOT NULL DEFAULT 24 CHECK (reminder_hours_before >= 1),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);
