CREATE TABLE competitions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id       UUID NOT NULL,
    season_id       UUID NOT NULL,
    sport_id        UUID NOT NULL,
    name            VARCHAR(180) NOT NULL,
    competition_type VARCHAR(30) NOT NULL DEFAULT 'LEAGUE'
                    CHECK (competition_type IN ('LEAGUE', 'CUP', 'TOURNAMENT', 'FRIENDLY', 'CHAMPIONSHIP')),
    format          VARCHAR(30) NOT NULL
                    CHECK (format IN ('ROUND_ROBIN', 'KNOCKOUT', 'GROUP_AND_KNOCKOUT', 'BEST_OF_SERIES', 'CUSTOM')),
    ruleset_id      UUID,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                    CHECK (status IN ('DRAFT', 'REGISTRATION_OPEN', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    start_date      DATE,
    end_date        DATE,
    configuration   JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_date IS NULL OR start_date IS NULL OR end_date >= start_date),
    FOREIGN KEY (league_id, sport_id) REFERENCES leagues(id, sport_id) ON DELETE RESTRICT,
    FOREIGN KEY (season_id, league_id) REFERENCES seasons(id, league_id) ON DELETE RESTRICT,
    FOREIGN KEY (ruleset_id, sport_id) REFERENCES sport_rulesets(id, sport_id) ON DELETE RESTRICT,
    UNIQUE (league_id, season_id, name),
    UNIQUE (id, sport_id)
);
CREATE INDEX idx_competitions_season_status ON competitions (season_id, status);

CREATE TABLE competition_stages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    name            VARCHAR(120) NOT NULL,
    stage_type      VARCHAR(30) NOT NULL
                    CHECK (stage_type IN ('LEAGUE', 'GROUP', 'ROUND_OF_32', 'ROUND_OF_16', 'QUARTER_FINAL', 'SEMI_FINAL', 'FINAL', 'PLACEMENT', 'CUSTOM')),
    sequence_number INTEGER NOT NULL CHECK (sequence_number > 0),
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    configuration   JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (competition_id, sequence_number),
    UNIQUE (id, competition_id)
);

CREATE TABLE competition_groups (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL,
    stage_id        UUID NOT NULL,
    name            VARCHAR(100) NOT NULL,
    sequence_number INTEGER,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (stage_id, competition_id) REFERENCES competition_stages(id, competition_id) ON DELETE CASCADE,
    UNIQUE (competition_id, stage_id, name),
    UNIQUE (id, competition_id)
);

CREATE TABLE competition_teams (
    competition_id  UUID NOT NULL,
    team_id         UUID NOT NULL,
    sport_id        UUID NOT NULL,
    group_id        UUID,
    registration_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED'
                        CHECK (registration_status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    seed_number     INTEGER CHECK (seed_number IS NULL OR seed_number > 0),
    registered_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (competition_id, team_id),
    FOREIGN KEY (competition_id, sport_id) REFERENCES competitions(id, sport_id) ON DELETE CASCADE,
    FOREIGN KEY (team_id, sport_id) REFERENCES teams(id, sport_id) ON DELETE RESTRICT,
    FOREIGN KEY (group_id, competition_id) REFERENCES competition_groups(id, competition_id) ON DELETE RESTRICT
);
CREATE INDEX idx_competition_teams_team ON competition_teams (team_id);

CREATE TABLE athlete_registrations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL,
    team_id         UUID NOT NULL,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    jersey_number   INTEGER CHECK (jersey_number IS NULL OR jersey_number BETWEEN 0 AND 999),
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'EXPIRED')),
    submitted_by    UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    submitted_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    reviewed_at     TIMESTAMPTZ,
    review_note     TEXT,
    FOREIGN KEY (competition_id, team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT
);
-- A player can have only one pending/approved team registration in a competition.
CREATE UNIQUE INDEX uq_active_athlete_competition_registration
    ON athlete_registrations (competition_id, athlete_id)
    WHERE status IN ('PENDING', 'APPROVED');
CREATE UNIQUE INDEX uq_active_team_jersey_number
    ON athlete_registrations (competition_id, team_id, jersey_number)
    WHERE status = 'APPROVED' AND jersey_number IS NOT NULL;
CREATE INDEX idx_registrations_team_status ON athlete_registrations (team_id, status);

CREATE TABLE registration_approvals (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    registration_id UUID NOT NULL REFERENCES athlete_registrations(id) ON DELETE CASCADE,
    action          VARCHAR(30) NOT NULL
                    CHECK (action IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'CHANGES_REQUESTED', 'WITHDRAWN')),
    action_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    comments        TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_registration_approvals_registration ON registration_approvals (registration_id, created_at);

CREATE TABLE player_contracts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    team_id         UUID NOT NULL REFERENCES teams(id) ON DELETE RESTRICT,
    contract_number VARCHAR(80) NOT NULL UNIQUE,
    start_date      DATE NOT NULL,
    end_date        DATE,
    contract_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                    CHECK (contract_status IN ('DRAFT', 'ACTIVE', 'EXPIRED', 'TERMINATED', 'VOID')),
    compensation_amount NUMERIC(14,2) CHECK (compensation_amount IS NULL OR compensation_amount >= 0),
    currency        CHAR(3),
    document_storage_key VARCHAR(500),
    created_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_date IS NULL OR end_date >= start_date),
    CHECK (compensation_amount IS NULL OR currency IS NOT NULL)
);
CREATE INDEX idx_player_contracts_athlete ON player_contracts (athlete_id, contract_status);
CREATE INDEX idx_player_contracts_team ON player_contracts (team_id, contract_status);
