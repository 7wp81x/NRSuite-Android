# USB Wi-Fi in the phone preview

This implementation is now ported to 1.0.1. Results explicitly dated November 8 below belong to the earlier 3.2.0 preview. Current release validation and the complete source inventory are recorded in [the native hardware changelog](NATIVE-HARDWARE-CHANGELOG.md).

Choose **Use phone > USB Wi-Fi** to run the native Wi-Fi tools through an external USB Wi-Fi adapter. Choose **Phone Wi-Fi** for the internal radio. Tap **USB Wi-Fi** to leave this session and return to the ESP32 selector before changing adapters.

The AWUS036ACH uses RTL8812AU. The Android kernel must expose the adapter as a wireless interface through its driver. Installing a Kali userspace package alone cannot supply a missing Android kernel driver. Connect through USB OTG; adapters may need external power. This app does not install drivers or flash kernels.

The session identifies USB interfaces through sysfs, pins one interface and physical radio, and queries that radio's own capabilities/channels. Multiple USB adapters are rejected until only the intended one remains. Removing/replacing the selected adapter fails instead of silently using the internal radio. Stop a running job before unplugging. Recovery from physical removal during a job has not been device-tested; an absent adapter cannot pass restoration verification, so an app restart may be required after reconnecting hardware.

USB discovery uses the selected interface's iw scan results. Passive capture, detection and the existing native radio tools share the selected adapter and cleanup supervisor. USB jobs preserve the initial link-up state and restore managed mode. They do not toggle Android Wi-Fi or the internal Qualcomm con_mode setting. The existing single-radio-job guard remains, so concurrent native Wi-Fi jobs are still restricted. This change does not coordinate a multi-adapter Evil Twin workflow.

ESP32 transport and protocol routes are unchanged. Stock Android USB permission alone does not provide the kernel/root radio access this backend requires.

## Validation

Offline adapter-selection, disappearance, identity-reuse and scan-parser tests are included. Opt-in device tests use `usbWifiAcceptance=true` with `NativeUsbWifiAcceptanceTest` and `NativeUsbWifiUiAcceptanceTest`. They perform discovery and passive capture on channels 1 and 36, check USB cleanup and internal Wi-Fi preservation, and exercise the selector. They do not validate transmission, WPS, AP services or every adapter/driver.

Initial OnePlus6T inspection on 2026-11-08 found USB ID 0bda:8812, interface wlan1, bound driver rtl88XXau. Build and device-test outcomes are recorded in the project logs; detection alone does not establish full runtime acceptance.

References: [ALFA AWUS036ACH](https://www.alfa.com.tw/products/awus036ach_1), [Kali NetHunter wireless cards](https://www.kali.org/docs/nethunter/wireless-cards/).


## Verified OnePlus 6T acceptance, 2026-11-08

The earlier 3.2.0 preview passed 208 unit tests, APK assembly, lint and both USB backend/selector device tests. The AWUS036ACH returned 36 scan rows and 303 captured packets on channels 1 and 36, restored its link flags and managed mode, and preserved the internal Wi-Fi association. Its installed APK hash matched the saved preview with the existing debug signer, and the official NRSuite package hash was unchanged. These are November 8 results. The [current 1.0.1 report](../test-artifacts/native-hardware-1.0.1-validation.json) records the new port's limits. Transmission, WPS, AP services and physical removal during a job were not tested in that historical run.

## Connected adapter display

The generic USB Wi-Fi option displays the selected adapter below the toolbar after connection. It uses USB manufacturer/product descriptors, VID:PID and the selected interface. Missing product names fall back to a generic adapter label and available identifiers. Shared USB IDs are not translated into guessed retail models.
