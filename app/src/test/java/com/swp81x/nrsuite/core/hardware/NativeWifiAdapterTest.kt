package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeWifiAdapterTest {
    private var attached=true
    private var phy="phy2"
    private var usbPath="/sys/devices/usb1/1-1/1-1:1.0"
    private fun root(cmd:String):String = when {
        cmd=="iw dev" -> "phy#0\n Interface wlan0\n type managed\n"+if(attached) "phy#2\n Interface wlan1\n type managed\n" else ""
        cmd.contains("/wlan1/phy80211") -> if(attached) "/sys/devices/usb1/ieee80211/$phy" else ""
        cmd.contains("/wlan0/phy80211") -> "/sys/devices/soc/ieee80211/phy0"
        cmd.contains("/wlan1/device/subsystem") -> "/sys/bus/usb"
        cmd.contains("/wlan0/device/subsystem") -> "/sys/bus/platform"
        cmd.contains("/wlan1/device") -> if(attached) usbPath else ""
        cmd.contains("/wlan0/device") -> "/sys/devices/soc/icnss"
        cmd=="iw phy 'phy2' info" -> "USB-only capability"
        else -> error(cmd)
    }
    @Test fun selectsUsbInsteadOfEarlierInternalInterface() {
        val adapter=NativeWifiAdapter(::root,true);adapter.probe()
        assertEquals("wlan1",adapter.device().name)
        assertEquals("USB-only capability",adapter.capabilities())
    }
    @Test fun internalSelectionExcludesUsb() {
        val adapter=NativeWifiAdapter(::root,false);adapter.probe();assertEquals("wlan0",adapter.device().name)
    }
    @Test fun unplugNeverFallsBackToInternal() {
        val adapter=NativeWifiAdapter(::root,true);adapter.probe();attached=false
        assertThrows(IllegalStateException::class.java) { adapter.device() }
    }
    @Test fun reusedInterfaceNameWithDifferentPhyIsRejected() {
        val adapter=NativeWifiAdapter(::root,true);adapter.probe();phy="phy3"
        assertThrows(IllegalStateException::class.java) { adapter.device() }
    }
    @Test fun absentUsbFailsAtProbe() {
        attached=false;assertThrows(IllegalStateException::class.java) { NativeWifiAdapter(::root,true).probe() }
    }
    @Test fun unsafeSysfsPathIsRejected() {
        usbPath="/sys/devices/usb';false";assertThrows(IllegalStateException::class.java) { NativeWifiAdapter(::root,true).probe() }
    }
    @Test fun parsesBothBandsAndHiddenSsid() {
        val rows=NativeIwScan.parse("BSS 02:11:22:33:44:55(on wlan1)\n\tfreq: 2412\n\tsignal: -51.25 dBm\n\tSSID: Test [Guest]\n\tRSN:\nBSS 02:11:22:33:44:66(on wlan1)\n\tfreq: 5180\n\tsignal: -62.00 dBm\n\tSSID: \n\tWPS:\n")
        assertEquals(2,rows.size);assertEquals("Test [Guest]",rows[0].ssid);assertEquals(1,rows[0].channel)
        assertEquals(-51,rows[0].rssi);assertEquals(36,rows[1].channel);assertEquals("",rows[1].ssid)
        assertTrue(rows[1].security.contains("[WPS]"))
    }
}
