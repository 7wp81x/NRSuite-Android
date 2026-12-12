package com.swp81x.nrsuite.core.audit

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class WifiAutoAuditSessionStoreTest {
    @Test
    fun sessionRoundTrips() {
        val dir = Files.createTempDirectory("nrsuite-auto-audit").toFile()
        try {
            val store = WifiAutoAuditSessionStore(File(dir, "sessions.json"))
            val session = WifiAutoAuditSession(
                id = "audit-1",
                ssid = "HomeNet",
                bssid = "AA:BB:CC:DD:EE:FF",
                channel = 6,
                startedAt = 1_700_000_000_000L,
                endedAt = 1_700_000_100_000L,
                status = WifiAutoAuditSessionStatus.COMPLETED,
                wordlistName = "wpa-top62.txt",
                captureName = "HS_HomeNet.pcap",
                resultPassword = "password123",
                stages = listOf(
                    WifiAutoAuditStageRecord(
                        stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                        status = WifiAutoAuditStageStatus.SUCCEEDED,
                    ),
                    WifiAutoAuditStageRecord(
                        stage = WifiAutoAuditStage.WPA_CRACKER,
                        status = WifiAutoAuditStageStatus.SUCCEEDED,
                    ),
                ),
            )
            store.save(listOf(session))
            assertEquals(listOf(session), store.load())
        } finally {
            dir.deleteRecursively()
        }
    }
}
