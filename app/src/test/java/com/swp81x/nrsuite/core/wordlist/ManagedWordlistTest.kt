package com.swp81x.nrsuite.core.wordlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagedWordlistTest {
    @Test
    fun `plain text gzip and zip wordlist extensions are accepted`() {
        assertTrue(isWordlistFileName("rockyou.txt"))
        assertTrue(isWordlistFileName("common.lst"))
        assertTrue(isWordlistFileName("custom.dict"))
        assertTrue(isWordlistFileName("names.wordlist"))
        assertTrue(isWordlistFileName("short.WL"))
        assertTrue(isWordlistFileName("rockyou.txt.gz"))
        assertTrue(isWordlistFileName("backup.gzip"))
        assertTrue(isWordlistFileName("archive.zip"))

        assertFalse(isWordlistFileName("capture.pcap"))
        assertFalse(isWordlistFileName("handshake.22000"))
        assertFalse(isWordlistFileName("image.png"))
        assertFalse(isWordlistFileName(null))
    }

    @Test
    fun `wordlist MIME types match stored compression`() {
        assertEquals("text/plain", wordlistMimeType("rockyou.txt"))
        assertEquals("application/gzip", wordlistMimeType("rockyou.txt.gz"))
        assertEquals("application/gzip", wordlistMimeType("rockyou.gzip"))
        assertEquals("application/zip", wordlistMimeType("rockyou.zip"))
    }
}
