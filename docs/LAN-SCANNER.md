# LAN Scanner and Logical Topology

Authorized lab/testing use only. The scanner may only be used on networks and
devices you own or are explicitly authorized to test. It performs ordinary
TCP connect probes and bounded UDP/TTL route discovery: no raw sockets, no
SYN/packet crafting, no credential guessing, and no automatic exploitation or
recording.

## Scope (Phase 1 — app-only)

### Manual Target mode

- Selected with the **Manual Target** / **Route Discovery** buttons inside the
  expanded Scan Setup card. Switching modes preserves the previous result and
  topology until a new scan is started.
- Detect the phone's current Wi-Fi/Ethernet IPv4 subnet and default gateway
  from `ConnectivityManager` link properties.
- Accept one or more IPv4 targets in a single field:
  - CIDR (`192.168.1.0/24`) and single IP (`10.0.0.5`)
  - full range (`192.168.1.10-192.168.1.50`)
  - last-octet shorthand (`192.168.1.10-50`)
  - third-octet shorthand (`192.168.0-225.1` → `192.168.0.1` … `192.168.225.1`)
  - comma/newline/whitespace-separated entries
- Validate, de-duplicate, merge adjacent/overlapping entries, sort in unsigned
  IPv4 order, preserve target groups, and show host count plus estimated
  duration at the configured probe rate.
- Classify target groups as on-link, routed private, public, or unrouted.
- Run configurable TCP connect probes with:
  - Quick / Common / custom port profiles
  - per-connect timeout selection
  - global rate limiting (default 200 probes/sec)
  - bounded concurrency (default 64 workers)
  - optional **Discovery-first** pass: probe a small discovery port set first,
    then run the selected profile only on hosts that responded
  - optional switches for **Only hosts with open ports** and **Require specific
    open port(s)** final result filters
  - required ports are merged into the effective probe and discovery port sets
    when missing from the selected profile
  - cancellation and partial-result preservation
- Aggregate probe results into hosts with:
  - IP address, open TCP ports, service labels, role, RTT, subnet group
  - one gateway marking only
- Role inference uses weighted port signatures so generic HTTP/HTTPS-only
  devices are not automatically labelled as servers.
- Render a deterministic interactive logical topology graph:
  - phone → gateway → every discovered host
  - local ON_LINK hosts fold into the actual gateway node
  - route discovery renders the private hop chain as a vertical route spine;
    hosts connect directly to their source hop and each subnet is shown as a
    non-interactive caption around its host ring instead of an extra graph node
  - repeated hop IPs (for example the same `192.168.0.1` on two NAT hops) stay
    distinct and are labelled with hop numbers (`#1`, `#3`, etc.)
  - subnet-to-hop parent lookup uses the source hop number, never IP-only
    matching
  - filter changes hide hosts while preserving hop/subnet group captions
  - pinch zoom, pan, node tap, selection ring, and selected-host details
  - floating top-right fullscreen icon plus `−` / `+` / `Fit` overlay controls
  - low-zoom label hiding, collision-culled labels, and adaptive host rings
  - adaptive topology height (250–330dp) inside the naturally scrollable page
  - All / With ports / role filters (Gateway, Router, Server, Camera, Printer,
    NAS, Phone, IoT, Unknown)
  - selection synchronised with the bounded host list; selecting a host zooms
    the topology to that node
  - edges represent logical subnet/gateway reachability, **not** physical L2
    topology
- Persist a bounded recent-scan history (`NetworkScanner/history.json`).
- Share the active result as JSON or CSV through the Android share sheet
  (generated in app cache and exposed with `FileProvider`).
- Clear the current result from the share sheet; clear recent history from the
  Recent scans section.

### Route Discovery mode

- Integrated into the same Scan Setup screen via the **Route Discovery** mode
  button. The Targets input is hidden because the route supplies the targets.
- Default anchor: `google.com`, resolved on a background dispatcher, with
  `8.8.8.8` as a Google fallback if DNS resolution fails. The anchor and
  technical hop limits are intentionally kept out of the primary UI and shown
  only in the Start confirmation dialog.
- Pressing Start runs one combined operation:
  1. resolve anchor
  2. native UDP/TTL route discovery
  3. classify private hops and infer bounded `/24` candidates
  4. automatically select up to 4 private `/24` subnets (≤1,024 hosts)
  5. run the configured TCP connect scan against those subnets
- Native unprivileged UDP/TTL traceroute in `libnrsuitelan.so`:
  - ordinary UDP sockets + `IP_TTL` + `IP_RECVERR` / `MSG_ERRQUEUE`
  - the responding router IP is read from `SO_EE_OFFENDER(ee)` inside the
    `IP_RECVERR` ancillary data, not from `msg_name`
  - no raw sockets and no root-required APIs
  - bounded probes, hop timeout, overall deadline, cancellation, and explicit
    statuses (`OK`, `PARTIAL`, `NO_RESPONSE`, `MAX_HOPS`, `CANCELLED`,
    `UNSUPPORTED`, `NETWORK_ERROR`)
  - stops at the first public hop and after consecutive silent hops
  - missing hops render as `*` in the route summary while partial paths remain
- Local and routed private hops become candidate gateway evidence:
  - hop 1 / local gateway → local ON_LINK subnet
  - private hop 2/3/... → candidate gateway for its inferred `/24`
- Private RFC1918 hops become bounded `/24` subnet candidates; public,
  loopback, link-local, multicast, and CGNAT hops are excluded.
- Safety caps:
  - max 6 private candidates retained by the pure classifier
  - route scan automatically selects at most 4 subnets / 1,024 hosts
  - only `/24` ranges are auto-derived from hops
- If route discovery fails, returns no private subnets, or the scan config is
  invalid, the TCP scan is not started and a clear non-hanging error is shown.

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
uses only outbound TCP/UDP sockets and `ConnectivityManager` link properties, so
no SSID/location or nearby-Wi-Fi permission is required.

SDK API 36 findings:

- `ConnectivityCompatChanges.RESTRICT_LOCAL_NETWORK` is still marked
  `@Disabled`; the compatibility change states that a release after Android 15
  may require permissions for local-network access.
- API 36 does not expose an `ACCESS_LOCAL_NETWORK` constant in
  `android.Manifest.permission`; only `INTERNET`, `ACCESS_NETWORK_STATE`,
  `ACCESS_WIFI_STATE`, and `NEARBY_WIFI_DEVICES` are present.
- This scanner does not call `WifiManager` for scan results or SSID, so
  `NEARBY_WIFI_DEVICES` is not needed.

Keep local-network access isolated in `MainViewModelLanScanner` and
`MainViewModelLanRouteDiscovery` so a future platform permission/gate can be
added in one place when Android enforces it.

## Architecture

- `core/lanscan/LanScanModels.kt` — plans, probe events, target groups, route
  discovery models, host results, limits, and UI state.
- `core/lanscan/LanScanPlanner.kt` — pure multi-target parsing/merging,
  target-group/route classification, port validation, duration estimation,
  weighted role heuristics, subnet-cluster topology layout, and JSON/CSV export.
- `core/lanscan/LanTopologyViewport.kt` — zoom/pan transform and node hit-test
  helpers shared by the card and fullscreen topology views.
- `core/lanscan/LanScanHistoryStore.kt` — bounded JSON persistence.
- `core/lanscan/NativeLanScanner.kt` + `src/main/cpp/lan_scanner.c` — native
  worker-pool TCP connect engine with rate limiting, timeouts, and cancellation.
- `core/lanscan/NativeLanRouteScanner.kt` + `src/main/cpp/lan_traceroute.c` —
  native unprivileged UDP/TTL route discovery engine.
- `core/lanscan/LanScanFallback.kt` — coroutine-based fallback if the native
  scanner library is unavailable.
- `MainViewModelLanScanner.kt` — network detection, scan ownership, discovery-
  first phase orchestration, progress, host filtering, history, and export.
- `MainViewModelLanRouteDiscovery.kt` — Google anchor resolution, route trace
  polling, /24 candidate selection, and route-driven scan start.
- `ui/LanScannerScreen.kt` — `RoundedTabRow` with **Scanner** / **History (N)**
  tabs, naturally scrollable Scanner page following the attack-module pattern,
  Manual Target / Route Discovery selector inside expanded Scan Setup, switch
  controls for discovery-first and host inclusion, compact setup, bounded
  accordion host list (`heightIn(max = 320dp)`) with indented child rows,
  History tab with Clear history, role filters, share bottom sheet, and
  fullscreen topology dialog.
- `ui/LanTopologyView.kt` — interactive topology canvas, overlay controls,
  floating fullscreen icon, collision-culled labels, selected-host details,
  and topology filter row.
- `ui/LanScanPresentation.kt` — role colors, pill labels, port summaries, and
  topology/list filter helpers.

## Native engine

`libnrsuitelan.so` exposes two session-based JNI APIs.

TCP connect scanner:

- `nativeCreate` / `nativeDestroy`
- `nativeStart(hosts[], ports[], timeoutMs, maxConcurrent, ratePerSecond)`
- `nativePoll(maxEvents)` — packed `[ip, port, latencyMs, status]` events
- `nativeProgress()` — completed/open/refused/failed counters
- `nativeIsDone` / `nativeCancel`

UDP/TTL route discovery:

- `nativeTraceCreate` / `nativeTraceDestroy`
- `nativeTraceStart(targetIp, maxHops, probesPerHop, hopTimeoutMs, overallTimeoutMs, stopAtPublicHop)`
- `nativeTracePoll()` — packed `[hop, ipInt, rtt0, rtt1, rtt2, responseCount]`
- `nativeTraceProgress()` — current hop, completed hops, status
- `nativeTraceStatus` / `nativeTraceIsDone` / `nativeTraceCancel`

Both engines perform blocking socket work on native worker threads and never
invoke JNI callbacks from worker threads. Kotlin polls and updates UI state.

## Limits

There is no hard subnet-prefix limit such as `/22`; safety is based on total
hosts and probes instead:

- General Target Scan:
  - at most 65,536 unique target hosts (covers a full `/16`)
  - at most 128 unique ports
  - at most 1,048,576 probes per scan
  - timeouts clamped to 100–5000 ms
  - concurrency clamped to 1–128; dispatch rate clamped to 10–1000 probes/sec
- Route Discovery:
  - default 5 hops, hard max 8
  - 3 probes per hop, 700 ms per-hop window, 10 s overall deadline
  - stop after 3 consecutive silent hops
  - stop at the first public hop
  - max 6 private `/24` candidates retained; auto-scan selects ≤4 / ≤1,024 hosts
  - no public hop is ever added to scan targets
- Large target sets show an estimated-time warning and highlight the
  Discovery-first option.

## Deferred (Phase 2 — ESP32 helper)

- ARP/MAC discovery while the ESP32 is in STA mode on the target LAN.
- Best-effort hostname/vendor enrichment using MAC/OUI.
- USB or authenticated Remote API transport; protocol/firmware changes require
  their own plan and 5-target validation matrix.
