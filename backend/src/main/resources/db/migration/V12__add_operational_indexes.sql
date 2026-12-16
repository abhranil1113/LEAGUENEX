-- Additional indexes for common filters, reporting and operational workflows.
CREATE INDEX idx_seasons_dates ON seasons (start_date, end_date);
CREATE INDEX idx_competitions_dates ON competitions (start_date, end_date);
CREATE INDEX idx_fixtures_status_start ON fixtures (status, scheduled_start);
CREATE INDEX idx_fixtures_venue_start ON fixtures (venue_id, scheduled_start) WHERE venue_id IS NOT NULL;
CREATE INDEX idx_matches_status_updated ON matches (status, updated_at);
CREATE INDEX idx_registrations_athlete ON athlete_registrations (athlete_id, submitted_at DESC);
CREATE INDEX idx_transfers_athlete_history ON player_transfers (athlete_id, requested_at DESC);
CREATE INDEX idx_contracts_dates ON player_contracts (start_date, end_date);
CREATE INDEX idx_disciplinary_subject_athlete ON disciplinary_cases (athlete_id, created_at DESC) WHERE athlete_id IS NOT NULL;
CREATE INDEX idx_match_events_athlete ON match_events (athlete_id, occurred_at) WHERE athlete_id IS NOT NULL;
