# Native phone mode

This contribution ports the native phone backend to NRSuite Android 1.0.1. Choose **Use phone > Phone Wi-Fi** or **USB Wi-Fi** for root tools, grant the selected tools' Android permissions and allow the superuser request. Choose **Phone · root** to return to the existing ESP mode. The earlier root service/chroot management panel is not included.

Choose **Use phone > Phone readers (no root)** for Android Wi-Fi discovery, BLE advertisements and foreground NFC tag identifiers/technologies. This opens the independent Android reader screen without starting a root phone session. Android permission, Location, radio and scan-throttling rules apply on rooted and non-rooted phones. Advanced monitor/capture/WPS operations and the selected USB Wi-Fi backend still require root and their driver/tool prerequisites.

The Use USB Bluetooth choice selects passive BLE discovery through a USB HCI adapter or a Nordic Sniffer USB serial dongle. The physical attachment is pinned and the reported adapter is displayed; Android Bluetooth remains separate. GATT and Classic HID use Phone Bluetooth and do not fall back to that adapter when USB discovery is selected. See [USB Bluetooth](USB-BLUETOOTH.md) for firmware support, cleanup and validation boundaries. The separate [BLE packet injection route](BLE-INJECTION.md) requires WHAD/ButteRFly injection capabilities; the existing Nordic Sniffer firmware remains passive only.

The phone session uses `NativePhoneTransport`. USB devices continue to use the existing ESP transports, frame codec and command builders. A phone command never falls back to an ESP device. Native-only controllers use the originating phone session for asynchronous cleanup.

## Implemented routes

| Tool | Phone backend | Prerequisites and scope |
| --- | --- | --- |
| Wi-Fi scan, channel analyzer, scan-based rogue AP analysis | Android root Wi-Fi service scans | Wi-Fi and root; scan ages are retained. Startup waits for service readiness and bounded scan-result warmup. |
| Packet sniffer and capture processing | Owned monitor interface and tcpdump radiotap stream | Monitor driver, `iw` and `tcpdump`. PCAP export uses existing app processing. |
| Deauth and beacon tools | Native raw monitor-frame helper | Monitor/injection driver and Python in the installed Kali chroot. Counts mean successful driver writes, not independently measured RF delivery. |
| NRuGochi | Existing app workflow plus native scan/capture and bounded channel bursts | Same monitor/injection dependencies. A fixed capture can share its interface with short same-channel injection jobs. |
| Probe monitor, client detector, hidden AP revealer, deauth detector | Bounds-checked radiotap/802.11 parsing over owned capture | Monitor driver. Hidden names are resolved from observed association/probe-response mappings, not guesses from unrelated probe names. |
| WPS lock discovery | Passive WPS beacon attributes; Android scan fallback without monitor support | Missing lock attributes remain unknown. Fallback discovery does not invent a parsed lock state. |
| WPS attempt detector | Passive EAP/WSC Identity and M1–M8 classification | Monitor driver. Incomplete WSC fragments are discarded rather than inferred as complete messages. |
| Pixie Dust / PIN attempt | Native Reaver/Pixiewps adapter and existing target/result screens | Installed Kali chroot with `reaver` and `pixiewps`, monitor driver. One-attempt invocation, 120-second supervisor limit and observed lockout handling. Reaver can validate a recovered PIN to obtain the key. |
| Captive portal | Owned hostapd, dnsmasq and HTTP processes | AP driver and Kali Python/hostapd/dnsmasq/iproute2. Serves uploaded HTML, local DHCP/DNS and app events. No Internet forwarding or global firewall modifications. |
| BLE scanner and tracker candidates | Android BLE scan callbacks | Enabled Bluetooth and Android permissions. Android chooses scan policy; firmware Active/Passive switches are hidden in phone mode. Tracker matches remain heuristic. |
| GATT profile | Android GATT metadata discovery | Connectable peer and permission; no attribute writes or automatic pairing. Bounded metadata count and timeout. |
| Bluetooth HID | Android Bluetooth HID Device profile | Android 9+ with this profile enabled. This is **Classic Bluetooth HID**, not the ESP BLE HID transport. Keyboard, mouse and a bounded DuckyScript subset use the existing phone tool controls. |
| RFID/NFC | Android NFC reader in the RFID screen | Enabled NFC adapter and foreground activity. UID, tag technologies and NFC-A ATQA/SAK where available. Read only; no PN532/GPIO configuration. |
| USB keyboard / supervised PIN input | Existing NetHunter boot-keyboard endpoint | Configured eight-byte keyboard endpoint at `/dev/hidg0`, exposed inside Kali. NRSuite does not change USB gadget bindings or USB role. PIN runs are supervised batches of at most five values, with no inferred unlock/lockout detection. |
| Phone files | Android document provider | User-selected folder grant. Browse/open/delete files; listing is bounded to 200 entries per folder. |
| USB disk image | Read-only private copy attached to an existing configured mass-storage LUN | An empty mass-storage function already bound by NetHunter USB Arsenal. Images up to 256 MiB. The helper checks the backing path before detach and leaves observed replacements untouched. It watches the owning app process and uses forced eject only for its own image when supported by the kernel. |
| Phone IR and offline tools | Existing upstream phone/offline backends | Their existing hardware, storage and data prerequisites apply. Root cannot add an absent IR emitter. |

## Remaining gaps and physical limits

Combined native Evil Twin AP + monitor/injection coordination is not implemented. The tested phone driver does not advertise AP+monitor concurrency. The standalone native portal and monitor tools work separately; a combined implementation would need appropriate additional interface coordination.

ESP-NOW mesh and GPIO/peripheral firmware modules retain their ESP implementations. The phone backend does not impersonate an ESP-NOW stack, LD2450 sensor or GPIO IR receiver. An absent phone backend is labeled **Phone integration pending**, not proof of unsupported hardware. Configured-gadget prerequisites and missing executables are described separately.

USB keyboard and mass-storage routes deliberately require already configured NetHunter gadget functions. They do not switch the active USB configuration or reuse the phone's ESP transport. Host input/media acceptance must be tested after the required gadget function is configured.

## Ownership and cancellation

Each monitor/AP job owns nonce-scoped control files and a root supervisor. The supervisor checks the app PID and kernel start time, stops only owned processes, restores managed mode and the prior Android Wi-Fi state, and drains output through exit. The app checks both driver state and the Android Wi-Fi service before acknowledging Stop. Qualcomm icnss uses its monitor `con_mode` path; other monitor drivers use `iw`.

Delayed phone cleanup retains its originating session even after the hardware selector changes. Native handshake watchdogs also reject an older run after replacement. Leaving Phone cancels its WPS/handshake workers and awaits its own Stop before disconnecting. ESP-mode watchdog selection retains its existing behavior.

Hardware-specific cancellation invalidates queued starts for that hardware. Stop All and session close invalidate all queued starts. Closing NFC, Bluetooth, media or another tool cannot prevent the remaining cleanup attempts from running. USB image and keyboard helpers release their owned resources on stop/owner loss; they do not stop shared system daemons.

The native keyboard uses a US layout. Supported script commands are STRING, STRINGLN, key chords, DELAY, DEFAULT_DELAY, REM and bounded REPEAT. Runs are limited to 7.5 seconds. Native channel-capture bursts have a command deadline; reduce target/frame/interval settings if the request exceeds it.

## Current validation

The 1.0.1 USB Bluetooth build passes 266 unit tests and 29 offline helper tests, with zero lint errors. Real OnePlus 6T and Nordic Sniffer 1915:522a acceptance covers repeated passive USB scans, Stop/reopen, hardware switching and app-death cleanup. The visible USB scanner showed 19 BLE entries. Built-in Bluetooth scan/Stop and session-isolation regressions also passed on this APK. See [the overall sanitized report](../test-artifacts/native-hardware-1.0.1-validation.json) and [USB Bluetooth report](../test-artifacts/usb-bluetooth-1.0.1-validation.json) for exact APK hashes, current Pixie Found coverage and remaining checks. Historical UI and adapter results are identified separately.

## Historical validation, 3.2.0 preview

Final cleanup acceptance, November 7, 2026: 201 unit tests, 12 offline helper tests, all 10 Android instrumentation tests, both external capture/AP app-death checks, APK assembly and lint passed. The actual selector was tested during passive capture and after reconnect. Final driver con_mode0, managed Wi-Fi and Wi-Fi enabled were verified. Thirty release-base USB/protocol/C++ files match after newline normalization; simulated ESP payload/session compatibility passed. No physical ESP board acceptance in this run.

The ten instrumentation tests cover six cleanup-isolation fixtures, simulated ESP compatibility, passive phone discovery/capture and an owned AP/HTTP fixture, plus the actual hardware selector both idle and during capture. Both external process-death fixtures confirm managed Wi-Fi restoration and disappearance of owned child processes after the app is terminated.

Twelve offline helper tests cover frame construction, local-only HTTP, mocked HID release and media ownership/detach/app-loss using temporary control-file fixtures. These do not establish USB host or live RF transmission acceptance.

Live WPS/targeted raw transmission, physical NFC tags, owned-peer GATT/HID and real USB gadget host/media workflows remain untested. USB keyboard and mass-storage functions are not configured on this phone. Native catalog parity remains incomplete.

## Build and repeatable checks

Use JDK 21 and an Android SDK. The optional preview property gives debug builds a separate package and label, preserving the release identity when the property is absent:

```powershell
.\gradlew.bat '-Pnrsuite.nativePreview=true' :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
python -B -m unittest discover -s tools/native-tests -v
```

The instrumentation acceptance classes are opt-in for hardware tests. Use an idle owned phone with no ESP attached. `EspSessionCompatibilityTest` uses a simulated endpoint and the production session/codec. `NativePhoneAcceptanceTest` uses passive discovery and an owned local AP; its process-death fixture requires an external harness. `NativePhoneUiAcceptanceTest` exercises the actual Phone/ESP selector. `NativeCleanupIsolationTest` uses simulated endpoints with the production controller and session to verify watchdog ownership, stale-run rejection, cancelled jobs and Stop-before-close ordering.

The preview package is `com.swp81x.nrsuite.nativepreview`, label **NRSuite Phone**. Use the existing private debug key for in-place preview updates. Never include signing keys, raw captures, credentials or personal project records in a contribution.

References: [Android Bluetooth HID Device](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice), [Linux mass-storage gadget attributes](https://docs.kernel.org/usb/mass-storage.html).
