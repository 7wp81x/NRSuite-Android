package com.swp81x.nrsuite.core.audit

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                wordlistUri = "content://nrsuite/wordlists/wpa-top62.txt",
                captureName = "HS_HomeNet.pcap",
                captureUri = "content://nrsuite/captures/HS_HomeNet.pcap",
                resultPassword = "password123",
                resultPin = "12345670",
                resultSource = "WPA/WPA2 cracker",
                evilTwinCredentials = 2,
                evilTwinCandidates = listOf(
                    WifiAutoAuditPasswordCandidate(
                        password = "candidate-one",
                        validated = false,
                        status = "incorrect",
                    ),
                    WifiAutoAuditPasswordCandidate(
                        password = "password123",
                        validated = true,
                        status = "correct",
                    ),
                ),
                portalTemplateName = "portal.html",
                targetRssi = -48,
                targetSecurity = "WPA2",
                targetWps = true,
                targetVendor = "Example Networks",
                stages = listOf(
                    WifiAutoAuditStageRecord(
                        stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                        status = WifiAutoAuditStageStatus.SUCCEEDED,
                        startedAt = 1_700_000_000_000L,
                        endedAt = 1_700_000_020_000L,
                    ),
                    WifiAutoAuditStageRecord(
                        stage = WifiAutoAuditStage.WPA_CRACKER,
                        status = WifiAutoAuditStageStatus.SUCCEEDED,
                        startedAt = 1_700_000_020_000L,
                        endedAt = 1_700_000_100_000L,
                    ),
                ),
            )
            store.save(listOf(session))
            assertEquals(listOf(session), store.load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun reportIncludesArtifactsAndTimeline() {
        val session = WifiAutoAuditSession(
            id = "audit-2",
            ssid = "LabNet",
            bssid = "11:22:33:44:55:66",
            channel = 11,
            startedAt = 1_700_000_000_000L,
            endedAt = 1_700_000_060_000L,
            status = WifiAutoAuditSessionStatus.COMPLETED,
            wordlistName = "lab.txt",
            captureName = "audit.pcap",
            captureUri = "content://nrsuite/captures/audit.pcap",
            resultPin = "87654321",
            resultSource = "Evil Twin",
            evilTwinCredentials = 1,
            evilTwinCandidates = listOf(
                WifiAutoAuditPasswordCandidate(
                    password = "not-validated",
                    validated = false,
                    status = "incorrect",
                ),
            ),
            portalTemplateName = "lab-portal.html",
            stages = listOf(
                WifiAutoAuditStageRecord(
                    stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                    status = WifiAutoAuditStageStatus.SUCCEEDED,
                    startedAt = 1_700_000_000_000L,
                    endedAt = 1_700_000_020_000L,
                ),
                WifiAutoAuditStageRecord(
                    stage = WifiAutoAuditStage.WPA_CRACKER,
                    status = WifiAutoAuditStageStatus.FAILED,
                    startedAt = 1_700_000_020_000L,
                    endedAt = 1_700_000_060_000L,
                    message = "Wordlist exhausted without a match.",
                ),
            ),
            message = "Wordlist exhausted without a match.",
        )

        val report = session.toAuditReportJson()
        assertEquals("nrsuite.wifi_auto_audit.report/v1", report.getString("schema"))
        assertEquals("LabNet", report.getJSONObject("target").getString("ssid"))
        assertEquals("audit.pcap", report.getJSONObject("capture").getString("name"))
        assertEquals("87654321", report.getString("resultPin"))
        assertEquals("Evil Twin", report.getString("resultSource"))
        assertEquals(1, report.getInt("evilTwinCredentials"))
        assertEquals(
            "not-validated",
            report.getJSONArray("evilTwinCandidates")
                .getJSONObject(0)
                .getString("password"),
        )
        assertEquals(20_000L, report.getJSONArray("stages").getJSONObject(0).getLong("durationMs"))
        assertTrue(report.toString().contains("Wordlist exhausted without a match."))
    }
}
