# NETRA VPN — API Reference

Status: implemented in `backend/app`. The API is versioned under `/api/v1/`.
Interactive OpenAPI docs (`/docs`, `/redoc`, `/openapi.json`) are enabled outside
production and disabled when `ENVIRONMENT=production`.

---

## 1. Endpoints

| Method | Path | Auth | Notes |
|---|---|---|---|
| `GET` | `/api/v1/health` | Public | Liveness. Returns `status`, `database` (`unchecked`), `version`. |
| `GET` | `/api/v1/health/ready` | Public | Readiness. Executes `SELECT 1`; returns `503` when the database is unavailable. |
| `GET` | `/api/v1/config` | Public | App version/config. Optional `platform=android` and `version_code`. |
| `POST` | `/api/v1/auth/register` | Public | Creates an account and a free subscription. Returns `201` + user; never returns tokens or hashes. |
| `POST` | `/api/v1/auth/login` | Public | Returns access + refresh tokens. Optional UUID `device_id` links the refresh token to a device. |
| `POST` | `/api/v1/auth/refresh` | Public | Rotates the refresh token; returns a new token pair. |
| `POST` | `/api/v1/auth/logout` | Bearer | `204`. Optional body `{"refresh_token": "..."}` revokes that token family; an empty body revokes all active refresh tokens for the user. |
| `GET` | `/api/v1/users/me` | Bearer | Current profile. |
| `PATCH` | `/api/v1/users/me` | Bearer | Updates `display_name`. |
| `GET` | `/api/v1/subscriptions` | Bearer | Current user's subscriptions (`items`). |
| `GET` | `/api/v1/devices` | Bearer | Current user's registered devices. |
| `POST` | `/api/v1/devices` | Bearer | Registers or refreshes a device by `(user_id, device_name, platform)`. `201`. |
| `DELETE` | `/api/v1/devices/{id}` | Bearer | `204`. Revokes the device, its refresh tokens, and cascading profiles. |
| `GET` | `/api/v1/servers` | Public | Server catalog. Filters: `country`, `protocol`, `status`, `premium`; pagination: `limit` (1–100), `offset`. |
| `GET` | `/api/v1/protocols` | Public | Protocol registry with honest capability metadata. |
| `GET` | `/api/v1/vpn-profiles` | Bearer | Metadata for the user's VPN profiles. Optional `device_id`. Secrets are never returned. |
| `POST` | `/api/v1/vpn-profiles` | Bearer | `201`. Encrypts profile credentials at rest; rejects protocols not supported by the client and unavailable servers. |
| `GET` | `/api/v1/vpn-profiles/{id}` | Bearer | Owned profile metadata only. |
| `DELETE` | `/api/v1/vpn-profiles/{id}` | Bearer | `204`. Owned profiles only. |
| `POST` | `/api/v1/diagnostics/events` | Bearer | `201`. Accepts sanitized events; redacts secrets server-side before storage. |
| `GET` | `/api/v1/diagnostics/events` | Bearer | Owned events, newest first; `limit`/`offset`. |

List responses use `{ "items": [...], "total": N, "limit": N, "offset": N }`.
Timestamps are UTC ISO-8601; IDs are UUID strings (protocol IDs are short strings).

Android DTOs in `android/core/network` require at least: `health` (`status`, `database`,
`version`), `register` (returns user), login/refresh (token pair), users/me, subscriptions,
devices, and servers.

---

## 2. Authentication and sessions

- Passwords are hashed with **Argon2id** (`argon2-cffi`); plaintext passwords are never stored.
- Access tokens are short-lived HS256 JWTs with `sub`, `iat`, `exp`, `iss`, `jti`, and
  `type=access`. Send as `Authorization: Bearer <token>`.
- Refresh tokens are opaque high-entropy values. Only their SHA-256 hash is stored.
- Each login creates a refresh-token family. Every refresh rotates the token; the old token
  is marked revoked and linked to its replacement.
- Reuse of an already-revoked refresh token revokes every active token in that family and
  returns `401 invalid_refresh_token` (reuse detection).
- Logout and device revocation invalidate refresh tokens; revoked/expired tokens cannot be
  used. Authentication errors for login are generic and do not enumerate users.
- Production configuration refuses to start with development-default or short JWT secrets.

---

## 3. Error envelope

All non-2xx responses use:

```json
{
  "error": {
    "code": "validation_error",
    "message": "Request validation failed",
    "details": [
      { "field": "email", "issue": "value is not a valid email address" }
    ],
    "request_id": "..."
  }
}
```

- `code` is stable and machine-readable; `request_id` is also returned as `X-Request-ID`.
- Messages are safe for clients: no stack traces, SQL, file paths, submitted values, or secrets.
- Validation `details` list field names and issues only; submitted passwords are never echoed.
- Security headers on API responses: `X-Content-Type-Options: nosniff`,
  `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`; production also sets `Cache-Control: no-store`.
- Readiness `503` uses the health schema instead of the error envelope so orchestrators can
  inspect `status`/`database`.

| Status | Typical code | Meaning |
|---|---|---|
| 200 / 201 / 204 | — | Success |
| 400 | `bad_request` | Malformed request |
| 401 | `authentication_required`, `invalid_token`, `invalid_credentials`, `invalid_refresh_token` | Missing/invalid credentials or token |
| 403 | `forbidden` | Authenticated but not permitted |
| 404 | `not_found`, resource-specific `*_not_found` | Missing resource or not owned by caller |
| 405 | `method_not_allowed` | Unsupported method |
| 409 | `conflict`, `email_exists`, `server_unavailable` | Conflict with current state |
| 422 | `validation_error`, `protocol_unsupported`, `unknown_protocol`, `protocol_not_available`, ... | Validation or rule failure |
| 429 | `rate_limited` | Rate limit exceeded (`Retry-After` header) |
| 500 | `internal_error` | Unexpected server error (details not exposed) |
| 503 | — | Dependency unavailable on readiness |

---

## 4. Rate limiting

- Auth routes are limited per client IP using a process-local sliding window
  (`AUTH_RATE_LIMIT_REQUESTS`, `AUTH_RATE_LIMIT_WINDOW_SECONDS`; defaults 20/60s).
- Diagnostics ingestion is limited per authenticated user using the same knobs.
- Exceeding a limit returns `429` with `Retry-After`.
- The limiter is **in-memory and per worker**. A multi-worker or multi-instance deployment
  should replace it with a shared store (for example Redis) or apply edge limits (nginx
  config includes a basic per-IP request-rate guard).

---

## 5. Data and protocol rules

- Public schemas never include password hashes, refresh tokens, access tokens, encrypted
  credential blobs, private keys, PSKs, or raw VPN secrets.
- VPN profile credentials are encrypted with Fernet (`VPN_ENCRYPTION_KEY`, from
  environment/KMS) before database storage and are not returned by any current endpoint.
- Creating a VPN profile requires an owned device, an online server that supports the
  protocol, and a protocol marked `client_supported=true`.
- The seeded registry is honest about platform capability:
  - `l2tp_ipsec`: `unsupported_by_platform` — Android public APIs do not expose an
    L2TP/IPsec client; profile creation is rejected with `protocol_unsupported`.
  - `ikev2_ipsec`: `system_managed`, `client_supported=true`, `requires_android_api=30`.
  - `wireguard`: `planned`, `client_supported=false`.
- Demo servers (only when `SEED_DEMO_CATALOG=true` outside production) use reserved
  `.invalid` hostnames, `offline` status, and load `0`. Production rejects that flag.
- Diagnostics messages/details are passed through the same redaction routines used for
  logging before storage; detail payloads are size/entry-limited.

---

## 6. Configuration

All configuration comes from environment variables / `.env` (see `backend/.env.example`).
Important variables: `ENVIRONMENT`, `DATABASE_URL`, `JWT_SECRET_KEY`,
`VPN_ENCRYPTION_KEY`, `AUTO_CREATE_TABLES`, `SEED_DEMO_CATALOG`, rate-limit settings and
`CORS_ORIGINS`. Production fails fast when secrets are missing/default/short, debug is on,
or development-only table auto-creation/demo seeding is enabled. Schema changes are applied
only through Alembic (`alembic upgrade head`).
