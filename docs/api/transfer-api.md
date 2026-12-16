# Transfers & Contracts API (`/api/v1/transfers`, `/api/v1/contracts`)

## Transfers (`/api/v1/transfers`)
- `GET /api/v1/transfers` (`TRANSFER_REVIEW` / `CLUB_READ`) — Scoped paginated listing.
- `POST /api/v1/transfers` (`CLUB_WRITE` + `Idempotency-Key`) — Validates active transfer window, source/destination teams, and no duplicate active transfer.
- `GET /api/v1/transfers/{transferId}` — Scoped detail retrieval.
- Lifecycle transitions (transactional with `FOR UPDATE` locking and post-commit `/user/queue/transfers` WebSocket notification):
  - `POST /api/v1/transfers/{transferId}/submit` (`REQUESTED` → `UNDER_REVIEW`)
  - `POST /api/v1/transfers/{transferId}/approve` (`UNDER_REVIEW` → `APPROVED`)
  - `POST /api/v1/transfers/{transferId}/reject` (`UNDER_REVIEW` → `REJECTED`)
  - `POST /api/v1/transfers/{transferId}/complete` (`APPROVED` → `COMPLETED`; closes source contract, creates destination contract, updates registration)
  - `POST /api/v1/transfers/{transferId}/cancel` (`ACTIVE` → `CANCELLED`)
- `GET /api/v1/transfers/{transferId}/history`, `GET /api/v1/transfers/{transferId}/approvals`.

## Contracts (`/api/v1/contracts`)
- `GET` / `POST` `/api/v1/contracts`, `GET` / `PUT` `/api/v1/contracts/{contractId}`, `POST .../activate`, `POST .../terminate`, `POST .../documents`, `GET .../documents`.
