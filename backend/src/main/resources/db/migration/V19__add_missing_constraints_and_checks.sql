-- Discipline: action_type-specific requirements
ALTER TABLE disciplinary_actions
    ADD CONSTRAINT ck_disciplinary_suspension_positive
    CHECK (action_type <> 'SUSPENSION'
           OR (suspension_matches IS NOT NULL AND suspension_matches > 0));

ALTER TABLE disciplinary_actions
    ADD CONSTRAINT ck_disciplinary_fine_positive
    CHECK (action_type <> 'FINE'
           OR (fine_amount IS NOT NULL AND fine_amount > 0));

-- Registration: reviewed states must record reviewer
ALTER TABLE athlete_registrations
    ADD CONSTRAINT ck_registration_reviewed_by
    CHECK (status NOT IN ('APPROVED', 'REJECTED')
           OR reviewed_by IS NOT NULL);

-- Country codes: ISO-2 uppercase
ALTER TABLE organizations
    ADD CONSTRAINT ck_organizations_country_code
    CHECK (country_code IS NULL OR country_code ~ '^[A-Z]{2}$');
ALTER TABLE leagues
    ADD CONSTRAINT ck_leagues_country_code
    CHECK (country_code IS NULL OR country_code ~ '^[A-Z]{2}$');
ALTER TABLE clubs
    ADD CONSTRAINT ck_clubs_country_code
    CHECK (country_code IS NULL OR country_code ~ '^[A-Z]{2}$');
ALTER TABLE venues
    ADD CONSTRAINT ck_venues_country_code
    CHECK (country_code IS NULL OR country_code ~ '^[A-Z]{2}$');
ALTER TABLE athletes
    ADD CONSTRAINT ck_athletes_nationality
    CHECK (nationality IS NULL OR nationality ~ '^[A-Z]{2}$');

-- Currency codes: ISO-4217 uppercase
ALTER TABLE player_contracts
    ADD CONSTRAINT ck_contracts_currency
    CHECK (currency IS NULL OR currency ~ '^[A-Z]{3}$');
ALTER TABLE player_transfers
    ADD CONSTRAINT ck_transfers_currency
    CHECK (currency IS NULL OR currency ~ '^[A-Z]{3}$');
ALTER TABLE disciplinary_actions
    ADD CONSTRAINT ck_disciplinary_actions_currency
    CHECK (currency IS NULL OR currency ~ '^[A-Z]{3}$');

-- Users: email shape (defense in depth; Bean Validation is primary)
ALTER TABLE users
    ADD CONSTRAINT ck_users_email_format
    CHECK (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$');

-- Match events: reversal tracking for append-only corrections
ALTER TABLE match_events
    ADD COLUMN reversed_at      TIMESTAMPTZ,
    ADD COLUMN reversed_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN reversal_reason  TEXT;
CREATE INDEX idx_match_events_reversed ON match_events (reversed_at)
    WHERE reversed_at IS NOT NULL;

-- Match results: reconciliation against event ledger
ALTER TABLE match_results
    ADD COLUMN reconciled_at          TIMESTAMPTZ,
    ADD COLUMN reconciliation_status  VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (reconciliation_status IN ('PENDING', 'MATCHED', 'MISMATCH', 'SKIPPED', 'MANUAL_REVIEW'));
CREATE INDEX idx_match_results_reconciliation ON match_results (reconciliation_status)
    WHERE reconciliation_status IN ('PENDING', 'MISMATCH', 'MANUAL_REVIEW');

-- Competition standings: idempotent rebuild watermark
ALTER TABLE competition_standings
    ADD COLUMN source_max_verified_at TIMESTAMPTZ;

-- Competition teams: eligibility verification columns
ALTER TABLE competition_teams
    ADD COLUMN eligibility_verified_at TIMESTAMPTZ,
    ADD COLUMN eligibility_verified_by UUID REFERENCES users(id) ON DELETE SET NULL;

-- updated_at trigger (defense-in-depth only; JPA remains the primary mechanism)
CREATE OR REPLACE FUNCTION trg_set_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DO $$
DECLARE
    t TEXT;
    tables TEXT[] := ARRAY[
        'users',
        'organizations',
        'leagues',
        'seasons',
        'clubs',
        'teams',
        'athletes',
        'athlete_sport_profiles',
        'competitions',
        'player_contracts',
        'venues',
        'fixtures',
        'matches',
        'competition_standings',
        'athlete_competition_statistics',
        'disciplinary_cases',
        'competition_formats',
        'league_announcements',
        'user_preferences',
        'system_settings'
    ];
BEGIN
    FOREACH t IN ARRAY tables LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS set_updated_at ON %I', t);
        EXECUTE format(
            'CREATE TRIGGER set_updated_at BEFORE UPDATE ON %I '
            'FOR EACH ROW EXECUTE FUNCTION trg_set_updated_at()',
            t
        );
    END LOOP;
END $$;
