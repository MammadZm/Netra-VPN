# NETRA VPN — Security Model

Status: controls described here are implemented and locally tested where `README.md`
reports verification. GitHub Actions runs, Docker/PostgreSQL runtime checks, live-device
tests and independent security review remain pending; no claim is made beyond that.

---

## 1. Principles

1. **Security is a first-class requirement.**
2. **No secrets in the repository, logs, or API responses.** This includes passwords,
   tokens, VPN keys/PSKs, signing keys, and certificates.
3. **Least privilege** for users, devices, services, and database roles.
4. **Honesty:** an authenticated account is never represented as an established tunnel.
5. **Fail safe and fail closed:** missing signing secrets must not produce an unsigned or
   mislabeled release; auth failures must not grant access.
6. **Public APIs only:** no root, Accessibility abuse, hidden APIs, or undocumented system
   modifications.

---

## 2. Assets and trust boundaries

| Asset | Where it lives | Sensitivity |
|---|---|---|
| User password | Backend DB (hash only) | Critical |
| Access token (JWT) | Client memory/secure storage; backend verifies | High |
| Refresh token | Client secure storage; backend stores **hash** | Critical |
| Device identity/key | Android Keystore-backed | Critical |
| VPN profile secrets (PSK/private key/etc.) | Backend (encrypted); delivered per device only | Critical |
| Signing keystore | CI secrets only, never repo | Critical |
| Server catalog / entitlement | Backend DB | Medium |
| Diagnostics | Client + backend | Low/Medium (must be sanitized) |

Trust boundaries: Android app ↔ HTTPS ↔ nginx/backend ↔ PostgreSQL. The VPN data plane is
separate; the backend is a control plane.

---

## 3. Threat summary and mitigations

| Threat | Mitigation |
|---|---|
| Credential stuffing / brute force | Argon2id hashing, rate limiting, generic auth errors |
| Token theft | Short-lived access tokens, refresh rotation + reuse detection, Keystore-backed storage |
| Interception (MITM) | HTTPS/TLS in production, no cleartext in release builds |
| Secrets in logs | Structured logging with redaction; no request bodies/headers logged in production |
| Secret leakage in API | Response schemas exclude secrets; profile secrets delivered only where required |
| Over-broad VPN routing | Explicit routes/DNS; no silent full-device capture without consent |
| Tunneling claimed without tunnel | State machine only reports CONNECTED on real tunnel confirmation |
| Tampering with builds | CI-built APKs, signed releases, checksums, verified package/signature |
| Device theft | Keystore-backed encryption; session revocation from account/devices |
| SQL injection | SQLAlchemy parameterized queries; no raw SQL string building |
| Malicious input | Pydantic validation, strict schemas, size limits |

---

## 4. Android security controls

- **Secret storage:** `:core:security` wraps storage so tokens/keys are encrypted using an
  Android Keystore–backed key (AES-GCM). The wrapper hides the implementation so it can be
  replaced; no app-held plaintext keys.
- **Keystore integration:** generate/use non-exportable keys; support StrongBox/hardware
  backing when available; handle key invalidation by clearing and re-authenticating.
- **No secrets in logs:** logging utility redacts tokens, passwords, keys, and sensitive
  headers. Debug HTTP logging is disabled in release; in debug it must still redact
  `Authorization`, cookies, and bodies containing credentials.
- **Network security config:** cleartext disabled by default and in release; debug allows
  cleartext only for the local development host.
- **No hardcoded credentials:** API base URLs and non-secret flags via build config; any
  keys provided by build environment and never committed.
- **State honesty:** the dashboard distinguishes account state from tunnel state;
  `CONNECTED` only on real tunnel confirmation.
- **Input handling:** validate server/protocol/profile inputs; never build shell commands or
  system profile payloads from unvalidated user input.
- **Sensitive screens:** consider FLAG_SECURE where appropriate (e.g., displaying profile
  material); avoid showing secrets by default.
- **Permissions:** request only what is required (VPN consent is user-driven; no unnecessary
  sensitive permissions).
- **Diagnostics:** aggregate sanitized events; redact before storage/upload; upload only with
  user consent.

---

## 5. Backend security controls

### 5.1 Authentication and tokens

- Passwords hashed with **Argon2id** (unique salt); never stored or logged in plaintext.
- Access token: short-lived JWT (e.g., 10–15 minutes), signed with a strong secret from
  environment; algorithm pinned; validation of issuer/audience/expiry.
- Refresh token: opaque high-entropy value, stored **hashed** server-side with expiry,
  rotation on every use, and reuse detection that revokes the token family.
- Logout revokes the refresh token; device revocation invalidates associated tokens.
- Authorization checks in services, not just routers.

### 5.2 Input, errors, and limits

- Pydantic v2 schemas for every request/response; strict typing and size limits.
- Rate limiting per IP and per identity on auth and sensitive endpoints.
- Typed error envelope; no stack traces, SQL, or internal paths in responses.
- Generic authentication errors (avoid user enumeration).
- Security headers at nginx (HSTS, no-sniff, frame denial) where applicable.

### 5.3 Data and database

- PostgreSQL with least-privilege application role.
- Constraints for uniqueness/foreign keys; timestamps and indexes.
- Secrets at rest (VPN profile material) encrypted with keys from environment/KMS, never
  stored in plaintext; or store references to externally-provisioned material.
- Public API responses never include password hashes, refresh tokens, private keys, PSKs,
  or raw secret material.
- Alembic-only schema changes; migrations reviewed.

### 5.4 Logging and observability

- Structured JSON logs with redaction filter for known sensitive fields.
- No tokens/passwords/secrets in logs at any level; request bodies not logged in production.
- Health endpoints return minimal status and do not leak versions/secrets/internal details.
- Diagnostics endpoints accept sanitized payloads and re-redact server-side.

---

## 6. Secrets management

| Secret | Storage | Never |
|---|---|---|
| DB password | env / secret manager | committed, logged |
| JWT signing key | env / secret manager | committed, logged |
| VPN profile keys/PSKs | encrypted DB / operator vault | committed, logged, returned publicly |
| Release keystore + passwords | GitHub Actions Secrets | committed, logged, printed |
| API base URLs with credentials | build config / env | committed |

`.gitignore` excludes keystores, `.env*` (except `.env.example`), keys, certificates.

---

## 7. Prompt §8 requirement mapping

| Requirement | Where addressed |
|---|---|
| HTTPS for production API | nginx/TLS in `infrastructure/nginx`, release network config |
| Secure local credential storage | `:core:security` Keystore-backed storage |
| Android Keystore integration | `:core:security` |
| Safe session management | JWT + refresh rotation/revocation (§5.1) |
| Input validation | Pydantic (backend), UI/domain validation (client) |
| Secure error handling | typed error envelope, generic auth errors |
| Sensitive-data redaction | client logging util + backend redaction filter |
| No hardcoded production credentials | env/build config/Secrets only |
| No sensitive info in logs | redaction controls (§4, §5.4) |
| Account ≠ tunnel distinction | protocol state machine, dashboard state model |

---

## 8. Verification (later phases)

- Unit tests for hashing, token rotation, redaction, validation.
- Negative API tests: invalid/expired/reused tokens, rate-limit behavior, enumeration.
- Static checks (ruff, mypy, Android lint) in CI.
- Manual security review before release; dependency vulnerability check.
- Release verification: package name, signature, SHA-256 checksum.
- No release is claimed secure based on intent alone; findings are documented.
