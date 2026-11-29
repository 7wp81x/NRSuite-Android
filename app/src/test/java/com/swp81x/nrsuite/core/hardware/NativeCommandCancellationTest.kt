package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeCommandCancellationTest {
    @Test fun radioStopCancelsQueuedRadioWorkWithoutCancellingOtherHardware() {
        val policy=NativeCommandCancellation()
        val sniff=policy.ticket("START_SNIFF");val wps=policy.ticket("WPS_PIXIE_ATTEMPT")
        val media=policy.ticket("PHONE_MSC_ATTACH");val nfc=policy.ticket("RFID_SCAN_START")
        assertTrue(policy.onStop("DEAUTH_STOP"));assertTrue(sniff());assertTrue(wps());assertFalse(media());assertFalse(nfc())
        val later=policy.ticket("START_SNIFF");assertFalse(later())
        policy.onStop("STOP_ALL");assertTrue(later());assertTrue(media());assertTrue(nfc())
    }
    @Test fun releaseKeysDoesNotCancelRegistrationAndBleStopsInvalidateOwnQueuedStart() {
        val policy=NativeCommandCancellation()
        val hid=policy.ticket("BLE_START");val scan=policy.ticket("BLE_SCAN_START")
        assertTrue(policy.onStop("BLE_RELEASE_ALL"));assertFalse(hid());assertFalse(scan())
        assertTrue(policy.onStop("BLE_SCAN_STOP"));assertTrue(scan());assertFalse(hid())
        assertTrue(policy.onStop("BLE_STOP"));assertTrue(hid());assertFalse(policy.onStop("STATUS"))
    }
}
