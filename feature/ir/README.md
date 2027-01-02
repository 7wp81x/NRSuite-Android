# `:feature:ir`

IR feature module for the NRSuite Android app.

## Current contents

- IR models and protocol encoding
- Pronto/IR file parsing
- IR database download, extraction, metadata, and remote index stores
- Phone IR transmitter adapter
- IR unit tests

## Target structure

IR screens, state holders, and navigation entry points will move here from
`:app` in follow-up behavior-preserving checkpoints:

```text
feature/ir/
  api/            navigation entry point and public contracts
  presentation/   Compose screens, state holders, UI components
  domain/         IR parsing/encoding logic
  data/           database stores, downloaders, local import/export
```

## Boundaries

- May depend on `:core:*` modules.
- Must not depend on other feature modules or the app composition root.
- App screen code should consume feature APIs rather than internal state.

## Tests

```bash
./gradlew :feature:ir:testDebugUnitTest --no-daemon
```
