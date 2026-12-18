-- LEAGUENEX V37: Section 4 — Advanced Fan Engagement (Loyalty, Prediction Contests, Fan Communities)

CREATE TABLE IF NOT EXISTS fan_loyalty_accounts (
    user_id        UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    points_balance BIGINT NOT NULL DEFAULT 0 CHECK (points_balance >= 0),
    lifetime_earned BIGINT NOT NULL DEFAULT 0,
    tier           VARCHAR(30) NOT NULL DEFAULT 'BRONZE',
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS fan_loyalty_transactions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    tx_type         VARCHAR(20) NOT NULL CHECK (tx_type IN ('EARN', 'REDEEM', 'ADJUST')),
    points          BIGINT NOT NULL,
    reason          VARCHAR(160) NOT NULL,
    reference_key   VARCHAR(120) UNIQUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS fan_prediction_contests (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id         UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    league_id        UUID REFERENCES leagues(id) ON DELETE SET NULL,
    title            VARCHAR(160) NOT NULL,
    deadline_at      TIMESTAMPTZ NOT NULL,
    points_reward    INTEGER NOT NULL DEFAULT 50,
    status           VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'LOCKED', 'SETTLED')),
    created_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS fan_prediction_entries (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    contest_id       UUID NOT NULL REFERENCES fan_prediction_contests(id) ON DELETE CASCADE,
    user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    predicted_winner VARCHAR(20) NOT NULL CHECK (predicted_winner IN ('HOME', 'AWAY', 'DRAW')),
    predicted_home_score INTEGER,
    predicted_away_score INTEGER,
    points_awarded   INTEGER NOT NULL DEFAULT 0,
    is_correct       BOOLEAN,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (contest_id, user_id)
);

CREATE TABLE IF NOT EXISTS fan_communities (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id   UUID REFERENCES leagues(id) ON DELETE SET NULL,
    club_id     UUID REFERENCES clubs(id) ON DELETE SET NULL,
    name        VARCHAR(160) NOT NULL,
    description TEXT,
    is_private  BOOLEAN NOT NULL DEFAULT FALSE,
    created_by  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS fan_community_posts (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    community_id UUID NOT NULL REFERENCES fan_communities(id) ON DELETE CASCADE,
    user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title        VARCHAR(200) NOT NULL,
    body         TEXT NOT NULL,
    likes_count  INTEGER NOT NULL DEFAULT 0,
    status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'FLAGGED', 'REMOVED')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
