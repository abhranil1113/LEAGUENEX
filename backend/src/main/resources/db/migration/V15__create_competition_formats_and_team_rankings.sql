CREATE TABLE competition_formats (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sport_id      UUID NOT NULL REFERENCES sports(id) ON DELETE RESTRICT,
    code          VARCHAR(60) NOT NULL,
    name          VARCHAR(120) NOT NULL,
    description   TEXT,
    format_type   VARCHAR(30) NOT NULL
                  CHECK (format_type IN ('ROUND_ROBIN', 'KNOCKOUT', 'GROUP_AND_KNOCKOUT', 'BEST_OF_SERIES', 'CUSTOM')),
    format_config JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (sport_id, code)
);
CREATE INDEX idx_competition_formats_sport ON competition_formats (sport_id, is_active);

ALTER TABLE competitions
    ADD COLUMN format_id UUID REFERENCES competition_formats(id) ON DELETE SET NULL;
CREATE INDEX idx_competitions_format ON competitions (format_id);

-- team_rankings is the team-side counterpart of athlete_rankings.
CREATE TABLE team_rankings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    team_id         UUID NOT NULL,
    ranking_type    VARCHAR(60) NOT NULL,
    rank_position   INTEGER NOT NULL CHECK (rank_position > 0),
    ranking_score   NUMERIC(14,4),
    ranking_details JSONB NOT NULL DEFAULT '{}'::jsonb,
    calculated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (competition_id, team_id)
        REFERENCES competition_teams(competition_id, team_id) ON DELETE CASCADE,
    UNIQUE (competition_id, ranking_type, team_id),
    UNIQUE (competition_id, ranking_type, rank_position)
);
CREATE INDEX idx_team_rankings_lookup ON team_rankings (competition_id, ranking_type, rank_position);
