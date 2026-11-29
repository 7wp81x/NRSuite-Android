package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeModulePolicyTest {
    @Test fun nativePixieUsesItsOwnBackendCapability() {
        assertTrue(NativeModulePolicy.supports("wps_pixie_live",setOf("wps_pixie")))
        assertFalse(NativeModulePolicy.supports("wps_pixie_live",setOf("wifi")))
    }
    @Test fun routesScanConsumersToWifiAndTrackerToBle() {
        val wifi = setOf("phone_native", "wifi")
        listOf("wifi", "channel_analyzer", "rogue_ap").forEach { assertTrue(NativeModulePolicy.supports(it, wifi)) }
        assertFalse(NativeModulePolicy.supports("ble_scanner", wifi))
        assertTrue(NativeModulePolicy.supports("tracker_detector", setOf("ble_scan")))
    }
    @Test fun rootAndRadioPresenceDoNotEnableUnsupportedCommands() {
        val features = setOf("phone_native", "wifi", "ble_scan", "sniff")
        listOf("deauth", "beacon", "portal", "evil_twin", "badusb", "mesh", "rfid", "probe_monitor", "new_unknown_tool")
            .forEach { assertFalse(it, NativeModulePolicy.supports(it, features)) }
        assertFalse(NativeModulePolicy.supports("sniff", emptySet()))
        assertTrue(NativeModulePolicy.supports("sniff", features))
    }
}
