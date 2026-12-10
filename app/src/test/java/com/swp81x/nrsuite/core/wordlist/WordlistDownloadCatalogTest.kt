package com.swp81x.nrsuite.core.wordlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordlistDownloadCatalogTest {
    @Test
    fun `catalog entries are unique pinned https plain text sources`() {
        val sources = CuratedWordlistSources.all
        assertTrue(sources.isNotEmpty())
        assertEquals(sources.size, sources.map { it.id }.toSet().size)
        assertEquals(sources.size, sources.map { it.fileName }.toSet().size)
        sources.forEach { source ->
            assertTrue(source.downloadUrl.startsWith("https://"))
            assertTrue(source.downloadUrl.contains(CuratedWordlistSources.SECLISTS_VERSION))
            assertTrue(source.expectedSizeBytes > 0L)
            assertTrue(source.expectedSizeBytes <= CuratedWordlistSources.MAX_SOURCE_BYTES)
            assertEquals(64, source.expectedSha256.length)
            assertTrue(isWordlistFileName(source.fileName))
            assertNotNull(CuratedWordlistSources.byId(source.id))
        }
    }

    @Test
    fun `download URLs must remain https with a host`() {
        assertTrue(WordlistSourceDownloader.isSecureHttpsUrl("https://example.com/list.txt"))
        assertTrue(!WordlistSourceDownloader.isSecureHttpsUrl("http://example.com/list.txt"))
        assertTrue(!WordlistSourceDownloader.isSecureHttpsUrl("file:///tmp/list.txt"))
        assertTrue(!WordlistSourceDownloader.isSecureHttpsUrl("not a URL"))
    }
}
