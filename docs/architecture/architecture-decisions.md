# Architecture Decision Records (ADRs)

## ADR-001: Modular Monolith First
- **Decision:** Structure LEAGUENEX as a single Spring Boot deployable with strict package boundaries (`identity`, `league`, `club`, `athlete`, `competition`, `match`, `standings`, `discipline`, `notification`, `analytics`, `common`).
- **Rationale:** Enables ACID transactions across tightly coupled workflows (e.g., transfer completion updating contracts and registrations) while keeping future microservice extraction straightforward via `outbox_events`.

## ADR-002: Hibernate `ddl-auto: validate` + Flyway (`V1`–`V20`)
- **Decision:** Schema evolution is owned exclusively by Flyway SQL migrations (`V1`–`V20`); Hibernate only validates entity mappings at startup.
- **Rationale:** Preserves PostgreSQL-specific features (`JSONB`, `INET`, `btree_gist` exclusion constraints, partial unique indexes, `updated_at` triggers).

## ADR-003: Fail-Closed File Malware Scanning & Notification Delivery
- **Decision:** `MalwareScanner` defaults to `UnavailableMalwareScanner` (`PENDING`) when `CLAMAV_ENABLED=false`, and `NotificationDeliveryWorker` marks unconfigured external channels as `FAILED`.
- **Rationale:** Prevents falsely marking unscanned uploads `CLEAN` or unconfigured email/SMS/push deliveries `SENT`.
