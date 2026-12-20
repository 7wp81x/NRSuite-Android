# Known Android Issues

## Resolved: startup `VerifyError` in `NRSuiteContentKt.NRSuiteContent`

**Status:** Resolved and verified on a physical device
**First observed:** 2026-12-18
**Affected area:** `app/src/main/java/com/swp81x/nrsuite/ui/NRSuiteContent.kt`

> The `NRSuiteContent` refactor landed and the fresh debug APK was launch-tested
> on a physical device without the startup `VerifyError`.


### Symptom

The app crashes immediately at startup with:

```text
FATAL EXCEPTION: main
Process: com.swp81x.nrsuite
java.lang.VerifyError: Verifier rejected class com.swp81x.nrsuite.ui.NRSuiteContentKt:
void com.swp81x.nrsuite.ui.NRSuiteContentKt.NRSuiteContent(
  com.swp81x.nrsuite.MainViewModel,
  androidx.compose.runtime.Composer,
  int
): [0xFFFFFFFF] invalid arg count (0) in invoke-direct/range
```

The crash occurs while `NRSuiteApp` is composing `NRSuiteContent` and before any
LED, IR, or USB screen logic runs.

### Root cause

`NRSuiteContent.kt` contains a single `NRSuiteContent()` composable that grew to
roughly 2743 lines with 350+ local state values. The compiled class is ~503 KB
and the generated `NRSuiteContent` method has extremely high stack/local
pressure. The remote IR GPIO configuration change (`127b90c`) added only a few
more `collectAsState()` values and `IrConfigScreen` parameters, which pushed the
generated method past what D8/ART can verify reliably.

This is the same underlying growth problem that previously caused a Kotlin
`MethodTooLargeException`; extracting `CategoryModulesHost` only created
temporary headroom.

### Mitigation already applied

- No code-level hotfix is included in `127b90c`.
- The build must not be distributed as a release until `NRSuiteContent` is
  reduced.
- The firmware and protocol commits for remote IR GPIO configuration are valid
  and do not cause this crash.

### Required fix / refactor plan

1. Reduce `NRSuiteContent()` to a thin navigation shell containing only:
   - navigation state (`selectedTab`, `activeModuleId`, `selectedCategory`)
   - back handling
   - dialogs
   - scaffold/top bar/bottom bar/snackbar
   - dispatch to route composables
2. Extract module branches into separate route composables, each collecting only
   its own state:
   - `IrConfigRoute`
   - IR remotes/finder/receiver/jammer routes
   - remote mode/capture/portal/evil-twin routes
   - tools/storage/BLE/HID/NRF24/CC1101/mesh routes
   - home/devices/terminal/logs tab routes
3. Remove the hundreds of top-level `collectAsState()` calls from
   `NRSuiteContent`; each route should own its state.
4. After the crash is fixed, split the remaining oversized Android files
   incrementally:
   - `MainViewModel.kt` (~195 KB)
   - `MainViewModelIr.kt` (~118 KB)
   - `RemoteFeatureDemoScreens.kt` (~95 KB)
   - `SettingsScreen.kt` (~87 KB)
   - `HomeScreen.kt` (~82 KB)
   - `WifiAutoAuditScreen.kt` (~78 KB)
5. Add a CI/build guard for oversized composables/files (Detekt `LongMethod` /
   `LargeClass` or a post-compile class/method size check).

### Fix applied

- `NRSuiteContent()` is now a thin navigation shell (about 475 lines and 11
  `collectAsState()` calls).
- Module branches were extracted into dedicated route composables that collect
  their own state:
  - IR routes, including `IrConfigRoute`
  - Wi-Fi/radio module routes
  - Remote API routes
  - BLE/Mesh routes
  - Tools/storage/BadUSB/DuckyScript/PIN/sensor/RFID/nRF24/CC1101 routes
  - Home, category, module catalog, Devices, Terminal, and Logs routes
  - Settings/Flasher route
- Shared shell effects (USB permission receiver, keep-screen-on, terminal
  autoconnect, module cleanup/memory logging, Wi-Fi normalization) were moved to
  `NRSuiteShellEffects.kt`.
- Module availability logic was moved to `RouteSupport.kt`.
- A source-size regression guard was added in
  `app/src/test/java/com/swp81x/nrsuite/ui/NRSuiteContentSizeGuardTest.kt`.
- Generated `NRSuiteContent()` method pressure is down from roughly
  `stack=270, locals=349` to `stack=42, locals=65`.

### Validation requirement for the fix

- [x] `./gradlew testDebugUnitTest assembleDebug` succeeds.
- [x] Existing unit tests continue to pass (332 existing + 1 new regression guard = 333/333).
- [x] Fresh APK launches to the main screen without `VerifyError` on a physical
  device.

### Beta.2 hardware and firmware validation

- [x] LED Control hardware validation.
- [x] Remote LED control hardware validation.
- [x] Remote IR hardware validation, including remote configuration changes.
- [x] Firmware capability gating validated (including ESP32-S2 `remote_*` exclusion).
- [x] Firmware native tests: 43/43 passed across 10 suites.
- [x] Firmware matrix builds: `esp32-s3`, `esp32-c3`, `esp32-c5`, `esp32-s2`, and `esp32-devkit` all succeeded.
