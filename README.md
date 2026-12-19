# NETRA VPN

Commercial-grade, multi-protocol VPN client for Android with a custom backend.

- **Brand:** NETRA
- **Package:** `com.netra.vpn`
- **Android:** Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore, Retrofit/OkHttp
- **Backend:** Python, FastAPI, PostgreSQL, SQLAlchemy Async, Alembic, Pydantic v2
- **Distribution:** Installable APK (debug CI artifact now; signed releases via tag workflow)

> **Implementation status**
>
> - Android app, modular VPN core, protocol adapters, backend API, migrations, tests,
>   infrastructure files and CI workflows are implemented in this repository.
> - Locally verified: backend `pytest` (**26 passed**), `ruff format --check`, `ruff check`;
>   Alembic upgrade/downgrade/upgrade and seeding on SQLite; Android JVM unit tests
>   (**8 passed**) and debug APK build with JDK 17 / Android SDK 35 / Gradle 8.9.
> - GitHub Actions workflows are committed but **have not been executed on GitHub yet**,
>   and the release workflow has **not produced a signed release yet**.
> - Real-world VPN tunneling was **not** device-tested: it requires operator-managed VPN
>   infrastructure and physical/emulator device testing. No result here claims otherwise.
> - L2TP/IPsec is honestly reported as **unsupported by Android public APIs**; see below.

---

## 1. What this project is

NETRA VPN is a native Android VPN client plus its own backend control plane.

The client is a **control surface** around VPN protocols. It is not itself a VPN protocol.
The product always distinguishes between:

1. an **authenticated account** (the user signed in to NETRA), and
2. an **established VPN tunnel** (traffic is actually routed through a VPN server).

The UI never reports "Connected" unless a tunnel was actually established through a
supported public Android mechanism.

The backend is a control plane only: it stores accounts, devices, subscriptions, server
catalog data, protocol metadata, encrypted VPN profile credentials and sanitized diagnostics.
It does not carry user traffic.

---

## 2. Protocol reality

- **L2TP/IPsec** is registered as the first-priority protocol in the registry/UI but its
  capability status is `UNSUPPORTED_BY_PLATFORM`. Android public APIs do not expose an
  L2TP/IPsec client, so the adapter never fakes a connection, and the backend rejects
  provisioning an L2TP profile. Details: [`docs/architecture/03-l2tp-ipsec-feasibility.md`](docs/architecture/03-l2tp-ipsec-feasibility.md).
- **IKEv2/IPsec** is the first real, implemented path. On Android 11+ (API 30+) the adapter
  uses `VpnManager` + `Ikev2VpnProfile`; provisioning returns the system consent `Intent`
  and the app launches it. System profile state readback (`getProvisionedVpnProfileState`)
  is available on Android 13+ (API 33+); on API 30–32 the OS still owns and runs the tunnel
  but the app does not poll its detailed state. On older supported versions (API 26–29) it
  reports `REQUIRES_ANDROID_VERSION`. Android owns the profile; there is no hidden API or
  root usage.
- **WireGuard** is reserved as `PLANNED`; no adapter is bundled. The protocol layer is
  pluggable (registry, capability reporting, multi-binding, central coordinator) so future
  adapters do not require rewriting UI/account code.
- No protocol is ever simulated. Unsupported protocols are shown honestly.

---

## 3. Implemented scope

### Android (`android/`)

- 20 Gradle modules: `app`, `core/*`, `domain`, `data`, `vpn/*`, `feature/*`.
- NETRA brand palette (`#0C2434`, `#165DAA`, `#A0CE6F`, `#72C18A`, `#3AAD97`, `#344C64`,
  `#FFFFFF`), gradient accents, dark/light theme, English/Persian strings with RTL, and
  accessible status colors.
- Screens: Splash, Home Dashboard (connect control, status, selected server/protocol,
  duration, account state), Servers (search/filter/compatibility), Protocols (capability
  status and IKEv2 configuration), Account (auth, profile, subscription, devices), Settings
  (language, theme, notifications, privacy, version), Diagnostics (backend health and local
  sanitized diagnostics).
- Architecture: Clean Architecture + MVVM, StateFlow UI state, Hilt DI, Room server cache,
  DataStore preferences, Retrofit/OkHttp network layer, Keystore-backed `SecureStorage`,
  redaction utility, and a centralized VPN coordinator/registry with protocol adapters.
- Unit tests: redaction (4), DTO mappers (2), L2TP/IPsec adapter behavior (2).

### Backend (`backend/`)

- Versioned `/api/v1` modules: health, config, auth, users, devices, subscriptions, servers,
  protocols, VPN profiles, diagnostics.
- Security: Argon2id password hashing, short-lived JWT access tokens, opaque refresh tokens
  stored as SHA-256 hashes with rotation and reuse-detection family revocation, Fernet
  encryption for VPN credentials, server-side redaction, generic auth errors, error envelope
  without internal details, security headers, input validation and rate limiting.
- PostgreSQL models + indexes/constraints for users, devices, subscriptions, servers, VPN
  profiles, protocols (with server-protocol association), connection events, refresh tokens
  and app versions. Alembic initial migration included.
- Structured JSON logging with sensitive-field redaction, production settings validation,
  idempotent reference/demo seeding, async tests (26 passing).
- API details and error/status contract: [`docs/api/README.md`](docs/api/README.md).

### Infrastructure, scripts and CI

- `infrastructure/docker`: development and production Compose files.
- `infrastructure/nginx`: TLS-terminating reverse proxy config + certificate instructions.
- `infrastructure/monitoring`: health endpoints/logging notes (no fake metrics exporter).
- `scripts/check-android.sh`, `scripts/check-backend.sh`: local verification helpers.
- `.github/workflows/android-ci.yml`: compile, unit tests, lint, debug APK artifact.
- `.github/workflows/backend-ci.yml`: format/lint, pytest, production config validation,
  Alembic round-trip + seed, Docker image build.
- `.github/workflows/release.yml`: tag-triggered tests, signed release APK, signature/package/
  version verification, SHA-256 checksum, artifact + GitHub Release upload.

---

## 4. Repository layout

```
NETRA-VPN/
  android/          Native Android app (Gradle multi-module, wrapper included)
  backend/          FastAPI service, models, Alembic migrations, tests
  infrastructure/   Docker Compose, nginx, monitoring notes
  docs/             Architecture, API, security documentation
  scripts/          Local check helpers
  .github/          GitHub Actions workflows
```

---

## 5. Android build and tests

Prerequisites: JDK 17, Android SDK with platform 35 and build-tools 35, normal network access
to Google Maven/Maven Central (or a configured mirror).

```bash
cd android
./gradlew --no-daemon compileDebugKotlin testDebugUnitTest lintDebug :app:assembleDebug
```

Debug APK output (ignored by Git; uploaded by CI as `netra-debug-apk`):

```
android/app/build/outputs/apk/debug/app-debug.apk
```

The debug network security config permits cleartext only for `10.0.2.2` (Android emulator
loopback to a locally running backend). Release builds disallow cleartext.

### Release signing (fail closed)

Release tasks require all four environment variables and Gradle throws if any are missing,
so an unsigned build cannot be mislabeled as a release:

- `NETRA_KEYSTORE_PATH` — path to a keystore file outside the repository
- `NETRA_KEYSTORE_PASSWORD`
- `NETRA_KEY_ALIAS`
- `NETRA_KEY_PASSWORD`

Optional `NETRA_VERSION_NAME` / `NETRA_VERSION_CODE` override the defaults (`0.1.0` / `1`).
The release workflow supplies the tag version (`v0.1.0` → `0.1.0`) and keeps secrets in
GitHub Actions Secrets.

---

## 6. Backend local development

```bash
cd backend
python3 -m venv .venv
. .venv/bin/activate
pip install -r requirements-dev.txt
cp .env.example .env

# Quick local option without PostgreSQL:
export DATABASE_URL="sqlite+aiosqlite:///./netra-dev.db"
alembic upgrade head
python -m app.seed
uvicorn app.main:create_app --factory --reload --port 8000
```

Health check: `GET http://127.0.0.1:8000/api/v1/health`. Interactive docs are at `/docs`
outside production. The Android emulator debug build points at `http://10.0.2.2:8000/`.

For PostgreSQL, start the dev Compose stack (or a local PostgreSQL 16 instance), set
`DATABASE_URL=postgresql+asyncpg://netra:<password>@localhost:5432/netra_vpn`, then run
`alembic upgrade head` and `python -m app.seed`.

```bash
# From repository root
docker compose -f infrastructure/docker/docker-compose.yml up --build
```

The dev stack applies migrations and seed on startup, binds API only to `127.0.0.1:8000`,
and runs PostgreSQL on `127.0.0.1:5432`. `SEED_DEMO_CATALOG=true` creates three clearly
labelled, **offline**, `.invalid` demo nodes for UI work only.

Run backend checks (use the venv's Python via `PYTHON=.venv/bin/python` if needed):

```bash
cd backend
ruff format --check .
ruff check .
pytest -q
```

### Production Compose

1. Copy `infrastructure/docker/prod.env.example` to `infrastructure/docker/prod.env` and set
   unique values. Generate secrets with:
   - `python -c "import secrets; print(secrets.token_urlsafe(48))"` for `JWT_SECRET_KEY`
   - `python -c "from cryptography.fernet import Fernet; print(Fernet.generate_key().decode())"` for `VPN_ENCRYPTION_KEY`
2. Place TLS cert/key at `infrastructure/nginx/certs/fullchain.pem` and `privkey.pem`
   (never commit them), and set the real domain in `infrastructure/nginx/netra.conf`.
3. Run:
   ```bash
   docker compose --env-file infrastructure/docker/prod.env \
     -f infrastructure/docker/docker-compose.prod.yml up -d --build
   ```

Production settings refuse development defaults, debug mode, `AUTO_CREATE_TABLES=true`,
and `SEED_DEMO_CATALOG=true`.

---

## 7. CI/CD and release process

- **Android CI:** compiles Kotlin, runs unit tests and `lintDebug`, builds
  `app-debug.apk`, and uploads it as the `netra-debug-apk` artifact (only if all prior steps
  pass).
- **Backend CI:** format/lint, tests, production config validation, Alembic upgrade/downgrade
  round-trip + seeding, then Docker image build (no push).
- **Release workflow:** triggered by tags like `v0.1.0`. Requires repository secrets:
  `RELEASE_KEYSTORE_BASE64` (base64 of the `.jks`), `NETRA_KEYSTORE_PASSWORD`,
  `NETRA_KEY_ALIAS`, `NETRA_KEY_PASSWORD`. It runs release tests/lint, builds the signed
  `app-release.apk`, verifies signature via `apksigner`, verifies package `com.netra.vpn`
  and tag version with `aapt`, writes `NETRA-VPN-<version>.apk.sha256`, uploads the workflow
  artifact, and attaches both files to the GitHub Release. Missing secrets fail the job
  before any build.

Workflow runs on GitHub are the authoritative build status; local success does not mean CI
has run yet.

---

## 8. Security

- No production credentials, signing keys, certificates or `.env` files are committed.
- Local Android tokens and IKEv2 configuration are stored with Keystore-backed AES-GCM.
- Backend passwords use Argon2id; refresh tokens are stored hashed; VPN credentials are
  encrypted at rest and never returned by current endpoints.
- Logs are structured JSON and redact bearer tokens, password/token/secret key-value pairs,
  nested sensitive fields, and unapproved extras. Request bodies are never logged.
- Error responses never expose stack traces, SQL, paths, or submitted secrets.
- Details: [`docs/security/security-model.md`](docs/security/security-model.md).

---

## 9. Verified vs. not yet verified

| Item | Status |
|---|---|
| Android compile, debug APK, 8 JVM unit tests | Verified locally |
| Android `lintDebug` / release build | Debug lint/build verified locally; release signing workflow not executed on GitHub |
| Backend 26 tests, ruff format/lint, SQLite migration round-trip, seed | Verified locally |
| Backend PostgreSQL + Docker image/Compose runtime | Not run locally (no Docker); image build configured in CI |
| GitHub Actions executions, tag release, signed APK | Not yet run |
| Real VPN endpoint connectivity / device compatibility | Not performed; needs operator infrastructure and device testing |
| L2TP/IPsec client on Android | Not possible via public APIs; reported honestly |

### Roadmap

- Phase 2: expand account/subscription management and billing integration if required.
- Phase 3: device/emulator testing of IKEv2 against real operator infrastructure, state and
  network-interruption tests.
- Phase 4: add verified protocol adapters (e.g. WireGuard/VpnService) through the existing
  registry.
- Phase 5–6: performance/battery/security review, signed release runs, update strategy.

---

## 10. Documentation index

| Document | Purpose |
|---|---|
| [`docs/architecture/01-overview.md`](docs/architecture/01-overview.md) | System architecture and data flow |
| [`docs/architecture/02-tech-decisions.md`](docs/architecture/02-tech-decisions.md) | Technology and dependency decisions |
| [`docs/architecture/03-l2tp-ipsec-feasibility.md`](docs/architecture/03-l2tp-ipsec-feasibility.md) | L2TP/IPsec platform feasibility |
| [`docs/architecture/04-directory-structure.md`](docs/architecture/04-directory-structure.md) | Complete monorepo structure |
| [`docs/architecture/05-phase-1-plan.md`](docs/architecture/05-phase-1-plan.md) | Phase 1 plan (historical) |
| [`docs/api/README.md`](docs/api/README.md) | Implemented API reference |
| [`docs/security/security-model.md`](docs/security/security-model.md) | Security model and requirements mapping |
