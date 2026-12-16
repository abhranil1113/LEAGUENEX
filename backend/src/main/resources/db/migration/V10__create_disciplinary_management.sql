CREATE TABLE disciplinary_cases (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    competition_id  UUID REFERENCES competitions(id) ON DELETE SET NULL,
    match_id        UUID REFERENCES matches(id) ON DELETE SET NULL,
    subject_type    VARCHAR(20) NOT NULL CHECK (subject_type IN ('ATHLETE', 'TEAM', 'CLUB')),
    athlete_id      UUID REFERENCES athletes(id) ON DELETE RESTRICT,
    team_id         UUID REFERENCES teams(id) ON DELETE RESTRICT,
    club_id         UUID REFERENCES clubs(id) ON DELETE RESTRICT,
    title           VARCHAR(180) NOT NULL,
    description     TEXT NOT NULL,
    incident_at     TIMESTAMPTZ,
    status          VARCHAR(25) NOT NULL DEFAULT 'OPEN'
                    CHECK (status IN ('OPEN', 'UNDER_INVESTIGATION', 'DECIDED', 'APPEALED', 'CLOSED', 'DISMISSED')),
    reported_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    assigned_to     UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (
        (subject_type = 'ATHLETE' AND athlete_id IS NOT NULL AND team_id IS NULL AND club_id IS NULL) OR
        (subject_type = 'TEAM' AND athlete_id IS NULL AND team_id IS NOT NULL AND club_id IS NULL) OR
        (subject_type = 'CLUB' AND athlete_id IS NULL AND team_id IS NULL AND club_id IS NOT NULL)
    )
);
CREATE INDEX idx_disciplinary_cases_status ON disciplinary_cases (status, created_at);
CREATE INDEX idx_disciplinary_cases_competition ON disciplinary_cases (competition_id, status);

CREATE TABLE disciplinary_actions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    case_id         UUID NOT NULL REFERENCES disciplinary_cases(id) ON DELETE CASCADE,
    action_type     VARCHAR(30) NOT NULL
                    CHECK (action_type IN ('WARNING', 'FINE', 'SUSPENSION', 'POINTS_DEDUCTION', 'DISQUALIFICATION', 'OTHER')),
    description     TEXT NOT NULL,
    suspension_matches INTEGER CHECK (suspension_matches IS NULL OR suspension_matches >= 0),
    fine_amount     NUMERIC(14,2) CHECK (fine_amount IS NULL OR fine_amount >= 0),
    currency        CHAR(3),
    effective_from  DATE,
    effective_to    DATE,
    issued_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    issued_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from),
    CHECK (fine_amount IS NULL OR currency IS NOT NULL)
);
CREATE INDEX idx_disciplinary_actions_case ON disciplinary_actions (case_id, issued_at);

CREATE TABLE disciplinary_appeals (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    case_id         UUID NOT NULL REFERENCES disciplinary_cases(id) ON DELETE CASCADE,
    action_id       UUID REFERENCES disciplinary_actions(id) ON DELETE SET NULL,
    submitted_by    UUID REFERENCES users(id) ON DELETE SET NULL,
    grounds         TEXT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED'
                    CHECK (status IN ('SUBMITTED', 'UNDER_REVIEW', 'UPHELD', 'PARTIALLY_UPHELD', 'OVERTURNED', 'WITHDRAWN')),
    decision        TEXT,
    decided_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    submitted_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_at      TIMESTAMPTZ
);
CREATE INDEX idx_disciplinary_appeals_case ON disciplinary_appeals (case_id, status);
