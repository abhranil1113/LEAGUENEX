-- LEAGUENEX V24: Phase 5 (Training, Fitness & Youth Academy), Phase 6 (Equipment, Travel & Logistics),
-- Phase 7 (Volunteers & Referee Performance), Phase 8 (Fantasy Sports).

-- ── PHASE 5: TRAINING, FITNESS & YOUTH ACADEMY ─────────────────────────────
CREATE TABLE training_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    coach_user_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(180) NOT NULL,
    session_date TIMESTAMPTZ NOT NULL,
    location VARCHAR(180),
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE training_attendance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES training_sessions(id) ON DELETE CASCADE,
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PRESENT', 'ABSENT', 'EXCUSED', 'INJURED')),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (session_id, athlete_id)
);

CREATE TABLE fitness_tests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    recorded_by UUID NOT NULL REFERENCES users(id),
    test_type VARCHAR(60) NOT NULL,
    metric_value NUMERIC(8,2) NOT NULL,
    unit VARCHAR(20) NOT NULL,
    tested_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE academy_programs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    age_group VARCHAR(30) NOT NULL,
    curriculum TEXT,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE academy_enrollments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    program_id UUID NOT NULL REFERENCES academy_programs(id) ON DELETE CASCADE,
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'COMPLETED')),
    enrolled_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (program_id, athlete_id)
);

CREATE TABLE academy_coaches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    program_id UUID NOT NULL REFERENCES academy_programs(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (program_id, user_id)
);

CREATE TABLE medical_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    file_upload_id UUID NOT NULL REFERENCES file_uploads(id),
    document_type VARCHAR(60) NOT NULL,
    cleared_until DATE,
    uploaded_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ── PHASE 6: EQUIPMENT, TRAVEL & LOGISTICS ─────────────────────────────────
CREATE TABLE equipment_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(150) NOT NULL,
    category VARCHAR(60) NOT NULL,
    condition_status VARCHAR(30) NOT NULL DEFAULT 'GOOD' CHECK (condition_status IN ('NEW', 'GOOD', 'FAIR', 'DAMAGED', 'RETIRED')),
    quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE equipment_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id UUID NOT NULL REFERENCES equipment_items(id) ON DELETE CASCADE,
    assigned_to_type VARCHAR(20) NOT NULL CHECK (assigned_to_type IN ('TEAM', 'CLUB', 'ATHLETE')),
    assigned_to_id UUID NOT NULL,
    quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    returned_at TIMESTAMPTZ
);

CREATE TABLE equipment_maintenance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id UUID NOT NULL REFERENCES equipment_items(id) ON DELETE CASCADE,
    scheduled_date DATE NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT false,
    notes TEXT
);

CREATE TABLE travel_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES teams(id) ON DELETE CASCADE,
    match_id UUID REFERENCES matches(id),
    destination VARCHAR(180) NOT NULL,
    departure_at TIMESTAMPTZ NOT NULL,
    return_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED' CHECK (status IN ('PLANNED', 'APPROVED', 'COMPLETED', 'CANCELLED'))
);

CREATE TABLE accommodation_bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    travel_plan_id UUID NOT NULL REFERENCES travel_plans(id) ON DELETE CASCADE,
    hotel_name VARCHAR(180) NOT NULL,
    check_in DATE NOT NULL,
    check_out DATE NOT NULL,
    cost_amount NUMERIC(12,2) NOT NULL DEFAULT 0
);

CREATE TABLE transport_bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    travel_plan_id UUID NOT NULL REFERENCES travel_plans(id) ON DELETE CASCADE,
    mode VARCHAR(40) NOT NULL,
    provider VARCHAR(120),
    departure_at TIMESTAMPTZ NOT NULL,
    cost_amount NUMERIC(12,2) NOT NULL DEFAULT 0
);

-- ── PHASE 7: VOLUNTEERS & REFEREE EVALUATIONS ──────────────────────────────
CREATE TABLE volunteers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    skills VARCHAR(255),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE volunteer_shifts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    role_name VARCHAR(80) NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE volunteer_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shift_id UUID NOT NULL REFERENCES volunteer_shifts(id) ON DELETE CASCADE,
    volunteer_id UUID NOT NULL REFERENCES volunteers(id) ON DELETE CASCADE,
    attendance_status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED' CHECK (attendance_status IN ('ASSIGNED', 'CHECKED_IN', 'COMPLETED', 'NO_SHOW')),
    UNIQUE (shift_id, volunteer_id)
);

CREATE TABLE referee_evaluations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    referee_user_id UUID NOT NULL REFERENCES users(id),
    assessor_user_id UUID NOT NULL REFERENCES users(id),
    overall_score NUMERIC(4,2) NOT NULL CHECK (overall_score BETWEEN 0 AND 10),
    criteria_scores_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    feedback TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ── PHASE 8: FANTASY SPORTS ────────────────────────────────────────────────
CREATE TABLE fantasy_leagues (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    owner_user_id UUID NOT NULL REFERENCES users(id),
    name VARCHAR(150) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC' CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    budget_cap NUMERIC(12,2) NOT NULL DEFAULT 100.00,
    max_squad_size INTEGER NOT NULL DEFAULT 11,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE fantasy_teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fantasy_league_id UUID NOT NULL REFERENCES fantasy_leagues(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id),
    name VARCHAR(120) NOT NULL,
    total_points NUMERIC(10,2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (fantasy_league_id, user_id)
);

CREATE TABLE fantasy_team_players (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fantasy_team_id UUID NOT NULL REFERENCES fantasy_teams(id) ON DELETE CASCADE,
    athlete_id UUID NOT NULL REFERENCES athletes(id),
    is_captain BOOLEAN NOT NULL DEFAULT false,
    purchase_price NUMERIC(10,2) NOT NULL DEFAULT 10.00,
    UNIQUE (fantasy_team_id, athlete_id)
);

CREATE TABLE fantasy_scoring_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sport_id UUID NOT NULL REFERENCES sports(id),
    event_type VARCHAR(60) NOT NULL,
    points_value NUMERIC(6,2) NOT NULL,
    UNIQUE (sport_id, event_type)
);

CREATE TABLE fantasy_points (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fantasy_team_id UUID NOT NULL REFERENCES fantasy_teams(id) ON DELETE CASCADE,
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    points_earned NUMERIC(8,2) NOT NULL DEFAULT 0.00,
    calculated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (fantasy_team_id, match_id)
);

CREATE TABLE fantasy_leaderboards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fantasy_league_id UUID NOT NULL REFERENCES fantasy_leagues(id) ON DELETE CASCADE,
    fantasy_team_id UUID NOT NULL REFERENCES fantasy_teams(id) ON DELETE CASCADE,
    rank_position INTEGER NOT NULL,
    total_points NUMERIC(10,2) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (fantasy_league_id, fantasy_team_id)
);
