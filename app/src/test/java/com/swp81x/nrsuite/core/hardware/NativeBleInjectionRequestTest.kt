package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeBleInjectionRequestTest {
    private val advertisement = NativeBleInjectionRequest(pdu = "42 0f 01 00 00 00 00 c0 08 09 4e 52 53 2d 4c 41 42")
    private val connection = NativeBleInjectionRequest(mode = "peripheral", pdu = "0100", accessAddress = "11223344",
        crcInit = "123456", channelMap = "1FFFFFFFFF", hopInterval = 24, hopIncrement = 5)
    private fun rejected(request: NativeBleInjectionRequest) = assertTrue(runCatching { request.validated() }.isFailure)

    @Test fun completeAdvertisementNormalizesWithoutChangingPacket() {
        for (channel in 37..39) assertEquals("420F0100000000C008094E52532D4C4142", advertisement.copy(channel = channel).validated().pdu)
    }
    @Test fun malformedOrMismatchedPdusFailBeforeTransmission() {
        for (pdu in listOf("", "420E0100000000C008094E52532D4C4142", "420101", "4206GG0000000000", "420600000000000", "4306000000000000")) rejected(advertisement.copy(pdu = pdu))
    }
    @Test fun packetAndTimingBoundsCannotBeBypassed() {
        for (count in listOf(0, 21, Int.MAX_VALUE)) rejected(advertisement.copy(count = count))
        for (interval in listOf(0, 99, 1001, Int.MAX_VALUE)) rejected(advertisement.copy(intervalMs = interval))
        for (channel in listOf(-1, 0, 36, 40)) rejected(advertisement.copy(channel = channel))
    }
    @Test fun connectionParametersAreRequiredAndNotGuessed() {
        rejected(connection.copy(accessAddress = "")); rejected(connection.copy(accessAddress = "8E89BED6"))
        rejected(connection.copy(crcInit = "")); rejected(connection.copy(channelMap = ""))
        rejected(connection.copy(channelMap = "FFFFFFFFFF")); rejected(connection.copy(channelMap = "0000000001"))
        rejected(connection.copy(hopInterval = 5)); rejected(connection.copy(hopIncrement = 17))
    }
    @Test fun bothConnectionDirectionsRetainExplicitParameters() {
        for (mode in listOf("central", "peripheral")) assertEquals(connection.copy(mode = mode), connection.copy(mode = mode).validated())
        rejected(connection.copy(pdu = "0000")); rejected(connection.copy(pdu = "E100"))
    }
    @Test fun delayedStopCannotCancelAnotherInjectionOwner() {
        val cancellation = NativeCommandCancellation()
        val old = cancellation.ticket("BLE_INJECT_START", "old")
        val current = cancellation.ticket("BLE_INJECT_START", "current")
        cancellation.onStop("BLE_INJECT_STOP", "old")
        assertTrue(old()); assertFalse(current())
    }
    @Test fun unscopedStopAndStopAllCancelQueuedInjection() {
        val cancellation = NativeCommandCancellation()
        val queued = cancellation.ticket("BLE_INJECT_START", "first")
        cancellation.onStop("BLE_INJECT_STOP"); assertTrue(queued())
        val next = cancellation.ticket("BLE_INJECT_START", "second")
        cancellation.onStop("STOP_ALL"); assertTrue(next())
    }
    @Test fun dedicatedWhadAndSnifferDevicesStayOutsideEspRouting() {
        assertTrue(NativeUsbBluetoothSelection.isDedicatedBluetooth(0xc0ff, 0xeeee))
        assertTrue(NativeUsbBluetoothSelection.isDedicatedBluetooth(0x1915, 0x522a))
        assertFalse(NativeUsbBluetoothSelection.isDedicatedBluetooth(0x303a, 0x1001))
        assertFalse(NativeUsbBluetoothSelection.isDedicatedBluetooth(0x2886, 0x0064))
    }
}
