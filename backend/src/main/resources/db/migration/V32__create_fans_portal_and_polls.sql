-- LEAGUENEX V32: Fans Portal (FAN role, fan_profiles, fan_follows, enhanced fan_polls & question/option voting).

INSERT INTO roles (code, name, description)
VALUES ('FAN', 'Fan', 'Public supporter account for polls, following, match centre, and notifications')
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS fan_profiles (
    user_id             UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    display_name        VARCHAR(120) NOT NULL,
    favorite_sport_id   UUID REFERENCES sports(id) ON DELETE SET NULL,
    bio                 TEXT,
    email_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    verification_token  VARCHAR(120),
    account_status      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (account_status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS fan_follows (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_type     VARCHAR(20) NOT NULL CHECK (target_type IN ('CLUB', 'TEAM', 'ATHLETE')),
    target_id       UUID NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, target_type, target_id)
);
CREATE INDEX IF NOT EXISTS idx_fan_follows_user ON fan_follows (user_id, target_type);

ALTER TABLE fan_polls
    ADD COLUMN IF NOT EXISTS title                  VARCHAR(200),
    ADD COLUMN IF NOT EXISTS description            TEXT,
    ADD COLUMN IF NOT EXISTS league_id              UUID REFERENCES leagues(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS competition_id         UUID REFERENCES competitions(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS club_id                UUID REFERENCES clubs(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS team_id                UUID REFERENCES teams(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS starts_at              TIMESTAMPTZ DEFAULT now(),
    ADD COLUMN IF NOT EXISTS status                 VARCHAR(20) NOT NULL DEFAULT 'OPEN'
                                                    CHECK (status IN ('DRAFT', 'SCHEDULED', 'OPEN', 'PAUSED', 'CLOSED', 'ARCHIVED')),
    ADD COLUMN IF NOT EXISTS visible_to_fans        BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS voting_enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS public_results_visible BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS allow_multiple_choice  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS updated_at             TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE TABLE IF NOT EXISTS fan_poll_questions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    poll_id         UUID NOT NULL REFERENCES fan_polls(id) ON DELETE CASCADE,
    question_text   VARCHAR(300) NOT NULL,
    question_type   VARCHAR(20) NOT NULL DEFAULT 'SINGLE_CHOICE' CHECK (question_type IN ('SINGLE_CHOICE', 'MULTIPLE_CHOICE')),
    sort_order      INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS fan_poll_options (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id     UUID NOT NULL REFERENCES fan_poll_questions(id) ON DELETE CASCADE,
    option_text     VARCHAR(160) NOT NULL,
    sort_order      INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS fan_poll_question_votes (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    poll_id         UUID NOT NULL REFERENCES fan_polls(id) ON DELETE CASCADE,
    question_id     UUID NOT NULL REFERENCES fan_poll_questions(id) ON DELETE CASCADE,
    option_id       UUID NOT NULL REFERENCES fan_poll_options(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (poll_id, question_id, user_id, option_id)
);
CREATE INDEX IF NOT EXISTS idx_fan_poll_qvotes_poll ON fan_poll_question_votes (poll_id, question_id, option_id);
