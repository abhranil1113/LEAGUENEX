-- LEAGUENEX V30: Athlete Account Provisioning & Mandatory Reset, QR Identity & Access Logs,
-- Athlete Bans, Coach Announcements, Private Group Chat & Retention, and Universal Live Scorecard.

-- 1. Athlete Account Provisioning & Profile Completion
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS password_reset_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS temp_password_expires_at TIMESTAMPTZ;

ALTER TABLE athletes
    ADD COLUMN IF NOT EXISTS height_cm NUMERIC(5,2),
    ADD COLUMN IF NOT EXISTS weight_kg NUMERIC(5,2),
    ADD COLUMN IF NOT EXISTS address_line TEXT,
    ADD COLUMN IF NOT EXISTS health_conditions TEXT,
    ADD COLUMN IF NOT EXISTS health_consent BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS aadhaar_masked VARCHAR(20),
    ADD COLUMN IF NOT EXISTS pan_masked VARCHAR(20),
    ADD COLUMN IF NOT EXISTS profile_completed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS profile_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'BANNED'));

CREATE TABLE IF NOT EXISTS athlete_qr_identities (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    qr_token        VARCHAR(128) NOT NULL UNIQUE,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED')),
    expires_at      TIMESTAMPTZ NOT NULL,
    issued_by       UUID NOT NULL REFERENCES users(id),
    revoked_by      UUID REFERENCES users(id),
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_athlete_qr_athlete ON athlete_qr_identities (athlete_id, status);

CREATE TABLE IF NOT EXISTS athlete_qr_scan_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    qr_identity_id  UUID NOT NULL REFERENCES athlete_qr_identities(id) ON DELETE CASCADE,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    scanned_by      UUID REFERENCES users(id),
    scanner_role    VARCHAR(40),
    outcome         VARCHAR(30) NOT NULL,
    scanned_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS athlete_ban_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    club_id         UUID REFERENCES clubs(id),
    ban_scope       VARCHAR(30) NOT NULL CHECK (ban_scope IN ('ACCOUNT_SUSPENSION', 'CLUB_BAN', 'COMPETITION_SUSPENSION')),
    reason          TEXT NOT NULL,
    effective_from  TIMESTAMPTZ NOT NULL DEFAULT now(),
    effective_until TIMESTAMPTZ,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'EXPIRED', 'LIFTED')),
    issued_by       UUID NOT NULL REFERENCES users(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 2. Coach Announcements & Targeted Notifications
CREATE TABLE IF NOT EXISTS coach_announcements (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id         UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    coach_user_id   UUID NOT NULL REFERENCES users(id),
    title           VARCHAR(200) NOT NULL,
    message         TEXT NOT NULL,
    category        VARCHAR(40) NOT NULL DEFAULT 'GENERAL',
    priority        VARCHAR(20) NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    target_scope    VARCHAR(20) NOT NULL DEFAULT 'TEAM' CHECK (target_scope IN ('TEAM', 'INDIVIDUAL')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 3. Private Group Chat & Configurable Retention
CREATE TABLE IF NOT EXISTS chat_groups (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id         UUID REFERENCES teams(id) ON DELETE SET NULL,
    club_id         UUID REFERENCES clubs(id) ON DELETE SET NULL,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    image_url       TEXT,
    retention_days  INTEGER CHECK (retention_days IN (5, 10)),
    created_by      UUID NOT NULL REFERENCES users(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS chat_group_members (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id        UUID NOT NULL REFERENCES chat_groups(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    member_role     VARCHAR(20) NOT NULL DEFAULT 'MEMBER' CHECK (member_role IN ('ADMIN', 'MEMBER')),
    last_read_at    TIMESTAMPTZ,
    joined_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (group_id, user_id)
);

CREATE TABLE IF NOT EXISTS chat_messages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id        UUID NOT NULL REFERENCES chat_groups(id) ON DELETE CASCADE,
    sender_user_id  UUID NOT NULL REFERENCES users(id),
    content         TEXT NOT NULL,
    attachment_file_id UUID REFERENCES file_uploads(id),
    edited_at       TIMESTAMPTZ,
    deleted_at      TIMESTAMPTZ,
    expires_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_chat_messages_group ON chat_messages (group_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_chat_messages_expiry ON chat_messages (expires_at) WHERE expires_at IS NOT NULL AND deleted_at IS NULL;

-- 4. Universal Multi-Sport Live Match Scorecard
CREATE TABLE IF NOT EXISTS live_scorecards (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id        UUID NOT NULL UNIQUE REFERENCES matches(id) ON DELETE CASCADE,
    sport_code      VARCHAR(40) NOT NULL DEFAULT 'FOOTBALL',
    status          VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
                    CHECK (status IN ('SCHEDULED', 'UPCOMING', 'LIVE', 'PAUSED', 'COMPLETED', 'ABANDONED', 'CANCELLED')),
    home_score      INTEGER NOT NULL DEFAULT 0,
    away_score      INTEGER NOT NULL DEFAULT 0,
    period_label    VARCHAR(40) DEFAULT '1st Half',
    details_json    JSONB NOT NULL DEFAULT '{}'::jsonb,
    version         INTEGER NOT NULL DEFAULT 1,
    updated_by      UUID REFERENCES users(id),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS live_score_events (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scorecard_id    UUID NOT NULL REFERENCES live_scorecards(id) ON DELETE CASCADE,
    match_id        UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    event_type      VARCHAR(60) NOT NULL,
    team_id         UUID REFERENCES teams(id),
    athlete_id      UUID REFERENCES athletes(id),
    period_label    VARCHAR(40),
    minute_mark     INTEGER,
    points_delta    INTEGER NOT NULL DEFAULT 0,
    payload_json    JSONB NOT NULL DEFAULT '{}'::jsonb,
    recorded_by     UUID NOT NULL REFERENCES users(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_live_score_events_match ON live_score_events (match_id, created_at DESC);
