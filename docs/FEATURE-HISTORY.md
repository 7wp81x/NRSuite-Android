# Android Feature History

This file records Android feature batches that are not yet represented by a
new release tag. It complements `FEATURES.md` and the session handoffs.

## 1.1.0-beta.2 batch — 2027-01-02

Baseline: `v1.1.0-beta.1` (`e51b0a9ede421b0146b9c8f3fc88cb43f357a3ce`).

### LAN Scanner and topology

- Added app-only Route Discovery with bounded non-root UDP/TTL probing,
  local-subnet fallback when no usable route hops are produced, and separate
  phone/gateway identity pills.
- Fixed repeated route hops in the native probe: per-TTL connected sockets
  isolate `IP_RECVERR` queues, terminal `ICMP_DEST_UNREACH` stops at the
  reporting router, and consecutive duplicate responders are collapsed while
  non-consecutive repeated IPs in bridged WISP paths remain distinct.
- Rebuilt topology as a bottom-up layout with the phone at the bottom, gateway
  and route hops ascending, concentric multi-rings for large host groups, and
  stable 100-host layouts.
- Added screen-space host-label LOD, collision culling, offscreen label
  handling, selected/focused label priority, and role colors (Server lime,
  IoT fuchsia).
- Merged hop number/network/prefix captions, suppressed duplicate ring
  captions, and removed directional arrowheads.
- Added hop/gateway focus, host focus with concentric service satellites, and
  pre-focus viewport snapshot restore on unfocus.
- Expanded the selected-host card with `/prefix`, Copy IP, Focus/Unfocus, Ping,
  and Scan ports actions; focused Unfocus is amber.
- Reworked host-list rows to compact IP/latency/role/port-count summaries and
  kept topology selection in sync without expanding subnet groups.
- Added bounded TCP-connect Ping with known/common-port fallbacks, `-ms` pending
  state, measured-latency and timeout pills, semantic colors, and no history
  mutation.
- Added single-host custom port scanning up to `1–65,535` with live progress,
  breathing selection halo, Stop preserving partial results, blocked controls
  while active, Snackbar/Toast Stop affordances, and automatic cancellation on
  module exit.
- Config edits now clear the previous active result/topology while preserving
  history; Route Discovery is the default and first mode; Scan Setup defaults
  to expanded; network detection auto-refreshes on module entry and app resume.

### UI consistency and module polish

- Added shared `NrSectionLabel` and `NrRowLabel` components and migrated
  section labels across LAN Scanner, WiFi/capture/WPS, BLE, HID, and related
  scanning screens plus channel-pill row labels across scanning modules.
- Fixed the WiFi Scan active dot to follow continuous scan state only.
- WiFi Config removes configurable capture output (captures use the global
  NRSuite root and legacy overrides are cleared), removes the Remote
  connectivity icon, uses the global NRSuite accent, and defaults
  auto-scan/resume-after-module to ON for unset preferences.
- Remote Handshake/PMKID cards suppress `REMOTE_MODE_OFF` operation cards, hide
  handshake status unless ready or active, use `Status unavailable` instead of
  `Reconnect needed`, and share equal-width Refresh / Wi-Fi settings buttons.
- PMKID Capture removes the Association trigger explanation and uses row/section
  labels; NRuGochi removes the Configuration subtext; WiFi Auto Audit removes
  the Attack stages subtext and clamps supporting copy.
- Module cards clamp descriptions to two lines and shorten long NRuGochi,
  Client Detector, WPS Lock Detector, and WPS Attempt Detector copy.

### Other beta.2 changes

- Added USB and Remote PMKID capture, PMKID-first NRuGochi hunting with
  handshake fallback, Auto PMKID combined PCAP/`.22000` output, WPA*01 support,
  and PMKID verification/cracking.
- Added continuous foreground target scanning with shared lifecycle controls
  and persisted auto-scan/resume preferences.
- Added Remote API parity and management-AP UX, LED Control (USB and remote
  targets), remote LED apply, and remote IR transmit/GPIO configuration.
- Added the Network category and the app-only LAN Scanner module.
- Split `NRSuiteContent` into route composables with a source-size regression
  guard, resolving the startup `VerifyError` recorded in `docs/KNOWN-ISSUES.md`.

## Unreleased batch — 2026-12-10

Baseline commit before this batch:

```text
082da6ff342fad3ce626e6baba0751d4c4988cd8
```

### WPA Cracker and Handshakes

- Added native C wordlist candidate counting for progress denominators.
  - Counts non-empty lines.
  - Skips counting files over 10 MiB.
  - Falls back to tested/rate/ETA when no denominator is available.
- Added compact progress display:

```text
0/10000 - 3000/s - ETA 2m 6s
```

- WPA Cracker now auto-scans PCAPs on entry, throttled to once per 60 seconds.
- WPA Cracker activity now appears on the Credentials category and module card.
- Credential session rows removed the trailing delete icon while keeping status pills.
- Home Credentials category now shows all five modules.

### Wordlists

- Increased generator token limit from 8 to 16.
- Added custom suffix editing.
- Fixed native suffix expansion for complete candidates.
- Wordlist Generator now saves directly into `<NRSuite root>/Wordlists/` when
  configured, refreshes Wordlist Manager, and offers `Use in WPA Cracker`.
- Added a Wordlist Manager downloader tab with pinned SecLists sources:
  - WPA Top 62
  - WPA Top 447
  - WPA Top 4,800
  - 10k Most Common
  - NCSC 100k
  - Pwdb Top 1M
  - Xato Top 1M
- Downloads are HTTPS-only, size/checksum validated, cancellable, duplicate
  checked, and written only into managed `Wordlists/`.
- Wordlist rows were compacted into overflow-menu actions.

### HTML Templates / Portal UI

- Moved HTML templates from app-private UUID storage to SAF-backed
  `<NRSuite root>/Portals/` scanning.
- Preserved original template filenames on import and added refresh behavior.
- Shared the template library across USB/Remote Portal and Evil Twin.
- Added Advanced portal options containing:
  - Show firmware test notice
  - Intercept custom DNS
- Renamed `Save 4-way handshake PCAP` to `Export handshake PCAP` and shortened
  its helper text.
- Disabled advanced portal options while a portal is running.

### Remote Evil Twin Sessions

- Added remote-only Evil Twin session history.
- Pending remote credential candidates are stored separately from validated
  Credential Manager sessions.
- Added a `Sessions` tab to Remote Evil Twin with candidate status, attached
  handshake metadata, and verification attempts.
- Added late handshake attachment from scanned captures, custom PCAP, and
  `.22000` WPA*02.
- Attaching a handshake re-verifies all candidates and promotes only a confirmed
  password into Credential Manager.
- See `docs/REMOTE-EVIL-TWIN-SESSIONS.md`.

### PCAP Manager
- Added the Credentials `PCAP Manager` module.
- Scans app-local and selected-root capture trees.
- Shows size/date, SHA-256, handshake count, SSIDs/BSSIDs, source, and duplicates.
- Detects content-hash duplicates and protects referenced captures.
- Supports Open in WPA Cracker, Share, confirmed deletion, multi-select cleanup,
  and refresh.
- Added `docs/PCAP-MANAGER.md`.

### WPS Pixie Auto Queue reliability and RSSI policy
- Replaced the -75 dBm hard cap with a recommended signal threshold.
- Manual weak-target attempts now require an explicit `Try anyway` confirmation.
- Auto Pixie confirmation now offers `Recommended only`, `Try all`, or Cancel.
- Added `INCLUDE_WEAK` queue policy with per-target weak-signal warnings.
- Fixed stuck queue paths:
  - blank PSK result now marks the target failed and advances;
  - terminal progress without a result schedules a fallback advance;
  - added a 120-second per-target watchdog.
- Added queue-policy tests and documentation in `docs/WPS-PIXIE-AUTO-QUEUE.md`.

### Post-validation UI and cleanup fixes

- Remote Evil Twin session actions were reorganized to prevent clipping:
  - Attach handshake now opens a menu for saved handshakes, PCAP, and `.22000`.
  - Delete moved into a per-session overflow menu with confirmation.
- Verified remote sessions now show only a prominent verified-password card by
  default, with a copy button and optional candidate expansion.
- Candidate rows now use tonal rows, status pills, and copy actions.
- USB Evil Twin M1–M4 milestone badges are borderless.
- NruGochi clears text-field focus when tapping elsewhere in the screen.
- Credential duplicate detection now groups the same target/password across
  Evil Twin, WPA Cracker, and WPS Pixie sources and keeps the newest session.
- Advanced Portal Options uses the WiFi Attacks accent for its label/icon.

### Documentation

- Added this feature history.
- Added remote Evil Twin session architecture documentation.

## Validation notes

- Unit tests currently cover wordlist naming, generator options, download
  catalog validity, HTML template naming, cracker progress text, and remote
  session persistence.
- Final hardware/device validation is required for the full batch before release.
