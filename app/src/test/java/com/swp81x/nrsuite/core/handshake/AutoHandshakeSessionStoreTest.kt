package com.swp81x.nrsuite.core.handshake

import com.swp81x.nrsuite.core.wifi.NetworkTarget
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoHandshakeSessionStoreTest {

    @Test
    fun `capture files use requested BSSID format and sane defaults`() {
        val root = Files.createTempDirectory("nrsuite-auto-handshake").toFile()
        val store = AutoHandshakeSessionStore(root)

        val finalFile = store.captureFile("aa:bb:cc:dd:ee:ff")
        val partialFile = store.partialCaptureFile("aa:bb:cc:dd:ee:ff")

        assertEquals("HS_AABBCCDDEEFF.pcap", finalFile.name)
        assertEquals("HS_AABBCCDDEEFF.pcap.part", partialFile.name)
        assertTrue(store.loadSessions().isEmpty())
        assertEquals(0, store.loadStats().totalCaptures)
        assertEquals("PMKID_AABBCCDDEEFF.pcap", store.pmkidCaptureFile("aa:bb:cc:dd:ee:ff").name)
    }

    @Test
    fun `PMKID-first config and target capture metadata round trip`() {
        val root = Files.createTempDirectory("nrsuite-auto-handshake-pmkid").toFile()
        try {
            val store = AutoHandshakeSessionStore(root)
            val target = AutoHandshakeTarget(
                target = NetworkTarget(
                    ssid = "LabNetwork",
                    bssid = "AA:BB:CC:DD:EE:FF",
                    channel = 6,
                    rssi = -42,
                    security = "WPA2-PSK",
                ),
                status = AutoHandshakeTargetStatus.CAPTURED,
                captureKind = AutoHandshakeCaptureKind.PMKID,
                pmkidStatus = AutoHandshakePmkidStatus.VULNERABLE,
                pmkidHex = "00112233445566778899aabbccddeeff",
                attempts = listOf(
                    AutoHandshakeAttempt(
                        id = "attempt-1",
                        startedAtMs = 100L,
                        endedAtMs = 200L,
                        channel = 6,
                        bssid = "AA:BB:CC:DD:EE:FF",
                        valid = true,
                        captureKind = AutoHandshakeCaptureKind.PMKID,
                        pmkidStatus = AutoHandshakePmkidStatus.VULNERABLE,
                        pmkidHex = "00112233445566778899aabbccddeeff",
                    ),
                ),
            )
            val session = AutoHandshakeSession(
                id = "session-1",
                createdAt = "2026-12-20 10:00:00",
                updatedAt = "2026-12-20 10:01:00",
                config = AutoHandshakeConfig(
                    pmkidFirst = true,
                    pmkidWaitMs = 12_000L,
                ),
                targets = listOf(target),
            )

            store.saveSessions(listOf(session))
            val loaded = store.loadSessions().single()

            assertEquals(true, loaded.config.pmkidFirst)
            assertEquals(12_000L, loaded.config.pmkidWaitMs)
            val loadedTarget = loaded.targets.single()
            assertEquals(AutoHandshakeCaptureKind.PMKID, loadedTarget.captureKind)
            assertEquals(AutoHandshakePmkidStatus.VULNERABLE, loadedTarget.pmkidStatus)
            assertEquals(target.pmkidHex, loadedTarget.pmkidHex)
            assertEquals(AutoHandshakeCaptureKind.PMKID, loadedTarget.attempts.single().captureKind)
        } finally {
            root.deleteRecursively()
        }
    }
}
