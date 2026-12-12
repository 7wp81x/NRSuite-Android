package com.swp81x.nrsuite.core.ducky

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuckyCatalogInstallStoreTest {
    @Test
    fun installRecordsRoundTrip() {
        val dir = Files.createTempDirectory("nrsuite-ducky-catalog").toFile()
        try {
            val store = DuckyCatalogInstallStore(File(dir, "installed.json"))
            val record = DuckyCatalogInstall(
                payloadId = "windows.system.open-notepad",
                localName = "Open Notepad (2)",
                sha256 = "a".repeat(64),
                catalogVersion = "1.0.0",
                downloadedAt = 1_700_000_000_000L,
                sourceUrl = "https://example.invalid/payload.txt",
            )
            assertTrue(store.save(mapOf(record.payloadId to record)))
            assertEquals(mapOf(record.payloadId to record), store.load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun uniqueNamesAvoidOverwrites() {
        assertEquals("Open Notepad", uniqueDuckyPayloadName("Open Notepad", emptySet()))
        assertEquals(
            "Open Notepad (2)",
            uniqueDuckyPayloadName("Open Notepad", setOf("Open Notepad")),
        )
        assertEquals(
            "Open Notepad (3)",
            uniqueDuckyPayloadName(
                "Open Notepad",
                setOf("Open Notepad", "Open Notepad (2)"),
            ),
        )
    }
}
