package com.swp81x.nrsuite.core.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureFileNameTest {
    @Test
    fun handshakeNameUsesSsidAndBssidPrefix() {
        assertEquals(
            "HS_Test_Target_AABBCC.pcap",
            targetCaptureFileName("Test Target", "AA:BB:CC:DD:EE:FF", handshake = true),
        )
    }

    @Test
    fun targetedPacketNameUsesCPrefix() {
        assertEquals(
            "C_Lab_AP_112233.pcap",
            targetCaptureFileName("Lab AP", "11:22:33:44:55:66", handshake = false),
        )
    }

    @Test
    fun handshake22000NameIsSanitizedAndPrefixed() {
        assertEquals(
            "HS_Lab_AP_AABBCC.22000",
            targetHandshake22000FileName("Lab AP", "AA:BB:CC:DD:EE:FF"),
        )
    }

    @Test
    fun globalCaptureNameIsTimestamped() {
        assertEquals(
            "nrsuite_capture_123456789.pcap",
            globalCaptureFileName(123456789L),
        )
    }

}
