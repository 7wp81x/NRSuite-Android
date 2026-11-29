package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeWifiRowsTest {
    @Test fun preservesBracketsInsideSsid() {
        val row = NativeWifiRows.parse("02:11:22:33:44:55 2412 -70 0 Cafe[Guest]    [WPA2-PSK][ESS]").single()
        assertEquals("Cafe[Guest]", row.ssid)
        assertEquals("[WPA2-PSK][ESS]", row.security)
    }
    @Test fun selectsManagedWifiInsteadOfEarlierP2pInterface() {
        val output = "phy#0\n\tInterface p2p0\n\t\ttype P2P-device\n\tInterface wlan0\n\t\ttype managed\n"
        assertEquals("wlan0", NativeWifiInterfaces.managedInterface(output))
        assertNull(NativeWifiInterfaces.managedInterface("Interface mon0\n type monitor\n"))
        assertNull(NativeWifiInterfaces.managedInterface("Interface wlan0;bad\n type managed\n"))
    }
    @Test fun handlesMultiChainRssiSpacesAndFlags() {
        val rows = NativeWifiRows.parse("  02:11:22:33:44:55  5220 -77(0:-85/1:-80) 4.976 My test SSID    [WPA2-PSK-CCMP][ESS]")
        assertEquals(1, rows.size)
        val row = rows.single()
        assertEquals("My test SSID", row.ssid)
        assertEquals(-77, row.rssi)
        assertEquals(44, row.channel)
        assertEquals(4.976, row.ageSeconds, .001)
        assertEquals("[WPA2-PSK-CCMP][ESS]", row.security)
    }
    @Test fun handlesHiddenSsidAndLegacyRssi() {
        val row = NativeWifiRows.parse(" 02:11:22:33:44:55 2412 -80 406.279     [ESS]").single()
        assertEquals("", row.ssid)
        assertEquals(1, row.channel)
        assertTrue(row.ageSeconds > 6)
    }
    @Test fun rejectsHeadersAndMalformedRowsAndDeduplicatesMacs() {
        val table = "BSSID Frequency RSSI Age SSID Flags\n02:11:22:33:44:55 2484 -70 0 test [ESS]\n02:11:22:33:44:55 2484 -60 1 test [ESS]\nnot:a:mac 5200 -50 0 x\n"
        val rows = NativeWifiRows.parse(table)
        assertEquals(1, rows.size)
        assertEquals(14, rows.single().channel)
    }
}
