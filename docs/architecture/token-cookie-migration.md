# Token Security & HttpOnly Refresh-Cookie Migration Plan

## Current State & Risks
- Currently, each frontend portal stores `accessToken` (15-minute TTL) and `refreshToken` (7-day TTL) in `localStorage` under a portal-specific prefix (`lx_<portal>:*`).
- **Risk:** `localStorage` is readable by any JavaScript executing in the same origin, making tokens vulnerable to exfiltration if an XSS vulnerability is ever introduced.

## Recommended Coordinated Migration (Backend + Frontend)
1. **Access Token:** Keep short-lived JWT access tokens in memory (`React` state / closure) rather than `localStorage`.
2. **Refresh Token (`HttpOnly; Secure; SameSite=Strict` Cookie):**
   - Backend `/api/v1/auth/login`, `/register`, and `/refresh` set `Set-Cookie: lx_refresh=<opaque_token>; HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth/refresh; Max-Age=604800`.
   - Frontend Axios configures `withCredentials: true` on auth refresh/logout calls and stops storing `refreshToken` in `localStorage`.
3. **CSRF Protection:**
   - Enable Spring Security `CookieCsrfTokenRepository.withHttpOnlyFalse()` (or double-submit `X-XSRF-TOKEN` header) for cookie-bearing `/api/v1/auth/refresh` and `/api/v1/auth/logout` endpoints.
4. **Rollout:** Implement behind a feature flag or dual-mode `AuthController` so existing mobile/API clients using JSON `refreshToken` continue to function during transition.
