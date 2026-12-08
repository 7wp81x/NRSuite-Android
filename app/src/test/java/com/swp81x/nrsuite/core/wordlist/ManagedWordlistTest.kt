package com.swp81x.nrsuite.core.wordlist

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagedWordlistTest {
    @Test
    fun `only plain text wordlist extensions are accepted`() {
        assertTrue(isWordlistFileName("rockyou.txt"))
        assertTrue(isWordlistFileName("common.lst"))
        assertTrue(isWordlistFileName("custom.dict"))
        assertTrue(isWordlistFileName("names.wordlist"))
        assertTrue(isWordlistFileName("short.WL"))

        assertFalse(isWordlistFileName("capture.pcap"))
        assertFalse(isWordlistFileName("handshake.22000"))
        assertFalse(isWordlistFileName("archive.zip"))
        assertFalse(isWordlistFileName("image.png"))
        assertFalse(isWordlistFileName(null))
    }
}
