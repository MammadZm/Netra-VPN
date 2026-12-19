# NETRA VPN — Phase 1 Implementation Plan

Status: historical plan; implementation has progressed beyond Phase 1. Gates that require
actual GitHub Actions runs or device-level VPN connectivity are not claimed as passed. See
`README.md` for local verification results and remaining work.

Scope source: prompt §10 PHASE 1. This plan is incremental: each step produces a small,
reviewable change with its own verification.

---

## 0. Constraints of the development environment

The current host has no JDK, Gradle, Android SDK, Docker, or GitHub CLI. Therefore:

- Android is built and tested **only** in GitHub Actions.
- Backend Python code can be linted/tested locally once dependencies are installed, and is
  also linted/tested in CI.
- Docker image build is verified in CI (Docker is unavailable locally).
- "Done" for any step means: files committed, CI run for that step's workflow is green.

---

## 1. Step P1.1 — Repository and CI scaffolding

**Files**

- `.github/workflows/android-ci.yml`
- `.github/workflows/backend-ci.yml`
- `.github/workflows/release.yml` (initial skeleton; signing gated by secrets)
- `.editorconfig`
- `scripts/` helper scripts

**Work**

- Android workflow: checkout, JDK 17, Android SDK setup, Gradle cache, compile, unit
  tests, lint, assemble `app-debug.apk`, upload artifact at
  `android/app/build/outputs/apk/debug/app-debug.apk`.
- Backend workflow: checkout, Python 3.11, install deps, ruff format check + lint, mypy,
  pytest, config validation (import app with test settings), Docker build.
- Release workflow: triggered by version tag (`v*.*.*`); requires signing secrets; verifies
  package name and signature; generates SHA-256; attaches to GitHub Release. Fails closed
  if secrets are missing; never logs secrets.
- Workflows are independently runnable (path filters, no cross-workflow dependency).

**Verify:** workflow files valid; once code exists, both workflows run and pass.

---

## 2. Step P1.2 — Android Gradle foundation

**Files**

- `android/settings.gradle.kts` (includes all modules)
- `android/build.gradle.kts`
- `android/gradle.properties`
- `android/gradle/libs.versions.toml`
- `android/gradle/wrapper/gradle-wrapper.properties` (+ wrapper jar/scripts)
- `android/build-logic/` convention plugins
- per-module `build.gradle.kts` (added as modules are created)

**Work**

- Pin Gradle, AGP, Kotlin, KSP, Compose BOM, Hilt, Room, Retrofit, OkHttp, DataStore per
  `02-tech-decisions.md`.
- Configure JVM toolchain 17, `compileSdk`/`targetSdk`, `minSdk = 26`.
- Enable Compose with Kotlin 2.x Compose compiler plugin.
- Configure Hilt, KSP, and version catalog usage in convention plugins.

**Verify:** Gradle configuration phase succeeds in CI (`./gradlew help`) before any UI.

---

## 3. Step P1.3 — Module skeletons and dependency rules

Create the modules with minimal, compilable skeletons:

- `:core:common`, `:core:designsystem`, `:core:ui`, `:core:network`, `:core:datastore`,
  `:core:security`
- `:domain`, `:data`
- `:vpn:api`, `:vpn:core`, `:vpn:protocol-l2tp`, `:vpn:protocol-ikev2`
- `:feature:splash`, `:feature:dashboard`, `:feature:servers`, `:feature:protocols`,
  `:feature:account`, `:feature:settings`, `:feature:diagnostics`
- `:app`

**Work**

- Apply convention plugins.
- Add dependency-boundary rules from `04-directory-structure.md`.
- `:vpn:api` defines protocol contracts, capability model and tunnel state types.
- `:vpn:protocol-l2tp` ships an adapter skeleton whose capability is
  `UNSUPPORTED_BY_PLATFORM` (honest; no connection attempt).
- `:vpn:protocol-ikev2` adapter skeleton reporting `REQUIRES_ANDROID_VERSION` below API 30
  (real implementation in Phase 3).

**Verify:** `./gradlew compileDebugKotlin` (or per-module compile) succeeds in CI.

---

## 4. Step P1.4 — NETRA design system

**Files (`:core:designsystem`)**

- Color tokens (Midnight Navy `#0C2434`, Electric Blue `#165DAA`, Lime Green `#A0CE6F`,
  Mint Green `#72C18A`, Teal `#3AAD97`, Steel Blue `#344C64`, White `#FFFFFF`).
- Brand gradient `#165DAA → #3AAD97 → #A0CE6F`.
- Connection-state colors (Connected/Connecting/Disconnected/Error).
- Typography scale, spacing, shape/radius tokens.
- `NetraTheme` with dark (default) and light schemes; accessible contrast.
- Shared components: primary button, status pill, surface card, screen scaffold, gradient
  accents, logo placement (preserve NETRA logo).

**Verify:** Compose previews/screens compile; unit test for contrast of key token pairs if
feasible; lint clean.

---

## 5. Step P1.5 — Navigation and app shell

**Files (`:app`)**

- `MainActivity`, `NetraApplication`, Hilt setup.
- `NetraNavHost` with routes: splash, dashboard, servers, protocols, account, settings,
  diagnostics.
- Bottom navigation for primary destinations (dashboard, servers, protocols, account,
  settings) with premium navy styling.
- RTL support for Persian and LTR for English.

**Verify:** app compiles; navigation instrumented tests planned for Phase 5; debug build.

---

## 6. Step P1.6 — Screens (functional shells)

Phase 1 delivers real (non-fake) shells that read state and navigate:

- **Splash:** branded loading animation; routes to dashboard when ready.
- **Dashboard:** large connect control (state-aware), connection status, selected server,
  selected protocol, connection duration, account/subscription status. In Phase 1 the
  connect control reflects protocol capability honestly and does not fake a tunnel.
- **Servers:** list with name/region/availability/compatibility, search and filter.
- **Protocols:** list from registry with availability/compatibility and reason text;
  L2TP shows unsupported explanation and system-settings action.
- **Account:** profile/subscription/device sections (real data in Phase 2; Phase 1 shows
  logged-out state).
- **Settings:** Persian/English, dark/light, notifications, privacy, app version.
- **Diagnostics:** connection + app diagnostics, sanitized, no secrets.

**Verify:** UI compiles; state flows wired; no hard-coded fake "Connected".

---

## 7. Step P1.7 — Backend foundation

**Files**

- `backend/app/main.py` — app factory, `/api/v1` router, middleware, structured logging.
- `backend/app/core/` — settings, logging with redaction, error handlers, rate limiting.
- `backend/app/db/` — async engine/session, base, health dependency.
- `backend/app/api/v1/health.py` — liveness and readiness (DB check).
- `backend/app/api/v1/__init__.py` — router aggregation.
- `backend/alembic.ini`, `backend/migrations/` — Alembic initialized.
- `backend/requirements*.txt`, `backend/pyproject.toml`, `backend/.env.example`.
- `infrastructure/docker/` — Dockerfile + docker-compose (PostgreSQL 16 + backend).
- `backend/tests/test_health.py`.

**Work**

- Config from environment only; no secrets in code.
- Health endpoint returns service status and DB connectivity without leaking internals.
- Structured logs; redact tokens/passwords/keys.
- Readiness fails appropriately if DB is unavailable.

**Verify:** local `ruff`, `mypy`, `pytest`; CI backend workflow builds image and passes.

---

## 8. Step P1.8 — Connect Android to development API

**Files**

- `:core:network` — Retrofit/OkHttp configuration, base URL per build type, JSON,
  logging interceptor that redacts headers/bodies, error mapper.
- Debug-only `network_security_config.xml` permitting cleartext **only** to the local
  development host; release disallows cleartext.
- A health/config repository + use case; app shows backend connectivity in Diagnostics.
- `:core:security` — Keystore wrapper skeleton (no tokens yet; Phase 2 uses it).

**Verify:** Android compiles and unit tests pass; API base URL configurable via build
config; no secrets in source.

---

## 9. Step P1.9 — Phase 1 gate: debug APK artifact

CI passes and the `android-ci` workflow uploads:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

**Gate checklist (all must be true in actual CI):**

- [ ] `android-ci.yml` green: compile, unit tests, lint.
- [ ] Debug APK artifact present at the expected path and downloadable.
- [ ] `backend-ci.yml` green: ruff format/lint, mypy, pytest, config validation, docker build.
- [ ] `release.yml` exists and is correctly gated by secrets (not required to sign yet).
- [ ] No secrets committed; `.gitignore` verified.
- [ ] README/docs updated with actual results.

---

## 10. Out of scope for Phase 1

Registration/login/session, real client VPN connection, IKEv2 implementation, Room
persistence of catalog data, billing/subscriptions logic, device management, signed release.
These are Phase 2+.

---

## 11. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Gradle/AGP/Kotlin/KSP version mismatch | Pin in catalog; verify with `./gradlew help` early in P1.2; adjust once in CI |
| Android SDK setup in CI | Use standard `android-actions/setup-android` + pinned SDK packages |
| No local toolchain | All Android verification in CI; keep changes small per run |
| Protocol expectations | Feasibility doc and capability-gated L2TP adapter prevent overclaiming |
| Secret leakage | Env/Secrets only; redacting log interceptor; ignore rules for keystores/env |
