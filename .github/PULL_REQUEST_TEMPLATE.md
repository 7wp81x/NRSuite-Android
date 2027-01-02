## Summary

<!-- What does this PR do? Link the related issue: Closes #123 -->

## Target branch

- [ ] Feature/fix/refactor targeting `dev`
- [ ] Release promotion or hotfix targeting `main`

## Type of change

- [ ] Bug fix
- [ ] New feature (matches a FEATURES.md roadmap item)
- [ ] Refactor / cleanup
- [ ] Docs / config only

## Testing

- [ ] Tested on real hardware (required for anything touching USB serial, flasher, or module screens)
- [ ] Tested on Android emulator only (acceptable for pure UI/logic changes with no USB interaction)
- Device tested on: <!-- e.g. Pixel 6, Android 14 -->
- ESP32 board used: <!-- e.g. ESP32-WROOM-32 DevKit -->
- Firmware version paired with: <!-- e.g. 1.1.0-beta.2 -->
- Commands run:
  - `./gradlew :app:testDebugUnitTest :app:lintDebug --no-daemon`
  - Additional checks:

## Protocol changes

- [ ] This PR changes app <-> firmware communication
- [ ] I have updated or proposed the change in `NRSuite/protocol` and referenced the spec version: <!-- e.g. 1.0 / proto_minor 6 -->

## Checklist

- [ ] I have read `CONTRIBUTING.md`
- [ ] My branch is based on `dev` (not `main`) unless this is a hotfix
- [ ] The PR is scoped to one feature, fix, or refactor
- [ ] Test source and small fixtures are included where appropriate; generated reports and build artifacts are not committed
- [ ] No hardcoded credentials, tokens, signing material, SSIDs, keys, or personal data included
- [ ] User-facing screenshots are linked from `NRSuite/docs` rather than duplicated in this repo
- [ ] I confirm this change is intended for authorized security testing use only

## Screenshots (if UI change)

<!-- Link to the updated docs gallery/page or paste review screenshots. -->
