-- LEAGUENEX V35: Live Match Win Predictor snapshots and post-match evaluations

CREATE TABLE IF NOT EXISTS match_win_predictor_snapshots (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id           UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    stage              VARCHAR(20) NOT NULL CHECK (stage IN ('PRE_MATCH', 'LIVE', 'POST_MATCH')),
    state_hash         VARCHAR(64) NOT NULL,
    home_win_prob      NUMERIC(5,2) NOT NULL CHECK (home_win_prob >= 0 AND home_win_prob <= 100),
    away_win_prob      NUMERIC(5,2) NOT NULL CHECK (away_win_prob >= 0 AND away_win_prob <= 100),
    predicted_winner   VARCHAR(20) NOT NULL CHECK (predicted_winner IN ('HOME', 'AWAY', 'DRAW')),
    confidence_score   NUMERIC(5,2) NOT NULL DEFAULT 50.00,
    model_version      VARCHAR(40) NOT NULL DEFAULT 'baseline-logistic-v1',
    factors_json       JSONB NOT NULL DEFAULT '[]'::jsonb,
    match_situation    JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (match_id, stage, state_hash)
);
CREATE INDEX IF NOT EXISTS idx_win_pred_match_created ON match_win_predictor_snapshots (match_id, created_at DESC);

CREATE TABLE IF NOT EXISTS match_win_predictor_evaluations (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id           UUID NOT NULL UNIQUE REFERENCES matches(id) ON DELETE CASCADE,
    last_snapshot_id   UUID REFERENCES match_win_predictor_snapshots(id) ON DELETE SET NULL,
    predicted_winner   VARCHAR(20) NOT NULL,
    actual_winner      VARCHAR(20) NOT NULL,
    is_correct         BOOLEAN NOT NULL,
    brier_score        NUMERIC(6,4),
    evaluated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
