-- LEAGUENEX V25: Non-duplicating column enhancements on core tables.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS avatar_url TEXT,
    ADD COLUMN IF NOT EXISTS bio TEXT,
    ADD COLUMN IF NOT EXISTS preferred_language VARCHAR(10) DEFAULT 'en',
    ADD COLUMN IF NOT EXISTS two_factor_enabled BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS last_password_change_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS marketing_opt_in BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE athletes
    ADD COLUMN IF NOT EXISTS passport_number VARCHAR(40),
    ADD COLUMN IF NOT EXISTS emergency_contact_name VARCHAR(120),
    ADD COLUMN IF NOT EXISTS emergency_contact_phone VARCHAR(30);

ALTER TABLE teams
    ADD COLUMN IF NOT EXISTS home_venue_id UUID REFERENCES venues(id),
    ADD COLUMN IF NOT EXISTS head_coach_user_id UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS captain_athlete_id UUID REFERENCES athletes(id),
    ADD COLUMN IF NOT EXISTS budget_amount NUMERIC(14,2),
    ADD COLUMN IF NOT EXISTS sponsor_organization_id UUID REFERENCES organizations(id);

ALTER TABLE leagues
    ADD COLUMN IF NOT EXISTS logo_file_id UUID REFERENCES file_uploads(id),
    ADD COLUMN IF NOT EXISTS banner_file_id UUID REFERENCES file_uploads(id),
    ADD COLUMN IF NOT EXISTS prize_pool_amount NUMERIC(14,2),
    ADD COLUMN IF NOT EXISTS broadcast_partner VARCHAR(180),
    ADD COLUMN IF NOT EXISTS official_ruleset_id UUID REFERENCES sport_rulesets(id);

ALTER TABLE matches
    ADD COLUMN IF NOT EXISTS attendance_count INTEGER,
    ADD COLUMN IF NOT EXISTS weather_conditions JSONB,
    ADD COLUMN IF NOT EXISTS broadcast_url TEXT,
    ADD COLUMN IF NOT EXISTS streaming_platform VARCHAR(80),
    ADD COLUMN IF NOT EXISTS var_used BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE player_contracts
    ADD COLUMN IF NOT EXISTS release_clause_amount NUMERIC(14,2),
    ADD COLUMN IF NOT EXISTS bonus_structure JSONB,
    ADD COLUMN IF NOT EXISTS image_rights JSONB,
    ADD COLUMN IF NOT EXISTS agent_user_id UUID REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS signing_bonus NUMERIC(14,2);

ALTER TABLE clubs
    ADD COLUMN IF NOT EXISTS stadium_venue_id UUID REFERENCES venues(id),
    ADD COLUMN IF NOT EXISTS training_facility_venue_id UUID REFERENCES venues(id),
    ADD COLUMN IF NOT EXISTS youth_academy_status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS financial_rating VARCHAR(10),
    ADD COLUMN IF NOT EXISTS logo_file_id UUID REFERENCES file_uploads(id);

ALTER TABLE venues
    ADD COLUMN IF NOT EXISTS seating_capacity INTEGER,
    ADD COLUMN IF NOT EXISTS pitch_type VARCHAR(40),
    ADD COLUMN IF NOT EXISTS lighting_system BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS parking_spaces INTEGER,
    ADD COLUMN IF NOT EXISTS accessibility_features JSONB;

ALTER TABLE sports
    ADD COLUMN IF NOT EXISTS governing_body VARCHAR(180),
    ADD COLUMN IF NOT EXISTS official_rules_url TEXT,
    ADD COLUMN IF NOT EXISTS popularity_score SMALLINT,
    ADD COLUMN IF NOT EXISTS olympic_sport BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE competitions
    ADD COLUMN IF NOT EXISTS prize_pool NUMERIC(14,2),
    ADD COLUMN IF NOT EXISTS broadcast_rights_holder VARCHAR(180),
    ADD COLUMN IF NOT EXISTS title_sponsor_id UUID REFERENCES sponsors(id);
