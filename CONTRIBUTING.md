# Contributing to NRSuite Android

Thanks for considering a contribution. NRSuite pairs an Android companion app
with ESP32 firmware and a shared wire protocol, so Android changes often need
coordination with the other repositories.

> **Authorized testing only.** Use NRSuite only on devices and networks you own
> or have explicit permission to test. Never include credentials, signing keys,
> tokens, private keys, real network secrets, or target-system details in
> issues, pull requests, logs, or test fixtures.

## Repositories

| Repository | Stack | Purpose |
|---|---|---|
| [`NRSuite/app`](https://github.com/NRSuite/app) | Kotlin / Jetpack Compose | Android companion app |
| [`NRSuite/firmware`](https://github.com/NRSuite/firmware) | C/C++, PlatformIO | ESP32 firmware |
| [`NRSuite/protocol`](https://github.com/NRSuite/protocol) | Markdown spec | Wire protocol and compatibility matrix |
| [`NRSuite/docs`](https://github.com/NRSuite/docs) | MkDocs Material | User documentation and screenshot gallery |

If a change affects frames, commands, events, or response fields, update or
propose the protocol change in `NRSuite/protocol` first and reference it in the
PR description.

## Branch model

Code repositories use three long-lived branches:

| Branch | Purpose |
|---|---|
| `main` | Stable, release-ready code. Stable tags `vX.Y.Z`. |
| `beta` | Pre-release integration and validation. Beta/RC tags. |
| `dev` | Active integration branch and default PR target. |

Short-lived branches:

- `feature/<area>-<short-name>`
- `fix/<area>-<short-name>`
- `refactor/<area>-<short-name>`
- `docs/<short-name>`
- `hotfix/<short-name>` — branched from `main`

Workflow:

```text
feature/* --PR--> dev --PR--> beta --PR--> main
                    ^                       |
                    +------ backmerge ------+
```

- Feature/fix PRs target `dev` and are squash merged.
- `dev` -> `beta`, `beta` -> `main`, and backmerge PRs use merge commits.
- Hotfixes branch from `main`, merge to `main`, and are backmerged into `beta`
  and `dev`.
- Release tags are created only at explicit promotion points.

Required approvals are `0` while the project has one maintainer; PRs and
required CI checks still apply. Raise the requirement to `1` when a second
maintainer is onboarded.

## Development setup

### Requirements

- Android Studio latest stable
- JDK 17
- Android SDK matching `app/build.gradle.kts`
- USB-OTG capable Android device for serial/USB features (emulators cannot test
  USB serial or the ESP32 flasher)

### Clone and build

```bash
git clone https://github.com/NRSuite/app.git
cd app
./gradlew :app:assembleDebug
```

### Quick validation

Before opening a PR, run the same core checks as the fast CI path:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug --no-daemon
```

For changes that touch shared logic or release behavior, also run:

```bash
./gradlew :app:testReleaseUnitTest :app:lintRelease --no-daemon
```

CI tiers:

- PRs to `dev`: debug build, debug unit tests, debug lint.
- PRs to `beta` / `main`: debug and release unit tests plus debug and release
  lint.

## Pull request process

1. Create a short-lived branch from `dev` (or from `main` for a hotfix).
2. Keep the PR scoped to one feature, fix, or refactor. Split unrelated
   refactors and workstreams into separate PRs.
3. Fill out the PR template, including validation commands and hardware tested.
4. Ensure required CI checks pass.
5. Address review feedback and squash merge into `dev`.

Maintainers may request changes, split PRs, or decline proposals that conflict
with the roadmap or scope boundaries.

## Testing expectations

- Add or update unit tests for parsing, protocol, state, and pure logic changes.
- Test on real hardware for anything touching USB serial, the ESP32 flasher,
  transport behavior, or module screens that interact with firmware.
- For protocol/UI coordination changes, list the firmware version and ESP32
  board used.
- Do not weaken or delete existing tests to make a change pass.

## Code style and structure

- Prefer small, focused classes and feature packages over growing large shared
  ViewModels or monolithic screen files.
- Keep Android UI code separate from pure parsing/protocol logic under `core/`.
- Keep USB/serial transport behind interfaces so logic can be unit tested.
- Follow existing Kotlin and Compose conventions; comment the "why" for
  protocol, crypto, and hardware behavior.
- Do not introduce behavior changes inside a behavior-preserving refactor PR.

The Android modularization work is tracked in
[docs/ARCHITECTURE.md](./docs/ARCHITECTURE.md), which defines the target module
map, dependency rules, and migration checkpoints. Keep new code aligned with
those boundaries and avoid adding behavior to a shared monolithic ViewModel.

## Tests, assets, and artifacts

- Commit test source and small deterministic fixtures with the code they test.
- Do not commit:
  - `build/`, `.gradle/`, `.kotlin/`, `.pio/`, or local tool/agent home dirs
  - APK/AAB files, test reports, coverage, lint HTML, or logs
  - signing keys, `keystore.properties`, tokens, or credentials
  - screenshots or other user-facing media
- User-facing screenshots belong in `NRSuite/docs`; update the docs gallery
  instead of adding images to `screenshots/`.
- Release binaries are published through GitHub Releases.

A reusable repository-hygiene check runs on PRs to catch accidental artifacts
and credentials.

## Commit style

Conventional commit prefixes are appreciated:

```text
feat(app): add feature
fix(app): correct behavior
refactor(app): restructure without behavior change
test(app): add or update tests
docs(app): update documentation
```

## Legal and ethical boundaries

NRSuite is a dual-use security research toolkit for authorized testing. PRs
implementing RF/Wi-Fi/BLE jamming or unauthorized targeting will be closed.
See [FEATURES.md](./FEATURES.md#explicitly-out-of-scope) for scope boundaries.
When in doubt, open an issue before building.

## Reporting security issues

Do not open a public issue for a vulnerability in NRSuite itself. Follow the
private reporting process in
[`SECURITY.md`](https://github.com/NRSuite/.github/blob/main/SECURITY.md).

## Code of conduct

Be respectful and constructive. See the
[NRSuite Code of Conduct](https://github.com/NRSuite/.github/blob/main/CODE_OF_CONDUCT.md).
