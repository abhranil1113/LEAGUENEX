# Database Schema Overview

LEAGUENEX uses PostgreSQL 13+ with 20 versioned Flyway migrations (`V1`–`V20`).

- **Identity & Security (`V1`, `V13`):** `users`, `roles`, `permissions`, `role_permissions`, `refresh_tokens`, `email_verification_tokens`, `password_reset_tokens`, `login_attempts`, `user_preferences`.
- **Organizations, Sports & Leagues (`V2`, `V3`, `V14`, `V17`):** `organizations`, `organization_memberships`, `sports`, `sport_rulesets`, `leagues`, `seasons`, `league_memberships`, `league_announcements`, `transfer_windows`.
- **Clubs, Teams & Athletes (`V3`, `V4`):** `clubs`, `club_memberships`, `teams`, `team_memberships`, `user_role_assignments`, `athletes`, `athlete_user_links`, `athlete_sport_profiles`, `athlete_documents`.
- **Competitions, Registrations, Contracts & Transfers (`V5`, `V6`, `V14`, `V15`):** `competition_formats`, `competitions`, `competition_stages`, `competition_groups`, `competition_teams`, `athlete_registrations`, `registration_history`, `player_contracts`, `contract_documents`, `player_transfers`, `transfer_approvals`, `transfer_history`.
- **Venues, Fixtures & Matches (`V7`, `V8`, `V16`, `V19`):** `venues`, `venue_availability`, `fixtures` (`btree_gist` exclusion constraint), `fixture_officials`, `matches`, `match_officials`, `match_lineups`, `match_events`, `match_results`, `match_team_statistics`, `match_athlete_statistics`.
- **Standings & Discipline (`V9`, `V10`, `V15`, `V16`):** `competition_standings`, `athlete_statistics`, `team_rankings`, `disciplinary_cases`, `disciplinary_actions`, `disciplinary_appeals`, `suspension_matches_served`, `referee_reports`.
- **Operations, Files & Audit (`V11`, `V12`, `V17`, `V18`):** `notifications`, `notification_delivery`, `audit_logs`, `outbox_events`, `processed_events`, `dead_letter_events`, `api_idempotency_keys`, `file_uploads`, `system_settings`.
