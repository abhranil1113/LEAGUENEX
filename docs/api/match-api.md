# Matches, Fixtures & Live WebSocket API

## Matches (`/api/v1/matches`)
- `GET /api/v1/matches`, `POST /api/v1/matches` (`MATCH_OPERATE`), `GET /api/v1/matches/{matchId}`.
- Lifecycle: `PATCH .../start`, `.../halftime`, `.../resume`, `.../suspend`, `.../complete`, `.../abandon`, `.../void`.
- Officials & Lineups: `GET` / `POST` / `DELETE` `.../officials`, `GET` / `PUT` / `PATCH` `.../lineups`.
- Events: `GET` / `POST` `.../events`, `POST .../events/{eventId}/reverse` — Broadcasts post-commit to `/topic/matches/{matchId}`.
- Results & Stats: `GET` / `POST` / `PUT` `.../result`, `PATCH .../result/verify` (`RESULT_VERIFY`), `PATCH .../result/unverify`, `GET` / `POST` `.../reconcile`, `GET` / `PUT` `.../statistics/teams`, `.../statistics/athletes`.

## Live STOMP WebSocket (`/ws`)
- Subscribe: `/topic/matches/{matchId}` (`LEAGUE_READ` + league scope)
- Publish: `/app/matches/{matchId}/events` (`MATCH_OPERATE` + league scope)
- Heartbeat: `/app/matches/{matchId}/ping` → `/user/queue/pong`
