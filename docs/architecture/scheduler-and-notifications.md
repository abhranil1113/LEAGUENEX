# LEAGUENEX Centralized Scheduler & Notification Automation

## Architecture Overview
- **Database Migration (`V28__create_central_scheduler_and_templates.sql`)**:
  - `scheduled_jobs`: persistent, restart-safe reminder jobs (`PENDING`, `PROCESSING`, `COMPLETED`, `CANCELLED`, `FAILED`) with `idempotency_key` (`eventType:aggregateId:recipientId:offsetMinutes:v{version}`), `claimed_at`, `lease_until`, `attempt_count`, `max_attempts`, and `next_retry_at`.
  - `scheduled_job_executions`: audit trail of job attempts, retry schedules, cancellations, and failures.
  - `reminder_rules`: global (`organization_id IS NULL`) and per-organization configurable offsets in minutes.
  - `notification_templates`: reusable title, body, and deep-link templates rendered in the recipient's IANA timezone (`user_preferences.timezone`, DST-aware).
  - `notification_delivery` + `notification_delivery_attempts`: lease-based (`claimed_at`, `lease_until`), exponential-backoff retry tracking with `correlation_id` and `idempotency_key`.

## Polling, Lease Recovery & Retry Policy
- **CentralSchedulerWorker**: polls every `5000ms` (`leaguenex.scheduler.poll-interval-ms`), claims due `PENDING` or expired-lease `PROCESSING` (`lease_until < now()`) rows using PostgreSQL `FOR UPDATE SKIP LOCKED` in a short transaction, then executes template rendering, eligibility checks, and notification dispatch outside the row lock.
- **Retry Backoff**: `min(3600s, 15s * 2^attempt + jitter(1..15s))` up to `max_attempts` (default `5`).
- **Quiet Hours**: respects `user_preferences.quiet_hours_start` and `quiet_hours_end` in the recipient's configured timezone, deferring execution by 15 minutes when inside quiet hours.

## Supported Notification Channels
- **IN_APP**: persisted in `notifications` and broadcast via STOMP `/user/queue/notifications`.
- **EMAIL**: dispatched by `NotificationDeliveryWorker` via `JavaMailSender` when `leaguenex.mail.enabled=true`.
- **PUSH / SMS**: `PushNotificationProvider` and `SmsNotificationProvider` abstractions; marked `FAILED` immediately if unconfigured (no fake success).
