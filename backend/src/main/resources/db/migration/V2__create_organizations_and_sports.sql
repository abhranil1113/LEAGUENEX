-- Organizations are the tenant boundary for league-owning entities.

CREATE TABLE organizations (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name         VARCHAR(180) NOT NULL,
    slug         VARCHAR(120) NOT NULL UNIQUE,
    organization_type VARCHAR(30) NOT NULL DEFAULT 'SPORTS_ORGANIZATION'
                 CHECK (organization_type IN ('SPORTS_ORGANIZATION', 'FEDERATION', 'LEAGUE_OPERATOR', 'ACADEMY', 'OTHER')),
    country_code CHAR(2),
    timezone     VARCHAR(80) NOT NULL DEFAULT 'UTC',
    status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                 CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ARCHIVED')),
    created_by   UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE organization_memberships (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    membership_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (membership_status IN ('INVITED', 'ACTIVE', 'SUSPENDED', 'ENDED')),
    joined_at       TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, user_id)
);
CREATE INDEX idx_org_memberships_user ON organization_memberships (user_id, membership_status);

CREATE TABLE sports (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(40) NOT NULL UNIQUE,
    name        VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sport_rulesets (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sport_id    UUID NOT NULL REFERENCES sports(id) ON DELETE RESTRICT,
    version     VARCHAR(40) NOT NULL,
    name        VARCHAR(120) NOT NULL,
    rules_config JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active   BOOLEAN NOT NULL DEFAULT FALSE,
    effective_from DATE,
    effective_to   DATE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from),
    UNIQUE (sport_id, version),
    UNIQUE (id, sport_id)
);
CREATE INDEX idx_sport_rulesets_active ON sport_rulesets (sport_id, is_active);

-- Starter sports can be extended without changing the schema.
INSERT INTO sports (code, name, description) VALUES
('CRICKET', 'Cricket', 'Bat-and-ball team sport'),
('FOOTBALL', 'Football', 'Association football'),
('BASKETBALL', 'Basketball', 'Indoor court team sport');
