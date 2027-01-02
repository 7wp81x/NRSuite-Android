# `:core:protocol`

Pure Kotlin wire-protocol primitives shared across the Android app.

## Contents

- `Frame` / `FrameType` — NRSuite bridge frame model
- `FrameCodec` / `FrameDecoder` — frame encoding and streaming decode
- `NrJson` — command-name constants used by protocol payloads

## Boundaries

- No Android framework dependencies.
- No feature-specific state or UI imports.
- Must remain JVM-testable without an Android device.
- Protocol changes follow `NRSuite/protocol` first and add paired tests here.

## Tests

```bash
./gradlew :core:protocol:test --no-daemon
```
