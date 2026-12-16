CREATE TABLE match_statistics (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id       UUID NOT NULL,
    competition_id UUID NOT NULL,
    team_id        UUID NOT NULL,
    stat_type      VARCHAR(60) NOT NULL,
    stat_value     NUMERIC(14,4) NOT NULL,
    period_label   VARCHAR(40),
    recorded_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (match_id, competition_id) REFERENCES matches(id, competition_id) ON DELETE CASCADE,
    FOREIGN KEY (competition_id, team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    UNIQUE (match_id, team_id, stat_type, period_label)
);
CREATE INDEX idx_match_statistics_match ON match_statistics (match_id, stat_type);

CREATE TABLE athlete_match_statistics (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id       UUID NOT NULL,
    competition_id UUID NOT NULL,
    athlete_id     UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    team_id        UUID NOT NULL,
    stat_type      VARCHAR(60) NOT NULL,
    stat_value     NUMERIC(14,4) NOT NULL,
    period_label   VARCHAR(40),
    recorded_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (match_id, competition_id) REFERENCES matches(id, competition_id) ON DELETE CASCADE,
    FOREIGN KEY (competition_id, team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    UNIQUE (match_id, athlete_id, stat_type, period_label)
);
CREATE INDEX idx_athlete_match_stats_athlete ON athlete_match_statistics (athlete_id, match_id);

-- suspension_serving tracks which matches have been served under a suspension.
CREATE TABLE suspension_serving (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    action_id   UUID NOT NULL REFERENCES disciplinary_actions(id) ON DELETE CASCADE,
    match_id    UUID NOT NULL REFERENCES matches(id) ON DELETE RESTRICT,
    athlete_id  UUID NOT NULL REFERENCES athletes(id) ON DELETE RESTRICT,
    served      BOOLEAN NOT NULL DEFAULT FALSE,
    served_at   TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (action_id, match_id)
);
CREATE INDEX idx_suspension_serving_athlete ON suspension_serving (athlete_id, served, match_id);
CREATE INDEX idx_suspension_serving_match ON suspension_serving (match_id, served);

-- referee_match_reports: structured official reports, distinct from
-- disciplinary_cases. A report may spawn zero or more disciplinary cases.
CREATE TABLE referee_match_reports (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id         UUID NOT NULL REFERENCES matches(id) ON DELETE RESTRICT,
    official_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    report_type      VARCHAR(30) NOT NULL DEFAULT 'POST_MATCH'
                     CHECK (report_type IN ('PRE_MATCH', 'POST_MATCH', 'INCIDENT', 'ABANDONMENT')),
    summary          TEXT NOT NULL,
    incidents        JSONB NOT NULL DEFAULT '[]'::jsonb,
    submitted_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    related_case_id  UUID REFERENCES disciplinary_cases(id) ON DELETE SET NULL,
    UNIQUE (match_id, official_user_id, report_type)
);
CREATE INDEX idx_referee_reports_match ON referee_match_reports (match_id);
CREATE INDEX idx_referee_reports_official ON referee_match_reports (official_user_id, submitted_at DESC);
