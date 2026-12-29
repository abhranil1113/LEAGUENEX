-- LEAGUENEX V45: Stadium & Matchday Operations (Security Personnel, Suspensions, Assignments, Readiness, Incidents)

CREATE TABLE IF NOT EXISTS security_personnel (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id                UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    venue_id                 UUID REFERENCES venues(id) ON DELETE SET NULL,
    personnel_code           VARCHAR(60) NOT NULL,
    full_name                VARCHAR(160) NOT NULL,
    mobile_number            VARCHAR(30) NOT NULL,
    email                    VARCHAR(160),
    designation              VARCHAR(40) NOT NULL DEFAULT 'SECURITY_GUARD'
                             CHECK (designation IN ('SECURITY_GUARD', 'SENIOR_SECURITY_GUARD', 'SECURITY_SUPERVISOR', 'SECURITY_MANAGER', 'HEAD_OF_SECURITY')),
    employment_type          VARCHAR(40) NOT NULL DEFAULT 'CONTRACTUAL'
                             CHECK (employment_type IN ('PERMANENT', 'CONTRACTUAL', 'TEMPORARY', 'THIRD_PARTY_AGENCY')),
    agency_name              VARCHAR(160),
    status                   VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                             CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE')),
    emergency_contact_name   VARCHAR(160),
    emergency_contact_number VARCHAR(30),
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (league_id, personnel_code)
);
CREATE INDEX IF NOT EXISTS idx_security_personnel_league_status ON security_personnel (league_id, status);

CREATE TABLE IF NOT EXISTS security_personnel_suspensions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    personnel_id  UUID NOT NULL REFERENCES security_personnel(id) ON DELETE CASCADE,
    league_id     UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    action        VARCHAR(20) NOT NULL CHECK (action IN ('SUSPEND', 'REINSTATE')),
    reason        TEXT NOT NULL,
    remarks       TEXT,
    actor_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_sec_suspensions_personnel ON security_personnel_suspensions (personnel_id, created_at DESC);

CREATE TABLE IF NOT EXISTS matchday_security_assignments (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id     UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    league_id    UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    venue_id     UUID REFERENCES venues(id) ON DELETE SET NULL,
    personnel_id UUID NOT NULL REFERENCES security_personnel(id) ON DELETE RESTRICT,
    zone_name    VARCHAR(80) NOT NULL,
    shift_start  TIMESTAMPTZ,
    shift_end    TIMESTAMPTZ,
    status       VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED'
                 CHECK (status IN ('ASSIGNED', 'REPLACEMENT_REQUIRED', 'CANCELLED', 'COMPLETED')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_matchday_sec_assign_match ON matchday_security_assignments (match_id, status);

CREATE TABLE IF NOT EXISTS matchday_readiness_items (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id   UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    league_id  UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    item_name  VARCHAR(160) NOT NULL,
    status     VARCHAR(30) NOT NULL DEFAULT 'NOT_STARTED'
               CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'PASSED', 'FAILED', 'REQUIRES_ATTENTION')),
    remarks    TEXT,
    updated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS matchday_incidents (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id    UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    league_id   UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    zone_name   VARCHAR(80),
    category    VARCHAR(40) NOT NULL DEFAULT 'SECURITY',
    severity    VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    description TEXT NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'REPORTED' CHECK (status IN ('REPORTED', 'ACKNOWLEDGED', 'RESOLVED', 'CLOSED')),
    reported_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_matchday_incidents_league ON matchday_incidents (league_id, severity, status);
