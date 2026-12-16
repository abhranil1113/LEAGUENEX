# Athletes & Self-Service API (`/api/v1/athletes`, `/api/v1/me/athlete`)

## Athlete Management (`/api/v1/athletes`)
- `GET /api/v1/athletes` (`ATHLETE_READ`) — Paginated, organization/club/team-scoped search (`name`, `status`, `nationality`, `clubId`, `teamId`).
- `POST /api/v1/athletes` (`ATHLETE_WRITE`) — Create athlete profile.
- `GET /api/v1/athletes/{athleteId}`, `PUT /api/v1/athletes/{athleteId}`, `PATCH /api/v1/athletes/{athleteId}/status`, `DELETE /api/v1/athletes/{athleteId}`.
- Sport profiles: `GET` / `POST` `/api/v1/athletes/{athleteId}/sport-profiles`, `PUT` / `DELETE` `.../sport-profiles/{profileId}`.
- Documents: `GET` / `POST` `/api/v1/athletes/{athleteId}/documents`, `PATCH .../documents/{documentId}/verify`, `DELETE .../documents/{documentId}`.
- User linking: `POST` / `DELETE` `/api/v1/athletes/{athleteId}/link-user`.
- Registrations, contracts, transfers, statistics, rankings, and disciplinary history: `GET` sub-resources under `/api/v1/athletes/{athleteId}/...`.

## Athlete Self-Service (`/api/v1/me/athlete`)
- `GET /api/v1/me/athlete` (`ATHLETE_READ`) — Retrieve linked athlete profile.
- `PATCH /api/v1/me/athlete` — Update allowed self-service fields.
- `GET /api/v1/me/athlete/contracts`, `GET /api/v1/me/athlete/registrations`.
