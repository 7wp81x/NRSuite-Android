# `:core:data`

Persistence, preferences, credentials, and capture-data primitives for the
NRSuite Android app.

## Contents

- `core.credentials` — credential models, stores, deduplication, Wi-Fi QR payloads,
  and remote Evil Twin session history
- `core.settings` — app-private Wi-Fi tool preferences
- `core.storage` — shared storage model types
- `core.pcap` — PCAP reader/writer primitives

## Boundaries

- Depends only on Android/JVM storage APIs and `org.json`; must not depend on
  feature UI or ViewModels.
- Features should use these stores/codecs instead of duplicating persistence logic.
- File formats shared with firmware or external tools belong in pure codecs here
  or in `:core:protocol` when they are wire-protocol concerns.

## Tests

```bash
./gradlew :core:data:testDebugUnitTest --no-daemon
```
