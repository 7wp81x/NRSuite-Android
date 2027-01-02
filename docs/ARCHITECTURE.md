# NRSuite Android Architecture

Status: **Target architecture — incremental migration in progress.**

This document defines the module boundaries and dependency rules for making the
Android app maintainable by multiple contributors without creating constant merge
conflicts in shared files.

> Authorized testing only. Use NRSuite only on devices and networks you own or
> have explicit permission to test.

## Goals

- Allow one feature to be developed, tested, and reviewed without editing a
  giant shared ViewModel or unrelated screens.
- Give contributors clear ownership boundaries and predictable places to add
  code.
- Keep protocol, transport, persistence, and UI logic separated.
- Preserve behavior while migrating incrementally.
- Keep separate workstreams (Camera/RTSP, Responder, ESP32 ARP/MAC, external
  radio modules) isolated in their own future modules.

## Target module graph

```text
:app                         composition root, navigation host, AppContainer
  │
  ├── :feature:device        home, device manager, flasher UI, updates, serial monitor
  ├── :feature:wifi          Wi-Fi recon, attacks, defense, auto-audit, WPS, WPA cracker
  ├── :feature:remote        remote mode/API, remote capture, LAN scan/topology
  ├── :feature:portal        captive portal, Evil Twin templates, visitor sessions
  ├── :feature:ble           BLE scanner, GATT, HID, PIN bruteforce
  ├── :feature:ir            IR database and remote controls
  ├── :feature:tools         wordlist, PCAP manager, credentials, Ducky Studio
  ├── :feature:terminal      SSH/terminal UI
  ├── :feature:mesh          mesh tools
  └── :feature:sensors       LD2450, RFID/PN532, external NRF24/CC1101
          │
          ▼
:core:common
:core:model
:core:protocol
:core:device
:core:data
:core:designsystem
```

Future workstreams start as their own feature modules, for example
`:feature:camera`, `:feature:responder`, or a dedicated ARP/MAC module. They
must not be mixed into the initial Wi-Fi/remote refactor.

## Core modules

| Module | Responsibility |
|---|---|
| `:core:common` | Logging, result/error types, dispatchers, time/clock abstractions |
| `:core:model` | Small cross-feature domain models only; avoid feature-specific models |
| `:core:protocol` | Frame format, `FrameCodec`, `NrJson`, protocol constants, contract tests |
| `:core:device` | `Transport`, USB/serial adapters, `DeviceSession`, `ProtocolDispatcher` |
| `:core:data` | Settings, credentials, storage, PCAP and wordlist repository contracts |
| `:core:designsystem` | Theme, shared Compose components, design tokens |

## Feature modules

Each feature module owns its screens, state holders, use cases, feature-specific
models, resources, and unit tests.

```text
feature/<name>/
  api/            public contracts exposed to :app
  presentation/   Compose screens, components, state holders
  domain/         use cases and pure feature logic
  data/           repositories/adapters specific to the feature
  src/test/       feature unit tests
```

Rules:

- A feature module may depend on `:core:*` modules.
- A feature module must **not** depend on another feature module.
- If two features need shared behavior, define a narrow contract in `:core:*`
  and have `:app` wire the implementation.
- Only the `api/` package is public to `:app`; everything else is internal.
- Module string/drawable resources use feature-prefixed names (`wifi_*`,
  `ble_*`, `ir_*`) to avoid collisions in merged resources.

## Device communication and state

Features must not parse raw transport frames or share a monolithic ViewModel.

```text
Feature UI
   ↓
Feature state holder / use case
   ↓
DeviceSession + ProtocolDispatcher          (:core:device)
   ↓
Transport interface
   ↓
USB / serial implementation                 (:core:device)
```

- `Transport` exposes byte/frame I/O and connection state.
- `DeviceSession` owns the connection lifecycle and device identity.
- `ProtocolDispatcher` correlates request IDs, parses responses, and emits typed
  command results and broadcast events.
- Feature state holders subscribe to typed flows and expose immutable `UiState`.
- Compose screens stay mostly stateless and call feature actions.

## Dependency injection

Use constructor injection with a manual `AppContainer` in `:app` initially.
Avoid introducing Hilt/KSP during the modularization migration. Feature modules
receive dependencies through explicit interfaces or a small feature dependency
object wired by `:app`.

## Navigation

`:app` owns the navigation host. Each feature exposes a small navigation entry
point/route contract from its `api/` package. Adding a feature should not require
editing feature business logic in `:app`.

## Testing

- `:core:protocol` has JVM unit tests for frame encoding/decoding and protocol
  contract behavior.
- Pure `core` and feature domain logic uses JUnit tests with fakes.
- State holders are tested without Android UI where practical.
- Compose UI tests cover critical flows and shared components.
- Protocol-related changes include contract tests and paired firmware changes.

## Migration checkpoints

1. Add module map, dependency rules, build logic, and `:core:protocol`.
2. Extract `:core:common`, `:core:model`, `:core:data`, and
   `:core:designsystem`.
3. Extract `:core:device` with `Transport`, `DeviceSession`, and
   `ProtocolDispatcher`.
4. Pilot `:feature:ir` end-to-end, including removal of its MainViewModel
   partials.
5. Migrate remaining features in small behavior-preserving PRs:
   terminal/tools → BLE → Wi-Fi → portal/remote → device → mesh/sensors.
6. Shrink `MainViewModel` to the app composition shell and remove it when no
   longer needed.

Every checkpoint must compile, pass existing tests, and avoid behavior changes.

## Contribution and branch rules during the refactor

- Branch from `dev` using `refactor/android-<boundary>`.
- Target `dev`; keep each PR focused on one module boundary or one feature.
- Do not mix file moves with behavior changes.
- Do not open a single long-lived refactor branch.
- Use labels `type:refactor` and `scope:android-only` (or `scope:paired-app-firmware`
  / `scope:protocol-change` when required).
- If a PR touches `:core:*`, expect broader review and dependent feature builds.

See [CONTRIBUTING.md](../CONTRIBUTING.md) for the repository contribution workflow.
