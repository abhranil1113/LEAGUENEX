-- Password reset, rate-limit signals, and per-user preferences.
-- Email/password signup is immediately active without email verification / OTP.

CREATE TABLE password_reset_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(255) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    requested_ip INET,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (expires_at > created_at)
);
CREATE INDEX idx_password_reset_user ON password_reset_tokens (user_id, expires_at)
    WHERE consumed_at IS NULL;

CREATE TABLE login_attempts (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email          VARCHAR(320) NOT NULL,
    user_id        UUID REFERENCES users(id) ON DELETE SET NULL,
    ip_address     INET,
    user_agent     VARCHAR(500),
    success        BOOLEAN NOT NULL,
    failure_reason VARCHAR(120),
    attempted_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_login_attempts_email_time ON login_attempts (lower(email), attempted_at DESC);
CREATE INDEX idx_login_attempts_ip_time ON login_attempts (ip_address, attempted_at DESC);
CREATE INDEX idx_login_attempts_failures ON login_attempts (lower(email), attempted_at DESC)
    WHERE success = FALSE;

CREATE TABLE user_preferences (
    user_id            UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    locale             VARCHAR(10) NOT NULL DEFAULT 'en',
    timezone           VARCHAR(80) NOT NULL DEFAULT 'UTC',
    notification_email BOOLEAN NOT NULL DEFAULT TRUE,
    notification_in_app BOOLEAN NOT NULL DEFAULT TRUE,
    notification_types JSONB NOT NULL DEFAULT '{}'::jsonb,
    theme              VARCHAR(20) NOT NULL DEFAULT 'SYSTEM'
                       CHECK (theme IN ('LIGHT', 'DARK', 'SYSTEM')),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);
