package com.swp81x.nrsuite.core.credentials

import org.junit.Assert.assertEquals
import org.junit.Test

class CredentialDeduplicationTest {
    @Test
    fun `deduplicates matching target and credential across sources`() {
        val newest = session(
            id = "new",
            startedAt = "2026-12-08T12:00:00",
            source = CredentialSource.EVIL_TWIN,
        )
        val olderCracker = session(
            id = "old",
            startedAt = "2026-12-08T11:00:00",
            source = CredentialSource.WPA_CRACKER,
        )
        val olderWps = session(
            id = "old-wps",
            startedAt = "2026-12-08T10:00:00",
            source = CredentialSource.WPS_PIXIE,
        )
        val distinct = session(
            id = "other",
            startedAt = "2026-12-08T09:00:00",
            source = CredentialSource.WPA_CRACKER,
        ).copy(credentials = listOf(credential("different-password", CredentialSource.WPA_CRACKER)))

        val sessions = listOf(newest, olderCracker, olderWps, distinct)
        val hidden = hideDuplicateCredentialSessions(sessions)

        assertEquals(2, hidden.size)
        assertEquals("new", hidden.first().id)
        assertEquals(2, duplicateCredentialSessionCount(sessions))
    }

    @Test
    fun `same target with different passwords is not a duplicate`() {
        val first = session("first", "2026-12-08T12:00:00", CredentialSource.EVIL_TWIN)
        val second = session("second", "2026-12-08T11:00:00", CredentialSource.WPA_CRACKER)
            .copy(credentials = listOf(credential("different-password", CredentialSource.WPA_CRACKER)))

        assertEquals(2, hideDuplicateCredentialSessions(listOf(first, second)).size)
    }

    private fun session(
        id: String,
        startedAt: String,
        source: CredentialSource,
    ): CredentialSession =
        CredentialSession(
            id = id,
            source = source,
            ssid = "TestNetwork",
            bssid = "AA:BB:CC:DD:EE:FF",
            channel = 6,
            startedAt = startedAt,
            endedAt = startedAt,
            pcapPath = null,
            credentials = listOf(credential("correct-horse", source)),
        )

    private fun credential(
        value: String,
        source: CredentialSource,
    ): CapturedCredential =
        CapturedCredential(
            value = value,
            capturedAt = "12:00:00",
            status = CredentialStatus.CORRECT,
            source = source,
        )
}
