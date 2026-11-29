# USB BLE packet injection

Open **Use phone**, enable **Use USB Bluetooth**, choose the Wi-Fi hardware, then open **BLE Scanner > BLE packet injection**. Stop discovery before transmitting. The screen shows the selected adapter, packet count, firmware acknowledgements and cleanup status.

Injection requires a USB adapter running compatible **WHAD/ButteRFly firmware**, exposing USB `c0ff:eeee`, manufacturer `WHAD` and product `ButteRFly dongle`. The app queries WHAD v1 device information and BLE command capabilities before enabling transmission. It requires raw-PDU injection, Start and Stop, with connection sniffing additionally required for connection injection. It never treats a chip name or Nordic Sniffer USB identity as proof of these capabilities.

Root, the phone's CDC ACM driver and Python 3 in NetHunter Kali are required. The helper implements the documented WHAD UART/protobuf messages using Python's standard library. It does not install or bundle the WHAD SDK, flash firmware or change the Android Bluetooth service.

## Modes

| Mode | Required input | Behavior |
|---|---|---|
| Advertising | Complete legacy advertising PDU, channel 37, 38 or 39 | Sends the requested raw PDU with the advertising access address. Firmware computes the advertising CRC. The default is one synthetic, non-connectable `NRS-LAB` advertisement. |
| To peripheral | Complete legacy data/control PDU and the selected connection's access address, CRC initialization, channel map, interval and hop increment | Synchronizes with that connection, then requests injection toward its peripheral. |
| To central | The same selected-connection parameters | Synchronizes with that connection, then requests injection toward its central. |

The hex field includes the two-byte PDU header and payload, excluding access address and CRC. Its length byte must match the payload. Advertising payloads are limited to 37 bytes including the advertiser address; connection payloads are limited to 27 bytes. The channel map is entered as a hexadecimal integer and sent in the protocol's little-endian byte order. Connection intervals use units of 1.25 ms. The helper does not discover a target connection automatically or guess its parameters.

Each explicit **Transmit** action submits 1-20 packets, with 100-1000 ms spacing, under a 30-second job deadline. Connection synchronization and injection-report waits have separate deadlines. No packet is sent while waiting for connection synchronization. A timed-out injection report ends the job and requests Stop.

## Results and ownership

`Firmware accepted` counts successful command acknowledgements. The separate connection counter uses matching WHAD `Injected` notifications. Neither proves receiver-side application behavior, decryption or over-air reception. Advertising injection has no receiver confirmation through this protocol. Use a separate owned receiver or capture to establish that result.

Discovery and injection share one pinned USB attachment and exclusive serial session. There is no HCI, Android Bluetooth or ESP fallback. Packet validation runs in both Kotlin and the root helper. Per-job identifiers bind queued Start/Stop and delayed UI events to their originating job. Leaving the screen or switching hardware stops the owned operation.

The helper watches the owning app PID/start time, Stop/EOF, termination signals and its deadline. It requests WHAD Stop, checks the acknowledgement, restores serial settings and releases the port. Unconfirmed cleanup blocks another start in that session and exposes **Stop** for recovery on the same attachment. A forced kill of the root helper or physical unplug cannot guarantee a Stop acknowledgement from firmware. Keep the selected adapter attached while resolving unconfirmed cleanup.

## The existing Sniffer dongle

The currently observed `1915:522a` dongle exposes **Nordic Sniffer**, last tested with firmware 4.1.1. That interface supports passive capture and does not implement the WHAD injection protocol. Injection is rejected before its serial port is opened, and the app explains the firmware requirement. Passive discovery remains available.

Its USB identity matches the previously verified Seeed XIAO nRF52840 Plus board record. The upstream ButteRFly build lists Nordic PCA10059 and Makerdiary targets. Those images do not establish XIAO Plus compatibility.

A separate local XIAO Plus candidate has compiled from the pinned ButteRFly source. Its port selects the XIAO RGB pins, internal LF clock, three-LED mapping and an application linker boundary that reserves the MBR and final 128 KiB. HEX checksums, vectors, HEX/BIN equality and UF2 decoding/address ranges passed. The UF2 family is `0xada52840`; data spans `0x1000` through `0x2ffff`, with no MBR, reserved bootloader or UICR records. The source pins and candidate hashes are in the injection report. The candidate and vendor toolchain are separate from this Android contribution.

The candidate has not been flashed or boot tested. Fresh bootloader/readback backup, board identity verification, owner-authorized firmware replacement and USB/radio checks remain pending. Installing it would replace Nordic Sniffer and its Nordic Wireshark interface until restored. The working Sniffer firmware and existing backups remain intact.

## Validation boundaries

The tests use synthetic PDUs and a real PTY serial emulator. They cover device/domain capability negotiation, fragmented/malformed framing, raw channel/PDU serialization, both connection injection directions, combined acknowledgement/notification delivery, passive WHAD discovery, cancellation, refused cleanup, serial restoration and attachment replacement. An independent `protoc` check uses the official schema to decode the helper's request and encode a reply accepted by the helper.

The actual connected Nordic Sniffer identity was checked and its injection request was rejected before serial I/O. This is a physical firmware gate check. It is not an over-air injection test. Current build, signing/install status and measured coverage are in [the injection report](../test-artifacts/ble-injection-1.0.1-validation.json). Earlier passive Sniffer acceptance remains identified by its earlier APK hash in [the passive report](../test-artifacts/usb-bluetooth-1.0.1-validation.json).

References: [WHAD firmware compatibility](https://whad.readthedocs.io/en/latest/device/compat.html), [ButteRFly firmware](https://github.com/whad-team/butterfly/tree/f0998af11500933245f64e1b0539a17e5e28ed47), [WHAD protocol schema](https://github.com/whad-team/whad-protocol/tree/c9244c7b1a3e59c1c34f8f5b69463a1a7a8af730), [WHAD injection connector](https://github.com/whad-team/whad-client/blob/e393b819042022698a17b72800fc3b6bdc5ecb28/whad/ble/connector/injector.py), [Seeed XIAO board documentation](https://wiki.seeedstudio.com/XIAO_BLE/).
