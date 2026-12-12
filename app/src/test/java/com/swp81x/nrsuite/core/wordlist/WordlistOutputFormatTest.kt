package com.swp81x.nrsuite.core.wordlist

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class WordlistOutputFormatTest {
    @Test
    fun outputNamesNormalizeToSelectedFormat() {
        assertEquals(
            "nrsuite-wordlist.txt",
            normalizeWordlistOutputName("nrsuite-wordlist", WordlistOutputFormat.PLAIN_TEXT),
        )
        assertEquals(
            "nrsuite-wordlist.txt.gz",
            normalizeWordlistOutputName("nrsuite-wordlist.txt", WordlistOutputFormat.GZIP),
        )
        assertEquals(
            "my-list.txt",
            normalizeWordlistOutputName("my-list.txt.gz", WordlistOutputFormat.PLAIN_TEXT),
        )
        assertEquals(
            "folder_list.txt.gz",
            normalizeWordlistOutputName("folder/list.txt", WordlistOutputFormat.GZIP),
        )
    }

    @Test
    fun gzipOutputRoundTripsThroughWordlistReader() {
        val dir = Files.createTempDirectory("nrsuite-generator-gzip").toFile()
        try {
            val source = File(dir, "generated.txt").apply {
                writeText("alpha\nbeta\ngamma\n")
            }
            val target = File(dir, "generated.txt.gz")
            gzipWordlistFile(source, target)

            val handle = openWordlistReader(target.inputStream(), target.name)
            assertEquals(WordlistCompression.GZIP, handle.compression)
            assertEquals(listOf("alpha", "beta", "gamma"), handle.reader.readLines())
        } finally {
            dir.deleteRecursively()
        }
    }
}
