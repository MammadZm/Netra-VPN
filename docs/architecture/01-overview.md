# NETRA VPN — Architecture Overview

Status: architecture design, implemented in this repository. See `README.md` for what was
verified locally and what remains unverified (GitHub Actions runs, real VPN endpoints and
device-level connectivity testing).

---

## 1. Goals and non-goals

### Goals

1. A native Android VPN client with a premium NETRA-branded experience.
2. A **modular protocol architecture** where protocols are independent adapters.
3. An honest product: an authenticated account is never confused with an established tunnel.
4. A custom backend control plane (accounts, devices, subscriptions, servers, profiles).
5. Security as a first-class property: no secrets in logs, Keystore-backed storage, HTTPS.
6. Reproducible builds through GitHub Actions, producing installable APKs.
7. A maintainable monorepo that a team can extend for years.

### Non-goals (for now)

- Root, hidden/non-SDK APIs, Accessibility abuse, or undocumented system changes.
- Claiming L2TP/IPsec support that the platform does not provide through public APIs.
- Universal device compatibility claims without device-level testing.
- A web dashboard (not in scope; backend exposes a REST API only).

---

## 2. System context

```
+---------------------------+        HTTPS / REST (JSON)        +----------------------+
|      Android client       |  <------------------------------> |   NETRA Backend      |
|  (Kotlin, Compose, MVVM)  |        /api/v1/*                  |  (FastAPI, async)    |
+-------------+-------------+                                   +----------+-----------+
              |                                                            |
              | platform VPN APIs / VpnService                            | async SQLAlchemy
              v                                                            v
+---------------------------+                                   +----------------------+
|  Android VPN subsystem    |                                   |     PostgreSQL       |
|  (VpnManager / VpnService)|                                   |  users, devices,     |
+-------------+-------------+                                   |  subscriptions,      |
              |                                                 |  servers, profiles,  |
              v                                                 |  events, tokens      |
+---------------------------+                                   +----------------------+
|   VPN server infrastructure (external, operator-managed)       |
+---------------------------+
```

The backend is a **control plane**: it stores accounts, entitlements, server catalogs and
per-device VPN profile material. It does not carry user traffic. The data plane is the VPN
tunnel between the device and the operator's VPN servers.

---

## 3. Android architecture

### 3.1 Clean Architecture + MVVM

Dependencies point inward. UI depends on domain; domain defines contracts; data and VPN
adapters implement those contracts.

```
 presentation (feature/*)  ──►  domain  ◄──  data
        │                         ▲            ▲
        │                         │            │
        └── core:ui / designsystem│      core:network / datastore / security
                                  │
                            vpn:api  ◄──  vpn:core  ◄──  vpn:protocol-*
```

### 3.2 Layers

- **Presentation** (`feature/*`): Compose screens, ViewModels, UI state (StateFlow).
  No networking, no protocol logic.
- **Domain**: pure Kotlin use cases, entities, repository and protocol interfaces.
  No Android framework types where avoidable.
- **Data**: repository implementations, Retrofit/OkHttp API clients, Room, DataStore.
  Maps DTOs to domain models.
- **VPN**: protocol abstraction (`vpn:api`), shared connection machinery (`vpn:core`),
  and independent adapters (`vpn:protocol-*`).
- **Core**: cross-cutting libraries (design system, common utilities, network,
  datastore, security, shared UI).

### 3.3 Module responsibilities

| Module | Responsibility |
|---|---|
| `:app` | Application entry, Hilt graph, Navigation host, DI composition |
| `:core:common` | Result types, dispatchers, shared pure utilities |
| `:core:designsystem` | NETRA color/typography/shape tokens, reusable components |
| `:core:ui` | Shared Compose components used by multiple features |
| `:core:network` | OkHttp/Retrofit setup, interceptors, error mapping |
| `:core:datastore` | Preferences and secure settings persistence |
| `:core:security` | Keystore-backed crypto, token storage, redaction utilities |
| `:domain` | Entities, use cases, repository/protocol interfaces |
| `:data` | Repository implementations, API + local sources, mappers |
| `:vpn:api` | Protocol contracts, capability model, connection state types |
| `:vpn:core` | Registry, state machine, orchestration, permission handling |
| `:vpn:protocol-l2tp` | L2TP/IPsec adapter (capability-gated; see feasibility doc) |
| `:vpn:protocol-ikev2` | IKEv2/IPsec adapter via platform `VpnManager` |
| `:feature:splash` | Branded splash + startup checks |
| `:feature:dashboard` | Home: connect control, status, duration, selected server/protocol |
| `:feature:servers` | Server list, search, filter, compatibility info |
| `:feature:protocols` | Protocol list, availability, per-protocol configuration |
| `:feature:account` | Profile, subscription, devices, account settings |
| `:feature:settings` | Language, theme, notifications, privacy, version |
| `:feature:diagnostics` | Sanitized connection/app diagnostics |

### 3.4 UI state

Each screen has a single immutable UI state emitted via `StateFlow`, produced by a
ViewModel from use cases. One-off effects (navigation, toasts) are delivered through a
channel/SharedFlow. UI never calls repositories directly.

---

## 4. VPN / protocol architecture

### 4.1 Abstraction

`vpn:api` defines the contracts. Adapters implement them; the UI and orchestration never
reference a concrete protocol.

```
interface VpnProtocolAdapter {
    val id: ProtocolId
    suspend fun capabilities(): ProtocolCapabilities
    suspend fun prepare(config: VpnProfileConfig): PreparedConnection
    suspend fun connect(prepared: PreparedConnection): ConnectionHandle
    suspend fun disconnect(handle: ConnectionHandle)
    fun observeState(): Flow<VpnTunnelState>
}
```

- `ProtocolRegistry` discovers adapters and exposes their capability/compatibility status.
- `ProtocolCapabilities` reports platform support, required Android version, whether a
  system-managed profile is used, and any limitations.
- `ConnectionCoordinator` (`vpn:core`) owns the lifecycle: permission checks, state
  transitions, timeouts, cancellation, and cleanup.

### 4.2 Connection state machine

```
        +--------------+
        | DISCONNECTED |<---------------------+
        +------+-------+                      |
               | connect()                    | disconnect()/failure
               v                              |
        +--------------+   permission ok      |
        |  PREPARING   |-----------------+    |
        +------+-------+                 |    |
               |                         v    |
               |                  +-------------+
               +----------------->|  CONNECTING |
                                  +------+------+
                                         |
                              tunnel up  |  error/timeout
                                         v        |
                                  +-------------+ |
                                  |  CONNECTED  | |
                                  +------+------+ |
                                         |        |
                                         v        |
                                  +-------------+ |
                                  | DISCONNECTING|
                                  +------+------+
                                         |
                                         +--------> DISCONNECTED
                     any failure -------------------> ERROR -> DISCONNECTED
```

`CONNECTED` is only emitted after the adapter confirms a real tunnel (platform callback or
interface verification). No timer-based or simulated success.

### 4.3 Capability gating

The Protocols screen reads capabilities at runtime:

- `SUPPORTED` — adapter can connect on this device.
- `SUPPORTED_SYSTEM_MANAGED` — connection is performed by the OS; the app opens the
  appropriate system flow and reflects the true OS state.
- `UNSUPPORTED_BY_PLATFORM` — public APIs do not permit it; UI explains why.
- `REQUIRES_ANDROID_VERSION` — supported only above a version threshold.

L2TP/IPsec is expected to be `UNSUPPORTED_BY_PLATFORM` (see feasibility doc).

---

## 5. Backend architecture

### 5.1 Layering

```
HTTP (FastAPI routers, /api/v1)
        │  request/response schemas (Pydantic v2)
        v
Services (business logic, transactions)
        │
        v
Repositories / SQLAlchemy async models
        │
        v
PostgreSQL
```

- Routers: validation, auth dependencies, status codes. No business logic.
- Services: orchestration, authorization checks, transactions, domain errors.
- Models: SQLAlchemy 2.x typed mappings.
- Schemas: Pydantic v2 request/response models; never expose secrets.
- Migrations: Alembic, one migration per schema change.

### 5.2 API modules (`/api/v1`)

| Module | Responsibility |
|---|---|
| `auth` | Register, login, refresh, logout, token rotation |
| `users` | Profile read/update |
| `devices` | Register/list/revoke devices |
| `subscriptions` | Plan and entitlement status |
| `servers` | Server catalog with availability/region |
| `vpn-profiles` | Per-device VPN profile material (secrets never in responses) |
| `protocols` | Protocol registry + capability metadata |
| `config` | App configuration / feature flags / min version |
| `diagnostics` | Sanitized client diagnostic ingestion |
| `health` | Liveness/readiness |

### 5.3 Request pipeline

1. HTTPS termination (nginx / managed LB in production).
2. Rate limiting (per-IP and per-identity).
3. Authentication (JWT access token) and authorization.
4. Input validation (Pydantic).
5. Service execution within a DB transaction.
6. Structured logging with redaction.
7. Typed error envelope.

---

## 6. Key data flows

### 6.1 Authentication

1. Client sends credentials over HTTPS to `/api/v1/auth/login`.
2. Backend verifies password hash (never plaintext), issues short-lived access token and
   rotating refresh token (stored hashed server-side).
3. Client stores tokens via `core:security` (Keystore-backed).
4. On expiry, client refreshes; refresh token rotation revokes the old token.
5. Account state is separate from tunnel state.

### 6.2 Server catalog

1. Client requests `/api/v1/servers` (authenticated).
2. Backend returns public server metadata and protocol support flags.
3. Client caches in Room and displays region/availability/compatibility.

### 6.3 Establishing a tunnel

1. User selects server + protocol; `ConnectionCoordinator` validates capability.
2. Adapter prepares configuration (system-managed profile or custom `VpnService`).
3. OS permission/consent is requested if needed.
4. Adapter connects; state flows through the state machine.
5. `CONNECTED` only on real tunnel confirmation; duration is tracked from that moment.

### 6.4 Diagnostics

1. Client aggregates sanitized events (state transitions, error codes, versions).
2. Secrets, tokens, keys and credentials are redacted before storage/upload.
3. Optional upload to `/api/v1/diagnostics` with explicit user consent.

---

## 7. Cross-cutting concerns

- **Security:** see `docs/security/security-model.md`.
- **Theming:** NETRA dark-first palette with accessible light theme; tokens centralized in
  `:core:designsystem`.
- **Localization:** Persian (RTL) and English (LTR) resources; locale-aware formatting.
- **Observability:** structured logs, sanitized error codes, no PII/secrets.
- **Testing:** unit tests per module; integration tests for backend; device tests for VPN.

---

## 8. Non-functional targets

- Minimum SDK 26; target SDK pinned to latest stable at implementation time.
- Cold start and dashboard interaction remain responsive on mid-range devices.
- Battery: no busy loops; state driven by OS callbacks and flows.
- No secrets in repository, logs, or API responses.
- Every release build reproducible through CI with documented artifacts.
