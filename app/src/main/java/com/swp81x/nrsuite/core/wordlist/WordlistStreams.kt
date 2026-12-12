package com.swp81x.nrsuite.core.wordlist

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

const val MAX_COMPRESSED_WORDLIST_BYTES = 256L * 1024L * 1024L
const val MAX_UNCOMPRESSED_WORDLIST_BYTES = 512L * 1024L * 1024L

enum class WordlistCompression(val label: String) {
    PLAIN("Plain text"),
    GZIP("GZIP"),
    ZIP("ZIP"),
}

data class WordlistReadHandle(
    val reader: BufferedReader,
    val compression: WordlistCompression,
)

/**
 * Detect and open a UTF-8 wordlist stream while preserving the original input
 * for progress accounting. Compression is detected from magic bytes first,
 * then validated against common file extensions when the header is ambiguous.
 */
fun openWordlistReader(
    input: InputStream,
    fileName: String?,
    maxUncompressedBytes: Long = MAX_UNCOMPRESSED_WORDLIST_BYTES,
): WordlistReadHandle {
    val buffered = if (input is BufferedInputStream) input else BufferedInputStream(input, 64 * 1024)
    return try {
        val compression = detectWordlistCompression(buffered, fileName)
        val decodedInput: InputStream = when (compression) {
            WordlistCompression.PLAIN -> buffered
            WordlistCompression.GZIP -> GZIPInputStream(buffered, 64 * 1024)
            WordlistCompression.ZIP -> openSingleEntryZip(buffered)
        }
        val bounded = BoundedInputStream(decodedInput, maxUncompressedBytes)
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        WordlistReadHandle(
            reader = BufferedReader(InputStreamReader(bounded, decoder), 64 * 1024),
            compression = compression,
        )
    } catch (error: Throwable) {
        runCatching { buffered.close() }
        throw error
    }
}

private fun detectWordlistCompression(
    input: BufferedInputStream,
    fileName: String?,
): WordlistCompression {
    input.mark(8)
    val header = ByteArray(8)
    val read = try {
        input.read(header)
    } finally {
        input.reset()
    }
    if (read >= 2 &&
        header[0].toInt() and 0xFF == 0x1F &&
        header[1].toInt() and 0xFF == 0x8B
    ) {
        return WordlistCompression.GZIP
    }
    if (read >= 2 &&
        header[0].toInt() and 0xFF == 0x50 &&
        header[1].toInt() and 0xFF == 0x4B
    ) {
        return WordlistCompression.ZIP
    }

    val lowerName = fileName?.lowercase().orEmpty()
    if (lowerName.endsWith(".gz") || lowerName.endsWith(".gzip")) {
        throw IOException("The selected .gz file is not a valid GZIP wordlist.")
    }
    if (lowerName.endsWith(".zip")) {
        throw IOException("The selected .zip file is not a valid ZIP wordlist.")
    }
    return WordlistCompression.PLAIN
}

private fun openSingleEntryZip(input: InputStream): InputStream {
    val zip = ZipInputStream(input, Charsets.UTF_8)
    var entry = zip.nextEntry
    while (entry != null && entry.isDirectory) {
        entry = zip.nextEntry
    }
    if (entry == null) throw IOException("The ZIP wordlist contains no files.")
    return SingleEntryZipInputStream(zip, entry)
}

private class SingleEntryZipInputStream(
    private val zip: ZipInputStream,
    private val firstEntry: ZipEntry,
) : InputStream() {
    private var checkedForExtraEntries = false

    override fun read(): Int {
        val value = zip.read()
        if (value < 0) checkNoAdditionalEntries()
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = zip.read(buffer, offset, length)
        if (read < 0) checkNoAdditionalEntries()
        return read
    }

    override fun close() {
        zip.close()
    }

    private fun checkNoAdditionalEntries() {
        if (checkedForExtraEntries) return
        checkedForExtraEntries = true
        val next = zip.nextEntry
        if (next != null) {
            if (next.isDirectory) {
                var candidate = zip.nextEntry
                while (candidate != null && candidate.isDirectory) {
                    candidate = zip.nextEntry
                }
                if (candidate == null) return
            }
            throw IOException(
                "ZIP wordlists must contain exactly one file entry " +
                    "(found '${firstEntry.name}' and an additional entry).",
            )
        }
    }
}

private class BoundedInputStream(
    input: InputStream,
    private val maxBytes: Long,
) : FilterInputStream(input) {
    private var count = 0L

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) account(1L)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = super.read(buffer, offset, length)
        if (read > 0) account(read.toLong())
        return read
    }

    override fun skip(byteCount: Long): Long {
        val skipped = super.skip(byteCount)
        if (skipped > 0L) account(skipped)
        return skipped
    }

    private fun account(bytes: Long) {
        count += bytes
        if (count > maxBytes) {
            throw IOException(
                "The decompressed wordlist exceeds the ${maxBytes / (1024L * 1024L)} MB limit.",
            )
        }
    }
}
