# Module Boundaries

Each business domain under `com.leaguenex` is organized into `api` (REST controllers), `application` (transactional services), `domain` (JPA entities), `dto` (records + Bean Validation), and `infrastructure` (Spring Data repositories / external adapters):

- `identity` — Users, JWT, refresh tokens, password reset, roles/permissions, `ScopedAccessService`.
- `league` — Organizations, sports, rulesets, leagues, seasons, announcements, transfer windows.
- `club` — Clubs, teams, club memberships, team memberships, rosters.
- `athlete` — Athletes, sport profiles, documents, user links, self-service.
- `registration` — Athlete competition/team registrations and approval history.
- `contract` — Player contracts, lifecycle, documents.
- `transfer` — Player transfers, approvals, transfer window validation.
- `competition` — Competition formats, competitions, stages, groups, enrolled teams.
- `venue` — Venues, availability windows, blackout/booking conflict checks.
- `fixture` — Fixtures, schedules, official assignments.
- `match` — Live matches, lineups, events, results, verification, reconciliation, statistics.
- `standings` — Standings calculation, snapshots, athlete/team rankings.
- `discipline` — Disciplinary cases, actions, suspensions, appeals, referee reports.
- `notification` — User notifications, preferences, `NotificationDeliveryWorker`.
- `analytics` — Aggregated league, club, team, athlete, and match reporting.
- `common` — `api` (`ApiResponse`, `ApiError`, `PageResponse`), `exception`, `storage` (`FileService`, `MalwareScanner`), `settings` (`SystemSettingsService`), `audit` (`AuditOperationsService`), `outbox` (`OutboxPublisherWorker`, `IdempotentEventConsumer`), `websocket`, `lookup`, `search`.
