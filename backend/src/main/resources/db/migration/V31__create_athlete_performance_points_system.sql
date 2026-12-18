-- LEAGUENEX V31: Athlete Performance Points, Scoring Rules, Immutable Ledger & Tournament Leaderboards.

CREATE TABLE IF NOT EXISTS athlete_scoring_policies (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sport_id        UUID NOT NULL REFERENCES sports(id) ON DELETE CASCADE,
    competition_id  UUID REFERENCES competitions(id) ON DELETE CASCADE,
    name            VARCHAR(150) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    active_version  INTEGER NOT NULL DEFAULT 1,
    effective_from  DATE,
    effective_to    DATE,
    created_by      UUID NOT NULL REFERENCES users(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_ath_scoring_policy_comp ON athlete_scoring_policies (competition_id, sport_id, status);

CREATE TABLE IF NOT EXISTS athlete_scoring_rules (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    policy_id           UUID NOT NULL REFERENCES athlete_scoring_policies(id) ON DELETE CASCADE,
    rule_group          VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
    metric_code         VARCHAR(60) NOT NULL,
    achievement_code    VARCHAR(80) NOT NULL,
    award_strategy      VARCHAR(30) NOT NULL DEFAULT 'PER_EVENT'
                        CHECK (award_strategy IN ('PER_EVENT', 'HIGHEST_MILESTONE', 'CUMULATIVE_MILESTONE')),
    threshold_value     NUMERIC(10,2) NOT NULL DEFAULT 1,
    points_awarded      NUMERIC(10,2) NOT NULL,
    priority            INTEGER NOT NULL DEFAULT 1,
    enabled             BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS athlete_scoring_policy_versions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    policy_id           UUID NOT NULL REFERENCES athlete_scoring_policies(id) ON DELETE CASCADE,
    version_number      INTEGER NOT NULL,
    rules_snapshot_json JSONB NOT NULL,
    published_by        UUID NOT NULL REFERENCES users(id),
    published_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (policy_id, version_number)
);

CREATE TABLE IF NOT EXISTS athlete_performance_submissions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    competition_id  UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    team_id         UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    metrics_json    JSONB NOT NULL DEFAULT '{}'::jsonb,
    status          VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED'
                    CHECK (status IN ('SUBMITTED', 'VERIFIED', 'REJECTED', 'REOPENED')),
    rejection_reason TEXT,
    submitted_by    UUID NOT NULL REFERENCES users(id),
    verified_by     UUID REFERENCES users(id),
    verified_at     TIMESTAMPTZ,
    version         INTEGER NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (match_id, athlete_id)
);

CREATE TABLE IF NOT EXISTS athlete_points_ledger (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    competition_id      UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    match_id            UUID REFERENCES matches(id) ON DELETE CASCADE,
    team_id             UUID REFERENCES teams(id) ON DELETE SET NULL,
    submission_id       UUID REFERENCES athlete_performance_submissions(id) ON DELETE SET NULL,
    policy_id           UUID REFERENCES athlete_scoring_policies(id) ON DELETE SET NULL,
    policy_version      INTEGER NOT NULL DEFAULT 1,
    rule_id             UUID REFERENCES athlete_scoring_rules(id) ON DELETE SET NULL,
    achievement_code    VARCHAR(80) NOT NULL,
    points_awarded      NUMERIC(10,2) NOT NULL,
    entry_type          VARCHAR(20) NOT NULL DEFAULT 'AWARD' CHECK (entry_type IN ('AWARD', 'REVERSAL', 'MANUAL_ADJUSTMENT')),
    reason              TEXT,
    idempotency_key     VARCHAR(200) NOT NULL UNIQUE,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_ath_points_ledger_ath ON athlete_points_ledger (athlete_id, competition_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ath_points_ledger_comp ON athlete_points_ledger (competition_id, points_awarded);
