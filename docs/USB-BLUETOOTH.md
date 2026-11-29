# USB Bluetooth in phone mode

Choose **Use phone**, enable **Use USB Bluetooth**, then choose Phone Wi-Fi or USB Wi-Fi. Bluetooth and Wi-Fi hardware choices are independent. Leave the USB Bluetooth option off to use Android's built-in Bluetooth. The connected USB adapter's reported identity is shown below the toolbar.

The USB backend supplies passive BLE advertisement discovery to BLE Scanner and Tracker Detector. A separate [BLE packet injection screen](BLE-INJECTION.md) supports firmware-capable WHAD adapters. It preserves address type, name, RSSI, advertised services, manufacturer data and the raw advertising payload. Discovery does not establish a device owner's identity. A scan stops after five minutes, on Stop, when leaving phone mode, or when the owning app process disappears. Injection has its own 30-second deadline and explicit controls.

## Supported interfaces

| USB interface | Requirements | Behavior |
|---|---|---|
| Linux Bluetooth HCI controller | Root, kernel driver, Python 3 in NetHunter Kali, an idle USB-backed hci interface | Uses an exclusive USER channel and legacy passive BLE scanning. It refuses a controller already powered or owned by another tool. Closing the socket releases the controller and returns it down. |
| Nordic nRF Sniffer for Bluetooth LE | Root, CDC ACM driver, Python 3 in Kali and Nordic Sniffer firmware exposing USB 1915:522a | Uses Nordic UART protocol versions 1–3 with bounded SLIP decoding. It reads firmware version, requests passive advertising discovery and sends Go Idle before releasing the serial port. The implementation supports legacy advertising on channels 37–39. |
| WHAD ButteRFly USB serial | Root, CDC ACM driver, Python 3 in Kali and compatible c0ff:eeee firmware | Queries BLE capabilities, supplies passive channel-37 discovery and enables the separate bounded injection route only when its commands are advertised. |

The user's connected nRF52 dongle reported USB `1915:522a`, manufacturer `ZEPHYR` and product `nRF Sniffer for Bluetooth LE`. Those observations identify the exposed firmware interface. A chip name alone does not establish which firmware/protocol a dongle runs. This implementation does not flash or replace firmware.

An nRF52 dongle with WHAD/ButteRFly, Nordic DFU or other custom firmware is not automatically treated as this Nordic Sniffer interface. Unknown serial devices, including ESP USB serial devices, are not probed with Nordic commands. WHAD/ButteRFly firmware is recognized separately as c0ff:eeee with its expected manufacturer/product and negotiated BLE capabilities. The selected interface and physical USB attachment are pinned; removal, replacement or an ambiguous multi-adapter setup fails instead of falling back to Android Bluetooth.

## Ownership and cleanup

The helper uses a per-interface ownership lock. HCI uses the kernel's exclusive USER channel. Nordic serial uses flock and TIOCEXCL, restores serial settings and closes its file descriptor. The helper watches the app PID and kernel start time, stdin Stop/EOF and a bounded scan deadline. PID reuse does not extend a previous app's ownership. Identity is checked before opening, again before radio commands and throughout discovery.

Android Bluetooth power and services are not changed. No shared Bluetooth daemon is stopped, and no controller is powered down to steal it from another tool. If cleanup cannot be confirmed, a new start is blocked while the old helper remains alive. Stop before unplugging a selected adapter.

## Capability boundaries

USB discovery is passive. It does not send scan requests or inject packets. The separate WHAD injection route sends explicit legacy advertising PDUs or synchronizes with a selected test connection for PDU injection. It does not pair, establish a GATT profile or send HID input. GATT profiling and Classic HID remain Android Phone Bluetooth routes and are disabled while USB Bluetooth is selected, preventing input from silently going through a different adapter. Bluetooth Classic and extended/coded advertising are not supplied by this USB discovery backend.

The independent non-root phone reader continues to use Android public Wi-Fi/BLE/NFC APIs. USB Bluetooth requires root and the kernel/firmware prerequisites above; selecting it does not bypass Android permissions for the separate built-in reader.

## Validation

Synthetic fixtures cover HCI and Nordic advertising payloads, SLIP framing and malformed lengths, CRC rejection, identity removal/replacement, non-USB exclusion, ownership locks, app PID/start-time checks and cancellation before opening a controller. Opt-in Android tests exercise missing-adapter failure, repeated scan/Stop/reopen, callback cleanup, no GATT fallback and hardware switching. Final measured device coverage is recorded in the current sanitized validation report; implemented routes and fixtures alone are not physical hardware acceptance.

In the preceding passive APK, on the OnePlus 6T, the exact helper read Sniffer firmware 4.1.1 and received 76 advertisements from 14 devices. Both Android USB tests passed, including three scan/Stop/reopen cycles and a hardware switch/reconnect. The actual scanner displayed 19 BLE entries. Stop returned it to idle, and app termination released the serial port. That earlier APK is identified in the [sanitized USB validation report](../test-artifacts/usb-bluetooth-1.0.1-validation.json) gives the exact APK/helper hashes and measured cleanup cases. No generic HCI dongle or physical hot-unplug acceptance is claimed. No firmware was flashed.

References: [Linux 4.9 HCI ownership and close behavior](https://github.com/torvalds/linux/blob/v4.9/net/bluetooth/hci_sock.c), [Nordic Sniffer overview](https://docs.nordicsemi.com/r/bundle/nrfutil/page/nrfutil-ble-sniffer/wireshark_sniffer_overview.html), [manufacturer-hosted Nordic UART protocol reference](https://github.com/makerdiary/nrf52840-mdk-usb-dongle/tree/main/tools/ble_sniffer/extcap/SnifferAPI). The helper implements the protocol independently and does not bundle the vendor SDK.
