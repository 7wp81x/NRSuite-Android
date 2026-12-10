package com.swp81x.nrsuite

import org.junit.Assert.assertEquals
import org.junit.Test

class WordlistFileNameTest {
    @Test
    fun `normalizes safe wordlist names and extensions`() {
        assertEquals("my wordlist.txt", safeWordlistName(" my wordlist "))
        assertEquals("a_b_c__.txt", safeWordlistName("a/b:c*?.txt"))
        assertEquals("list.lst", safeWordlistName("list.lst"))
        assertEquals("wordlist.txt", safeWordlistName("   "))
    }
}
