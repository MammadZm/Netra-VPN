# L2TP/IPsec on Android — Feasibility Assessment

Status: research finding, implemented as an honest `UNSUPPORTED_BY_PLATFORM` adapter and
protocol-registry entry (profile provisioning rejected by the backend). Re-verify against
the exact target SDK and device matrix before approving any bundled userspace stack.

---

## 1. Bottom line

**L2TP/IPsec cannot be implemented by a third-party Android app through public,
supported Android APIs.** There is no public API to create, provision, or control an
L2TP/IPsec VPN from an app, and `VpnService` does not implement the L2TP or IPsec
protocols — it only provides a TUN device that the app must feed with its own
implementation.

Therefore, honoring the project rule *"never simulate a successful VPN connection"*, the
L2TP/IPsec protocol adapter will report **`UNSUPPORTED_BY_PLATFORM`** on standard Android
devices. The app will be honest about the limitation and offer a user-approved,
system-managed workflow where possible.

The **first actually implementable** protocol through public APIs is
**IKEv2/IPsec** using `android.net.VpnManager` + `Ikev2VpnProfile` (API 30+). It should be
the first protocol with a real tunnel in Phase 3, behind the same protocol abstraction.
L2TP/IPsec remains registered and can be enabled later only if the product explicitly
approves a bundled userspace stack (see §5, Option E).

---

## 2. What Android actually exposes

### 2.1 What exists

| Platform API | Since | What it does | L2TP/IPsec? |
|---|---|---|---|
| `android.net.VpnService` | API 14 | Lets an app create a TUN interface and route selected traffic; app must implement the tunnel protocol itself | **No** — provides no L2TP or IPsec logic |
| `android.net.VpnManager` | API 30 | App provisions a **platform-managed** VPN profile; OS runs the tunnel | **No L2TP profile type** |
| `android.net.Ikev2VpnProfile` | API 30 | Platform-managed **IKEv2/IPsec** profile used with `VpnManager` | IKEv2 only |
| `VpnService.Builder` (incl. `setMetered`, per-app routing, DNS, routes) | API 14+ | Configures the TUN interface, not a protocol | No |

### 2.2 What does not exist

- No `L2tpVpnProfile` or equivalent public class.
- No public API to read, create, edit, or connect the OS Settings "L2TP/IPsec" VPN entry.
- No public API that runs an L2TP control channel or IPsec association on the app's behalf.
- Modern Android releases have removed or deprecated the legacy built-in L2TP/IPsec
  client; behaviour varies by OEM and version. Treat availability as unknown and
  device-dependent.

### 2.3 The crucial distinction

An **authenticated user** is not a **tunnel**. The backend can authenticate a user and
return entitlement metadata, but unless the OS or an app-shipped stack actually establishes
the tunnel, the app must display **Disconnected / Unsupported**, never **Connected**.

---

## 3. Options evaluated

| # | Approach | Verdict | Why |
|---|---|---|---|
| A | `VpnManager` platform profile | **Not possible for L2TP** | Only `Ikev2VpnProfile` exists for IPsec. No L2TP profile type. |
| B | `VpnService` TUN + plain Java/Kotlin L2TP/IPsec implementation | **Not viable** | Requires a full IPsec IKE/IKEv2 stack (ESP, NAT-T, crypto) and an L2TP control/data channel. No maintained, production-grade pure-JVM implementation. Security-critical to build from scratch. |
| C | Hidden/non-SDK APIs, reflection into `com.android.internal`, Accessibility, root | **Forbidden** | Violates project rules, breaks across versions, blocked by Play policy, security risk. |
| D | System-managed workflow: app explains limitation and directs user to system VPN settings to configure L2TP manually (if the device/ROM supports it) | **Allowed, honest, limited** | Uses public `Settings.ACTION_VPN_SETTINGS` intent. The app cannot provision or reliably detect/label the tunnel; connection state is OS-owned. User must act manually. |
| E | Bundle a userspace L2TP/IPsec stack (IPsec daemon + L2TP daemon) via NDK and route through `VpnService` | **Technically possible, high cost** | Requires IPsec (e.g., strongSwan/LibreSwan for IKEv1/IKEv2 + ESP) **and** an L2TP control daemon (xl2tpd-like), both integrated with `VpnService` and NAT-T UDP sockets. GPL/licensing, native build complexity, battery, OEM-specific bugs, security code ownership. Needs explicit product approval. |
| F | Use a custom implementable protocol first (IKEv2/IPsec via `VpnManager`, or WireGuard via `VpnService`) | **Recommended for Phase 3** | Public APIs, verifiable tunnel, real value; pluggable architecture keeps L2TP slot open. |

---

## 4. Recommended approach

1. **Keep L2TP/IPsec in the protocol registry** as `vpn:protocol-l2tp`.
2. Its adapter returns capability:
   - `state = UNSUPPORTED_BY_PLATFORM`
   - `reason = "Android does not expose public APIs to establish L2TP/IPsec tunnels."`
   - `systemManagedAvailable = device-dependent` (whether the OS Settings UI exposes it).
3. In the Protocols/Server UI, show L2TP as unavailable with a plain-language explanation
   and, where the device supports it, an **"Open system VPN settings"** action
   (`Settings.ACTION_VPN_SETTINGS`) — clearly labeled as a manual, OS-managed workflow that
   the app cannot control or verify.
4. Implement **IKEv2/IPsec** (`vpn:protocol-ikev2`) as the first real tunnel using
   `VpnManager` + `Ikev2VpnProfile` (API 30+). On API 26–29 report
   `REQUIRES_ANDROID_VERSION`.
5. Never report `CONNECTED` for L2TP. Do not simulate. Do not add fake progress.

If the product owner later decides that L2TP/IPsec must be app-managed, that is a separate,
funded workstream (Option E) with a security review, licensing decision, NDK build
pipeline, and dedicated device test matrix before it ships.

---

## 5. Option E deep dive (only if explicitly approved later)

To build app-managed L2TP/IPsec without platform APIs, the app would have to ship:

1. **IPsec stack** — IKE (v1 for classic L2TP/IPsec), ESP, NAT-T (UDP 4500/500), crypto.
   Candidate: strongSwan (GPLv2 or commercial license) or LibreSwan (GPLv2).
2. **L2TP stack** — L2TP control and data channel; candidate: xl2tpd (GPLv2) or a custom
   implementation.
3. **Glue layer (NDK/JNI)** — configure both, open protected UDP sockets via
   `VpnService.protect()`, route inner traffic through the TUN interface, surface state
   and errors to Kotlin, and handle reconnect/teardown.
4. **Licensing** — GPLv2 components conflict with a closed-source commercial app unless a
   commercial license is obtained (strongSwan offers one) or the product is GPL-compliant.
5. **Play & compliance** — VPN apps must use `VpnService` and follow Play's VPN and
   sensitive-permission policies; no hidden APIs.
6. **Testing** — real devices across OEMs and Android versions; NAT/firewall variations;
   battery and network-handover behavior.

Estimated cost is high relative to IKEv2/IPsec and WireGuard. It is **not** part of the
baseline Phase 3 scope unless the product owner explicitly accepts it.

---

## 6. What we will not do

- We will not present L2TP as working when it is not.
- We will not use hidden Android APIs, root, Accessibility abuse, or undocumented changes.
- We will not claim universal device compatibility without device-level testing.
- We will not add a "demo" or "mock" connected state for L2TP.

---

## 7. Phase 3 verification checklist

Before marking any protocol as supported:

1. Re-check current Android SDK public API surface for the pinned `compileSdk`.
2. Confirm `VpnManager`/`Ikev2VpnProfile` behavior on the target `minSdk`–`targetSdk` range.
3. Build the IKEv2 adapter and verify a real tunnel with OS callbacks on physical devices.
4. Confirm state transitions only fire `CONNECTED` on real tunnel establishment.
5. Test airplane mode, Wi-Fi↔cellular handover, revocation, and reboot.
6. Document per-protocol compatibility honestly in the registry and UI.
7. Confirm L2TP adapter reports `UNSUPPORTED_BY_PLATFORM` on all tested stock devices and
   never attempts hidden APIs.

---

## 8. Product impact

- The Protocols and Server screens must present **availability/compatibility** rather than
  assuming every server supports every protocol.
- The Server catalog records protocol support from backend metadata; the client intersects
  that with adapter capabilities.
- The dashboard must make clear which party owns the tunnel:
  - **App-managed** (e.g., IKEv2 via `VpnManager`)
  - **System-managed / manual** (Settings workflow)
  - **Unsupported**
- Marketing and documentation must not claim L2TP/IPsec client support unless Option E is
  approved and implemented.
