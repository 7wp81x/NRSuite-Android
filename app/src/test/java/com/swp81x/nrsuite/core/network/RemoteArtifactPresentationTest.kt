package com.swp81x.nrsuite.core.network

import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteArtifactPresentationTest {
    private val validPmkid = CapturedPmkid(
        pmkidHex = "00112233445566778899aabbccddeeff",
        bssid = "AA:BB:CC:DD:EE:FF",
        station = "11:22:33:44:55:66",
        ssid = "Lab AP",
        source = "remote",
    )

    @Test
    fun `capture ready without artifact allows download`() {
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.HANDSHAKE,
            artifact = null,
            fileExists = false,
            captureReady = true,
            sessionId = 9L,
            downloading = false,
        )
        assertEquals(RemoteArtifactFileState.NONE, result.state)
        assertTrue(result.canDownload)
        assertFalse(result.canShare)
        assertFalse(result.isMissing)
    }

    @Test
    fun `saved valid artifact exposes share and cracker actions`() {
        val artifact = RemoteHandshakeArtifact(
            handshakeId = "hs1",
            ssid = "Lab AP",
            bssid = "AA:BB:CC:DD:EE:FF",
            station = "11:22:33:44:55:66",
            fileSize = 2048,
            localPath = "/tmp/handshake.pcap",
            capturedAtMs = 100L,
            valid = true,
        )
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.HANDSHAKE,
            artifact = artifact,
            fileExists = true,
            captureReady = false,
            sessionId = 0L,
            downloading = false,
        )
        assertEquals(RemoteArtifactFileState.SAVED, result.state)
        assertTrue(result.isSaved)
        assertTrue(result.canShare)
        assertTrue(result.canOpenCracker)
        assertFalse(result.showValidationWarning)
        assertEquals("Handshake saved", result.title)
    }

    @Test
    fun `missing local file is distinct and disables share`() {
        val artifact = RemoteHandshakeArtifact(
            handshakeId = "hs1",
            ssid = "Lab AP",
            bssid = "AA:BB:CC:DD:EE:FF",
            station = "",
            fileSize = 2048,
            localPath = "/tmp/missing.pcap",
            capturedAtMs = 100L,
            valid = true,
        )
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.PMKID,
            artifact = artifact,
            fileExists = false,
            captureReady = false,
            sessionId = 0L,
            downloading = false,
        )
        assertEquals(RemoteArtifactFileState.MISSING, result.state)
        assertTrue(result.isMissing)
        assertFalse(result.canShare)
        assertFalse(result.canOpenCracker)
        assertTrue(result.detail.contains("no longer present"))
        assertEquals("PMKID file missing", result.title)
    }

    @Test
    fun `invalid artifact shows validation warning and permits redownload`() {
        val artifact = RemoteHandshakeArtifact(
            handshakeId = "hs1",
            ssid = "Lab AP",
            bssid = "AA:BB:CC:DD:EE:FF",
            station = "",
            fileSize = 512,
            localPath = "/tmp/invalid.pcap",
            capturedAtMs = 100L,
            valid = false,
            validationMessage = "No complete handshake.",
        )
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.HANDSHAKE,
            artifact = artifact,
            fileExists = true,
            captureReady = true,
            sessionId = 12L,
            downloading = false,
        )
        assertTrue(result.showValidationWarning)
        assertEquals("No complete handshake.", result.validationMessage)
        assertTrue(result.canDownload)
        assertFalse(result.canOpenCracker)
    }

    @Test
    fun `valid pmkid artifact can hand off to cracker without pcap file`() {
        val artifact = RemoteHandshakeArtifact(
            handshakeId = "pmkid1",
            ssid = "Lab AP",
            bssid = "AA:BB:CC:DD:EE:FF",
            station = "11:22:33:44:55:66",
            fileSize = 0,
            localPath = "/tmp/pmkid.pcap",
            capturedAtMs = 100L,
            valid = true,
            pmkid = validPmkid,
        )
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.PMKID,
            artifact = artifact,
            fileExists = true,
            captureReady = false,
            sessionId = 0L,
            downloading = false,
            pmkid = validPmkid,
        )
        assertTrue(result.canOpenCracker)
        assertFalse(result.showValidationWarning)
        assertEquals("PMKID saved", result.title)
    }

    @Test
    fun `pmkid material without artifact can still hand off`() {
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.PMKID,
            artifact = null,
            fileExists = false,
            captureReady = false,
            sessionId = 0L,
            downloading = false,
            pmkid = validPmkid,
        )
        assertTrue(result.canOpenCracker)
        assertEquals(RemoteArtifactFileState.NONE, result.state)
    }
    @Test
    fun `saved artifact with a ready remote capture permits force redownload`() {
        val artifact = RemoteHandshakeArtifact(
            handshakeId = "hs2",
            ssid = "Lab AP",
            bssid = "AA:BB:CC:DD:EE:FF",
            station = "",
            fileSize = 1024,
            localPath = "/tmp/existing.pcap",
            capturedAtMs = 100L,
            valid = true,
        )
        val result = resolveRemoteArtifactPresentation(
            kind = RemoteCaptureKind.HANDSHAKE,
            artifact = artifact,
            fileExists = true,
            captureReady = true,
            sessionId = 77L,
            downloading = false,
        )
        assertTrue(result.canDownload)
        assertEquals("Handshake saved", result.title)
    }

}
