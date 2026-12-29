-- LEAGUENEX V46: Non-Security Matchday Staff Allocation & Facility Inspections

CREATE TABLE IF NOT EXISTS matchday_staff_allocations (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id      UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    match_id       UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    staff_name     VARCHAR(160) NOT NULL,
    staff_category VARCHAR(40) NOT NULL DEFAULT 'USHER'
                   CHECK (staff_category IN ('USHER', 'VOLUNTEER', 'MEDICAL', 'FACILITY', 'CLEANING', 'TECHNICAL', 'GATE_STAFF', 'COORDINATOR', 'OTHER')),
    zone_name      VARCHAR(80) NOT NULL,
    status         VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED'
                   CHECK (status IN ('ASSIGNED', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'ABSENT', 'CANCELLED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_matchday_staff_league_match ON matchday_staff_allocations (league_id, match_id);

CREATE TABLE IF NOT EXISTS facility_inspections (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id          UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    venue_id           UUID REFERENCES venues(id) ON DELETE SET NULL,
    match_id           UUID REFERENCES matches(id) ON DELETE SET NULL,
    category           VARCHAR(60) NOT NULL,
    result             VARCHAR(30) NOT NULL DEFAULT 'PASS'
                       CHECK (result IN ('PASS', 'FAIL', 'NEEDS_REPAIR', 'NOT_APPLICABLE')),
    severity           VARCHAR(20) NOT NULL DEFAULT 'LOW'
                       CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    findings           TEXT,
    maintenance_status VARCHAR(20) NOT NULL DEFAULT 'OPEN'
                       CHECK (maintenance_status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'VERIFIED')),
    inspected_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_facility_inspections_league ON facility_inspections (league_id, result, maintenance_status);
