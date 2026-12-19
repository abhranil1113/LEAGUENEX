-- LEAGUENEX V39: 11 Sports Operations, Commercial & Financial Modules

-- 1. Tactical Formation & Strategy Planner
CREATE TABLE IF NOT EXISTS tactical_formation_templates (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(80) NOT NULL,
    formation   VARCHAR(30) NOT NULL,
    layout_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_by  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS tactical_strategies (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id           UUID REFERENCES teams(id) ON DELETE CASCADE,
    match_id          UUID REFERENCES matches(id) ON DELETE CASCADE,
    template_id       UUID REFERENCES tactical_formation_templates(id) ON DELETE SET NULL,
    title             VARCHAR(160) NOT NULL,
    instructions      TEXT,
    positions_json    JSONB NOT NULL DEFAULT '[]'::jsonb,
    set_pieces_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
    shared_with_users JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_by        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 2. Referee Availability & Assignment System
CREATE TABLE IF NOT EXISTS referee_availability_slots (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    referee_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    slot_date   DATE NOT NULL,
    start_time  TIME NOT NULL,
    end_time    TIME NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    notes       TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS referee_assignments_v2 (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fixture_id  UUID NOT NULL REFERENCES fixtures(id) ON DELETE CASCADE,
    referee_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_type   VARCHAR(40) NOT NULL DEFAULT 'MAIN_REFEREE',
    status      VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REASSIGNED')),
    fee_amount  NUMERIC(12,2) NOT NULL DEFAULT 0,
    paid_status VARCHAR(20) NOT NULL DEFAULT 'UNPAID' CHECK (paid_status IN ('UNPAID', 'PAID')),
    rating      INTEGER CHECK (rating BETWEEN 1 AND 5),
    comments    TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (fixture_id, referee_id)
);

-- 3. Sports Academy & Talent Development
CREATE TABLE IF NOT EXISTS sports_academies (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id     UUID REFERENCES clubs(id) ON DELETE CASCADE,
    name        VARCHAR(160) NOT NULL,
    city        VARCHAR(100),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS academy_age_groups (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    academy_id  UUID NOT NULL REFERENCES sports_academies(id) ON DELETE CASCADE,
    name        VARCHAR(60) NOT NULL,
    min_age     INTEGER NOT NULL,
    max_age     INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS academy_development_plans (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    academy_id  UUID NOT NULL REFERENCES sports_academies(id) ON DELETE CASCADE,
    athlete_id  UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    coach_id    UUID REFERENCES users(id) ON DELETE SET NULL,
    goal_title  VARCHAR(160) NOT NULL,
    progress_pct INTEGER NOT NULL DEFAULT 0 CHECK (progress_pct BETWEEN 0 AND 100),
    status      VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 4. Medical & Rehabilitation Workflow
CREATE TABLE IF NOT EXISTS medical_rehab_plans (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id            UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    diagnosis             TEXT NOT NULL,
    severity              VARCHAR(20) NOT NULL CHECK (severity IN ('LOW', 'MODERATE', 'HIGH', 'CRITICAL')),
    recovery_progress_pct INTEGER NOT NULL DEFAULT 0 CHECK (recovery_progress_pct BETWEEN 0 AND 100),
    clearance_status      VARCHAR(30) NOT NULL DEFAULT 'RESTRICTED' CHECK (clearance_status IN ('RESTRICTED', 'PENDING_APPROVAL', 'CLEARED', 'REJECTED')),
    approved_by           UUID REFERENCES users(id) ON DELETE SET NULL,
    created_by            UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 5. Club Subscription Management
CREATE TABLE IF NOT EXISTS club_subscription_plans (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          VARCHAR(100) NOT NULL,
    monthly_price NUMERIC(12,2) NOT NULL,
    max_teams     INTEGER NOT NULL DEFAULT 5,
    is_active     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS club_subscriptions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id     UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    plan_id     UUID NOT NULL REFERENCES club_subscription_plans(id) ON DELETE RESTRICT,
    status      VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('PENDING', 'ACTIVE', 'EXPIRED', 'CANCELLED')),
    starts_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 6. Advanced Payment Ledger
CREATE TABLE IF NOT EXISTS financial_ledger_entries (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference_id     VARCHAR(120) NOT NULL UNIQUE,
    entry_type       VARCHAR(30) NOT NULL CHECK (entry_type IN ('PAYMENT', 'REFUND', 'SETTLEMENT', 'REVERSAL')),
    amount           NUMERIC(14,2) NOT NULL,
    currency         VARCHAR(10) NOT NULL DEFAULT 'INR',
    status           VARCHAR(30) NOT NULL DEFAULT 'RECORDED',
    reconciled       BOOLEAN NOT NULL DEFAULT FALSE,
    created_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 7. Player Transfer Marketplace
CREATE TABLE IF NOT EXISTS transfer_market_listings (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id   UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    club_id      UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    asking_fee   NUMERIC(14,2) NOT NULL DEFAULT 0,
    status       VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'WITHDRAWN', 'COMPLETED')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS transfer_market_offers (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id     UUID NOT NULL REFERENCES transfer_market_listings(id) ON DELETE CASCADE,
    buying_club_id UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    offer_amount   NUMERIC(14,2) NOT NULL,
    status         VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'COUNTERED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN')),
    message        TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 8. Stadium & Venue Booking Marketplace
CREATE TABLE IF NOT EXISTS venue_marketplace_bookings (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id    UUID NOT NULL REFERENCES venues(id) ON DELETE CASCADE,
    booked_by   UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    slot_date   DATE NOT NULL,
    start_time  TIME NOT NULL,
    end_time    TIME NOT NULL,
    total_fee   NUMERIC(12,2) NOT NULL DEFAULT 0,
    status      VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED' CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (venue_id, slot_date, start_time)
);

-- 9. Merchandise Marketplace
CREATE TABLE IF NOT EXISTS shop_products (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(160) NOT NULL,
    category    VARCHAR(60) NOT NULL,
    price       NUMERIC(12,2) NOT NULL,
    stock_qty   INTEGER NOT NULL DEFAULT 0 CHECK (stock_qty >= 0),
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS shop_orders (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    total_amount NUMERIC(12,2) NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'PLACED' CHECK (status IN ('PLACED', 'FULFILLED', 'CANCELLED')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 10. Sponsorship Contracts
CREATE TABLE IF NOT EXISTS sponsorship_contracts_v2 (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id     UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    sponsor_name  VARCHAR(160) NOT NULL,
    package_tier  VARCHAR(40) NOT NULL,
    contract_value NUMERIC(14,2) NOT NULL,
    status        VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'COMPLETED')),
    deliverables  JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 11. Prize Distribution
CREATE TABLE IF NOT EXISTS competition_prize_pools (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    total_pool     NUMERIC(14,2) NOT NULL,
    status         VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'APPROVED', 'DISTRIBUTED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS prize_payouts (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pool_id     UUID NOT NULL REFERENCES competition_prize_pools(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL,
    amount      NUMERIC(14,2) NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'PAID', 'REJECTED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
