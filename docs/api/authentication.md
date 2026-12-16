# Authentication & Identity API (`/api/v1/auth`, `/api/v1/users`, `/api/v1/roles`)

## Public Endpoints (No JWT Required)

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/auth/register` | Register a new `ACTIVE` user; enforces strong password policy (8–128 chars, upper, lower, digit, special char). Returns `201` + `Authorization: Bearer` header. |
| `POST` | `/api/v1/auth/login` | Authenticate email/password (rate-limited after 10 failed attempts in 15 min per email/IP). Returns `200` + JWT access token + opaque refresh token. |
| `POST` | `/api/v1/auth/refresh` | Rotates refresh token using `FOR UPDATE` locking. Presenting a revoked token triggers reuse detection and revokes all user sessions. |
| `POST` | `/api/v1/auth/logout` | Revokes the supplied refresh token. |
| `POST` | `/api/v1/auth/forgot-password` | Rate-limited (5 requests / 15 min) out-of-band reset token generation via `PasswordResetTokenDelivery` (SMTP when `MAIL_ENABLED=true`). Never enumerates accounts or returns raw tokens. |
| `POST` | `/api/v1/auth/reset-password` | Atomically consumes reset token (`FOR UPDATE`), updates password hash, and revokes all active refresh tokens. |

## Authenticated Self-Service Endpoints

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/auth/change-password` | Verifies current password, updates hash, and revokes all active refresh tokens. |
| `GET` / `PATCH` | `/api/v1/auth/me` | Get or update current user profile (`firstName`, `lastName`, `phoneNumber`). |
| `GET` | `/api/v1/auth/sessions` | List active refresh-token sessions. |
| `DELETE` | `/api/v1/auth/sessions/{sessionId}` | Revoke a specific session. |
| `DELETE` | `/api/v1/auth/sessions` | Revoke all active sessions. |
| `GET` / `PUT` | `/api/v1/auth/me/preferences` | Read or upsert `user_preferences`. |

## Admin User & Role Management (`IDENTITY_MANAGE`)

- `GET /api/v1/users` — Paginated (`page`, `size`), organization-scoped for non-super-admins.
- `GET /api/v1/users/{userId}`, `PATCH /api/v1/users/{userId}/status`, `PATCH /activate`, `PATCH /deactivate`, `DELETE /api/v1/users/{userId}` — Enforces shared organization scope and writes `audit_logs`.
- `GET` / `POST` `/api/v1/users/{userId}/role-assignments`, `DELETE .../{assignmentId}`, `POST .../{assignmentId}/expire` — Validates target resource existence and scope; only `SUPER_ADMIN` may assign `SUPER_ADMIN` or unscoped roles.
- `GET /api/v1/roles`, `GET /api/v1/roles/{roleCode}/permissions`, `PUT /api/v1/roles/{roleCode}/permissions` (blocks `is_system=true`), `GET /api/v1/permissions`.
- `GET /api/v1/audit/login-attempts` — Filterable login attempt audit log.
