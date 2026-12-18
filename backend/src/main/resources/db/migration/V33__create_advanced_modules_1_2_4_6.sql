-- LEAGUENEX V33: Modules 1 (Ticketing & Razorpay), 2 (Athlete Health), 4 (Sponsors & Ads), 6 (Training & Attendance)

-- ==================== MODULE 1: STADIUMS, TICKETING & RAZORPAY ====================
CREATE TABLE IF NOT EXISTS stadium_sections (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id    UUID NOT NULL REFERENCES venues(id) ON DELETE CASCADE,
    name        VARCHAR(120) NOT NULL,
    category    VARCHAR(30) NOT NULL CHECK (category IN ('REGULAR', 'PREMIUM', 'VIP', 'CORPORATE')),
    base_price  NUMERIC(12,2) NOT NULL DEFAULT 0,
    capacity    INTEGER NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS stadium_seats (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    section_id  UUID NOT NULL REFERENCES stadium_sections(id) ON DELETE CASCADE,
    row_label   VARCHAR(20) NOT NULL,
    seat_number VARCHAR(20) NOT NULL,
    status      VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'UNAVAILABLE')),
    UNIQUE (section_id, row_label, seat_number)
);

CREATE TABLE IF NOT EXISTS ticket_pricing_rules (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id         UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    category         VARCHAR(30) NOT NULL CHECK (category IN ('REGULAR', 'PREMIUM', 'VIP', 'CORPORATE')),
    base_price       NUMERIC(12,2) NOT NULL,
    multiplier       NUMERIC(6,2) NOT NULL DEFAULT 1.00,
    final_price      NUMERIC(12,2) NOT NULL,
    importance_level VARCHAR(30) NOT NULL DEFAULT 'STANDARD',
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (match_id, category)
);

CREATE TABLE IF NOT EXISTS ticket_bookings (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_reference VARCHAR(40) NOT NULL UNIQUE,
    match_id          UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    user_id           UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    booking_status    VARCHAR(30) NOT NULL DEFAULT 'PENDING_PAYMENT'
                      CHECK (booking_status IN ('PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED', 'EXPIRED', 'REFUND_PENDING', 'REFUNDED')),
    total_amount      NUMERIC(12,2) NOT NULL,
    currency          VARCHAR(10) NOT NULL DEFAULT 'INR',
    qr_token          VARCHAR(160) UNIQUE,
    checked_in_at     TIMESTAMPTZ,
    checked_in_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    expires_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS ticket_booking_seats (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id  UUID NOT NULL REFERENCES ticket_bookings(id) ON DELETE CASCADE,
    match_id    UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    seat_id     UUID NOT NULL REFERENCES stadium_seats(id) ON DELETE CASCADE,
    category    VARCHAR(30) NOT NULL,
    price       NUMERIC(12,2) NOT NULL,
    UNIQUE (match_id, seat_id)
);

CREATE TABLE IF NOT EXISTS razorpay_payments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES ticket_bookings(id) ON DELETE CASCADE,
    razorpay_order_id   VARCHAR(100) NOT NULL UNIQUE,
    razorpay_payment_id VARCHAR(100) UNIQUE,
    razorpay_signature  VARCHAR(256),
    amount              NUMERIC(12,2) NOT NULL,
    currency            VARCHAR(10) NOT NULL DEFAULT 'INR',
    payment_status      VARCHAR(30) NOT NULL DEFAULT 'CREATED'
                        CHECK (payment_status IN ('CREATED', 'PENDING', 'AUTHORIZED', 'SUCCESS', 'FAILED', 'REFUND_PENDING', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    refund_id           VARCHAR(100),
    refund_amount       NUMERIC(12,2),
    webhook_event_id    VARCHAR(120),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ==================== MODULE 2: ATHLETE HEALTH & INJURY PREVENTION ====================
CREATE TABLE IF NOT EXISTS athlete_health_assessments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    assessed_by         UUID REFERENCES users(id) ON DELETE SET NULL,
    assessment_date     DATE NOT NULL DEFAULT CURRENT_DATE,
    fitness_status      VARCHAR(30) NOT NULL DEFAULT 'FIT',
    availability_status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
    vo2_max             NUMERIC(6,2),
    resting_hr          INTEGER,
    body_fat_pct        NUMERIC(5,2),
    physio_report       TEXT,
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS athlete_training_loads (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id       UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    session_date     DATE NOT NULL DEFAULT CURRENT_DATE,
    duration_minutes INTEGER NOT NULL,
    intensity_rpe    INTEGER NOT NULL CHECK (intensity_rpe BETWEEN 1 AND 10),
    training_load_au INTEGER NOT NULL,
    notes            TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS athlete_injuries (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id             UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    recorded_by            UUID REFERENCES users(id) ON DELETE SET NULL,
    category               VARCHAR(80) NOT NULL,
    severity               VARCHAR(20) NOT NULL CHECK (severity IN ('LOW', 'MODERATE', 'HIGH', 'CRITICAL')),
    injury_date            DATE NOT NULL,
    recovery_start_date    DATE,
    expected_recovery_date DATE,
    actual_recovery_date   DATE,
    recovery_progress_pct  INTEGER NOT NULL DEFAULT 0 CHECK (recovery_progress_pct BETWEEN 0 AND 100),
    physio_recommendation  TEXT,
    return_to_training     BOOLEAN NOT NULL DEFAULT FALSE,
    return_to_match        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ==================== MODULE 4: SPONSORS & ADVERTISEMENTS ====================
CREATE TABLE IF NOT EXISTS league_advertisements (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id        UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    title            VARCHAR(160),
    image_url        TEXT NOT NULL,
    image_mime_type  VARCHAR(80),
    image_size_bytes BIGINT,
    is_active        BOOLEAN NOT NULL DEFAULT TRUE,
    display_order    INTEGER NOT NULL DEFAULT 1,
    impressions      BIGINT NOT NULL DEFAULT 0,
    created_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS league_sponsors (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id           UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    name                VARCHAR(160) NOT NULL,
    logo_url            TEXT,
    package_tier        VARCHAR(40) NOT NULL CHECK (package_tier IN ('TITLE_SPONSOR', 'GOLD_SPONSOR', 'SILVER_SPONSOR', 'OFFICIAL_PARTNER')),
    contract_amount     NUMERIC(14,2) NOT NULL DEFAULT 0,
    contract_start_date DATE NOT NULL,
    contract_end_date   DATE NOT NULL,
    status              VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'EXPIRED', 'PENDING_RENEWAL', 'CANCELLED')),
    renewal_notes       TEXT,
    created_by          UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ==================== MODULE 6: TRAINING, HOLIDAYS & ATTENDANCE ====================
CREATE TABLE IF NOT EXISTS club_holidays (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id      UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    holiday_date DATE NOT NULL,
    title        VARCHAR(160) NOT NULL,
    reason       TEXT,
    is_recurring BOOLEAN NOT NULL DEFAULT FALSE,
    created_by   UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (club_id, holiday_date)
);

CREATE TABLE IF NOT EXISTS club_training_sessions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id       UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    team_id       UUID REFERENCES teams(id) ON DELETE SET NULL,
    coach_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    session_date  DATE NOT NULL,
    start_time    TIME NOT NULL,
    end_time      TIME NOT NULL,
    training_type VARCHAR(60) NOT NULL,
    description   TEXT,
    location      VARCHAR(160),
    status        VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    cancel_reason TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS club_training_session_athletes (
    session_id UUID NOT NULL REFERENCES club_training_sessions(id) ON DELETE CASCADE,
    athlete_id UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    PRIMARY KEY (session_id, athlete_id)
);

CREATE TABLE IF NOT EXISTS athlete_training_attendance (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id      UUID NOT NULL REFERENCES club_training_sessions(id) ON DELETE CASCADE,
    athlete_id      UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    coach_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    attendance_date DATE NOT NULL,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('PRESENT', 'ABSENT', 'LATE', 'EXCUSED')),
    check_in_time   TIMESTAMPTZ,
    remarks         TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (session_id, athlete_id)
);

CREATE TABLE IF NOT EXISTS coach_attendance (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id         UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    coach_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    attendance_date DATE NOT NULL,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('PRESENT', 'ABSENT', 'APPROVED_LEAVE')),
    remarks         TEXT,
    marked_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (club_id, coach_id, attendance_date)
);

CREATE TABLE IF NOT EXISTS monthly_attendance_reports (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id            UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    user_id            UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    user_type          VARCHAR(20) NOT NULL CHECK (user_type IN ('ATHLETE', 'COACH')),
    report_month       VARCHAR(7) NOT NULL,
    total_sessions     INTEGER NOT NULL DEFAULT 0,
    present_sessions   INTEGER NOT NULL DEFAULT 0,
    absent_sessions    INTEGER NOT NULL DEFAULT 0,
    excused_sessions   INTEGER NOT NULL DEFAULT 0,
    attendance_pct     NUMERIC(5,2) NOT NULL DEFAULT 0,
    below_threshold    BOOLEAN NOT NULL DEFAULT FALSE,
    delivery_status    VARCHAR(20) NOT NULL DEFAULT 'GENERATED',
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (club_id, user_id, user_type, report_month)
);
