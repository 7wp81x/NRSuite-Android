package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeUsbWifiIdentityTest {
    @Test fun showsReportedProductAndHardwareIdWithoutInventingRetailModel() {
        val label=NativeUsbWifiIdentity.describe("Realtek\n802.11n NIC\n0bda\n8812\n","wlan1")
        assertEquals("Realtek 802.11n NIC · 0bda:8812 · wlan1",label)
        assertFalse(label.contains("AWUS036ACH"))
    }
    @Test fun missingNamesFallBackToUsbIdAndInterface() {
        assertEquals("USB Wi-Fi adapter · 0e8d:7612 · wlan2",NativeUsbWifiIdentity.describe("\n\n0E8D\n7612\n","wlan2"))
    }
    @Test fun avoidsDuplicateManufacturerAndBoundsUntrustedDescriptors() {
        assertEquals("ALFA Example · 0bda:8812 · wlan1",NativeUsbWifiIdentity.describe("ALFA\nALFA Example\n0bda\n8812\n","wlan1"))
        val label=NativeUsbWifiIdentity.describe("\n"+"X".repeat(1000)+"\nnothex\n8812\n","wlan1")
        assertTrue(label.length<100);assertFalse(label.contains("nothex"))
    }
}
