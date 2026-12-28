# NRSuite - Features & Roadmap

> **Current development snapshot:** Reflects the Android/firmware `1.1.0-beta.2` development line (protocol `1.0 / proto_minor 6`). The latest published beta is `1.1.0-beta.1`; beta behavior and capabilities remain subject to change before the 1.1.0 stable release.

This document lists all current and planned features across the NRSuite ecosystem (Android app + ESP32 firmware + mesh network). Status legend:

- [x] Implemented
- [ ] Planned / in progress
- [~] Experimental concept; not release-ready

---

## 1. Offense Modules (Wi-Fi / BLE)

- [x] **Wi-Fi Scan** - AP/channel discovery with SSID, BSSID, RSSI, security, and WPS flags; screen-local Auto/2.4/5 GHz filter; regulatory settings display allowed 2.4 and 5 GHz channel lists; pull-based `SCAN_RESULTS` retrieval with per-chunk CRC/retry and legacy event fallback; retry/result-preservation transport diagnostics
- [x] **WiFi Signal Graph** - Viewport canvas with 2.4 GHz channels 1–14, observed-only 5 GHz channels, All/Selected AP filters, stable per-AP colors, tap channel/AP selection and selected-AP details, one-finger pan, pinch zoom, and 0.5×–4× manual zoom with no Fit/auto-fit behavior
- [x] **Wi-Fi regulatory country** - C5-only Settings control for the persisted country/channel mask
- [x] **Beacon Spam** - Broadcast custom or hidden SSIDs
- [x] **Deauthentication** - Finite burst or stoppable duration-based loop mode with mutually exclusive count/duration controls; multi-target selection; firmware-native `DEAUTH_MULTI` when advertised; repeated `DEAUTH_BURST` channel-hopping fallback for older firmware; manual channel locked to a target-derived schedule when multiple targets are selected
- [x] **Evil Twin** - Rogue AP with file-backed captive-portal HTML, `#SSID#` template substitution, persistent captured-password results after auto-stop, source-scoped consolidated credential card with verification status, FAB start/stop progress that clears on disconnect, visitor kick controls, and Advanced Portal Options for the firmware test notice and custom DNS interception
- [x] **Captive Portal** - File-backed HTML serving with app-side `#SSID#` token substitution, chunked upload without a full-page RAM buffer, POST/GET form capture, force-served landing page for unmatched HTTP routes, DHCP DNS + wildcard DNS + optional best-effort plaintext custom-resolver DNS interception, FAB start/stop progress that clears on disconnect, bounded visitor records with active/idle/submitted/kicked status and manual Kick, separate Portal/Evil Twin visitor and metric logs, shared SAF-backed `Portals/` template library, and collapsible Advanced Portal Options. ESP32-S2 builds intentionally do not advertise Portal/Evil Twin.
- [x] **Remote Mode Config and Remote API** - Access Point and Station modes with persistent management-AP settings, API-key pairing/rotation/clearing, hashed device key storage, status/heap/uptime telemetry, remote stop/reboot, per-device profiles, and authenticated HTTP API v1 endpoints for remote capture, portal, Wi-Fi scan, remote IR transmit/config, remote LED control, and device control
- [x] **Remote Handshake Capture** - Remote target scan/selection, passive or active/deauth mode, timeout/capture-window handling, M1–M4 milestones, frames/dropped/file metrics, automatic/manual PCAP download, sharing, and handoff to WPA/WPA2 Cracker or Evil Twin
- [x] **Remote Captive Portal and Remote Evil Twin** - Remote scan, chunked template upload/status/reset, live event and submission polling with cursors/dedupe, visitor listing/kicking, captured-credential routing through the shared pipeline, and Remote Evil Twin EAPOL/handshake download and analysis
- [x] **Remote Evil Twin Sessions** - Remote-only post-session credential workflow that stores pending candidates separately from validated Credential Manager results, supports attaching scanned/custom/`.22000` handshakes later, re-verifies every captured candidate, and promotes only a confirmed password
- [x] **WPS Pixie Dust** - Live WPS registrar flow on all supported ESP32 targets with AP-lock preflight, M3-only capture, same-session recovered-PIN continuation, Android-side Pixiewps search, and PIN/PSK persistence; Auto Pixie processes the current scan snapshot strongest-first, one target at a time, with per-target status/PIN/password cards, stop-after-first-PSK behavior, and a -75 dBm recommended RSSI threshold that warns/confirms weak targets (`Try anyway`; `Recommended only`/`Try all`) instead of enforcing a hard cap
- [x] **PMKID Capture** - Dedicated USB and Remote API modules with randomized authentication/association triggering, M1 PMKID KDE/RSN IE extraction, valid-PMKID minimal beacon + M1 PCAP, automatic `WPA*01` `.22000` export, PMKID verification in WPA Cracker, Auto PMKID with combined PCAP/`.22000` output, and non-leaking/all-zero classification with no retained PCAP
- [x] **WiFi Auto Audit** - Single-target workflow with WPS Pixie, 60-second PMKID capture stage, USB handshake capture, Evil Twin fallback, and WPA/WPA2 Cracker handoff; valid non-zero PMKIDs skip handshake capture and proceed to PMKID verification; target scan/plan/timeout/deauth configuration, persisted WiFi tool defaults, pause/resume/skip/stop, history/timeline/resume from saved capture, and JSON report export
- [x] **Packet Capture** - Monitor-mode capture, pcap export, per-module Auto/2.4/5 GHz hopping, target-channel-aware fixed mode, post-start deauth assist with periodic retries, and explicit session ownership for live results
- [x] **USB Handshake Capture** - Dedicated target EAPOL capture with target scan/selection, passive or active/deauth mode, configurable deauth count/interval/retry, overwrite confirmation, and M1–M4 milestone metrics
- [x] **Wi-Fi device-handoff channel safety** - Normalizes all module channel state against the connected device and clears stale scan/target selections when the primary radio or its channel capabilities change; preserves valid selections across same-device reconnects
- [x] **Device telemetry** - Live heap, PSRAM, CPU, flash, transport, and internal chip/die temperature on Home, Devices details, and Status-driven telemetry; temperature is optional and labeled as chip temperature, not ambient
- [x] **WPA Handshake Capture/Crack** - Offline WPA2 M1/M2 dictionary cracking from saved credential/NRuGochi captures, custom PCAP, or imported `.22000`; single wordlist; multi-target selection with select-all; best M1/M2 pair selection; pause/resume with frozen progress; foreground progress notification; checkpointed sessions that can be resumed after interruption; and an optional native ARM batch backend with Kotlin orchestration/fallback behind an Auto/Kotlin/Native engine switch; configurable 1–30 second engine benchmarks with selectable worker counts; 500 ms throttled UI progress with rolling speed/ETA; throttled automatic PCAP handshake scan; compressed/managed/custom wordlist support; and paused/resumable checkpoint sessions
- [x] **PCAP Manager** - Data module for scanning app-local and managed-root capture folders, showing handshake counts and SSIDs/BSSIDs, content-hash duplicate detection, reference protection for credential/cracker/remote sessions, open-in-cracker, sharing, confirmed deletion, and multi-select cleanup
- [x] **Wordlist Generator** - Native C token-combination generator/counter with case/leet/suffix transforms, custom suffixes, up to 64 tokens, length filtering, alpha-first filtering, exact duplicate suppression, 500 MB output cap, cancellation/progress, debounced byte estimates, automatic exact counting, GZIP output, starter-token controls, and managed `NRSuite/Wordlists/` or SAF output
- [x] **Wordlist Manager** - Dedicated Data module for `NRSuite/Wordlists/` with managed import, rename, delete, refresh, plain-text validation, size/date metadata, a pinned SecLists downloader with expected size/SHA-256 verification, duplicate detection, and managed wordlist selection in WPA Cracker and Auto Audit alongside custom file selection
- [ ] **WPA Cracker advanced improvements** - Candidate rules/transforms and explicit WPA3-SAE/PMF unsupported reporting remain. `.22000` WPA*02/WPA*01 import, PMKID verification, multi-target cracking, background progress, checkpoint/resume, ZIP/GZIP streaming, native backend, benchmark, and automatic handshake scan are implemented
- [ ] **Custom STA/AP MAC configuration** - planned interface-safe STA/AP MAC overrides with default, random-per-campaign/session, and custom modes
- [ ] **AP Repeater mode (experimental)** - not committed; requires APSTA NAPT/routing, DHCP/DNS/upstream forwarding, and C5 coexistence/regulatory validation
- [x] **PCAP to .hs22000** - Multi-select classic PCAP merge into a Hashcat `.22000` file; automatic best-handshake-per-BSSID+station dedupe; automatic SSID extraction; dropdown-based BSSID→ESSID overrides; preview, successful-export display, and malformed/missing-SSID reporting
- [x] **Nrugochi** - Pwnagotchi-style channel-density hunting: RECON -> INTERACT, optional PMKID-first stage (shared configurable per-channel window, 8s default, top 4 targets, early exit, automatic handshake fallback), multi-AP authorized deauth (8 frames/AP default with requested/sent/failed telemetry), all-EAPOL/all-beacon capture, per-BSSID `HS_<BSSID>.pcap` and `PMKID_<BSSID>.pcap` files, WPA*01/WPA*02 `.22000` export, PMKID-aware Pwn Mode, mood/status UI, and today/total stats (hardware validation pending). Disabled on ESP32-S2.
- [x] **DuckyScript Studio** - Library / Editor / Download tabs, search/import/save/save-as/export/delete, BadUSB and BLE HID handoff, SAF-backed `DuckyLibrary/Local` with exports and legacy migration, and a remote payload catalog with platform/category filters, search, refresh, and installation
- [x] **BLE HID** - Bluetooth LE keyboard/mouse HID and DuckyScript payloads
- [x] **BLE Scanner** - Device discovery with names, RSSI, manufacturer data, and service badges; module-owned scan lifecycle
- [x] **BLE GATT Profile** - Read-only GATT service/characteristic enumeration with integrated BLE target scanner and module-owned scan controls
- [ ] **FastPair Model ID** - Map FastPair model IDs to known device names/types
- [x] **BadUSB** - HID injection via USB
- [x] **PIN Bruteforce** - Supervised native-HID range/wordlist tester; one-shot boot-arm like BadUSB; max-attempt cap, progress/ETA, configurable typing/start delays, saved sessions
- [x] **BLE HID PIN Bruteforce** - Hidden/experimental BLE-HID range/wordlist tester retained for future use; lock-screen use is unsupported
- [x] **Credential Manager** - Local storage of harvested credentials with per-credential Wi-Fi QR display/share, source-scoped filters, duplicate-session cleanup across Evil Twin/WPA Cracker/WPS Pixie, a consolidated Evil Twin verification card, compact rows, and a separate WPS PIN row

## 2. Defense Modules

- [x] **Rogue AP Detector** - Autonomous nearby AP comparison with OUI rules; flags duplicate SSIDs, security downgrades, and suspicious APs
- [x] **Deauth Detector** - Passive deauth/disassoc monitoring with BSSID/client/RSSI/reason filters, async alerts, and live logs
- [x] **WPS Lock Detector** - Passive WPS AP discovery and AP Setup Locked parsing with Locked / Likely unlocked / Unknown states and WPS metadata
- [x] **WPS Attempt Detector** - Multi-select WPS targets; passive Identity/M1-M8/M2D/NACK monitoring; per-session evidence retention; live lock-state events; Low/Medium/High risk based on M1-M3 cracking material or M7-M8 PSK-transfer evidence
- [ ] **Deauth Locator** - RSSI-based direction/distance estimate; multi-node triangulation
- [x] **Tracker Detector** - Find My-style advert detection, repeated sightings, alerts, and export
- [x] **Client Detector** - Passive probe/assoc/reassoc/auth monitoring plus active deauth-trigger mode
- [x] **Hidden AP Revealer** - Passive hidden AP detection, probe-request SSID candidates, and association-based SSID resolution
- [ ] **Unauthorized RFID Reader Detector** - Detect unattended/skimmer-style RF field polling nearby
- [ ] **Jam Detector (Sub-GHz / 2.4GHz)** - Wideband noise-floor anomaly detection (detection only - see Legal notes)

## 3. Sensor Modules

- [x] **mmWave Radar (LD2450)** - 120° fan with green blurred dots, heartbeat scan/sleep mode, position-based dot persistence, configurable/unlimited dot cap, scan wave animation, max-range display control, no-data/parse-error/zero-target states; zone config and mesh broadcast intentionally disabled on feature/non-mesh

## 4. Tools & Firmware Utilities

- [x] **LAN Scanner and Logical Topology** - Network category app-only scanner with automatic Wi-Fi/Ethernet IPv4 subnet and gateway detection, manual CIDR override, Quick/Common/custom TCP port profiles, native C worker-pool connect engine with rate limiting/timeouts/cancellation plus Kotlin fallback, host role heuristics, logical phone-to-gateway-to-host topology graph, bounded history, and JSON/CSV export. MAC/vendor/hostname enrichment and ESP32 ARP helper remain planned
- [x] **LED Control** - persistent GPIO/WS2812 configuration with auto-apply, safe-GPIO and pixel-count validation, board built-in RGB pin defaults, color order, brightness/current caps, RGB presets and custom `#RRGGBB`, power `Off` mode, Solid/Breathing/Blink/Chase/Rainbow/Color-Cycle effects, opt-in Enable on boot, reconnect-safe status refresh, and USB/Remote API target selection (1.1.0-beta.2 development)
- [x] **ESP32 Flasher** - Merged firmware flashing for ESP32, S2, S3, S3 PSRAM, C3, and C5; esptool-aligned reset timing, C5 SYNC/SPI-attach handling, TinyUSB-to-ROM bootloader restart, automatic manual-recovery fallback, C5 local chip review, background foreground-service progress notification with firmware-specific icon, distinct `ESP32-S3 (PSRAM)` target selection, and target-chip validation
- [x] **BSSID Geolocation** - Offline OUI/vendor lookup combined with approximate Wi-Fi AP location, persistent `Overview / Lookup History` tabs, retry/cache fallback, embedded Leaflet map, and external Google Maps link
- [x] **MAC Lookup** - Separate offline-only OUI/vendor lookup with a bundled OUI snapshot, locally-administered/multicast indicators, and copy/share actions; no map, geolocation, or lookup network request
- [x] **Credential Manager Wi-Fi QR** - `Share QR` beside `Share PCAP`; standard Wi-Fi QR generated locally with ZXing, image share, and payload copy; WPS PIN remains separate
- [x] **Serial Monitor** - Raw USB serial monitor with reliable clipboard copy, bounded log retention, and visible save/export success or failure feedback

## 4.1 UI and appearance

- [x] **Switchable themes** - Obsidian near-black/lime, Black true-black AMOLED, and Daylight high-contrast light palettes
- [x] **Global UI refresh** - consistent navigation shell, module/category cards, dialogs, filters, semantic buttons, logs, and terminal styling
- [x] **Theme-aware semantic colors** - shared status, category, surface, outline, and log colors across all screens

## 5. Terminal / Termux SSH

- [x] **Native terminal** - Native Termux terminal view over local OpenSSH; multiple shell tabs, PTY resize, scrollback, selection, clipboard, and session paging
- [x] **SSH authentication** - Ed25519 and RSA public-key auth, Android Keystore-encrypted key storage, key fingerprint display, BouncyCastle Ed25519 signatures on Android, and pinned host-key validation
- [x] **Connection lifecycle** - silent app-open autoconnect, per-visit Terminal autoconnect, connecting status in the terminal surface, manual disconnect, force reconnect, and last-tab protection
- [x] **Terminal UI defaults** - 34 dp font, block cursor, 500 ms blink, pinch-to-zoom, keyboard controls, and extra keys shown only with the IME
- [x] **Terminal startup branding** - SSH-managed `~/.NRSuite/nr.sh` startup helper, styled version banner on new shells, automatic missing/modified script repair and SHA-256 verification, plus an optional non-persistent NRSuite Bash prompt with shortened paths and `$`/`#` user-root indicator
- [x] **Terminal Shortcuts** - Quick shortcut bottom sheet, search/category filters, run modes, Home pinning, confirmations, parameterized `{{name}}` commands with previews, and seeded editable examples
- [x] **Terminal documentation** - [Terminal / Termux SSH guide](docs/TERMINAL-GUIDE.md)
- [ ] **Termux tools** - planned Nmap scanning/topology, PCAP workflows, and optional Wireshark through Termux:X11

## 6. Mesh Network (ESP-NOW)

- [x] **Shared Group Key Provisioning** - HKDF-derived auth/transport keys provisioned over USB and stored in NVS
- [x] **Dynamic Master Election** - USB-authenticated candidate election with self-demotion
- [x] **Client Idle/Standby Mode** - Provisioned nodes passively listen and auto-join a valid master
- [x] **Encrypted ESP-NOW Transport** - AES-CCM transport encryption with replay protection
- [x] **Activation Handshake** - USB HMAC challenge, replay counter, and 30 s auth window
- [x] **Session Locking** - Fresh master session ID and client recovery after master reboot
- [x] **Heartbeat/Auto-Timeout** - 1 s master heartbeat, 5 s master timeout, 8 s peer timeout
- [x] **Mesh Node Health Reporting** - Phase 3A encrypted report transport and `node_health` aggregation; hardware-validated on S3 + S2
- [ ] **Distributed Detector Reporting** - Deauth/Rogue AP reports and same-frame correlation (Phase 3B+)
- [ ] **Triangulation Engine (app-side)** - Log-distance path-loss + trilateration from 3+ node RSSI reports

## 7. Mesh Chat

- [ ] **ESP-NOW Chat Transport** - Reuses mesh group-key infra
- [ ] **Multi-hop Relay** - Flood-fill with message-ID dedup
- [ ] **Store-and-Forward** - Hold messages for out-of-range recipients
- [ ] **Message Fragmentation** - Handles ESP-NOW's ~250 byte payload cap
- [ ] **Sender Aliases** - Human-readable operator names instead of raw MAC
- [ ] **Quick/Canned Messages** - Preset messages for fast field use
- [ ] **Chat/Sensor Traffic Prioritization** - Alerts pre-empt chat traffic on shared channel

## 8. Remote Camera Node (ESP32-CAM)

- [ ] **Live Feed Streaming** - Separate Wi-Fi link (not over ESP-NOW - bandwidth)
- [ ] **Snapshot-on-Trigger** - Captures still on detection events from other modules
- [ ] **Motion Detection** - Frame-diff trigger, reduces idle streaming
- [ ] **Deep-sleep/Low-power Mode** - Timer or PIR-interrupt wake
- [ ] **SD Card Buffering** - Local storage if master link is down
- [ ] **Mesh Manager Integration** - Camera nodes shown alongside sensor/chat nodes

## 9. Long-Range Relay (LoRa)

- [ ] **LoRa Node-to-Node Link** - SX1276/78, kilometers of range, requires soldering
- [ ] **LoRa Chat Bridge** - Bridges distant node clusters into mesh chat
- [ ] **Low-bandwidth Telemetry** - Alerts, GPS, heartbeats - not video
- [ ] **Long-baseline Locator Beacon** - Improves triangulation geometry via wider node spacing
- [ ] **Multi-hop Routing** - Beyond simple flood-relay, given larger distances/node counts

## 10. Peripheral Radios (planned expansion modules)

- [x] **IR** - Capture/Replay - Flipper `.ir` import/library, Flipper-IRDB download/rescan card on the Home > IR category screen with NRSuite-root guard/picker, direct extraction without large SAF directory renames, parallel SAF indexing, ESP32 GPIO defaults and save-state UI, raw TX/RX, and phone IR support
- [x] **Remote IR Transmit and GPIO Config** - explicit `Remote API (ESP32)` output target, quick TX backend pill dropdown, authenticated JSON-body transmit endpoint, USB/Remote IR GPIO source selector, authenticated remote IR status/config endpoints, and `remote_ir_tx`/`remote_ir_config` capability gating (1.1.0-beta.2 development)
- [ ] **IR** - Universal Remote DB - Common protocol library (NEC, SIRC, RC5)
- [ ] **IR** - TV-off Brute-force - TV-B-Gone style
- [~] **Sub-GHz (CC1101)** - Config and 425–450 MHz RSSI spectrum implemented behind `EXTERNAL_RADIO_MODULES_ENABLED=false`; hidden in the 1.1.0-beta.1 release UI
- [ ] **Sub-GHz** - Capture/Replay - Fixed-code devices; rolling-code explicitly not supported/replayable
- [ ] **Sub-GHz** - Protocol Decoder - Identifies fixed vs. rolling code
- [ ] **nRF24** - RC/Device Scanner - Detect nearby nRF24-based peripherals
- [ ] **nRF24** - MouseJack-style Analysis - Detection/analysis of known-vulnerable wireless HID dongles
- [~] **nRF24** - Config and 2.4 GHz Spectrum Analyzer implemented behind `EXTERNAL_RADIO_MODULES_ENABLED=false`; hidden in the 1.1.0-beta.1 release UI, with Jammer Detection marked Upcoming
- [ ] **RFID/NFC** - Read (125kHz + 13.56MHz) - RC522 + LF reader modules
- [ ] **RFID/NFC** - Emulate - Replay previously-read tag
- [ ] **RFID/NFC** - Write/Clone - To blank/magic tags
- [ ] **RFID/NFC** - Access Control Analyzer - Identify tag type + known weaknesses (e.g., MIFARE Classic)

## 11. System / USB

- [x] **Multi-device USB sessions** - Multiple simultaneous USB serial sessions with per-device permission, connect/disconnect, and reconnect state. User-initiated disconnect uses idle-session reuse for S2 CDC stability.
- [x] **BadUSB device picker** - Select which connected device receives BadUSB independent of the primary Wireless/Flasher session.
- [x] **Persistent firmware device ID** - Firmware generates/stores `NRxxxxxxx` in NVS and exposes it via `STATUS.device_id`; Android shows it on Home and Device manager.
- [x] **Dual USB/UART transport reporting** - Firmware reports whether the active protocol path is `usb_cdc` or `uart0`; the app displays the reported transport in device specs and connection logs. Native-USB-capable firmware can answer on either exposed devkit port.

## Experimental Concepts

- [~] **Half Handshake capture** - Active probe-response/SoftAP experiment intended to elicit WPA2 M1+M2 from an authorized auto-connecting client for offline `.22000` analysis. Requires explicit authorization, compatible RSN/WPA2 security, client auto-join, temporary-AP cleanup, and hardware validation. Not beta.3.1 release scope unless separately approved.

## Explicitly Out of Scope

- **RF/Wi-Fi/BLE Jamming (transmission-based denial)** - illegal in most jurisdictions regardless of stated intent (US 47 U.S.C. §333 and equivalents). NRSuite implements **jam detection**, not jamming. This is a firm project boundary, not just a "not yet built" item.

---

## Roadmap Phasing

### v1 - Near-term
Builds on existing offense infrastructure (sniff/pcap/frame codec). Rogue AP Detector, Deauth Detector, and Tracker Detector shipped in beta.2 - remaining:
- Mesh Chat (single-hop, basic)

### v2 - Mesh & Camera
- Mesh master/client election + activation handshake
- Distributed sensor reporting + triangulation
- Deauth Locator
- ESP32-CAM node integration

### v3 - Peripheral & Long-range Expansion
- Sub-GHz, nRF24, RFID/NFC, IR modules
- LoRa long-range relay node
- Multi-hop mesh routing

Contributions toward any phase are welcome - see [CONTRIBUTING.md](./CONTRIBUTING.md). If you want to pick up an unchecked item, open an issue first so work isn't duplicated.
