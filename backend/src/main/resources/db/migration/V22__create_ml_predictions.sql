-- LEAGUENEX V22: AI/ML Prediction Models, Evaluation Metrics (Precision/Recall),
-- Match Predictions, and Player Performance Predictions.

CREATE TABLE ml_model_runs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    algorithm_name VARCHAR(40) NOT NULL CHECK (algorithm_name IN ('XGBOOST', 'RANDOM_FOREST', 'KMEANS')),
    task_type VARCHAR(40) NOT NULL CHECK (task_type IN ('MATCH_OUTCOME', 'PLAYER_PERFORMANCE', 'PLAYER_CLUSTERING')),
    precision_score NUMERIC(6,4) NOT NULL,
    recall_score NUMERIC(6,4) NOT NULL,
    f1_score NUMERIC(6,4) NOT NULL,
    accuracy NUMERIC(6,4) NOT NULL,
    confusion_matrix_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    feature_importance_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    chart_image_path VARCHAR(255),
    is_champion BOOLEAN NOT NULL DEFAULT false,
    trained_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE match_predictions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    model_run_id UUID NOT NULL REFERENCES ml_model_runs(id) ON DELETE CASCADE,
    home_win_prob NUMERIC(5,4) NOT NULL,
    draw_prob NUMERIC(5,4) NOT NULL,
    away_win_prob NUMERIC(5,4) NOT NULL,
    predicted_home_score NUMERIC(5,2),
    predicted_away_score NUMERIC(5,2),
    confidence NUMERIC(5,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE player_performance_predictions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    match_id UUID REFERENCES matches(id) ON DELETE CASCADE,
    model_run_id UUID NOT NULL REFERENCES ml_model_runs(id) ON DELETE CASCADE,
    expected_primary_stat NUMERIC(6,2) NOT NULL DEFAULT 0.00,
    expected_assists NUMERIC(6,2) NOT NULL DEFAULT 0.00,
    injury_risk_score NUMERIC(5,4) NOT NULL DEFAULT 0.0000,
    cluster_label VARCHAR(40),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
