<p align="center">
  <img src="screenshots/banner.png" width="180" alt="NRSuite app logo">
</p>

# NRSuite

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](./LICENSE)
[![Documentation](https://img.shields.io/badge/docs-NRSuite--Docs-3DDC84?logo=readthedocs&logoColor=white)](https://7wp81x.github.io/NRSuite-Docs/)
[![Platform: Android](https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)](#requirements)
[![Firmware: ESP32](https://img.shields.io/badge/firmware-ESP32-E7352C?logo=espressif&logoColor=white)](https://github.com/7wp81x/nrsuite-firmware)
[![Status: Beta](https://img.shields.io/badge/status-beta-yellow.svg)](../../releases)
[![Discord](https://img.shields.io/badge/Discord-Join%20the%20server-5865F2?logo=discord&logoColor=white)](https://discord.gg/xzrPDEWSBN)

**NRSuite turns a phone and a cheap ESP32 board into a portable Wi-Fi/BLE security research platform** - no laptop required.

Install the Android app, flash an ESP32 over USB-OTG with NRSuite firmware, and the app drives it as a combined offense/defense toolkit: Wi-Fi recon and attack modules, WPS Pixie Dust and lock/attempt detection, passive threat detection, BLE tooling, IR, BadUSB/HID, and more - all from a single pocketable setup.

> **Authorized use only.** NRSuite is for security research and testing on networks and devices you own or are explicitly authorized to test. See [LEGAL.md](./LEGAL.md).

**Published beta candidate:** Android `1.1.0-beta.1` / firmware `1.1.0-beta.1` — protocol `1.0 / proto_minor 4`, minimum Android 7.0 (API 24).  
**Current development line:** `1.1.0-beta.2` in development — protocol `1.0 / proto_minor 6`. Beta features remain subject to change before the 1.1.0 stable release.

> **Development status:** the `NRSuiteContent` refactor is in progress. See [`docs/KNOWN-ISSUES.md`](docs/KNOWN-ISSUES.md) for the current startup `VerifyError` record before building a development APK.

---

## Quick Start

1. Download the latest signed prebuilt APK from [Releases](../../releases) and verify it against the release's `checksums.txt`.
2. Flash an ESP32 with NRSuite firmware using the in-app flasher (no PC needed).
3. Connect the ESP32 to your phone with a USB-OTG cable and open NRSuite. The app auto-detects the connected device.
4. Grant USB host permission when prompted (one-time per device), then choose a module from Home.

See [Installation](#installation) for detailed steps, [Building from Source](#building-from-source) for local builds, and [Documentation](#documentation) for user guides.

---

## Community

Join the NRSuite Discord server for setup help, build showcases, release news, and development discussion.

[![Discord](https://img.shields.io/badge/Discord-Join%20the%20server-5865F2?logo=discord&logoColor=white)](https://discord.gg/xzrPDEWSBN)

Use `#support` for help, `#showcase` for builds, and `#github` for repo/code discussion.

---

## Table of Contents

- [Quick Start](#quick-start)
- [Highlights](#highlights)
- [Installation](#installation)
- [Updating](#updating)
- [Building from Source](#building-from-source)
- [Documentation](#documentation)
- [Wire Protocol](#wire-protocol)
- [Screenshots](#screenshots)
- [Contributing](#contributing)
- [Security](#security)
- [License and Legal](#license-and-legal)

---

## Highlights

NRSuite combines a phone-side Android app with ESP32 firmware into a pocketable Wi-Fi/BLE security research platform. Modules are grouped into categories in the app; the table below summarizes the major areas.

| Area | Highlights |
|---|---|
| Wi-Fi Recon | Wi-Fi Scan, Packet Capture, Handshake Capture, Probe Request Monitor, Wi-Fi Signal Graph, Hidden AP Revealer, Channel Analyzer |
| Wi-Fi Attacks | WiFi Auto Audit, WPS Pixie Dust, PMKID-first NRuGochi, Evil Twin, Captive Portal, Deauth, Beacon, HTML Template Manager |
| Wi-Fi Defense | Deauth Detector, Rogue AP Detector, Client Detector, WPS Lock Detector, WPS Attempt Detector |
| Remote Mode / Network | Remote Mode Config, Remote Handshake/PMKID Capture, Remote Portal/Evil Twin, Remote IR/LED, Client Mode Config, LAN Scanner with logical topology map |
| BLE, Sensors, Mesh | BLE Scanner/GATT/Tracker, LD2450 mmWave radar, experimental ESP-NOW mesh |
| Utilities and Data | WPA/WPA2 Cracker, PCAP Manager, Credential Manager with Wi-Fi QR, Wordlist Generator/Manager, `.22000` tooling |
| Hardware and Interfaces | In-app ESP32 Flasher, BadUSB/HID, IR, Terminal SSH, firmware diagnostics |

> **Implemented vs. planned:** NRSuite has a broad module catalog; some screens are feature-gated, experimental, or hidden until firmware/hardware validation. See [FEATURES.md](./FEATURES.md) for the full module-by-module list and roadmap, including planned custom STA/AP MAC configuration and the experimental AP repeater concept.

### Board Capability Matrix

Not every ESP32 variant supports every capability. Check your board before relying on a feature:

| Board | Wi-Fi scan/sniff/deauth/portal | BLE (scan/GATT/HID) | Mass Storage / BadUSB | C5 regulatory channel filtering |
|---|---|---|---|---|
| ESP32 (classic) | ✅ | ✅ | ❌ | ❌ |
| ESP32-C3 | ✅ | ✅ | ❌ | ❌ |
| ESP32-S2 | ✅ | ❌ | ✅ | ❌ |
| ESP32-S3 | ✅ | ✅ | ✅ | ❌ |
| ESP32-C5 | ✅ | ✅ | ❌ | ✅ |

See [nrsuite-firmware](https://github.com/7wp81x/nrsuite-firmware) for the authoritative per-board build matrix. Remote Mode and the HTTP API are only available on firmware advertising `network_mode`/`http_api`; ESP32-S2 builds disable Remote Mode and Remote Capture.

---

## Installation

### Requirements

- Android 7.0 (API 24) or newer with USB-OTG support
- USB-OTG cable or adapter
- ESP32 development board flashed with NRSuite firmware

### Option A — Prebuilt APK (recommended)

1. Download the latest signed `.apk` asset from [Releases](../../releases). Published beta asset names include a release-channel suffix, so use the `.apk` file and verify it against the release's `checksums.txt`.
2. Enable **Install from unknown sources** on your device if needed — Settings → Security.
3. Install the APK. Android's package installer checks the APK signature against the previous install on update, so a tampered or mismatched build will fail to install.

### Verify the SHA-256 checksum

Each release publishes a `checksums.txt` asset. To confirm the downloaded file matches:

```sh
# Linux / macOS
sha256sum <downloaded-apk-file>.apk

# Windows (PowerShell)
certutil -hashfile <downloaded-apk-file>.apk SHA256
```

### Flashing the ESP32

Flash NRSuite firmware directly from inside the app using the built-in flasher, or manually via PlatformIO. See [nrsuite-firmware](https://github.com/7wp81x/nrsuite-firmware) for supported boards and instructions.

### Build from source

To build the APK yourself, follow [Building from Source](#building-from-source).

---

## Updating

NRSuite checks the `NRSuite-Android` and `nrsuite-firmware` GitHub repos for new releases automatically — no manual "check for updates" step needed day-to-day.

- **Check frequency** — an update check runs on app start and roughly once per hour while in use (sooner if you force a check from Settings). Toggle automatic checks off in **Settings** if you'd rather check manually.
- **App updates** — when a newer app release is found, NRSuite lets you download the APK in-app; once downloaded, you confirm the install through Android's standard package installer. Nothing installs itself without that confirmation.
- **Firmware updates** — the latest firmware release is surfaced on the Firmware Flasher screen (even without a device connected), so you can see what's available and flash it over USB when ready. Flashing is always a manual, in-app action.

This does **not** reach out anywhere except GitHub's API to check release metadata — no telemetry, no third-party update server.

---

## Building from Source

### Prerequisites

- Android Studio Ladybug or newer (latest stable recommended)
- Android Studio's bundled JBR (JDK 21) or a compatible JDK 17+ to run Gradle. The app targets Java 11 bytecode compatibility.
- Android SDK with API 36 (`compileSdk`) and API 24 (`minSdk`) installed

### Steps

```sh
git clone https://github.com/7wp81x/NRSuite-Android.git
cd NRSuite-Android
./gradlew assembleDebug
```

Signed release APKs are published by the maintainer. For testing your own changes, the debug build is sufficient.

### Project Structure

<details>
<summary>Expand full directory layout</summary>

```
app/src/main/java/com/swp81x/nrsuite/
  core/
    ble/            # BLE scan, profile, tracker, and HID models
    credentials/    # Credential sessions and storage
    defense/        # Rogue AP / client presence / hidden AP / deauth alert rules
    eapol/          # EAPOL handshake parsing
    flasher/        # ESP32 in-app flasher support
    geo/            # BSSID geolocation history and models
    history/        # Session history entries
    ir/             # IR models, parsers, encoders, and library indexing
    lanscan/        # App-only LAN scanner models, planner, native bridge, and history
    led/            # LED models, presets, apply requests, and current-safety helpers
    log/            # Typed log model
    network/        # Remote Mode / Remote API models and URL helpers
    notifications/  # Android notifications
    oui/            # Offline OUI/vendor database
    pcap/           # PCAP reader/writer
    portal/         # Captive Portal / Evil Twin HTML template support
    protocol/       # Frame codec and NrJson wire protocol
    session/        # Connection state and NrSession manager
    sniff/          # Sniff request models
    storage/        # Mass storage, BadUSB, and DuckyScript models
    terminal/       # Termux/SSH terminal models and shortcuts
    update/         # App/firmware update assets and verification
    usb/            # USB serial transport and device catalog
    wifi/           # Wi-Fi scan, channel, and RF helpers
    wps/            # WPS PIN generation, Pixie Dust, and parsers
    wpa/            # WPA handshake parsing, verification, and cracking
  service/
    NrSuiteForegroundService.kt
  ui/
    components/     # Shared Compose components
    theme/          # Theme, colors, typography
    util/           # UI utility helpers
    NRSuiteApp.kt   # App entry point and module catalog
    NRSuiteContent.kt # Navigation shell and screen dispatch (route refactor in progress)
    HomeScreen.kt / DeviceScreen.kt / LogsScreen.kt / SettingsScreen.kt
    LedControlRoute.kt / LedControlScreen.kt
    IrScreen.kt / IrConfigScreen.kt / IrReceiverScreen.kt /
    IrSearchScreen.kt / IrJammerScreen.kt
    NetworkModeScreen.kt / RemoteFeatureDemoScreens.kt
    *Screen.kt      # Feature-specific screens
  MainActivity.kt
  MainViewModel.kt                  # App-scoped controller facade
  MainViewModel*.kt                 # Feature-scoped ViewModel extensions
  NrSuiteApplication.kt
```

Additional project docs:

- [`docs/KNOWN-ISSUES.md`](docs/KNOWN-ISSUES.md) — open crash/refactor tracking
- [`docs/FEATURE-HISTORY.md`](docs/FEATURE-HISTORY.md) — feature history
- [`docs/LAN-SCANNER.md`](docs/LAN-SCANNER.md) — LAN scanner and topology design notes
- [`docs/TERMINAL-GUIDE.md`](docs/TERMINAL-GUIDE.md) — terminal guide

</details>

---

## Documentation

- [NRSuite Documentation](https://7wp81x.github.io/NRSuite-Docs/) — setup, category guides, troubleshooting, and downloadable resources
- [LAN Scanner design notes](docs/LAN-SCANNER.md) — app-only scanning scope, Android 16 permission audit, native engine, and limits
- [Terminal / Termux SSH guide](docs/TERMINAL-GUIDE.md)
- [Known Issues](docs/KNOWN-ISSUES.md) and [Feature History](docs/FEATURE-HISTORY.md)
- [Full feature list and roadmap](FEATURES.md)

### Related Repositories

| Repo | Contents |
|---|---|
| [nrsuite-firmware](https://github.com/7wp81x/nrsuite-firmware) | ESP32 firmware (PlatformIO / ESP-IDF) |
| [nrsuite-protocol](https://github.com/7wp81x/nrsuite-protocol) | Wire protocol specification |
| [NRSuite-Docs](https://github.com/7wp81x/NRSuite-Docs) | User guides, protocol docs, and downloadable resources |

---

## Wire Protocol

NRSuite uses a custom framing protocol (`FrameCodec` / `NrJson`) over USB serial between the app and the ESP32 firmware. The current development spec is wire major `1.0` / `proto_minor 6`, versioned separately in [nrsuite-protocol](https://github.com/7wp81x/nrsuite-protocol) so the app and firmware can evolve independently without silent breaking changes.

> If your contribution touches any app ↔ firmware communication, **update the protocol spec first** and reference the spec version in your PR.

---

## Screenshots

| Home | WiFi Attack | Remote API |
|---|---|---|
| ![Home](screenshots/1.1.0-beta.1/12-home-dashboard.jpg) | ![WiFi attack](screenshots/1.1.0-beta.1/10-wifi-attack-modules.jpg) | ![Remote API](screenshots/1.1.0-beta.1/11-remote-api-mode-status.jpg) |

| WPA/WPA2 Cracker | Credential Manager | Firmware Flasher |
|---|---|---|
| ![WPA/WPA2 Cracker](screenshots/1.1.0-beta.1/05-wpa-cracker-session-controls.jpg) | ![Credential Manager](screenshots/1.1.0-beta.1/07-credential-manager-dedupe.jpg) | ![Firmware flasher](screenshots/firmware-flasher.jpg) |

| Terminal | IR | Settings |
|---|---|---|
| ![Terminal](screenshots/terminal.jpg) | ![IR](screenshots/ir-category.jpg) | ![Settings](screenshots/settings.jpg) |

Full galleries: [screenshots/README.md](screenshots/README.md) and the [1.1.0-beta.1 screenshot set](screenshots/1.1.0-beta.1/).

### Hardware

| USB hub + ESP32-S2 | ESP32-S3 SuperMini |
|---|---|
| ![USB hub and ESP32-S2 hardware setup](screenshots/hardware-setup-usb-hub-esp32-s2.jpg) | ![ESP32-S3 SuperMini hardware setup](screenshots/hardware-setup-esp32-s3-supermini.jpg) |

---

## Contributing

See [CONTRIBUTING.md](./CONTRIBUTING.md) for the full guide: branching model, PR process, testing expectations, and legal/ethical scope boundaries.

**Short version:**

- Open an issue before starting any non-trivial feature.
- Branch from `develop`, not `main`.
- One feature or fix per PR.
- Test on real hardware for anything touching USB serial, the flasher, or module screens.
- Jamming features (RF/Wi-Fi/BLE denial-of-service transmission) will not be merged - see [CONTRIBUTING.md](./CONTRIBUTING.md).

---

## Versioning & Compatibility

| App version | Firmware version | Protocol spec |
|---|---|---|
| v1.1.0-beta.2 (in development) | v1.1.0-beta.2 (in development) | v1.0 / proto_minor 6 (non-mesh); mesh protocol 1.1 is experimental |
| v1.1.0-beta.1 | v1.1.0-beta.1 | v1.0 / proto_minor 4 (non-mesh); mesh protocol 1.1 is experimental |
| v1.0.0-rc.3.1 | v1.0.0-rc.2.1 | v1.0 / proto_minor 2 (non-mesh); mesh protocol 1.1 is experimental |
| v1.0.0-rc.3 | v1.0.0-rc.2 | v1.0 / proto_minor 2 (non-mesh); mesh protocol 1.1 is experimental |
| v1.0.0-beta.3.2.0 | v1.0.0-beta.3.2.0 | v1.0 / proto_minor 2 (non-mesh); mesh protocol 1.1 is experimental |

This table is updated with each release. Always check compatibility before mixing app and firmware versions.

---

## Security

If you find a vulnerability in NRSuite itself (for example, a flaw in the mesh encryption scheme, credential storage, or the USB flasher), please report it privately rather than opening a public issue. See [SECURITY.md](./SECURITY.md).

---

## License and Legal

[GNU General Public License v3.0 or later](./LICENSE)

NRSuite is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

The license covers code redistribution only; it does not authorize use against systems you do not own or lack explicit permission to test. See [LEGAL.md](./LEGAL.md) for full authorized-use terms and [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) for third-party components.

NRSuite is provided "as is", without warranty of any kind. Use at your own risk.
