# Leagues, Organizations, Seasons, Announcements & Transfer Windows API

## Organizations (`/api/v1/organizations`)
- `GET /api/v1/organizations` (`LEAGUE_READ`) — Scoped to organizations the user belongs to (or all for `SUPER_ADMIN`).
- `POST /api/v1/organizations` (`IDENTITY_MANAGE`) — Creates organization and establishes creator membership.
- `GET /api/v1/organizations/{orgId}`, `PUT /api/v1/organizations/{orgId}`, `PATCH /api/v1/organizations/{orgId}/status` (`LEAGUE_READ` / `LEAGUE_WRITE` + org scope).
- `GET` / `POST` / `PATCH` / `DELETE` `/api/v1/organizations/{orgId}/members` — Manage organization memberships.

## Leagues (`/api/v1/leagues`)
- `GET /api/v1/leagues` (`LEAGUE_READ`) — Paginated filterable listing (`organizationId`, `sportId`, `status`, `countryCode`).
- `POST /api/v1/leagues` (`LEAGUE_WRITE` + org scope + `Idempotency-Key`) — Validates unique slug within organization and active sport.
- `GET /api/v1/leagues/{leagueId}`, `PUT /api/v1/leagues/{leagueId}`, `PATCH /api/v1/leagues/{leagueId}/status`, `DELETE /api/v1/leagues/{leagueId}` (soft archive).
- `GET /api/v1/leagues/{leagueId}/statistics` (`ANALYTICS_READ` + league scope).
- `GET` / `POST` / `DELETE` `/api/v1/leagues/{leagueId}/members`.

## Seasons, Announcements & Transfer Windows
- `GET` / `POST` `/api/v1/leagues/{leagueId}/seasons`, `GET` / `PUT` / `PATCH .../status` `/api/v1/leagues/{leagueId}/seasons/{seasonId}`.
- `GET` / `POST` `/api/v1/leagues/{leagueId}/announcements`, `GET` / `PUT` / `DELETE` `.../announcements/{announcementId}`, `PATCH .../publish` (broadcasts post-commit to `/topic/leagues/{leagueId}/announcements`).
- `GET` / `POST` `/api/v1/leagues/{leagueId}/transfer-windows`, `GET` / `PUT` / `PATCH .../activate` / `PATCH .../deactivate` `.../transfer-windows/{windowId}`.
