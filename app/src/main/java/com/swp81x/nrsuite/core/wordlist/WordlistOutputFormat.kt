package com.swp81x.nrsuite.core.wordlist

import java.io.File
import java.io.IOException
import java.util.zip.GZIPOutputStream

enum class WordlistOutputFormat(
    val label: String,
    val suffix: String,
    val mimeType: String,
) {
    PLAIN_TEXT("Plain .txt", ".txt", "text/plain"),
    GZIP("GZIP .txt.gz", ".txt.gz", "application/gzip"),
}

fun normalizeWordlistOutputName(
    rawName: String,
    format: WordlistOutputFormat,
): String {
    var base = rawName.trim()
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim('.', ' ')
        .ifBlank { "nrsuite-wordlist" }
    base = base
        .removeSuffix(".txt.gz")
        .removeSuffix(".txt")
        .removeSuffix(".gzip")
        .removeSuffix(".gz")
        .removeSuffix(".zip")
        .trim()
        .ifBlank { "nrsuite-wordlist" }
    return "$base${format.suffix}"
}

fun gzipWordlistFile(source: File, target: File) {
    if (!source.isFile || source.length() <= 0L) {
        throw IOException("Generated wordlist is empty.")
    }
    target.parentFile?.mkdirs()
    runCatching {
        source.inputStream().use { input ->
            GZIPOutputStream(target.outputStream().buffered(), 64 * 1024).use { gzip ->
                input.copyTo(gzip, 256 * 1024)
            }
        }
    }.getOrElse { error ->
        runCatching { target.delete() }
        throw error
    }
}
