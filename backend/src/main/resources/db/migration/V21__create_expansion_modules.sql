-- LEAGUENEX V21: Expansion modules (Sport-Specific Scoring, Ticketing & Payments,
-- Sponsorship, Athlete Health, Referee Availability, Scouting, Venue Facilities).

-- 1. Sport-Specific Scoring
CREATE TABLE cricket_innings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    batting_team_id UUID NOT NULL REFERENCES teams(id),
    innings_number SMALLINT NOT NULL CHECK (innings_number BETWEEN 1 AND 4),
    runs INTEGER NOT NULL DEFAULT 0,
    wickets SMALLINT NOT NULL DEFAULT 0,
    overs_bowled NUMERIC(5,1) NOT NULL DEFAULT 0.0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (match_id, innings_number)
);

CREATE TABLE cricket_batting_scorecards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    innings_id UUID NOT NULL REFERENCES cricket_innings(id) ON DELETE CASCADE,
    athlete_id UUID NOT NULL REFERENCES athletes(id),
    runs INTEGER NOT NULL DEFAULT 0,
    balls_faced INTEGER NOT NULL DEFAULT 0,
    fours INTEGER NOT NULL DEFAULT 0,
    sixes INTEGER NOT NULL DEFAULT 0,
    dismissal_info VARCHAR(120),
    UNIQUE (innings_id, athlete_id)
);

CREATE TABLE cricket_bowling_scorecards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    innings_id UUID NOT NULL REFERENCES cricket_innings(id) ON DELETE CASCADE,
    athlete_id UUID NOT NULL REFERENCES athletes(id),
    overs NUMERIC(5,1) NOT NULL DEFAULT 0.0,
    maidens INTEGER NOT NULL DEFAULT 0,
    runs_conceded INTEGER NOT NULL DEFAULT 0,
    wickets INTEGER NOT NULL DEFAULT 0,
    UNIQUE (innings_id, athlete_id)
);

CREATE TABLE basketball_period_scores (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    period_number SMALLINT NOT NULL,
    home_points INTEGER NOT NULL DEFAULT 0,
    away_points INTEGER NOT NULL DEFAULT 0,
    UNIQUE (match_id, period_number)
);

-- 2. Ticketing & Payments
CREATE TABLE ticket_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    name VARCHAR(80) NOT NULL,
    price NUMERIC(12,2) NOT NULL CHECK (price >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    total_quantity INTEGER NOT NULL CHECK (total_quantity >= 0),
    available_quantity INTEGER NOT NULL CHECK (available_quantity >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ticket_orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    match_id UUID NOT NULL REFERENCES matches(id),
    total_amount NUMERIC(12,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'REFUNDED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ticket_order_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES ticket_orders(id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES ticket_categories(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(12,2) NOT NULL
);

CREATE TABLE tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES ticket_orders(id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES ticket_categories(id),
    qr_code VARCHAR(120) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ISSUED' CHECK (status IN ('ISSUED', 'CHECKED_IN', 'CANCELLED')),
    issued_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ticket_check_ins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL UNIQUE REFERENCES tickets(id) ON DELETE CASCADE,
    checked_in_by UUID REFERENCES users(id),
    gate_name VARCHAR(60),
    checked_in_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE payment_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES ticket_orders(id),
    provider VARCHAR(40) NOT NULL,
    provider_reference VARCHAR(120),
    amount NUMERIC(12,2) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('INITIATED', 'CAPTURED', 'FAILED', 'REFUNDED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE payment_refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID NOT NULL REFERENCES payment_transactions(id),
    amount NUMERIC(12,2) NOT NULL,
    reason VARCHAR(255),
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 3. Sponsorship & Partnership Management
CREATE TABLE sponsors (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(150) NOT NULL,
    industry VARCHAR(100),
    contact_email VARCHAR(320),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sponsorship_agreements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sponsor_id UUID NOT NULL REFERENCES sponsors(id) ON DELETE CASCADE,
    target_type VARCHAR(30) NOT NULL CHECK (target_type IN ('LEAGUE', 'COMPETITION', 'CLUB')),
    target_id UUID NOT NULL,
    amount NUMERIC(14,2) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE sponsorship_deliverables (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    agreement_id UUID NOT NULL REFERENCES sponsorship_agreements(id) ON DELETE CASCADE,
    title VARCHAR(180) NOT NULL,
    due_date DATE,
    completed BOOLEAN NOT NULL DEFAULT false
);

-- 4. Athlete Health, Fitness & Injury Management
CREATE TABLE athlete_injuries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    injury_type VARCHAR(120) NOT NULL,
    severity VARCHAR(30) NOT NULL CHECK (severity IN ('MINOR', 'MODERATE', 'SEVERE')),
    injured_at DATE NOT NULL,
    expected_return_date DATE,
    cleared_for_play BOOLEAN NOT NULL DEFAULT false,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE athlete_medical_assessments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    assessed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    fitness_score INTEGER CHECK (fitness_score BETWEEN 0 AND 100),
    cleared BOOLEAN NOT NULL DEFAULT true,
    notes TEXT
);

CREATE TABLE athlete_rehabilitation_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    injury_id UUID NOT NULL REFERENCES athlete_injuries(id) ON DELETE CASCADE,
    session_date DATE NOT NULL,
    progress_notes TEXT NOT NULL
);

-- 5. Referee Availability
CREATE TABLE official_availability (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    available_from TIMESTAMPTZ NOT NULL,
    available_to TIMESTAMPTZ NOT NULL,
    notes VARCHAR(255)
);

CREATE TABLE official_unavailability (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    unavailable_from TIMESTAMPTZ NOT NULL,
    unavailable_to TIMESTAMPTZ NOT NULL,
    reason VARCHAR(255)
);

-- 6. Player Scouting & Recruitment
CREATE TABLE scouting_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    scout_user_id UUID NOT NULL REFERENCES users(id),
    technical_rating SMALLINT CHECK (technical_rating BETWEEN 1 AND 10),
    physical_rating SMALLINT CHECK (physical_rating BETWEEN 1 AND 10),
    recommendation VARCHAR(30) NOT NULL CHECK (recommendation IN ('SIGN', 'MONITOR', 'TRIAL', 'PASS')),
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE athlete_trials (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    club_id UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    trial_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED'
);

-- 7. Venue Facilities & Maintenance
CREATE TABLE venue_facilities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id UUID NOT NULL REFERENCES venues(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    facility_type VARCHAR(60) NOT NULL,
    operational BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE venue_maintenance_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id UUID NOT NULL REFERENCES venues(id) ON DELETE CASCADE,
    title VARCHAR(150) NOT NULL,
    scheduled_date DATE NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT false,
    notes TEXT
);
