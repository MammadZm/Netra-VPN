# NETRA VPN — Technology and Dependency Decisions

Status: baseline decisions adopted in the Android version catalog and backend requirements.
Local builds/tests passed with the pinned versions; GitHub Actions runs were still pending
at the time of writing. See `README.md` for verified status.

---

## 1. Decision summary (ADRs)

| ID | Decision | Rationale | Alternatives rejected |
|---|---|---|---|
| ADR-01 | Native Android with Kotlin + Jetpack Compose | Required by product; first-class platform VPN APIs; Compose gives a custom, premium UI | Flutter/React Native (weak native VPN integration, larger binary) |
| ADR-02 | Modular Gradle multi-module project | Enforces boundaries, enables parallel builds, isolates protocol code | Single-module app (becomes monolithic) |
| ADR-03 | Clean Architecture + MVVM + StateFlow | Testable domain, predictable UI state, clear separation from VPN internals | MVVM without domain layer |
| ADR-04 | Hilt for DI | First-party, compile-time graph validation, good multi-module support | Koin (runtime), manual DI |
| ADR-05 | Retrofit + OkHttp + kotlinx.serialization | Standard, well-understood HTTP stack; serialization is fast and multiplatform-friendly | Ktor client (less common on Android teams), Gson |
| ADR-06 | Room for local cache | Type-safe queries, migrations, Flow support | Raw SQLite, DataStore for relational data |
| ADR-07 | DataStore for preferences | Async, transactional, replaces SharedPreferences | SharedPreferences |
| ADR-08 | Android Keystore-backed secret storage | Hardware-backed key material where available | Plain encrypted prefs with app-held key |
| ADR-09 | Protocol abstraction + registry | Future protocols without UI rewrites; honest capability reporting | Hard-coding one protocol |
| ADR-10 | L2TP/IPsec marked platform-unsupported | No public Android API; honesty over simulation | Bundling GPL userspace stack by default (deferred, see feasibility) |
| ADR-11 | IKEv2/IPsec via `VpnManager` as first implementable protocol | Public, OS-managed, API 30+ | Custom `VpnService` stack from day one |
| ADR-12 | FastAPI + async SQLAlchemy + PostgreSQL | Async performance, typed schemas, strong migration story | Django (heavier), Flask (less async/typed) |
| ADR-13 | GitHub Actions as authoritative build | Reproducible, no local toolchain required, artifacts for testers | Local-only builds |
| ADR-14 | Version catalog (`libs.versions.toml`) | Single source of dependency truth | Hard-coded versions per module |

---

## 2. Android stack

### 2.1 Language and build

| Item | Baseline | Notes |
|---|---|---|
| Kotlin | 2.0.21 | Compose compiler ships with Kotlin 2.x plugin |
| Gradle | 8.9 | Wrapper pinned in repo |
| Android Gradle Plugin | 8.7.2 | Verify against Gradle/Kotlin in CI |
| Java toolchain | 17 | Required by AGP 8.x |
| KSP | 2.0.21-1.0.28 | Must match Kotlin version |
| compileSdk / targetSdk | 35 (baseline) | Bump to latest stable at implementation time |
| minSdk | 26 | Subject to protocol compatibility verification |
| Build config | `build-logic` convention plugins | Shared config across modules |

### 2.2 Libraries

| Library | Baseline | Purpose |
|---|---|---|
| `androidx.core:core-ktx` | 1.13.1 | Core Kotlin extensions |
| `androidx.activity:activity-compose` | 1.9.2 | Compose activity host |
| `androidx.lifecycle:*` | 2.8.6 | ViewModel, runtime-compose |
| Compose BOM | 2024.10.01 | Aligns Compose artifacts |
| `androidx.compose.material3` | via BOM | Material 3 components |
| `androidx.navigation:navigation-compose` | 2.8.3 | In-app navigation |
| Hilt | 2.52 | Dependency injection |
| `androidx.hilt:hilt-navigation-compose` | 1.2.0 | Hilt + Navigation |
| Room | 2.6.1 | Local database |
| DataStore (preferences) | 1.1.1 | Settings/preferences |
| Retrofit | 2.11.0 | HTTP client |
| OkHttp | 4.12.0 | Transport, interceptors |
| kotlinx.serialization | 1.7.3 | JSON |
| Kotlin Coroutines | 1.9.0 | Async/concurrency |
| `androidx.security:security-crypto` | 1.1.0-alpha06 | Encrypted prefs (evaluate; prefer Keystore directly for tokens) |
| JUnit 4/5, Truth, Turbine, MockK | latest compatible | Unit tests |
| `androidx.compose.ui:ui-test-junit4` | via BOM | Compose UI tests |

> `androidx.security:security-crypto` has had maintenance concerns; the security module
> will wrap secret storage so the implementation can change without touching callers.

### 2.3 Design system

- NETRA palette tokens in `:core:designsystem` (dark-first).
- Material 3 `ColorScheme`, custom typography, shape and spacing scales.
- Brand gradient `#165DAA → #3AAD97 → #A0CE6F` used for accents, not for body text.
- Connection state colors: Connected `#A0CE6F`, Connecting `#165DAA`,
  Disconnected `#344C64`, Error accessible red with verified contrast.
- Both dark and light themes must meet contrast requirements; components are theme-aware.

### 2.4 Version management rules

- All dependency versions live in `android/gradle/libs.versions.toml`.
- No dynamic versions (`+`, `latest.release`) in committed build files.
- Upgrades are made in dedicated commits and must pass CI before merge to `develop`.

---

## 3. VPN layer decisions

- `vpn:api` is a pure-Kotlin contract module with no Android UI dependencies.
- Adapters are discovered via a registry populated by Hilt multibindings.
- The connection state machine lives in `vpn:core`; adapters only report tunnel facts.
- L2TP/IPsec adapter exists as a **capability-gated** adapter. On stock Android it reports
  `UNSUPPORTED_BY_PLATFORM`; it never pretends to connect.
- IKEv2/IPsec uses `android.net.VpnManager` + `Ikev2VpnProfile` (API 30+). System profile
  state readback via `getProvisionedVpnProfileState` is available on API 33+; on API 30–32
  the adapter provisions/starts/stops the OS profile but reports no polled system status.
  On API 26–29 the adapter reports `REQUIRES_ANDROID_VERSION` unless an approved bundled
  stack is added.
- Any future custom stack (e.g., WireGuard via `VpnService`, or a bundled L2TP/IPsec stack)
  is implemented as a new adapter, not by modifying the dashboard.

See [`03-l2tp-ipsec-feasibility.md`](03-l2tp-ipsec-feasibility.md) for the full analysis.

---

## 4. Backend stack

| Item | Baseline | Notes |
|---|---|---|
| Python | 3.11+ | Match CI and Docker base image |
| FastAPI | 0.115.x | Async, OpenAPI docs |
| Uvicorn | 0.32.x | ASGI server |
| SQLAlchemy | 2.0.x (async) | `asyncpg` driver |
| asyncpg | 0.30.x | PostgreSQL async driver |
| Alembic | 1.13.x | Migrations |
| Pydantic | 2.x | Validation, settings |
| pydantic-settings | 2.x | Env-based config |
| PostgreSQL | 16 | Primary datastore |
| passlib[argon2] or argon2-cffi | latest | Password hashing (Argon2id) |
| PyJWT | 2.x | Access/refresh tokens |
| slowapi | 0.1.x | Rate limiting |
| structlog / stdlib logging | latest | Structured logs with redaction |
| pytest, pytest-asyncio, httpx | latest | Tests |
| ruff | latest | Lint + format |
| mypy | latest | Static typing |
| Docker Compose | v2 | Local/CI stack |

### Backend conventions

- All endpoints under `/api/v1/`.
- Typed error envelope; no stack traces in responses.
- Passwords: Argon2id; never logged or returned.
- Refresh tokens stored as hashes; rotation on use; revocation supported.
- DB access only through repositories/services; routers stay thin.
- Migrations are the only way schema changes reach a database.

---

## 5. Infrastructure decisions

| Item | Decision | Rationale |
|---|---|---|
| Containers | Docker + Docker Compose | Reproducible local/CI environment |
| Reverse proxy | nginx | TLS termination, headers, rate-limit aid |
| CI/CD | GitHub Actions | Required; artifacts + releases |
| Secrets | GitHub Actions Secrets + env vars | Never in repo or logs |
| APK distribution | Actions artifacts (debug) / Releases (signed) | Traceable, reproducible |

---

## 6. Open questions to resolve before Phase 3

1. Which protocol is the first **verified** integration: IKEv2/IPsec (platform) or a
   bundled userspace stack? Recommendation: IKEv2/IPsec first.
2. Is a bundled L2TP/IPsec userspace stack acceptable given GPL/commercial licensing,
   NDK complexity, and maintenance cost? Decision required from product owner.
3. Target device matrix for VPN testing (OEMs, Android versions, battery savers).
4. Whether the backend issues per-device VPN profiles or the operator provisions servers
   out-of-band.
