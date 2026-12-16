-- btree_gist enables UUID equality in the GiST exclusion constraint used to prevent
-- overlapping confirmed fixtures at the same venue.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE venues (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID REFERENCES organizations(id) ON DELETE SET NULL,
    name            VARCHAR(180) NOT NULL,
    venue_type      VARCHAR(40),
    address_line1   VARCHAR(200),
    address_line2   VARCHAR(200),
    city            VARCHAR(100),
    region          VARCHAR(100),
    postal_code     VARCHAR(30),
    country_code    CHAR(2),
    timezone        VARCHAR(80) NOT NULL DEFAULT 'UTC',
    latitude        NUMERIC(9,6) CHECK (latitude BETWEEN -90 AND 90),
    longitude       NUMERIC(9,6) CHECK (longitude BETWEEN -180 AND 180),
    capacity        INTEGER CHECK (capacity IS NULL OR capacity >= 0),
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE', 'MAINTENANCE', 'INACTIVE')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_venues_location ON venues (country_code, city, status);

CREATE TABLE venue_availability (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id    UUID NOT NULL REFERENCES venues(id) ON DELETE CASCADE,
    starts_at   TIMESTAMPTZ NOT NULL,
    ends_at     TIMESTAMPTZ NOT NULL,
    availability_status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
                        CHECK (availability_status IN ('AVAILABLE', 'BLOCKED', 'MAINTENANCE')),
    reason      VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);
CREATE INDEX idx_venue_availability_period ON venue_availability (venue_id, starts_at, ends_at);

CREATE TABLE fixtures (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    stage_id        UUID,
    group_id        UUID,
    home_team_id    UUID NOT NULL,
    away_team_id    UUID NOT NULL,
    venue_id        UUID REFERENCES venues(id) ON DELETE RESTRICT,
    round_number    INTEGER CHECK (round_number IS NULL OR round_number > 0),
    leg_number      SMALLINT CHECK (leg_number IS NULL OR leg_number > 0),
    scheduled_start TIMESTAMPTZ NOT NULL,
    scheduled_end   TIMESTAMPTZ NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
                    CHECK (status IN ('DRAFT', 'SCHEDULED', 'CONFIRMED', 'POSTPONED', 'CANCELLED', 'IN_PROGRESS', 'COMPLETED')),
    reschedule_reason TEXT,
    created_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (home_team_id <> away_team_id),
    CHECK (scheduled_end > scheduled_start),
    FOREIGN KEY (competition_id, home_team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    FOREIGN KEY (competition_id, away_team_id) REFERENCES competition_teams(competition_id, team_id) ON DELETE RESTRICT,
    FOREIGN KEY (stage_id, competition_id) REFERENCES competition_stages(id, competition_id) ON DELETE RESTRICT,
    FOREIGN KEY (group_id, competition_id) REFERENCES competition_groups(id, competition_id) ON DELETE RESTRICT,
    UNIQUE (id, competition_id)
);
CREATE INDEX idx_fixtures_competition_schedule ON fixtures (competition_id, scheduled_start);
CREATE INDEX idx_fixtures_home_team ON fixtures (home_team_id, scheduled_start);
CREATE INDEX idx_fixtures_away_team ON fixtures (away_team_id, scheduled_start);
-- Prevent overlapping scheduled/confirmed/in-progress matches at a venue.
-- DRAFT, POSTPONED and CANCELLED are intentionally excluded:
--   - DRAFT does not claim venue time until confirmed (confirmed via UPDATE).
--   - POSTPONED fixtures release the venue.
--   - CANCELLED fixtures release the venue.
ALTER TABLE fixtures ADD CONSTRAINT ex_fixtures_venue_time
    EXCLUDE USING gist (
        venue_id WITH =,
        tstzrange(scheduled_start, scheduled_end, '[)') WITH &&
    )
    WHERE (venue_id IS NOT NULL AND status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS'));

CREATE TABLE fixture_officials (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fixture_id      UUID NOT NULL REFERENCES fixtures(id) ON DELETE CASCADE,
    official_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    official_role   VARCHAR(40) NOT NULL,
    assignment_status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED'
                      CHECK (assignment_status IN ('ASSIGNED', 'ACCEPTED', 'DECLINED', 'REPLACED')),
    assigned_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (fixture_id, official_user_id, official_role)
);
CREATE INDEX idx_fixture_officials_user ON fixture_officials (official_user_id, assignment_status);
