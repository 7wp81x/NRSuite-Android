# LAN Scanner and Logical Topology

Authorized lab/testing use only. The scanner may only be used on networks and
devices you own or are explicitly authorized to test. It performs ordinary
TCP connect probes: no raw sockets, no SYN/packet crafting, no credential
guessing, and no automatic exploitation or recording.

## Scope (Phase 1 — app-only)

- Detect the phone's current Wi-Fi/Ethernet IPv4 subnet and default gateway
  from `ConnectivityManager` link properties.
- Accept one or more IPv4 targets in a single field:
  - CIDR (`192.168.1.0/24`) and single IP (`10.0.0.5`)
  - full range (`192.168.1.10-192.168.1.50`)
  - last-octet shorthand (`192.168.1.10-50`)
  - third-octet shorthand (`192.168.0-225.1` → `192.168.0.1` … `192.168.225.1`)
  - comma/newline/whitespace-separated entries
- Validate, de-duplicate, merge adjacent/overlapping entries, sort in unsigned
  IPv4 order, and show host count plus an estimated duration at the configured
  probe rate.
- Run configurable TCP connect probes with:
  - Quick / Common / custom port profiles
  - per-connect timeout selection
  - global rate limiting (default 200 probes/sec)
  - bounded concurrency (default 64 workers)
  - optional **Discovery-first** pass: probe a small discovery port set first,
    then run the selected profile only on hosts that responded
  - cancellation and partial-result preservation
- Aggregate probe results into hosts with:
  - IP address, open TCP ports, service labels, guessed role, RTT
  - one gateway marking only (no duplicate gateway badge)
- Render a deterministic interactive logical topology graph:
  - phone → gateway → every discovered host in concentric rings
  - pinch zoom, pan, node tap, selection ring, and selected-host details
  - `−` / `+` / `Fit` / `Full screen` controls
  - low-zoom label hiding with labels on zoom or selection
  - All / With ports / Gateway / Unknown filter chips
  - selection synchronised with the independently scrolling host list
  - edges represent subnet/gateway reachability, **not** physical L2 topology
- Persist a bounded recent-scan history (`NetworkScanner/history.json`).
- Share the active result as JSON or CSV through the Android share sheet
  (generated in app cache and exposed with `FileProvider`).
- Clear the current result from the share sheet; clear recent history from the
  Recent scans section.

## Role colors

A single mapping drives both host-row role pills and topology circles:

| Role | Color |
|---|---|
| Gateway | Amber |
| Router | Orange |
| Server | Blue |
| Camera / DVR | Rose |
| Printer | Teal |
| NAS / File server | Indigo |
| Phone / Tablet | Cyan |
| IoT | Green |
| Unknown | Slate gray |

Role pills use `RoundedCornerShape(50)`, a tinted fill with no border, and
small monospace text, matching the shared Wi-Fi scan pill language.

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

- `core/lanscan/LanScanModels.kt` — plans, probe events, host results,
  history results, limits, and UI state.
- `core/lanscan/LanScanPlanner.kt` — pure multi-target parsing/merging,
  port validation, duration estimation, role heuristics, deterministic
  topology layout, and JSON/CSV export.
- `core/lanscan/LanTopologyViewport.kt` — zoom/pan transform and node hit-test
  helpers shared by the card and fullscreen topology views.
- `core/lanscan/LanScanHistoryStore.kt` — bounded JSON persistence.
- `core/lanscan/NativeLanScanner.kt` + `src/main/cpp/lan_scanner.c` — native
  worker-pool TCP connect engine with rate limiting, timeouts, and cancellation.
- `core/lanscan/LanScanFallback.kt` — coroutine-based fallback if the native
  library is unavailable.
- `MainViewModelLanScanner.kt` — network detection, scan ownership, discovery-
  first phase orchestration, progress, history, and export.
- `ui/LanScannerScreen.kt` — compact Network-category UI, dedicated host
  `LazyColumn`, interactive Compose Canvas topology, fullscreen dialog, and
  share bottom sheet.
- `ui/LanScanPresentation.kt` — role colors, pill labels, port summaries, and
  topology/list filter helpers.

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

There is no hard subnet-prefix limit such as `/22`; safety is based on total
hosts and probes instead:

- At most 65,536 unique target hosts per scan (covers a full `/16`).
- At most 128 unique ports.
- At most 1,048,576 probes per scan. Discovery-first validates the smaller
  discovery pass and applies the selected profile only to responding hosts.
- Timeout clamped to 100–5000 ms.
- Concurrency clamped to 1–128; dispatch rate clamped to 10–1000 probes/sec.
- Large target sets show an estimated-time warning and highlight the
  Discovery-first option.

## Deferred (Phase 2 — ESP32 helper)

- ARP/MAC discovery while the ESP32 is in STA mode on the target LAN.
- Best-effort hostname/vendor enrichment using MAC/OUI.
- USB or authenticated Remote API transport; protocol/firmware changes require
  their own plan and 5-target validation matrix.
