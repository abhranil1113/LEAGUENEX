-- A user can hold a role globally or within exactly one organization/league/club/team scope.
CREATE TABLE user_role_assignments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id         UUID NOT NULL REFERENCES roles(id) ON DELETE RESTRICT,
    organization_id UUID REFERENCES organizations(id) ON DELETE CASCADE,
    league_id       UUID REFERENCES leagues(id) ON DELETE CASCADE,
    club_id         UUID REFERENCES clubs(id) ON DELETE CASCADE,
    team_id         UUID REFERENCES teams(id) ON DELETE CASCADE,
    assigned_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    assigned_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at      TIMESTAMPTZ,
    CHECK (num_nonnulls(organization_id, league_id, club_id, team_id) <= 1),
    CHECK (expires_at IS NULL OR expires_at > assigned_at)
);
CREATE UNIQUE INDEX uq_user_role_global ON user_role_assignments (user_id, role_id)
    WHERE organization_id IS NULL AND league_id IS NULL AND club_id IS NULL AND team_id IS NULL;
CREATE UNIQUE INDEX uq_user_role_org ON user_role_assignments (user_id, role_id, organization_id)
    WHERE organization_id IS NOT NULL;
CREATE UNIQUE INDEX uq_user_role_league ON user_role_assignments (user_id, role_id, league_id)
    WHERE league_id IS NOT NULL;
CREATE UNIQUE INDEX uq_user_role_club ON user_role_assignments (user_id, role_id, club_id)
    WHERE club_id IS NOT NULL;
CREATE UNIQUE INDEX uq_user_role_team ON user_role_assignments (user_id, role_id, team_id)
    WHERE team_id IS NOT NULL;
CREATE INDEX idx_user_role_assignments_user ON user_role_assignments (user_id);

CREATE TABLE athletes (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    first_name      VARCHAR(100) NOT NULL,
    last_name       VARCHAR(100) NOT NULL,
    display_name    VARCHAR(180),
    date_of_birth   DATE,
    gender          VARCHAR(20) CHECK (gender IN ('MALE', 'FEMALE', 'NON_BINARY', 'UNSPECIFIED')),
    nationality     CHAR(2),
    email           VARCHAR(320),
    phone_number    VARCHAR(30),
    profile_image_url TEXT,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'RETIRED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_athletes_name ON athletes (lower(last_name), lower(first_name));

CREATE TABLE athlete_user_links (
    athlete_id  UUID PRIMARY KEY REFERENCES athletes(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    linked_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    linked_by   UUID REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE athlete_sport_profiles (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    sport_id        UUID NOT NULL REFERENCES sports(id) ON DELETE RESTRICT,
    external_registration_number VARCHAR(100),
    primary_position VARCHAR(80),
    secondary_position VARCHAR(80),
    dominant_side   VARCHAR(20) CHECK (dominant_side IN ('LEFT', 'RIGHT', 'BOTH', 'NOT_APPLICABLE')),
    height_cm       NUMERIC(5,2) CHECK (height_cm > 0 AND height_cm < 300),
    weight_kg       NUMERIC(5,2) CHECK (weight_kg > 0 AND weight_kg < 400),
    sport_metadata  JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (athlete_id, sport_id),
    UNIQUE (sport_id, external_registration_number)
);

CREATE TABLE athlete_documents (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    document_type   VARCHAR(50) NOT NULL,
    storage_key     VARCHAR(500) NOT NULL UNIQUE,
    original_filename VARCHAR(255),
    mime_type       VARCHAR(120),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                    CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'EXPIRED')),
    issued_at       DATE,
    expires_at      DATE,
    verified_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at     TIMESTAMPTZ,
    rejection_reason TEXT,
    uploaded_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (expires_at IS NULL OR issued_at IS NULL OR expires_at >= issued_at)
);
CREATE INDEX idx_athlete_documents_status ON athlete_documents (athlete_id, verification_status);
