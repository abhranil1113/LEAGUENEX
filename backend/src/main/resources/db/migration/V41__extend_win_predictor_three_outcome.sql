-- LEAGUENEX V41: PredictX 3-outcome probabilities, calibration metrics, and historical query indexes

ALTER TABLE match_win_predictor_snapshots
    ADD COLUMN IF NOT EXISTS draw_prob NUMERIC(5,2) NOT NULL DEFAULT 0.00
    CHECK (draw_prob >= 0 AND draw_prob <= 100);

ALTER TABLE ml_model_runs
    ADD COLUMN IF NOT EXISTS log_loss NUMERIC(8,6),
    ADD COLUMN IF NOT EXISTS brier_score NUMERIC(8,6),
    ADD COLUMN IF NOT EXISTS model_version VARCHAR(40) NOT NULL DEFAULT 'v1';

ALTER TABLE match_win_predictor_evaluations
    ADD COLUMN IF NOT EXISTS log_loss NUMERIC(8,6);

CREATE INDEX IF NOT EXISTS idx_fixtures_teams_scheduled
    ON fixtures (home_team_id, away_team_id, scheduled_start_time DESC);
