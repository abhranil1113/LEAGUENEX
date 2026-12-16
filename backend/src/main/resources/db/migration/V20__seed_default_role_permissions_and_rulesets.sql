-- Default role->permission mappings. Scope (org/league/club/team) is never
-- encoded here; every business operation must additionally check
-- user_role_assignments via the application authorization service.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'LEAGUE_ADMIN'
  AND p.code IN (
      'LEAGUE_READ', 'LEAGUE_WRITE',
      'CLUB_READ', 'CLUB_WRITE',
      'ATHLETE_READ', 'ATHLETE_WRITE',
      'REGISTRATION_REVIEW', 'TRANSFER_REVIEW',
      'COMPETITION_MANAGE', 'FIXTURE_MANAGE',
      'MATCH_OPERATE', 'RESULT_VERIFY',
      'ANALYTICS_READ'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'CLUB_ADMIN'
  AND p.code IN (
      'CLUB_READ', 'CLUB_WRITE',
      'ATHLETE_READ', 'ATHLETE_WRITE',
      'REGISTRATION_REVIEW', 'TRANSFER_REVIEW'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'COACH'
  AND p.code IN (
      'CLUB_READ', 'ATHLETE_READ',
      'FIXTURE_MANAGE', 'MATCH_OPERATE'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'ATHLETE'
  AND p.code IN ('ATHLETE_READ', 'ANALYTICS_READ')
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'REFEREE'
  AND p.code IN ('MATCH_OPERATE', 'DISCIPLINE_MANAGE')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Seed one active ruleset per starter sport.
INSERT INTO sport_rulesets (sport_id, version, name, rules_config, is_active, effective_from)
SELECT s.id, '1.0', 'Standard ' || s.name || ' Ruleset', v.rules_config, TRUE, CURRENT_DATE
FROM sports s
JOIN (VALUES
    ('CRICKET', '{
        "points_for_win": 2,
        "points_for_tie": 1,
        "points_for_no_result": 1,
        "points_for_loss": 0,
        "tie_breakers": ["net_run_rate", "head_to_head", "wins"],
        "match_duration_minutes": 240,
        "min_rest_minutes": 720,
        "overs_per_innings_default": 50,
        "innings_per_match": 2
    }'::jsonb),
    ('FOOTBALL', '{
        "points_for_win": 3,
        "points_for_draw": 1,
        "points_for_loss": 0,
        "tie_breakers": ["goal_difference", "goals_scored", "head_to_head"],
        "match_duration_minutes": 90,
        "min_rest_minutes": 2880,
        "substitutions_allowed": 5,
        "halves": 2,
        "half_minutes": 45
    }'::jsonb),
    ('BASKETBALL', '{
        "points_for_win": 2,
        "points_for_loss": 1,
        "points_for_draw": null,
        "tie_breakers": ["point_difference", "points_scored", "head_to_head"],
        "match_duration_minutes": 48,
        "min_rest_minutes": 1440,
        "quarters": 4,
        "quarter_minutes": 12
    }'::jsonb)
) AS v(code, rules_config) ON v.code = s.code
ON CONFLICT (sport_id, version) DO NOTHING;
