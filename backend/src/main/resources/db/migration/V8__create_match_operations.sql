CREATE TABLE matches (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fixture_id      UUID NOT NULL UNIQUE REFERENCES fixtures(id) ON DELETE RESTRICT,
    competition_id  UUID NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED'
                    CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'HALFTIME', 'SUSPENDED', 'COMPLETED', 'ABANDONED', 'VOID')),
    started_at      TIMESTAMPTZ,
    ended_at        TIMESTAMPTZ,
    result_verified_at TIMESTAMPTZ,
    result_verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    operations_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (ended_at IS NULL OR started_at IS NULL OR ended_at >= started_at),
    FOREIGN KEY (fixture_id, competition_id) REFERENCES fixtures(id, competition_id) ON DELETE RESTRICT,
    UNIQUE (id, competition_id)
);
CREATE INDEX idx_matches_competition_status ON matches (competition_id, status);

CREATE TABLE match_officials (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    official_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    official_role   VARCHAR(40) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (match_id, official_user_id, official_role)
);

CREATE TABLE match_lineups (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL,
    competition_id  UUID NOT NULL,
    team_id         UUID NOT NULL,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    jersey_number   INTEGER CHECK (jersey_number IS NULL OR jersey_number BETWEEN 0 AND 999),
    lineup_role     VARCHAR(30) NOT NULL DEFAULT 'STARTER'
                    CHECK (lineup_role IN ('STARTER', 'SUBSTITUTE', 'RESERVE')),
    is_captain      BOOLEAN NOT NULL DEFAULT FALSE,
    selected_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (match_id, competition_id) REFERENCES matches(id, competition_id) ON DELETE CASCADE,
    FOREIGN KEY (competition_id, team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    UNIQUE (match_id, team_id, athlete_id)
);
CREATE UNIQUE INDEX uq_match_lineup_jersey ON match_lineups (match_id, team_id, jersey_number)
    WHERE jersey_number IS NOT NULL;
CREATE INDEX idx_match_lineups_athlete ON match_lineups (athlete_id, match_id);

-- match_events is the append-only event ledger.
-- Corrections are appended as new events that reference the reversed one,
-- via reversed_at / reversed_by / reversal_reason columns added in V19.
CREATE TABLE match_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL,
    competition_id  UUID NOT NULL,
    sequence_number INTEGER NOT NULL CHECK (sequence_number > 0),
    event_type      VARCHAR(60) NOT NULL,
    period_label    VARCHAR(40),
    elapsed_seconds INTEGER CHECK (elapsed_seconds IS NULL OR elapsed_seconds >= 0),
    team_id         UUID,
    athlete_id      UUID REFERENCES athletes(id) ON DELETE SET NULL,
    related_athlete_id UUID REFERENCES athletes(id) ON DELETE SET NULL,
    event_data      JSONB NOT NULL DEFAULT '{}'::jsonb,
    recorded_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    occurred_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (match_id, competition_id) REFERENCES matches(id, competition_id) ON DELETE CASCADE,
    FOREIGN KEY (competition_id, team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    UNIQUE (match_id, sequence_number)
);
CREATE INDEX idx_match_events_match_time ON match_events (match_id, sequence_number);
CREATE INDEX idx_match_events_type ON match_events (event_type, occurred_at);

CREATE TABLE match_results (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL UNIQUE,
    competition_id  UUID NOT NULL,
    home_score      NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (home_score >= 0),
    away_score      NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (away_score >= 0),
    result_type     VARCHAR(30) NOT NULL
                    CHECK (result_type IN ('HOME_WIN', 'AWAY_WIN', 'DRAW', 'TIE', 'NO_RESULT', 'ABANDONED', 'FORFEIT')),
    winner_team_id  UUID,
    result_details  JSONB NOT NULL DEFAULT '{}'::jsonb,
    submitted_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    submitted_by    UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at     TIMESTAMPTZ,
    verified_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    FOREIGN KEY (match_id, competition_id) REFERENCES matches(id, competition_id) ON DELETE CASCADE,
    FOREIGN KEY (competition_id, winner_team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    CHECK ((result_type IN ('HOME_WIN', 'AWAY_WIN', 'FORFEIT') AND winner_team_id IS NOT NULL)
        OR (result_type IN ('DRAW', 'TIE', 'NO_RESULT', 'ABANDONED') AND winner_team_id IS NULL))
);
CREATE INDEX idx_match_results_verification ON match_results (verified_at, submitted_at);
