# Changelog

## Unreleased

### Added

- 2026-11-29: Added independent USB Bluetooth selection, physical adapter identity pinning and passive BLE discovery through Linux HCI USER channels or Nordic Sniffer UART firmware 1915:522a. Added lifecycle/parser/ownership fixtures and opt-in physical acceptance; kept Nordic sniffer devices out of ESP connect/flash routes.

- 2026-11-29: Exposed the existing Android Wi-Fi/BLE/NFC readers directly through a Phone readers (no root) choice.
- 2026-11-28: Ported the existing root phone backend, native hardware routes, explicit Phone Wi-Fi/USB Wi-Fi selector, connected-adapter identity and owned-job cleanup to upstream NRSuite Android 1.0.1.
- 2026-11-28: Added an unsigned preview build configuration and a signing helper that requires the original preview certificate before producing an in-place update APK.
- 2026-11-28: Preserved native helper, unit and opt-in device acceptance tests and documented the new release port and its signing requirements.

### Changed

- 2026-11-28: Set the preview's app label through the new upstream manifest placeholder while retaining the separate nativepreview package.
- 2026-11-28: Kept upstream verification-queue cleanup and the originating native-session guard together in NRuGochi Stop handling. The 30 protected ESP transport, protocol and C++ files remain unchanged from upstream 1.0.1.

### Fixed

- 2026-11-28: Decode native RSN/WPA security and beacon channel metadata so eligible Pixie Dust APs reach the Found list. Managed USB WPS scans now emit WPS result events; the UI explains AP totals and filtered results without treating ineligible networks as WPS targets.

- 2026-11-28: Use +native-preview build metadata in the preview version label, avoiding a false same-release update banner while preserving detection of newer official releases.
- 2026-11-28: Report the actual app build version in phone-local status instead of retaining the previous 3.2.0-native label.

- 2026-11-28: Replaced API-26-only native process polling, timed waits and stderr redirection with API-24-compatible helpers; added explicit Bluetooth HID and process-destruction API guards and removed the native transport's blanket NewApi suppression.
- 2026-11-28: Guarded BLE connectability metadata at API 26 and reports it as unknown on API 24/25 instead of calling an unavailable platform method.
- 2026-11-28: Moved unsigned preview configuration into AGP's finalizeDsl lifecycle so default debug signing is cleared before variants are created.

See [the exact native and USB hardware changelog](docs/NATIVE-HARDWARE-CHANGELOG.md) for the complete per-file inventory, patch base and replay instructions.

<!-- exact-native-changelog:start -->

### Exact native and USB hardware changelog

#### Source identity

- Upstream repository: https://github.com/7wp81x/NRSuite-Android
- Exact target: `v1.0.1`, commit `146b66d5b62df13cf8f3aa26fecdfd664b6ca5fe`, versionCode 17, minSdk 24, targetSdk 36.
- Previous native implementation release base: `596f9cb8e876be92d743ad1c8b5f2211d5422a18`.
- Preview identity: `com.swp81x.nrsuite.nativepreview`, version `1.0.1+native-preview`, label `NRSuite Phone`.
- This records the complete native contribution relative to pristine 1.0.1. The compatibility adjustments listed below are the additional changes made while porting the previous implementation.

#### Behavior and ownership

1. `Use phone` explicitly selects internal Phone Wi-Fi or external USB Wi-Fi. Supported existing tool screens use a local `NativePhoneTransport`; ESP sessions retain their USB transport.
   The independent Phone readers choice opens Android Wi-Fi/BLE/NFC discovery without a root session. USB Bluetooth separately selects passive discovery through a pinned USB HCI or Nordic Sniffer adapter.
2. Root, driver modes, Kali tools, NFC/BLE and configured USB gadget capabilities are probed. Unsupported integrations and missing setup are reported individually.
3. USB Wi-Fi selection is generic. One interface/physical radio is pinned per session, descriptors/VID:PID are displayed, and absent/replaced/multiple adapters fail instead of selecting the internal radio.
4. Internal and USB capture jobs use their selected radio's modes/channels. USB jobs preserve the USB link state and do not toggle Android's internal Wi-Fi or Qualcomm con_mode.
5. Radio jobs use nonce-scoped supervisor files, application PID/start-time ownership and a single-radio guard. Stop, app exit and session switching retain the originating session and verify restoration before releasing ownership.
6. Native scan/capture/detection, WPS helper, AP/portal, BLE/GATT/NFC, Classic Bluetooth HID, Android document access, configured USB keyboard and configured read-only media routes are retained with their documented prerequisites. Their implementation does not establish physical acceptance of every route.
7. Native job IDs and native-result events are added only to local phone operations. Optional native status fields do not change existing ESP command payloads. The 30 upstream USB/protocol/C++ files compare byte-for-byte after newline normalization.

#### Adjustments for this release

- The new upstream manifest uses `appLabel` placeholders. The preview label is set through that placeholder, alongside its package/version suffix.
- The preview version uses `+native-preview` build metadata. The existing comparator therefore treats the same upstream release as current; a regression test preserves detection of later releases and real release candidates.
- Phone-local status uses the actual app build version, removing the stale hardcoded 3.2.0-native status label from earlier previews.
- The hardware chooser exposes Phone readers (no root) directly, without creating a root phone session or asking for superuser access.
- An independent Use USB Bluetooth option routes existing BLE discovery through exclusive Linux HCI USER channels or Nordic Sniffer UART firmware 1915:522a. USB attachment identity is pinned and shown; GATT/HID do not fall back to Android while USB is selected.
- Nordic Sniffer UART versions 1-3 and passive legacy advertisements are parsed with bounded SLIP framing. The known Nordic sniffer is excluded from high-level ESP connect/flash routing; protected ESP transports remain unchanged.
- USB discovery stops on Stop, stdin EOF, owning app PID/start-time loss and a five-minute deadline. HCI uses an exclusive USER channel; Nordic serial restores termios, sends Go Idle and closes its exclusive port. No shared Bluetooth daemon is stopped or Android Bluetooth power changed.
- USB GATT/HID, Bluetooth Classic, extended/coded advertisements and packet injection remain outside this backend. Repeated scan/Stop/reopen, hardware switching, helper supervision and visible scanner/app-death checks are recorded separately from protocol fixtures and unavailable hardware.
- NRuGochi Stop retains upstream verification-queue cleanup and the native originating-session/watchdog guard.
- API 24 compatibility replaces API-26-only process liveness, timed wait and stderr redirection calls. `NativeProcesses` uses bounded monotonic polling and drains stderr separately from binary capture stdout.
- The blanket native-transport NewApi suppression was removed. Bluetooth HID remains explicitly guarded at API 28; forceful process destruction is guarded at API 26 with the older platform operation below that version.
- BLE connectability metadata is read at API 26 or later and represented as unknown on API 24/25.
- Native beacon discovery now decodes RSN/WPA authentication suites and beacon primary-channel information. Replacing the generic WPS-beacon label fixes valid native PSK/WPS results being hidden by the current actionable-target filter.
- Managed USB iw scan results include parsed authentication suites and use WPS result events during WPS scans. Event counters and the Found model therefore receive the same selected rows.
- Pixie Dust reports total APs received and filtered rows shown, with a Show all action when the WPS-only filter excludes every result. Existing eligibility rules remain unchanged.
- Four process compatibility unit tests cover liveness, an immediate deadline, completion before a deadline and separate stderr draining.
- Local unsigned-build configuration runs in `finalizeDsl` before variants exist. The local signing helper requires the original public certificate and expected package/version; private keys are never added to a patch.

#### Exact file inventory

There are 99 files in the runtime/review patch and 7 additional local build/review files. Full before/after SHA-256, Git blob IDs, modes and line counts are in the generated manifests. `A` means added to upstream; `M` means modified.

| Status | Patch | File | Change |
|---|---|---|---|
| A | Runtime | `CHANGELOG.md` | Unreleased native/USB changes with the complete exact inventory and verification snapshot. |
| M | Runtime | `README.md` | Links to capability, USB adapter and exact change documentation. |
| M | Runtime | `app/build.gradle.kts` | Optional nativepreview package/version suffix and preview app label. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/EspSessionCompatibilityTest.kt` | Production-session simulated ESP command/status compatibility fixture. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeCleanupIsolationTest.kt` | Watchdog ownership, stale cleanup and Stop-before-disconnect regression fixtures. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeDiscoveryAcceptanceTest.kt` | Passive WPS discovery-to-Found-model and native BLE callback cleanup acceptance. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeExpandedAcceptanceTest.kt` | Opt-in lifecycle, validation, passive band and owned-peer/tag acceptance cases. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeFilesAcceptanceTest.kt` | Opt-in Android document-provider navigation and persisted-grant checks. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativePhoneAcceptanceTest.kt` | Opt-in rooted phone native tool, discovery/capture and cleanup acceptance. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativePhoneUiAcceptanceTest.kt` | Actual phone selector, passive capture and return-to-ESP-mode acceptance. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeUsbBluetoothAcceptanceTest.kt` | Opt-in missing-adapter failure, scan/Stop/reopen and hardware-switch USB Bluetooth acceptance. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeUsbWifiAcceptanceTest.kt` | Opt-in selected USB radio discovery/capture and restoration checks. |
| A | Runtime | `app/src/androidTest/java/com/swp81x/nrsuite/NativeUsbWifiUiAcceptanceTest.kt` | Opt-in actual USB Wi-Fi selector and reported-adapter display checks. |
| A | Runtime | `app/src/debug/res/values/strings.xml` | Preview app-name resource. |
| M | Runtime | `app/src/main/AndroidManifest.xml` | Optional hardware declarations, native permissions and NFC reader activity. |
| A | Runtime | `app/src/main/assets/native-portal.py` | Owned local portal HTTP/form helper used by the native AP backend. |
| A | Runtime | `app/src/main/assets/native-radio.py` | Validated packet construction and bounded native Wi-Fi transmit helper. |
| A | Runtime | `app/src/main/assets/native-usb-bluetooth.py` | Exclusive HCI or Nordic Sniffer UART passive discovery with bounded parsing, owner/deadline checks and cleanup. |
| A | Runtime | `app/src/main/assets/native-usb-hid.py` | Keyboard report helper with release/Stop/owner-lifetime handling. |
| A | Runtime | `app/src/main/assets/native-usb-media.sh` | Owned read-only LUN supervisor preserving external media changes. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainActivity.kt` | Attach/detach native NFC reader with foreground activity lifecycle. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModel.kt` | Explicit phone/USB backend selection, local session observation and owned-operation cleanup. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelAutoHandshake.kt` | Bind native Stop/watchdogs to the originating session and preserve upstream verification cleanup. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelBleScanner.kt` | Report built-in Android or passive USB BLE discovery according to the selected Bluetooth source. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelPortal.kt` | Associate native portal completion with its originating native job. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelRfid.kt` | Read Android NFC tag types/status without changing ESP RFID parsing. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelUsb.kt` | Leave native phone sessions before ESP selection/connect and exclude the known Nordic Sniffer from ESP attach/connect/flash routing. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelWifi.kt` | Attach native-only job IDs and handle asynchronous native Wi-Fi completion. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/MainViewModelWpsPixieLive.kt` | Handle native Reaver/Pixiewps results and keep delayed cleanup on its owner session. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/PhoneHardwareActivity.kt` | Permission-aware foreground Android Wi-Fi/BLE/NFC reader activity. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeApTools.kt` | Owned native AP/local portal setup, uploaded HTML and scoped cleanup. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeBluetoothHid.kt` | Android 9+ Classic Bluetooth HID keyboard/mouse and lifecycle control. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeCapture.kt` | Bounded radiotap capture with stream draining and radio restoration. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeCommandCancellation.kt` | Cancel queued native starts when a later Stop supersedes them. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeGatt.kt` | Android BLE advertisements and GATT metadata discovery with cleanup. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeHidKeys.kt` | Validated keyboard usages, characters, modifiers and chords. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeHidScript.kt` | Bounded HID script parsing shared by phone HID routes. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeIwScan.kt` | Parse selected-interface iw scan output into Wi-Fi rows. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeModulePolicy.kt` | Gate module cards against actual native capabilities and available integrations. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeMonitorFrames.kt` | Parse radiotap/802.11 observations for native passive tools. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeNetHunterTools.kt` | Probe Kali tools and implement the native Reaver/Pixiewps command/result route. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeNfcReader.kt` | Foreground Android NFC reader with scoped tag/status events. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativePassiveWifi.kt` | Native client/probe, hidden AP and detection jobs on the selected radio. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativePhoneTransport.kt` | Local framed command endpoint, root/tool probes, events and capability/status metadata. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeProcesses.kt` | API-24-compatible process liveness/deadlines and stderr draining that preserves binary stdout. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeRadioLease.kt` | Nonce-owned radio supervisor, app-death cleanup and verified selected-radio restoration. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeToolCommands.kt` | Validated and quoted arguments for fixed native/Kali helper commands. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeUsbBluetooth.kt` | Independent USB HCI/Nordic selection, attachment identity, supervised BLE discovery and Stop/close lifecycle. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeUsbHid.kt` | Run bounded keyboard reports through an existing configured HID endpoint; release keys on Stop. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeUsbMedia.kt` | Attach a private read-only image to an existing empty USB mass-storage LUN and restore it on eject. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeUsbWifiIdentity.kt` | Bounded/sanitized USB descriptor, manufacturer, product and VID:PID display. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWiFiTxTools.kt` | Native versions of existing beacon/deauth operations with owned-job counters and cleanup. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWifiAdapter.kt` | Detect/pin one USB Wi-Fi interface and physical device; reject missing/replaced/multiple adapters. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWifiChannels.kt` | Resolve usable per-radio channels from driver/regulatory capabilities. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWifiRows.kt` | Parse native discovery rows into the app Wi-Fi model. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWifiSecurity.kt` | Decode RSN/WPA authentication suites and classify PSK, enterprise, SAE and unknown security conservatively. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWpsBeacons.kt` | Extract WPS metadata from observed beacon information elements. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/NativeWpsFrames.kt` | Parse observed WPS/EAPOL frame information for native detection. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/hardware/PhoneHardwareViewModel.kt` | Bounded Android Wi-Fi/BLE discovery, permission/radio checks and foreground cleanup. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/session/ConnectionState.kt` | Optional native-unavailable reasons and selected-adapter identity on connected state. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/core/session/NrSession.kt` | Read optional local status metadata while retaining existing ESP framing/payloads. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/BleScannerScreen.kt` | Show phone-specific Android discovery behavior and available controls. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/BleScreen.kt` | Present Classic Bluetooth HID controls for the phone backend. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/NRSuiteContent.kt` | Root Phone Wi-Fi/USB Wi-Fi and no-root reader chooser, native routing, adapter display and lifecycle Stop. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/NativeFilesScreen.kt` | Android file-picker grants, folder navigation and operations on granted documents. |
| A | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/NativeUsbHidScreen.kt` | Phone USB keyboard/script controls and configured-gadget prerequisite messages. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/RfidScreen.kt` | Android NFC labels and native capability presentation. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/TrackerDetectorScreen.kt` | Describe discovery without claiming active scanning when the selected USB source is passive. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/WpsPixieLiveScreen.kt` | Show received AP totals and filtered Found counts with an explicit show-all action. |
| M | Runtime | `app/src/main/java/com/swp81x/nrsuite/ui/components/ModuleCard.kt` | Allow native availability/setup reasons to display on module cards. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeCommandCancellationTest.kt` | Unit regressions for NativeCommandCancellation. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeHidKeysTest.kt` | Unit regressions for NativeHidKeys. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeModulePolicyTest.kt` | Unit regressions for NativeModulePolicy. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeMonitorFramesTest.kt` | Unit regressions for NativeMonitorFrames. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeProcessesTest.kt` | Unit regressions for NativeProcesses. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeToolCommandsTest.kt` | Unit regressions for NativeToolCommands. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeUsbBluetoothSelectionTest.kt` | Unit regressions for NativeUsbBluetoothSelection. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeUsbWifiIdentityTest.kt` | Unit regressions for NativeUsbWifiIdentity. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeWifiAdapterTest.kt` | Unit regressions for NativeWifiAdapter. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeWifiChannelsTest.kt` | Unit regressions for NativeWifiChannels. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeWifiRowsTest.kt` | Unit regressions for NativeWifiRows. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeWifiSecurityTest.kt` | Unit regressions for NativeWifiSecurity. |
| A | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/hardware/NativeWpsFramesTest.kt` | Unit regressions for NativeWpsFrames. |
| M | Runtime | `app/src/test/java/com/swp81x/nrsuite/core/update/VersionComparatorTest.kt` | Unit regressions for VersionComparator. |
| A | Runtime | `docs/NATIVE-HARDWARE-CHANGELOG.md` | Exact per-file inventory, behavior changes, verification and replay instructions. |
| A | Runtime | `docs/NATIVE-PHONE-MODE.md` | Native capability matrix, prerequisites and historical acceptance boundaries. |
| A | Local | `docs/NATIVE-PORT-1.0.1.md` | Local build, original-key signing and release-port instructions. |
| A | Local | `docs/PR-NATIVE-HARDWARE.md` | Reviewable PR title/body using the repository template and verified test limits. |
| A | Runtime | `docs/USB-BLUETOOTH.md` | USB HCI/Nordic Sniffer protocols, selection, capability boundaries and ownership/cleanup. |
| A | Runtime | `docs/USB-WIFI.md` | USB adapter detection, identity pinning, restoration and dated prior-device results. |
| A | Local | `porting/inspect_apk.py` | Validate packaged native classes, exact USB helper payload, absence of Python cache files and Compose outgoing-register limit. |
| A | Local | `porting/package_patch.py` | Regenerate allowlisted patch bundles, file hashes and complete change inventory. |
| A | Local | `porting/unsigned-preview.init.gradle` | Clear default debug signing before AGP creates variants. |
| A | Local | `porting/verify_patch_replay.py` | Apply both bundles to pristine alternate Git indexes and compare every file hash/mode. |
| A | Local | `scripts/sign_native_preview.py` | Require the existing preview certificate/package/version before signing a local update. |
| A | Runtime | `test-artifacts/native-hardware-1.0.1-validation.json` | Sanitized final build/device verification evidence; no private captures or backups. |
| A | Runtime | `test-artifacts/native-hardware-chooser.png` | Installed preview hardware chooser, with no network or peer observations. |
| A | Runtime | `test-artifacts/native-phone-readers.png` | Independent Android Wi-Fi/BLE/NFC reader reached through the no-root choice. |
| A | Runtime | `test-artifacts/native-phone-root.png` | Installed phone-root home status, with no network or peer observations. |
| A | Runtime | `test-artifacts/native-usb-bluetooth-status.png` | Connected USB Bluetooth adapter status with no discovered peer observations. |
| A | Runtime | `test-artifacts/usb-bluetooth-1.0.1-validation.json` | Sanitized measured USB Bluetooth helper/app device coverage and limitations. |
| A | Runtime | `tools/native-tests/test_native_portal.py` | Loopback portal-serving and configuration-injection regression fixtures. |
| A | Runtime | `tools/native-tests/test_native_radio.py` | Offline native packet construction/validation fixtures. |
| A | Runtime | `tools/native-tests/test_native_usb_bluetooth.py` | HCI/Nordic framing and metadata, physical identity, malformed input, ownership and cancellation fixtures. |
| A | Runtime | `tools/native-tests/test_native_usb_hid.py` | Offline key-release, invalid-report and Stop fixtures. |
| A | Runtime | `tools/native-tests/test_native_usb_media.py` | Offline owned-LUN restoration, replacement and owner-exit fixtures. |

#### Native command routes

These dispatch routes are present in the local endpoint. Capability and setup checks still decide whether they can run; this is an implementation inventory, not a device-acceptance claim.

`BEACON_STATUS`, `BLE_KEY_DOWN`, `BLE_KEY_TAP`, `BLE_KEY_UP`, `BLE_MOUSE_BUTTON`, `BLE_MOUSE_MOVE`, `BLE_MOUSE_RELEASE`, `BLE_MOUSE_SCROLL`, `BLE_PROFILE_START`, `BLE_PROFILE_STOP`, `BLE_RELEASE_ALL`, `BLE_RUN_SCRIPT`, `BLE_SCAN_START`, `BLE_SCAN_STOP`, `BLE_START`, `BLE_STATUS`, `BLE_STOP`, `BLE_TYPE_TEXT`, `DEAUTH`, `DEAUTH_BURST`, `DEAUTH_CHANNEL_CAPTURE`, `DEAUTH_DETECT_START`, `DEAUTH_DETECT_STOP`, `DEAUTH_STOP`, `PHONE_MSC_ATTACH`, `PHONE_MSC_DETACH`, `PHONE_MSC_STATUS`, `PHONE_USB_RUN`, `PHONE_USB_STOP`, `PING`, `PORTAL_STATUS`, `RESET_HTML`, `RFID_SCAN_START`, `RFID_SCAN_STOP`, `RFID_STATUS`, `SCAN_WIFI`, `SET_HTML_CHUNK`, `START_BEACON`, `START_CLIENT_DETECT`, `START_HIDDEN_AP`, `START_PORTAL`, `START_SNIFF`, `STATUS`, `STOP_ALL`, `STOP_BEACON`, `STOP_CLIENT_DETECT`, `STOP_HIDDEN_AP`, `STOP_PORTAL`, `STOP_SNIFF`, `WPS_ATTEMPT_DETECT_START`, `WPS_ATTEMPT_DETECT_STOP`, `WPS_LOCK_SCAN`, `WPS_PIXIE_ATTEMPT`, `WPS_PIXIE_STOP`.

#### Verification

The following is the current sanitized verification snapshot. Device counts, signing, APK hashes and remaining gaps are updated from actual results before the bundle is finalized.

```json
{
  "status": "Final USB Bluetooth build and measured rooted-phone acceptance passed; remaining physical coverage is explicit",
  "validated_client_date": "2026-11-29",
  "upstream_tag": "v1.0.1",
  "base_commit": "146b66d5b62df13cf8f3aa26fecdfd664b6ca5fe",
  "upstream_release_url": "https://github.com/7wp81x/NRSuite-Android/releases/tag/v1.0.1",
  "preview_package": "com.swp81x.nrsuite.nativepreview",
  "preview_version": "1.0.1+native-preview",
  "version_code": 17,
  "apk_sha256": "27ed69910699bf09240ec09f4077aa27a263f00fda7119612cb8eb3ad5e8e633",
  "certificate_sha256": "b8651b4b8556d0f515d93be8009d345e33e7a8a24911824fd1c46c49d8b92a44",
  "signed_payload_matches_current_build": true,
  "build": {
    "assemble_debug": true,
    "assemble_android_test": true,
    "unit_tests": {
      "tests": 266,
      "failures": 0,
      "errors": 0,
      "skipped": 0
    },
    "offline_helper_tests": {
      "tests": 29,
      "failed": 0
    },
    "lint": {
      "errors": 0,
      "warnings": 130,
      "hints": 18
    }
  },
  "physical_phone": {
    "model": "OnePlus 6T / A6013",
    "android": 15,
    "kernel": "4.9.337+",
    "device_tests": {
      "tests": 14,
      "failed": 0,
      "skipped": 0,
      "count_basis": "Unique tests on this exact APK across USB and core regression runs"
    },
    "passive_wps": {
      "observed_ap_count": 57,
      "found_model_count": 57,
      "eligible_wps_count": 23,
      "all_observed_rows_reached_found_model": true,
      "active_wps_attempt_started": false
    },
    "native_bluetooth": {
      "scan_started": true,
      "advertisement_events": 112,
      "scan_stopped": true,
      "callbacks_stopped": true,
      "gatt_or_hid_peer_input_tested": false
    },
    "manual_ui": {
      "no_root_reader_reachable_without_root_session": true,
      "returned_without_starting_root_mode": true,
      "root_status_shows_current_build": true,
      "same_release_update_banner_absent": true,
      "pixie_found_ui": {
        "received": 51,
        "shown": 20,
        "network_rows_rendered": true,
        "active_wps_attempt_started": false
      }
    },
    "preservation": {
      "preview_uid_preserved": true,
      "preview_first_install_time_preserved": true,
      "installed_apk_matches_artifact": true,
      "official_package_unchanged": true,
      "original_signer_retained": true,
      "app_data_cleared_or_uninstalled": false,
      "wifi_enabled": true,
      "android_bluetooth_enabled": true,
      "driver_con_mode": 0,
      "interfaces": [
        {
          "name": "p2p0",
          "type": "P2P-device"
        },
        {
          "name": "wlan0",
          "type": "managed"
        }
      ],
      "owned_helpers_remaining": {
        "native-radio.py": 0,
        "native-usb-bluetooth.py": 0,
        "native-usb-hid.py": 0,
        "native-usb-media.sh": 0,
        "native-portal.py": 0,
        "tcpdump": 0,
        "reaver": 0,
        "pixiewps": 0
      },
      "screen_off_timeout_restored": true,
      "stay_awake_setting_unchanged": true,
      "wireless_debugging_restored_usb_only": true,
      "usb_only_adb_property_verified_over_cable": true
    },
    "usb_bluetooth_visible_ui": {
      "usb_choice_reachable": true,
      "selected_adapter_displayed": true,
      "visible_ble_devices": 19,
      "visible_stop_returned_idle": true,
      "same_release_banner_absent": true,
      "app_death": {
        "serial_reacquired_after_app_death": true,
        "firmware": "4.1.1",
        "advertising_frames_before_any_control": 0
      },
      "peer_input_or_injection_tested": false
    }
  },
  "apk_inspection": {
    "required_native_classes": 12,
    "missing_classes": [],
    "usb_bluetooth_helper_sha256": "15c68288f73955c187ec07e33946055be4e2e999e184dcbb35fee5d30626d804",
    "compose_methods": [
      {
        "name": "NRSuiteContent",
        "registers": 348,
        "incoming": 3,
        "outgoing": 246
      }
    ],
    "compose_outgoing_limit": 255
  },
  "protected_esp_source": {
    "protected_esp_files_checked": 30,
    "differences_from_v1_0_1": []
  },
  "usb_bluetooth": {
    "dedicated_backend_implemented": true,
    "nordic_hardware_acceptance": true,
    "generic_hci_hardware_acceptance": false,
    "validation_report": "usb-bluetooth-1.0.1-validation.json"
  },
  "limits": [
    "Generic USB HCI protocol and ownership are covered by fixtures; no physical HCI dongle was attached",
    "USB discovery supports passive legacy BLE advertisements; no Classic Bluetooth or extended/coded advertisements",
    "No pairing, target connection, GATT writes, HID input, advertising or packet injection through this USB backend",
    "Unknown serial, Nordic DFU and WHAD/ButteRFly firmware are not treated as Nordic Sniffer UART",
    "Physical hot-unplug was not tested; removal and replacement rejection have synthetic coverage",
    "No USB Wi-Fi adapter attached for this exact build; older AWUS036ACH acceptance is historical",
    "No separate physical non-rooted/API24 phone, physical ESP/NFC tag, owned GATT/HID peer or configured gadget host acceptance",
    "Active WPS attempts, directed Wi-Fi transmission and BLE packet injection were not tested"
  ]
}
```

#### Reapplying the patch

The runtime patch contains the complete contribution against the exact released base. The full local patch also contains the personal build/signing/review helpers. Apply one patch to a clean checkout; they overlap and are not a sequence.

```bash
git fetch origin refs/tags/v1.0.1:refs/tags/v1.0.1
git switch --detach v1.0.1
git apply --check /absolute/path/native-hardware-runtime.patch
git apply --3way --index /absolute/path/native-hardware-runtime.patch
```

For a later release, fetch/select that exact tag in a separate checkout and use `git apply --3way --index`. Resolve and review conflicts; retain the original base/blob hashes. Re-run build, unit tests, lint, native helper fixtures and relevant device acceptance before signing/installing. A clean application on 1.0.1 does not guarantee a clean application to a future release.

Preserve the existing preview package and original signing key for an in-place preview update. A new development key cannot update an already installed app signed by a different key.

#### Pull request preparation

The runtime patch includes code, tests, public guides and sanitized validation evidence. The full local patch adds the owner-specific signing and packaging helpers. Neither bundle includes exact chat transcripts, private application data, captures, keystores or passwords.

The local PR draft follows the repository template. CONTRIBUTING.md asks for a develop-based feature branch, but the public remote publishes main as its default and had no develop head when checked. Main matched the pinned release commit during preparation. Use a feature branch targeting main and document the stale-template exception; recheck the remote base before publishing. Physical ESP, generic USB HCI, current-build USB Wi-Fi and other outstanding hardware coverage must be described accurately.
