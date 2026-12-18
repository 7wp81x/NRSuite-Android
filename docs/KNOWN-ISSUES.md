# Known Android Issues

## Open: startup `VerifyError` in `NRSuiteContentKt.NRSuiteContent`

**Status:** Open / blocks shipping the debug APK built from commit `127b90c`
**First observed:** 2026-12-18
**Affected area:** `app/src/main/java/com/swp81x/nrsuite/ui/NRSuiteContent.kt`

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

### Validation requirement for the fix

- `./gradlew testDebugUnitTest assembleDebug` succeeds.
- Fresh APK launches to the main screen without `VerifyError`.
- Existing 332 unit tests continue to pass.
