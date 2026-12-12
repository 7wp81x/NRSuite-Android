package com.swp81x.nrsuite.core.wordlist

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordlistStreamsTest {
    @Test
    fun plainTextRoundTrips() {
        val handle = openWordlistReader(
            ByteArrayInputStream("password\n123456\n".toByteArray()),
            "words.txt",
        )
        assertEquals(WordlistCompression.PLAIN, handle.compression)
        assertEquals(listOf("password", "123456"), handle.reader.readLines())
    }

    @Test
    fun gzipTextRoundTrips() {
        val compressed = gzip("password\n123456\n".toByteArray())
        val handle = openWordlistReader(ByteArrayInputStream(compressed), "words.txt.gz")
        assertEquals(WordlistCompression.GZIP, handle.compression)
        assertEquals(listOf("password", "123456"), handle.reader.readLines())
    }

    @Test
    fun singleEntryZipTextRoundTrips() {
        val compressed = zip("words.txt", "password\n123456\n".toByteArray())
        val handle = openWordlistReader(ByteArrayInputStream(compressed), "words.zip")
        assertEquals(WordlistCompression.ZIP, handle.compression)
        assertEquals(listOf("password", "123456"), handle.reader.readLines())
    }

    @Test
    fun multiEntryZipIsRejected() {
        val compressed = zip(
            "one.txt", "password\n".toByteArray(),
            "two.txt", "123456\n".toByteArray(),
        )
        val handle = openWordlistReader(ByteArrayInputStream(compressed), "words.zip")
        assertThrows(IOException::class.java) { handle.reader.readLines() }
    }

    @Test
    fun invalidUtf8IsRejected() {
        val handle = openWordlistReader(
            ByteArrayInputStream(byteArrayOf(0xC3.toByte(), 0x28)),
            "words.txt",
        )
        assertThrows(Exception::class.java) { handle.reader.readLine() }
    }

    @Test
    fun uncompressedLimitIsEnforced() {
        val handle = openWordlistReader(
            ByteArrayInputStream("abcdefghij".toByteArray()),
            "words.txt",
            maxUncompressedBytes = 5,
        )
        assertThrows(IOException::class.java) { handle.reader.readLines() }
    }

    @Test
    fun missingCompressionMagicWithCompressedExtensionIsRejected() {
        assertThrows(IOException::class.java) {
            openWordlistReader(ByteArrayInputStream("plain".toByteArray()), "words.gz")
        }
        assertThrows(IOException::class.java) {
            openWordlistReader(ByteArrayInputStream("plain".toByteArray()), "words.zip")
        }
    }

    private fun gzip(bytes: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { it.write(bytes) }
        return output.toByteArray()
    }

    private fun zip(vararg entries: Any): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            var index = 0
            while (index < entries.size) {
                val name = entries[index] as String
                val content = entries[index + 1] as ByteArray
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
                index += 2
            }
        }
        return output.toByteArray()
    }

    private fun assertThrows(expected: Class<out Throwable>, block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            assertTrue(
                "Expected ${expected.simpleName}, got ${error.javaClass.simpleName}",
                expected.isInstance(error),
            )
            return
        }
        throw AssertionError("Expected ${expected.simpleName} to be thrown")
    }
}
