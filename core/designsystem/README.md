# `:core:designsystem`

Shared NRSuite Compose design system.

## Contents

- Color tokens and category colors
- Material theme, typography, shapes, and system-bar handling
- Shared design primitives consumed by `:app` and feature modules
- Semantic action buttons (`NrPrimaryButton`, `NrSecondaryButton`, `NrQuietButton`,
  `NrDangerButton`, `NrStatusButton`), `NrFilterChip`, and `RoundedTabRow`

## Boundaries

- Must not depend on feature modules or app state/ViewModels.
- Shared UI components move here only when they are generic across features.
- Feature-specific screens and components stay inside their feature module.

## Build

```bash
./gradlew :core:designsystem:assembleDebug --no-daemon
```
