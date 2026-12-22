# LEAGUENEX — Enterprise Multi-Sport League Operations & Intelligence Platform

LEAGUENEX is a modular-monolith Java 21 / Spring Boot 3.4.3 backend for multi-organization, multi-sport league management (Cricket, Football, Basketball, and configurable sport rulesets).

## Core Features

- **Identity & Scoped RBAC:** JWT access tokens (`issuer=leaguenex`), rotating refresh tokens with reuse detection, BCrypt password hashing, rate-limited login & password reset, and resource-scoped role assignments (`organization`, `league`, `club`, `team`).
- **League, Club & Athlete Operations:** Organizations, sports & versioned JSONB rulesets, leagues, seasons, announcements, transfer windows, clubs, teams, athletes, registrations, contracts, and transfers.
- **Competitions, Venues, Fixtures & Live Matches:** Competition formats, stages/groups, venue availability & exclusion-constraint conflict checks, fixtures, match lineups, events, results, verification, standings, rankings, and disciplinary cases/appeals/referee reports.
- **Real-Time & Event-Driven Infrastructure:** Spring WebSocket (STOMP + SockJS) with JWT handshake/channel authorization and post-commit broadcasting; PostgreSQL transactional `outbox_events` publisher (`FOR UPDATE SKIP LOCKED`), Kafka `IdempotentEventConsumer` (`processed_events`), and `dead_letter_events` replay/retry/resolve operations.
- **Files, Audit, Settings, Lookups & Search:** Local file storage with `MalwareScanner` abstraction (ClamAV `INSTREAM` or safe `PENDING` fallback), immutable `audit_logs` with sensitive-field redaction, Redis-cached `system_settings`, ISO-2 country/enum lookups, and unified scoped search (`GET /api/v1/search`).

## Technology Stack

- **Backend:** Java 21, Spring Boot 3.4.3, Spring Web, Spring Data JPA, Spring Security, Spring Validation, Spring WebSocket, Spring Kafka, Spring Data Redis, Spring Mail, Springdoc OpenAPI 2.8.5, Spring Boot Actuator
- **Database:** PostgreSQL 13+, Flyway (`V1`–`V40`), HikariCP, Hibernate `ddl-auto: validate`
- **Testing:** JUnit 5, Mockito, MockMvc, Spring Security Test, Testcontainers (PostgreSQL)
- **DevOps:** Docker (multi-stage non-root build), Docker Compose, Kubernetes manifests, GitHub Actions, Prometheus

## Prerequisites

- JDK 21
- Maven 3.9+
- PostgreSQL 15+ (with `btree_gist` extension enabled for `V7`)
- Redis 7+
- Apache Kafka (optional for local API testing; required for outbox/consumer streaming)

## Setup & Running Locally

1. Copy `.env.example` to `.env` and set strong values (especially `JWT_SECRET` >= 32 bytes and `DB_PASSWORD`).
2. Start infrastructure services:
   ```bash
   docker compose -f infra/docker-compose.yml up -d postgres redis kafka
   ```
3. Run the backend (Flyway runs `V1`–`V40` automatically on startup):
   ```bash
   mvn -f backend/pom.xml spring-boot:run
   ```
4. Run tests:
   ```bash
   mvn -f backend/pom.xml clean verify
   ```

## Swagger / OpenAPI & WebSocket Endpoints

- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **Committed Spec:** `docs/api/openapi.yaml`
- **WebSocket Endpoint:** `ws://localhost:8080/ws` (SockJS + STOMP; pass JWT via `Authorization: Bearer <token>` on handshake or STOMP `CONNECT`, or `?token=<jwt>` query param).

## Security Considerations

- Never commit `.env`, database credentials, or `JWT_SECRET`.
- Malformed or expired `Authorization: Bearer` tokens are rejected with `401 Unauthorized`.
- File downloads require `virus_scan_status` to be `CLEAN` (or `SKIPPED`); when `CLAMAV_ENABLED=false`, uploads remain `PENDING` rather than being falsely marked clean.
- Email/SMS/Push notification channels require configured providers (`MAIL_ENABLED=true` for SMTP); unconfigured channels record `FAILED` rather than silently succeeding.

## Seven Role-Based Frontend Portals

| # | Role | Portal App | Port | Start Command |
|---|------|------------|------|---------------|
| 1 | `SUPER_ADMIN` | `frontend/apps/super-admin` | `5173` | `npm --prefix frontend run dev:super-admin` |
| 2 | `LEAGUE_ADMIN` | `frontend/apps/league-admin` | `5174` | `npm --prefix frontend run dev:league-admin` |
| 3 | `CLUB_ADMIN` | `frontend/apps/club-admin` | `5175` | `npm --prefix frontend run dev:club-admin` |
| 4 | `COACH` | `frontend/apps/coach` | `5176` | `npm --prefix frontend run dev:coach` |
| 5 | `ATHLETE` | `frontend/apps/athlete` | `5177` | `npm --prefix frontend run dev:athlete` |
| 6 | `REFEREE` | `frontend/apps/referee` | `5178` | `npm --prefix frontend run dev:referee` |
| 7 | `FAN` | `frontend/apps/fan` | `5179` | `npm --prefix frontend run dev:fan` |

Run all seven portals together:
```bash
npm --prefix frontend run dev:all
```
