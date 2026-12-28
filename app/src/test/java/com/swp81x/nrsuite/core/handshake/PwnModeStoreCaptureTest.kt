package com.swp81x.nrsuite.core.handshake

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PwnModeStoreCaptureTest {
    @Test
    fun `PMKID capture metadata round trips`() {
        val dir = Files.createTempDirectory("nrsuite-pwn-capture").toFile()
        try {
            val store = PwnModeStore(dir)
            val entry = CapturedHandshakeEntry(
                bssid = "AA:BB:CC:DD:EE:FF",
                ssid = "LabNetwork",
                channel = 6,
                pcapPath = "/tmp/PMKID_AABBCCDDEEFF.pcap",
                capturedAt = "2026-12-20 12:00:00",
                captureKind = CapturedMaterialKind.PMKID,
                station = "11:22:33:44:55:66",
                pmkidHex = "00112233445566778899aabbccddeeff",
                wpa22000Line = "WPA*01*00112233445566778899aabbccddeeff*" +
                    "AABBCCDDEEFF*112233445566*4c61624e6574776f726b***",
            )

            store.upsertCapture(entry)
            val loaded = store.loadCaptures().single()

            assertEquals(CapturedMaterialKind.PMKID, loaded.captureKind)
            assertEquals(entry.station, loaded.station)
            assertEquals(entry.pmkidHex, loaded.pmkidHex)
            assertEquals(entry.wpa22000Line, loaded.wpa22000Line)
            assertTrue(loaded.displayName.startsWith("PMKID_"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
