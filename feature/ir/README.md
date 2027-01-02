# `:feature:ir`

IR feature module for the NRSuite Android app.

## Current contents

- IR models and protocol encoding
- Pronto/IR file parsing
- IR database download, extraction, metadata, and remote index stores
- Phone IR transmitter adapter
- IR unit tests
- `api/IrFeatureApi`, `api/IrFeatureHost`, `api/IrRouteSupport`, and the feature
  state controller (`IrFeatureController`), which owns IR state/actions and
  receives app platform services through a narrow host boundary
- `presentation/` Compose screens, routes, and feature-specific UI components

## Target structure

The foreground service and IR notification glue remain in `:app` as platform
wiring for now; they can move once shared notification infrastructure lands in
a core module.

```text
feature/ir/
  api/            public contracts and route support
  presentation/   Compose screens, routes, feature UI components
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
