package com.swp81x.nrsuite.core.hardware

/** Explicit routes prevent unknown firmware tools from becoming enabled by root alone. */
object NativeModulePolicy {
    private val required = mapOf(
        "wifi" to "wifi", "channel_analyzer" to "wifi", "rogue_ap" to "wifi",
        "probe_monitor" to "client_detect", "client_presence" to "client_detect",
        "hidden_ap" to "hidden_ap", "deauth_detector" to "deauth_detector",
        "sniff" to "sniff", "ble_scanner" to "ble_scan", "tracker_detector" to "ble_scan",
        "wps_lock_detector" to "wps_lock_detect", "wps_attempt_detector" to "wps_attempt_detect",
        "badusb" to "usb_hid", "pin_bruteforce" to "usb_hid", "nrugochi" to "nrugochi", "storage" to "phone_files", "portal" to "portal", "rfid" to "nfc_reader", "ble" to "android_hid",
        "deauth" to "deauth", "beacon" to "beacon",
        "ble_profile" to "ble_profile", "wps_pixie_live" to "wps_pixie",
    )
    fun supports(module: String, features: Set<String>): Boolean =
        required[module]?.let { it in features } ?: false
}
