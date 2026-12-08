package com.swp81x.nrsuite.core.credentials

import org.junit.Assert.assertEquals
import org.junit.Test

class CredentialDeduplicationTest {
    @Test
    fun `deduplicates matching source ssid bssid and credentials`() {
        val first = session("new", "2026-12-08T12:00:00")
        val duplicate = session("old", "2026-12-08T11:00:00")
        val distinct = session("other", "2026-12-08T10:00:00").copy(
            credentials = listOf(credential("different-password")),
        )

        val hidden = hideDuplicateCredentialSessions(listOf(first, duplicate, distinct))

        assertEquals(2, hidden.size)
        assertEquals("new", hidden.first().id)
        assertEquals(1, duplicateCredentialSessionCount(listOf(first, duplicate, distinct)))
    }

    private fun session(id: String, startedAt: String): CredentialSession =
        CredentialSession(
            id = id,
            source = CredentialSource.WPA_CRACKER,
            ssid = "TestNetwork",
            bssid = "AA:BB:CC:DD:EE:FF",
            channel = 6,
            startedAt = startedAt,
            endedAt = startedAt,
            pcapPath = null,
            credentials = listOf(credential("correct-horse")),
        )

    private fun credential(value: String): CapturedCredential =
        CapturedCredential(
            value = value,
            capturedAt = "12:00:00",
            status = CredentialStatus.CORRECT,
            source = CredentialSource.WPA_CRACKER,
        )
}
