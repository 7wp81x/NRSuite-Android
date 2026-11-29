package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeUsbBluetoothSelectionTest {
    private fun adapter(backend:String="hci",iface:String="hci1") =
        NativeUsbBluetoothAdapter(backend,iface,"a".repeat(64),"Fixture USB radio")

    @Test fun missingAdapterNeverSelectsAndroidBluetooth() {
        assertThrows(IllegalArgumentException::class.java) { NativeUsbBluetoothSelection.single(emptyList()) }
    }
    @Test fun nordicSnifferIsKeptOutOfEspConnectAndFlashRoutes() {
        assertTrue(NativeUsbBluetoothSelection.isNordicSniffer(0x1915,0x522a))
        assertFalse(NativeUsbBluetoothSelection.isNordicSniffer(0x303a,0x1001))
        assertFalse(NativeUsbBluetoothSelection.isNordicSniffer(0x1915,0x521f))
    }
    @Test fun multipleAdaptersRequireAnExplicitPhysicalChoice() {
        assertThrows(IllegalArgumentException::class.java) { NativeUsbBluetoothSelection.single(listOf(adapter(),adapter(iface="hci2"))) }
    }
    @Test fun hciAndNordicFirmwareUseTheirOwnValidatedInterface() {
        assertEquals("hci1",NativeUsbBluetoothSelection.single(listOf(adapter())).iface)
        assertEquals("nordic_sniffer",NativeUsbBluetoothSelection.single(listOf(adapter("nordic_sniffer","ttyACM0"))).backend)
        assertThrows(IllegalArgumentException::class.java) { adapter("nordic_sniffer","hci1") }
        assertThrows(IllegalArgumentException::class.java) { adapter(iface="hci1;reboot") }
    }
}
