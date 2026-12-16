CREATE TABLE leagues (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    sport_id        UUID NOT NULL REFERENCES sports(id) ON DELETE RESTRICT,
    name            VARCHAR(180) NOT NULL,
    slug            VARCHAR(140) NOT NULL,
    description     TEXT,
    country_code    CHAR(2),
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                    CHECK (status IN ('DRAFT', 'ACTIVE', 'PAUSED', 'COMPLETED', 'ARCHIVED')),
    created_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, slug),
    UNIQUE (id, sport_id)
);
CREATE INDEX idx_leagues_org_status ON leagues (organization_id, status);

CREATE TABLE seasons (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id   UUID NOT NULL REFERENCES leagues(id) ON DELETE RESTRICT,
    name        VARCHAR(120) NOT NULL,
    start_date  DATE NOT NULL,
    end_date    DATE NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'PLANNED'
                CHECK (status IN ('PLANNED', 'REGISTRATION_OPEN', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (end_date >= start_date),
    UNIQUE (league_id, name),
    UNIQUE (id, league_id)
);
CREATE INDEX idx_seasons_league_status ON seasons (league_id, status);

CREATE TABLE league_memberships (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id     UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    user_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    member_type   VARCHAR(30) NOT NULL DEFAULT 'STAFF'
                  CHECK (member_type IN ('STAFF', 'ADMINISTRATOR', 'OFFICIAL', 'OTHER')),
    status        VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                  CHECK (status IN ('INVITED', 'ACTIVE', 'SUSPENDED', 'ENDED')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (league_id, user_id)
);

CREATE TABLE clubs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    name            VARCHAR(180) NOT NULL,
    slug            VARCHAR(140) NOT NULL,
    short_name      VARCHAR(40),
    founded_year    SMALLINT CHECK (founded_year BETWEEN 1800 AND 2200),
    country_code    CHAR(2),
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE', 'ARCHIVED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, slug)
);
CREATE INDEX idx_clubs_org_status ON clubs (organization_id, status);

CREATE TABLE teams (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id     UUID NOT NULL REFERENCES clubs(id) ON DELETE RESTRICT,
    sport_id    UUID NOT NULL REFERENCES sports(id) ON DELETE RESTRICT,
    name        VARCHAR(140) NOT NULL,
    age_category VARCHAR(30) NOT NULL DEFAULT 'SENIOR',
    gender_category VARCHAR(20) NOT NULL DEFAULT 'OPEN'
                    CHECK (gender_category IN ('OPEN', 'MEN', 'WOMEN', 'MIXED')),
    status      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'ARCHIVED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (club_id, sport_id, name),
    UNIQUE (id, sport_id)
);
CREATE INDEX idx_teams_club ON teams (club_id, status);
CREATE INDEX idx_teams_sport ON teams (sport_id, status);

CREATE TABLE club_memberships (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id     UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    membership_type VARCHAR(30) NOT NULL DEFAULT 'STAFF',
    status      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                CHECK (status IN ('INVITED', 'ACTIVE', 'SUSPENDED', 'ENDED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (club_id, user_id)
);

CREATE TABLE team_memberships (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id     UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    membership_type VARCHAR(30) NOT NULL DEFAULT 'STAFF'
                    CHECK (membership_type IN ('COACH', 'MANAGER', 'ANALYST', 'MEDICAL_STAFF', 'OTHER')),
    status      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                CHECK (status IN ('INVITED', 'ACTIVE', 'SUSPENDED', 'ENDED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (team_id, user_id, membership_type)
);
