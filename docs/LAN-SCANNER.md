# LAN Scanner and Logical Topology

Authorized lab/testing use only. The scanner may only be used on networks and
devices you own or are explicitly authorized to test. It performs ordinary
TCP connect probes: no raw sockets, no SYN/packet crafting, no credential
guessing, and no automatic exploitation or recording.

## Scope (Phase 1 — app-only)

- Detect the phone's current Wi-Fi/Ethernet IPv4 subnet and default gateway
  from `ConnectivityManager` link properties.
- Allow a manual IPv4 CIDR override with validation and bounded size.
- Run configurable TCP connect probes with:
  - Quick / Common / custom port profiles
  - per-connect timeout selection
  - global rate limiting (default 200 probes/sec)
  - bounded concurrency (default 64 workers)
  - cancellation and partial-result preservation
- Aggregate probe results into hosts with:
  - IP address, open TCP ports, service labels, guessed role, RTT
  - gateway marking
- Render a deterministic logical topology graph:
  - phone → gateway → discovered hosts
  - edges represent subnet/gateway reachability, **not** physical L2 topology
- Persist a bounded recent-scan history (`NetworkScanner/history.json`).
- Export the active result as JSON or CSV via the system document picker.

## Android 16 / targetSdk 36 audit

The app already declares `INTERNET` and `ACCESS_NETWORK_STATE`. The LAN scanner
uses only outbound TCP sockets and `ConnectivityManager` link properties, so
no SSID/location or nearby-Wi-Fi permission is required.

SDK API 36 findings:

- `ConnectivityCompatChanges.RESTRICT_LOCAL_NETWORK` is still marked
  `@Disabled`; the compatibility change states that a release after Android 15
  may require permissions for local-network access.
- API 36 does not expose an `ACCESS_LOCAL_NETWORK` constant in
  `android.Manifest.permission`; only `INTERNET`, `ACCESS_NETWORK_STATE`,
  `ACCESS_WIFI_STATE`, and `NEARBY_WIFI_DEVICES` are present.
- This initial scanner does not call `WifiManager` for scan results or SSID,
  so `NEARBY_WIFI_DEVICES` is not needed.

Keep local-network access isolated in `MainViewModelLanScanner` so a future
platform permission/gate can be added in one place when Android enforces it.

## Architecture

- `core/lanscan/LanScanModels.kt` — CIDR, plans, probe events, host results,
  history results, UI state.
- `core/lanscan/LanScanPlanner.kt` — pure CIDR/host/port validation, role
  heuristics, deterministic topology layout, JSON/CSV export.
- `core/lanscan/LanScanHistoryStore.kt` — bounded JSON persistence.
- `core/lanscan/NativeLanScanner.kt` + `src/main/cpp/lan_scanner.c` — native
  worker-pool TCP connect engine with rate limiting, timeouts, and cancellation.
- `core/lanscan/LanScanFallback.kt` — coroutine-based fallback if the native
  library is unavailable.
- `MainViewModelLanScanner.kt` — network detection, scan ownership, progress,
  history, and export.
- `ui/LanScannerScreen.kt` — Network-category UI, progress, host cards,
  Compose Canvas topology graph, and export launchers.

## Native engine

`libnrsuitelan.so` exposes a session-based JNI API:

- `nativeCreate` / `nativeDestroy`
- `nativeStart(hosts[], ports[], timeoutMs, maxConcurrent, ratePerSecond)`
- `nativePoll(maxEvents)` — packed `[ip, port, latencyMs, status]` events
- `nativeProgress()` — completed/open/refused/failed counters
- `nativeIsDone` / `nativeCancel`

The C worker pool uses non-blocking `connect()` + `poll()` and never invokes
JNI callbacks from worker threads. Kotlin polls every 100 ms on the main
coroutine and updates UI state.

## Limits

- Subnet must be `/22` or smaller (at most 1024 scan targets).
- At most 128 unique ports.
- At most 65,536 probes per scan.
- Timeout clamped to 100–5000 ms.
- Concurrency clamped to 1–128; dispatch rate clamped to 10–1000 probes/sec.

## Deferred (Phase 2 — ESP32 helper)

- ARP/MAC discovery while the ESP32 is in STA mode on the target LAN.
- Best-effort hostname/vendor enrichment using MAC/OUI.
- USB or authenticated Remote API transport; protocol/firmware changes require
  their own plan and 5-target validation matrix.
