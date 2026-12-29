# LEAGUENEX Frontend Workspace (7 Role-Based Applications)

## Applications & Fixed Development Ports

| Portal | Workspace Package | Backend Role | Port | URL |
|---|---|---|---:|---|
| LEAGUENEX Platform Admin | `@leaguenex/super-admin` | `SUPER_ADMIN` | 5173 | http://localhost:5173 |
| LEAGUENEX League Operations | `@leaguenex/league-admin` | `LEAGUE_ADMIN` | 5174 | http://localhost:5174 |
| LEAGUENEX Club & Squad Portal | `@leaguenex/club-admin` | `CLUB_ADMIN` | 5175 | http://localhost:5175 |
| LEAGUENEX Coach & Team Portal | `@leaguenex/coach` | `COACH` | 5176 | http://localhost:5176 |
| LEAGUENEX Athlete Self-Service | `@leaguenex/athlete` | `ATHLETE` | 5177 | http://localhost:5177 |
| LEAGUENEX Match Official Portal | `@leaguenex/referee` | `REFEREE` | 5178 | http://localhost:5178 |
| LEAGUENEX Fan Portal | `@leaguenex/fan` | `FAN` | 5179 | http://localhost:5179 |

Each Vite config sets `strictPort: true` on its assigned port and shares `@leaguenex/shared` (`frontend/packages/shared/`).

## Prerequisites

- Node.js 20+ (verified with Node v24.13.0)
- npm 10+
- Running LEAGUENEX Spring Boot backend (`http://localhost:8080`)

## Installation

```bash
npm --prefix frontend install
```

Or from root:

```bash
npm run install:frontend
```

## Environment Variables

Each app includes `.env.example`:

```env
VITE_API_BASE_URL=http://localhost:8080
```

Never place backend secrets (`JWT_SECRET`, `DB_PASSWORD`, etc.) in frontend `.env` files.

## Development Commands

Start individual portals:

```bash
npm run dev:super-admin   # :5173
npm run dev:league-admin  # :5174
npm run dev:club-admin    # :5175
npm run dev:coach         # :5176
npm run dev:athlete       # :5177
npm run dev:referee       # :5178
npm run dev:fan           # :5179
```

Start all seven portals concurrently:

```bash
npm run dev:all
```

## Testing, Type Checking & Production Builds

```bash
npm run test        # Vitest unit & component suite
npm run typecheck   # TypeScript verification for shared + all 6 apps
npm run build:all   # Production Vite build for all 6 apps
```
