# Competitions, Formats & Standings API

## Competition Formats (`/api/v1/competition-formats`)
- `GET` / `POST` `/api/v1/competition-formats`, `GET` / `PUT` / `DELETE` `/api/v1/competition-formats/{formatId}`.

## Competitions (`/api/v1/competitions`)
- `GET` / `POST` `/api/v1/competitions` (`LEAGUE_READ` / `COMPETITION_MANAGE`), `GET` / `PUT` / `PATCH .../status` `/api/v1/competitions/{competitionId}`.
- Stages: `GET` / `POST` `/api/v1/competitions/{competitionId}/stages`, `PUT` / `PATCH .../status` / `DELETE` `.../stages/{stageId}`.
- Groups: `GET` / `POST` `/api/v1/competitions/{competitionId}/groups`, `PUT` / `DELETE` `.../groups/{groupId}`.
- Enrolled Teams: `GET` / `POST` `/api/v1/competitions/{competitionId}/teams`, `PATCH .../approve`, `PATCH .../withdraw`, `DELETE .../teams/{teamId}`.

## Standings & Rankings (`/api/v1/standings`, `/api/v1/rankings`)
- `GET /api/v1/standings` & `GET /api/v1/standings/{competitionId}` — Public standings lookup.
- `POST /api/v1/standings/{competitionId}/recalculate` (`COMPETITION_MANAGE` + `Idempotency-Key`) — Recalculates standings using sport rulesets and broadcasts post-commit to `/topic/competitions/{competitionId}/standings`.
- `GET /api/v1/standings/{competitionId}/history`, `GET /api/v1/rankings/athletes`, `GET /api/v1/rankings/teams`.
