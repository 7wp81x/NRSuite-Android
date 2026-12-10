package com.swp81x.nrsuite.core.credentials

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RemoteEvilTwinSessionStoreTest {
    @Test
    fun `remote session candidates and attached handshake round trip`() {
        val directory = Files.createTempDirectory("remote-evil-twin-sessions").toFile()
        try {
            val store = RemoteEvilTwinSessionStore(directory)
            val session = RemoteEvilTwinSession(
                id = "session-1",
                remoteDeviceId = "NR1234567",
                ssid = "Lab WiFi",
                bssid = "AA:BB:CC:DD:EE:FF",
                channel = 6,
                startedAt = "2026-12-10T12:00:00",
                endedAt = "2026-12-10T12:05:00",
                candidates = listOf(
                    CapturedCredential(
                        value = "candidate-password",
                        capturedAt = "12:01:00",
                        status = CredentialStatus.PENDING,
                        source = CredentialSource.EVIL_TWIN,
                        details = mapOf("username" to "admin"),
                    ),
                ),
                state = RemoteEvilTwinSessionState.VERIFIED,
                attachedHandshake = RemoteHandshakeAttachment(
                    reference = "content://handshake.pcap",
                    displayName = "handshake.pcap",
                    source = RemoteHandshakeAttachmentSource.CUSTOM_PCAP,
                    bssid = "AA:BB:CC:DD:EE:FF",
                    ssid = "Lab WiFi",
                    attachedAt = "2026-12-10T12:06:00",
                ),
                lastVerifiedAt = "2026-12-10T12:06:01",
                verificationAttemptCount = 1,
            )
            store.upsert(session)
            val loaded = store.loadSessions().single()
            assertEquals(session.id, loaded.id)
            assertEquals(session.state, loaded.state)
            assertEquals(session.candidates.single().value, loaded.candidates.single().value)
            assertEquals("admin", loaded.candidates.single().details["username"])
            assertNotNull(loaded.attachedHandshake)
            assertEquals(
                RemoteHandshakeAttachmentSource.CUSTOM_PCAP,
                loaded.attachedHandshake?.source,
            )
        } finally {
            directory.deleteRecursively()
        }
    }
}
