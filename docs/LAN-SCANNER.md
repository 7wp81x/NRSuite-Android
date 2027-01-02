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
- Render a deterministic interactive bottom-up logical topology graph:
  - phone sits at the bottom, with the gateway and route hops climbing upward
  - route hops form the route chain as graph nodes
  - each hop owns its discovered subnet hosts in concentric multi-rings around
    it; ring capacity grows with circumference so 100 hosts fit without node
    overlap
  - adjacent hop centers are spaced by their host-ring radii plus a route gap
  - local ON_LINK hosts orbit the actual gateway node (`#1` when route
    discovery identifies the first hop as the gateway)
  - route-hop labels merge the hop number, network, and muted prefix, for
    example `#1 192.168.0 /24`, so no duplicate subnet caption is drawn for a
    hop that owns one subnet group
  - secondary ring captions remain only when one owner has multiple groups
  - host-to-hop spokes stay faint in the overview, become role-colored as the
    user zooms in, and brighten for the focused branch; route-chain edges remain
    distinct in amber and become muted gray in focus mode
  - host IP labels use screen-space level-of-detail: offscreen hosts are never
    clamped onto canvas edges, far labels dim, and labels fade in progressively
    as the user zooms closer; selected/focused labels stay fully opaque
  - repeated hop IPs (for example the same `192.168.0.1` on two NAT hops) stay
    distinct and are labelled with hop numbers (`#1`, `#3`, etc.)
  - subnet-to-hop parent lookup uses the declared hop index first, never
    IP-only matching
  - tapping a hop/gateway toggles branch focus: the focused branch auto-centers
    and zooms, unrelated branches are dimmed/hidden, route-chain edges become
    muted gray, and host taps still select the tapped host with details
  - focus exits by tapping the same hop, tapping empty canvas, or the Clear
    focus chip; exiting focus restores the pre-focus zoom/pan snapshot instead
    of resetting to Fit
  - host-list row selection clears focus and zooms to that host
  - filter changes hide hosts while preserving hop/subnet captions; a focused
    hop with no matching hosts shows a compact hint
  - pinch zoom, pan, node tap, selection ring, and selected-host details
  - floating top-right fullscreen icon plus `−` / `+` / `Fit` overlay controls
  - low-zoom label hiding, collision-culled labels, and density-scaled host
    nodes
  - adaptive topology height up to 450dp inside the naturally scrollable page
  - topology card is always visible, with an icon + `No topology yet` empty
    state before any hosts, route hops, or active result exist
  - All / With ports / role filters (Gateway, Router, Server, Camera, Printer,
    NAS, Phone, IoT, Unknown)
  - selection synchronised with the bounded host list; selecting a host zooms
    the topology to that node
  - edges represent logical subnet/gateway reachability, **not** physical L2
    topology
- Selected-host details open expanded when a host is selected:
  - summary: IP, `/prefix` pill, role, semantic latency pill, and compact port
    summary
  - expanded: open-port/service list, Copy IP, Focus/Unfocus, Ping, and Scan
    ports
  - the active `Unfocus` action is highlighted in amber
  - tapping a host on the topology syncs selection without auto-expanding its
    subnet group in the host list
  - host list rows stay compact: IP, latency pill, role pill, and open-port
    count only; the full open-port list lives in the selected-host card
- Host ping is a bounded non-root TCP reachability/latency probe:
  - known open ports are tried first, with common-port fallbacks when none are
    known
  - the latency pill shows `-ms` in amber while pinging, then updates the host
    latency or shows `timeout` in red
  - successful latency pills use green/amber/red thresholds
- Single-host port rescan:
  - opens from selected-host details with Quick/Common/Custom ports or ranges
    (full 1–65,535 range) and reuses the existing native TCP connect engine
  - selected host halo breathes while the scan is active; the host dropdown
    shows progress plus a Stop action
  - other host selections, focus changes, filters, and the main scan FAB are
    locked while a host port scan is active; blocked taps show a Stop action
  - discovered ports are merged into the host, its role is reclassified with
    the shared weighted heuristics, and the topology/host-focus service
    satellites update without rewriting saved scan history
  - leaving the LAN Scanner module automatically stops an active host port scan
- Host focus mode:
  - selected host auto-centers/zooms and unrelated hosts/branches are
    dimmed/hidden
  - open ports are shown as color-coded service satellites around the host
  - tapping the same host, Clear focus, or empty canvas restores the overview
- Changing scan configuration (targets, profile, custom ports, timeout, or
  host inclusion rules) clears the previous active result/topology so it is
  never mistaken for output from the new configuration; history is preserved.
  Switching scan mode alone may keep the previous topology until a new scan.
- Scan Setup defaults to expanded and Route Discovery is the primary mode:
  - Route Discovery appears first and falls back to the detected local subnet
    scan when route tracing yields no usable hops/candidates
  - Manual Target remains available for explicit IPs/ranges
  - this phone and local gateway are shown as compact identity pills
  - network detection refreshes automatically on module entry and resume; the
    old manual Refresh button was removed
  - setup section headings use consistent uppercase muted labels while keeping
    the shared NRSuite chip/switch accent styling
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
  - each TTL probe batch uses a fresh connected UDP socket so delayed ICMP
    errors from an earlier TTL cannot be attributed to a later hop
  - terminal non-port-unreachable ICMP errors stop at the reporting router
    instead of repeating the same gateway on every higher TTL
  - consecutive duplicate responding hops are collapsed, while non-consecutive
    repeated IPs (bridged WISP `A -> B -> A`) stay distinct by hop number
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
- If route discovery fails or returns no private subnets, the scanner falls
  back to the detected local subnet when available; otherwise the scan stops
  with a clear non-hanging error.

## Role colors

A single mapping drives both host-row role pills and topology circles
(Server uses lime and IoT uses fuchsia so every role has a distinct hue):

| Role | Color |
|---|---|
| Gateway | Amber |
| Router | Orange |
| Server | Lime |
| Camera / DVR | Rose |
| Printer | Teal |
| NAS / File server | Indigo |
| Phone / Tablet | Cyan |
| IoT | Fuchsia |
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
- `ui/LanTopologyView.kt` — hop-centered radial topology canvas, branch
  focus indicator and auto-framing, overlay controls, floating fullscreen
  icon, collision-culled labels, selected-host details, empty topology
  state, and topology filter row.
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
