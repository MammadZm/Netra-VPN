# NETRA VPN — Complete Directory Structure

Status: structure realized across Android, backend, infrastructure, docs and workflows.
Some originally planned Phase 2+ capabilities remain roadmap items; see `README.md` for the
verified implementation and remaining work.

---

## 1. Monorepo tree

```
NETRA-VPN/
├── README.md
├── .gitignore
├── .editorconfig
├── .github/
│   └── workflows/
│       ├── android-ci.yml            # compile, unit tests, lint, debug APK artifact
│       ├── backend-ci.yml            # ruff, mypy, pytest, config validation, docker build
│       └── release.yml               # signed release APK + checksum + GitHub Release
│
├── android/                          # Native Android app (Kotlin, Compose, M3)
│   ├── settings.gradle.kts
│   ├── build.gradle.kts
│   ├── gradle.properties
│   ├── gradlew / gradlew.bat
│   ├── gradle/
│   │   ├── libs.versions.toml        # version catalog (single dependency source)
│   │   └── wrapper/
│   ├── build-logic/                  # convention plugins (shared module config)
│   │   └── src/main/kotlin/
│   │       ├── NetraAndroidLibraryPlugin.kt
│   │       ├── NetraFeaturePlugin.kt
│   │       └── NetraComposePlugin.kt
│   │
│   ├── app/                          # application shell, DI graph, navigation host
│   │   └── src/main/kotlin/com/netra/vpn/
│   │       ├── NetraApplication.kt
│   │       ├── MainActivity.kt
│   │       ├── di/
│   │       └── navigation/
│   │
│   ├── core/                         # cross-cutting libraries
│   │   ├── common/                   # Result types, dispatchers, pure utilities
│   │   ├── designsystem/             # NETRA tokens, theme, reusable components
│   │   ├── ui/                       # shared Compose UI used by multiple features
│   │   ├── network/                  # OkHttp/Retrofit, interceptors, error mapping
│   │   ├── datastore/                # preferences/settings persistence
│   │   └── security/                 # Keystore, token storage, redaction
│   │
│   ├── domain/                       # entities, use cases, repository/protocol contracts
│   ├── data/                         # repository impls, API/local sources, mappers
│   │
│   ├── vpn/                          # protocol abstraction and implementations
│   │   ├── api/                      # VpnProtocolAdapter, capabilities, state types
│   │   ├── core/                     # registry, coordinator, state machine, permissions
│   │   ├── protocol-l2tp/            # L2TP/IPsec adapter (capability-gated)
│   │   └── protocol-ikev2/           # IKEv2/IPsec adapter (VpnManager, API 30+)
│   │
│   └── feature/                      # one module per screen/feature
│       ├── splash/
│       ├── dashboard/
│       ├── servers/
│       ├── protocols/
│       ├── account/
│       ├── settings/
│       └── diagnostics/
│
├── backend/                          # FastAPI control plane
│   ├── requirements.txt
│   ├── requirements-dev.txt
│   ├── pyproject.toml                # ruff, mypy, pytest config
│   ├── alembic.ini
│   ├── .env.example                  # non-secret config template
│   ├── app/
│   │   ├── main.py                   # FastAPI app factory, routers, middleware
│   │   ├── core/                     # settings, logging, errors, rate limit, security
│   │   ├── api/
│   │   │   └── v1/                   # versioned routers
│   │   ├── models/                   # SQLAlchemy ORM models
│   │   ├── schemas/                  # Pydantic request/response schemas
│   │   ├── services/                 # business logic / transactions
│   │   ├── db/                       # engine, session, base, dependencies
│   │   └── security/                 # password hashing, JWT, token rotation
│   ├── migrations/                   # Alembic env + versions
│   └── tests/                        # unit + API integration tests
│
├── infrastructure/
│   ├── docker/                       # backend image, compose for local/CI
│   ├── nginx/                        # reverse proxy config
│   └── monitoring/                   # health/metrics/logging config
│
├── docs/
│   ├── architecture/
│   │   ├── 01-overview.md
│   │   ├── 02-tech-decisions.md
│   │   ├── 03-l2tp-ipsec-feasibility.md
│   │   ├── 04-directory-structure.md
│   │   └── 05-phase-1-plan.md
│   ├── api/
│   │   └── README.md                 # API conventions and module index
│   └── security/
│       └── security-model.md
│
└── scripts/
    ├── bootstrap-android.sh          # local toolchain note/check (not required for CI)
    ├── run-backend.sh
    └── verify-release.sh             # package/signature/checksum checks
```

---

## 2. Android module dependency rules

Enforced by Gradle module boundaries (and reviewed in PRs):

| From | May depend on |
|---|---|
| `:app` | all `:feature:*`, `:data`, `:vpn:core`, `:vpn:protocol-*`, `:core:*`, `:domain` |
| `:feature:*` | `:domain`, `:core:designsystem`, `:core:ui`, `:core:common` |
| `:data` | `:domain`, `:core:network`, `:core:datastore`, `:core:security`, `:core:common` |
| `:domain` | `:core:common`, `:vpn:api` |
| `:vpn:core` | `:vpn:api`, `:core:common` |
| `:vpn:protocol-*` | `:vpn:api`, `:core:common`, required platform/NDK libs |
| `:core:*` | `:core:common` and lower-level libs only |

Forbidden:

- `:feature:*` -> `:data`, `:vpn:*`, or `:core:network` (UI must not touch transport or
  protocol internals).
- `:domain` -> Android framework/UI types.
- Any concrete protocol type leaking into `:app` UI, `domain`, or `feature` modules.

---

## 3. Backend package responsibilities

| Package | Responsibility |
|---|---|
| `app.main` | App factory, middleware registration, router inclusion |
| `app.core` | Settings, structured logging, error handlers, rate limiting |
| `app.api.v1` | Routers only; validation, auth deps, HTTP status mapping |
| `app.services` | Business logic, authorization, transactions |
| `app.models` | SQLAlchemy ORM tables and relationships |
| `app.schemas` | Pydantic request/response contracts (no secrets exposed) |
| `app.db` | Async engine/session, base, FastAPI dependencies |
| `app.security` | Argon2id hashing, JWT issue/verify, refresh rotation |
| `migrations` | Alembic environment and versioned migrations |
| `tests` | Unit tests and API integration tests |

---

## 4. Naming conventions

- Kotlin packages: `com.netra.vpn.<module>`; Gradle modules `:core:network`,
  `:feature:dashboard`, `:vpn:protocol-ikev2`.
- Python modules: `snake_case`; FastAPI routers grouped by module under `api/v1/`.
- API paths: kebab-case resources under `/api/v1/`.
- Migrations: descriptive revision messages, one logical change each.
- Files are small and focused; avoid monolithic classes (see prompt §11).
