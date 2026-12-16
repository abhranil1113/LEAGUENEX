-- Standings are maintained projections. Rebuild/recalculate them from verified match results
-- when required; do not treat them as the immutable source of match truth.
CREATE TABLE competition_standings (
    competition_id  UUID NOT NULL,
    team_id         UUID NOT NULL,
    played          INTEGER NOT NULL DEFAULT 0 CHECK (played >= 0),
    won             INTEGER NOT NULL DEFAULT 0 CHECK (won >= 0),
    drawn           INTEGER NOT NULL DEFAULT 0 CHECK (drawn >= 0),
    lost            INTEGER NOT NULL DEFAULT 0 CHECK (lost >= 0),
    points          NUMERIC(10,2) NOT NULL DEFAULT 0,
    score_for       NUMERIC(14,3) NOT NULL DEFAULT 0,
    score_against   NUMERIC(14,3) NOT NULL DEFAULT 0,
    score_difference NUMERIC(14,3) NOT NULL DEFAULT 0,
    net_run_rate    NUMERIC(10,4),
    rank_position   INTEGER CHECK (rank_position IS NULL OR rank_position > 0),
    tie_break_data  JSONB NOT NULL DEFAULT '{}'::jsonb,
    calculation_version BIGINT NOT NULL DEFAULT 1,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (competition_id, team_id),
    FOREIGN KEY (competition_id, team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE CASCADE,
    CHECK (played = won + drawn + lost)
);
CREATE INDEX idx_standings_rank ON competition_standings (competition_id, rank_position);

CREATE TABLE athlete_competition_statistics (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    team_id         UUID REFERENCES teams(id) ON DELETE SET NULL,
    appearances     INTEGER NOT NULL DEFAULT 0 CHECK (appearances >= 0),
    metrics         JSONB NOT NULL DEFAULT '{}'::jsonb,
    calculation_version BIGINT NOT NULL DEFAULT 1,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (competition_id, athlete_id)
);
CREATE INDEX idx_athlete_competition_stats_athlete ON athlete_competition_statistics (athlete_id, competition_id);

CREATE TABLE athlete_rankings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    ranking_type    VARCHAR(60) NOT NULL,
    rank_position   INTEGER NOT NULL CHECK (rank_position > 0),
    ranking_score   NUMERIC(14,4),
    ranking_details JSONB NOT NULL DEFAULT '{}'::jsonb,
    calculated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (competition_id, ranking_type, athlete_id),
    UNIQUE (competition_id, ranking_type, rank_position)
);
CREATE INDEX idx_athlete_rankings_lookup ON athlete_rankings (competition_id, ranking_type, rank_position);
