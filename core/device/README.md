# `:core:device`

Device transport and session layer for the NRSuite Android app.

## Contents

- `core.usb` — `NrTransport`, USB serial catalog/transport, native USB bridge,
  and the USB-owner service client
- `core.session` — `NrSession`, connection state, diagnostics, and device memory
  health models
- `core.scan` — pull-based scan result frame codec
- `core.log` — log models and lifecycle memory logger
- `service` — AIDL/USB-owner process used for fd handoff

## Boundaries

- Depends on `:core:protocol`; must not depend on feature modules or app UI.
- USB-specific Android framework code stays here behind transport interfaces.
- Protocol frame encoding/decoding remains in `:core:protocol`.
- Features should consume session/transport APIs rather than parsing raw frames.

## Tests

```bash
./gradlew :core:device:testDebugUnitTest --no-daemon
```
