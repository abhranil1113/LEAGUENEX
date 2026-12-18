-- LEAGUENEX V29: Six Intelligence & Decision Modules
-- 1) Fixture Optimization, 2) Match Integrity / VAR, 3) Explainable AI Scouting,
-- 4) What-If Competition Simulator, 5) Dynamic Rules & Policy Engine, 6) Athlete Career & Transfer Market.

-- ── 1. INTELLIGENT FIXTURE OPTIMIZATION ENGINE ──────────────────────────────
CREATE TABLE IF NOT EXISTS schedule_optimization_jobs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    competition_id      UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    season_id           UUID REFERENCES seasons(id) ON DELETE SET NULL,
    status              VARCHAR(30) NOT NULL DEFAULT 'COMPLETED'
                        CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'APPROVED', 'REJECTED', 'CANCELLED')),
    algorithm           VARCHAR(60) NOT NULL DEFAULT 'CSP_SIMULATED_ANNEALING',
    selected_alternative INTEGER NOT NULL DEFAULT 1,
    rejection_reason    TEXT,
    created_by          UUID NOT NULL REFERENCES users(id),
    approved_by         UUID REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS schedule_constraints (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id              UUID NOT NULL REFERENCES schedule_optimization_jobs(id) ON DELETE CASCADE,
    constraint_type     VARCHAR(60) NOT NULL,
    is_hard             BOOLEAN NOT NULL DEFAULT TRUE,
    weight              INTEGER NOT NULL DEFAULT 10,
    config_json         JSONB NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS schedule_candidate_fixtures (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id              UUID NOT NULL REFERENCES schedule_optimization_jobs(id) ON DELETE CASCADE,
    alternative_index   INTEGER NOT NULL DEFAULT 1,
    matchday            INTEGER NOT NULL,
    home_team_id        UUID NOT NULL REFERENCES teams(id),
    away_team_id        UUID NOT NULL REFERENCES teams(id),
    venue_id            UUID REFERENCES venues(id),
    referee_user_id     UUID REFERENCES users(id),
    scheduled_at        TIMESTAMPTZ NOT NULL,
    penalty_points      NUMERIC(10,2) NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sched_cand_job ON schedule_candidate_fixtures (job_id, alternative_index, matchday);

CREATE TABLE IF NOT EXISTS schedule_conflicts (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id              UUID REFERENCES schedule_optimization_jobs(id) ON DELETE CASCADE,
    competition_id      UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    conflict_type       VARCHAR(60) NOT NULL,
    severity            VARCHAR(20) NOT NULL DEFAULT 'HARD' CHECK (severity IN ('HARD', 'SOFT')),
    description         TEXT NOT NULL,
    fixture_a_id        UUID,
    fixture_b_id        UUID,
    detected_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS schedule_optimization_scores (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id              UUID NOT NULL REFERENCES schedule_optimization_jobs(id) ON DELETE CASCADE,
    alternative_index   INTEGER NOT NULL DEFAULT 1,
    hard_violations     INTEGER NOT NULL DEFAULT 0,
    soft_penalty        NUMERIC(10,2) NOT NULL DEFAULT 0,
    total_score         NUMERIC(10,2) NOT NULL DEFAULT 100,
    breakdown_json      JSONB NOT NULL DEFAULT '{}'::jsonb,
    UNIQUE (job_id, alternative_index)
);

CREATE TABLE IF NOT EXISTS schedule_approval_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id              UUID NOT NULL REFERENCES schedule_optimization_jobs(id) ON DELETE CASCADE,
    actor_user_id       UUID NOT NULL REFERENCES users(id),
    action              VARCHAR(30) NOT NULL CHECK (action IN ('CREATED', 'APPROVED', 'REJECTED', 'CANCELLED')),
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ── 2. MATCH INTEGRITY, VAR & DECISION REVIEW SYSTEM ────────────────────────
CREATE TABLE IF NOT EXISTS match_incidents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    match_id            UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    competition_id      UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    reported_by         UUID NOT NULL REFERENCES users(id),
    incident_type       VARCHAR(60) NOT NULL,
    minute_mark         INTEGER,
    description         TEXT NOT NULL,
    on_field_decision   VARCHAR(120) NOT NULL,
    status              VARCHAR(30) NOT NULL DEFAULT 'EVENT_CREATED',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS match_review_cases (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id         UUID NOT NULL REFERENCES match_incidents(id) ON DELETE CASCADE,
    match_id            UUID NOT NULL REFERENCES matches(id) ON DELETE CASCADE,
    requested_by        UUID NOT NULL REFERENCES users(id),
    status              VARCHAR(40) NOT NULL DEFAULT 'REVIEW_REQUESTED'
                        CHECK (status IN ('REVIEW_REQUESTED', 'REVIEW_ASSIGNED', 'EVIDENCE_SUBMITTED',
                                          'REVIEW_IN_PROGRESS', 'DECISION_CONFIRMED', 'DECISION_OVERTURNED',
                                          'MATCH_STATE_RECONCILED')),
    final_decision      VARCHAR(120),
    decision_notes      TEXT,
    appeal_deadline     TIMESTAMPTZ,
    version             INTEGER NOT NULL DEFAULT 1,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS match_review_assignments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_case_id      UUID NOT NULL REFERENCES match_review_cases(id) ON DELETE CASCADE,
    reviewer_user_id    UUID NOT NULL REFERENCES users(id),
    role                VARCHAR(40) NOT NULL DEFAULT 'INDEPENDENT_REVIEWER',
    assigned_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (review_case_id, reviewer_user_id)
);

CREATE TABLE IF NOT EXISTS match_review_evidence (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_case_id      UUID NOT NULL REFERENCES match_review_cases(id) ON DELETE CASCADE,
    file_upload_id      UUID REFERENCES file_uploads(id),
    submitted_by        UUID NOT NULL REFERENCES users(id),
    evidence_type       VARCHAR(30) NOT NULL DEFAULT 'VIDEO',
    notes               TEXT,
    submitted_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS match_review_opinions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_case_id      UUID NOT NULL REFERENCES match_review_cases(id) ON DELETE CASCADE,
    reviewer_user_id    UUID NOT NULL REFERENCES users(id),
    recommended_outcome VARCHAR(40) NOT NULL CHECK (recommended_outcome IN ('CONFIRM', 'OVERTURN')),
    rationale           TEXT NOT NULL,
    submitted_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS match_decision_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_case_id      UUID NOT NULL REFERENCES match_review_cases(id) ON DELETE CASCADE,
    actor_user_id       UUID NOT NULL REFERENCES users(id),
    event_state         VARCHAR(40) NOT NULL,
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS match_appeals (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_case_id      UUID NOT NULL REFERENCES match_review_cases(id) ON DELETE CASCADE,
    submitted_by        UUID NOT NULL REFERENCES users(id),
    grounds             TEXT NOT NULL,
    status              VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'UPHELD', 'DISMISSED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ── 3. EXPLAINABLE AI SCOUTING & RECRUITMENT INTELLIGENCE ───────────────────
CREATE TABLE IF NOT EXISTS scouting_criteria (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id             UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    name                VARCHAR(150) NOT NULL,
    position            VARCHAR(60),
    max_budget          NUMERIC(14,2),
    min_age             INTEGER,
    max_age             INTEGER,
    weights_json        JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS scouting_recommendations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id             UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    criteria_id         UUID REFERENCES scouting_criteria(id) ON DELETE SET NULL,
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    overall_score       NUMERIC(6,2) NOT NULL,
    recommendation_tier VARCHAR(30) NOT NULL,
    explanations_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
    risk_factors_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS scouting_shortlists (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id             UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    name                VARCHAR(150) NOT NULL,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS scouting_shortlist_items (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shortlist_id        UUID NOT NULL REFERENCES scouting_shortlists(id) ON DELETE CASCADE,
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    notes               TEXT,
    added_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (shortlist_id, athlete_id)
);

-- ── 4. WHAT-IF COMPETITION SIMULATOR ────────────────────────────────────────
CREATE TABLE IF NOT EXISTS simulation_scenarios (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id      UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    season_id           UUID REFERENCES seasons(id) ON DELETE SET NULL,
    name                VARCHAR(150) NOT NULL,
    description         TEXT,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS simulation_match_overrides (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scenario_id         UUID NOT NULL REFERENCES simulation_scenarios(id) ON DELETE CASCADE,
    match_id            UUID REFERENCES matches(id) ON DELETE CASCADE,
    home_team_id        UUID NOT NULL REFERENCES teams(id),
    away_team_id        UUID NOT NULL REFERENCES teams(id),
    home_score          INTEGER NOT NULL CHECK (home_score >= 0),
    away_score          INTEGER NOT NULL CHECK (away_score >= 0)
);

CREATE TABLE IF NOT EXISTS simulation_results (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scenario_id         UUID NOT NULL REFERENCES simulation_scenarios(id) ON DELETE CASCADE,
    executed_by         UUID NOT NULL REFERENCES users(id),
    summary_json        JSONB NOT NULL DEFAULT '{}'::jsonb,
    executed_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS simulation_team_standings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scenario_id         UUID NOT NULL REFERENCES simulation_scenarios(id) ON DELETE CASCADE,
    team_id             UUID NOT NULL REFERENCES teams(id),
    rank_position       INTEGER NOT NULL,
    played              INTEGER NOT NULL DEFAULT 0,
    won                 INTEGER NOT NULL DEFAULT 0,
    drawn               INTEGER NOT NULL DEFAULT 0,
    lost                INTEGER NOT NULL DEFAULT 0,
    goals_for           INTEGER NOT NULL DEFAULT 0,
    goals_against       INTEGER NOT NULL DEFAULT 0,
    goal_difference     INTEGER NOT NULL DEFAULT 0,
    points              INTEGER NOT NULL DEFAULT 0,
    actual_rank         INTEGER,
    rank_delta          INTEGER DEFAULT 0,
    UNIQUE (scenario_id, team_id)
);

CREATE TABLE IF NOT EXISTS simulation_execution_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scenario_id         UUID NOT NULL REFERENCES simulation_scenarios(id) ON DELETE CASCADE,
    executed_by         UUID NOT NULL REFERENCES users(id),
    status              VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    executed_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ── 5. DYNAMIC RULES & POLICY EXECUTION ENGINE ──────────────────────────────
CREATE TABLE IF NOT EXISTS competition_policies (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id      UUID NOT NULL REFERENCES competitions(id) ON DELETE CASCADE,
    sport_id            UUID NOT NULL REFERENCES sports(id),
    name                VARCHAR(150) NOT NULL,
    active_version      INTEGER NOT NULL DEFAULT 1,
    status              VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'VALIDATED', 'ACTIVE', 'ARCHIVED')),
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS competition_policy_rules (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    policy_id           UUID NOT NULL REFERENCES competition_policies(id) ON DELETE CASCADE,
    priority            INTEGER NOT NULL CHECK (priority > 0),
    rule_code           VARCHAR(60) NOT NULL,
    direction           VARCHAR(10) NOT NULL DEFAULT 'DESC' CHECK (direction IN ('ASC', 'DESC')),
    config_json         JSONB NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS competition_policy_versions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    policy_id           UUID NOT NULL REFERENCES competition_policies(id) ON DELETE CASCADE,
    version_number      INTEGER NOT NULL,
    rules_snapshot_json JSONB NOT NULL,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (policy_id, version_number)
);

-- ── 6. ATHLETE CAREER & TRANSFER MARKET INTELLIGENCE ────────────────────────
CREATE TABLE IF NOT EXISTS athlete_market_valuations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    estimated_value     NUMERIC(14,2) NOT NULL,
    currency            VARCHAR(3) NOT NULL DEFAULT 'INR',
    factors_json        JSONB NOT NULL DEFAULT '[]'::jsonb,
    calculated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS transfer_negotiations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    from_club_id        UUID REFERENCES clubs(id),
    to_club_id          UUID NOT NULL REFERENCES clubs(id),
    status              VARCHAR(30) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACCEPTED', 'REJECTED', 'WITHDRAWN')),
    initiated_by        UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS transfer_offers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    negotiation_id      UUID NOT NULL REFERENCES transfer_negotiations(id) ON DELETE CASCADE,
    offered_by_club_id  UUID NOT NULL REFERENCES clubs(id),
    transfer_fee        NUMERIC(14,2) NOT NULL CHECK (transfer_fee >= 0),
    proposed_salary     NUMERIC(14,2) NOT NULL CHECK (proposed_salary >= 0),
    currency            VARCHAR(3) NOT NULL DEFAULT 'INR',
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'COUNTERED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS transfer_offer_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    offer_id            UUID NOT NULL REFERENCES transfer_offers(id) ON DELETE CASCADE,
    actor_user_id       UUID NOT NULL REFERENCES users(id),
    action              VARCHAR(30) NOT NULL,
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS athlete_agent_relationships (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    agent_user_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    commission_percent  NUMERIC(5,2) NOT NULL DEFAULT 5.00 CHECK (commission_percent BETWEEN 0 AND 50),
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (athlete_id, agent_user_id)
);

CREATE TABLE IF NOT EXISTS contract_renewal_proposals (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    contract_id         UUID REFERENCES player_contracts(id) ON DELETE SET NULL,
    athlete_id          UUID NOT NULL REFERENCES athletes(id) ON DELETE CASCADE,
    club_id             UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    proposed_salary     NUMERIC(14,2) NOT NULL CHECK (proposed_salary > 0),
    proposed_end_date   DATE NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'PROPOSED' CHECK (status IN ('PROPOSED', 'ACCEPTED', 'REJECTED')),
    proposed_by         UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
