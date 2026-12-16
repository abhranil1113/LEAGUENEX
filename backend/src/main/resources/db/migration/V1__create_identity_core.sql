-- LEAGUENEX: identity, roles, permissions and refresh-token storage.
-- PostgreSQL 13+ (gen_random_uuid() is built in on supported PostgreSQL versions).

CREATE TABLE users (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email               VARCHAR(320) NOT NULL,
    password_hash       VARCHAR(255) NOT NULL,
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100) NOT NULL,
    phone_number        VARCHAR(30),
    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'PENDING', 'SUSPENDED', 'DEACTIVATED')),
    last_login_at       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at          TIMESTAMPTZ
);
CREATE UNIQUE INDEX uq_users_email_lower ON users (lower(email)) WHERE deleted_at IS NULL;
CREATE INDEX idx_users_status ON users (status) WHERE deleted_at IS NULL;

CREATE TABLE roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(50) NOT NULL UNIQUE,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    is_system   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE permissions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE role_permissions (
    role_id       UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE refresh_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash      VARCHAR(255) NOT NULL UNIQUE,
    expires_at      TIMESTAMPTZ NOT NULL,
    revoked_at      TIMESTAMPTZ,
    replaced_by_id  UUID REFERENCES refresh_tokens(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    device_label    VARCHAR(150),
    CHECK (expires_at > created_at)
);
CREATE INDEX idx_refresh_tokens_user_active ON refresh_tokens (user_id, expires_at)
    WHERE revoked_at IS NULL;

INSERT INTO roles (code, name, description) VALUES
('SUPER_ADMIN', 'Super Administrator', 'Platform-wide administration'),
('LEAGUE_ADMIN', 'League Administrator', 'Administration within an assigned league'),
('CLUB_ADMIN', 'Club Administrator', 'Administration within an assigned club'),
('COACH', 'Coach', 'Team and athlete operations within an assigned team'),
('ATHLETE', 'Athlete', 'Athlete self-service access'),
('REFEREE', 'Referee', 'Match-official operations');

INSERT INTO permissions (code, description) VALUES
('IDENTITY_MANAGE', 'Manage platform identities and access'),
('LEAGUE_READ', 'View league information'),
('LEAGUE_WRITE', 'Create and manage leagues'),
('CLUB_READ', 'View clubs and teams'),
('CLUB_WRITE', 'Manage clubs and teams'),
('ATHLETE_READ', 'View athlete profiles'),
('ATHLETE_WRITE', 'Manage athlete profiles'),
('REGISTRATION_REVIEW', 'Review athlete registrations'),
('TRANSFER_REVIEW', 'Review player transfers'),
('COMPETITION_MANAGE', 'Manage competitions'),
('FIXTURE_MANAGE', 'Manage fixtures and schedules'),
('MATCH_OPERATE', 'Record match operations'),
('RESULT_VERIFY', 'Verify official match results'),
('DISCIPLINE_MANAGE', 'Manage disciplinary cases'),
('ANALYTICS_READ', 'View analytics and reports');

-- Role-to-permission defaults are intentionally conservative. Scoped authorization
-- is still enforced by application code using user_role_assignments (V4).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r CROSS JOIN permissions p
WHERE r.code = 'SUPER_ADMIN';
