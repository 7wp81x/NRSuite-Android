package com.swp81x.nrsuite.core.wordlist

data class ManagedWordlist(
    val name: String,
    val uri: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

val WORDLIST_FILE_EXTENSIONS = setOf(
    "txt",
    "lst",
    "dict",
    "wordlist",
    "wl",
    "gz",
    "gzip",
    "zip",
)

fun isWordlistFileName(name: String?): Boolean {
    val extension = name
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.lowercase()
        ?: return false
    return extension in WORDLIST_FILE_EXTENSIONS
}

fun wordlistMimeType(name: String?): String {
    val lower = name?.lowercase().orEmpty()
    return when {
        lower.endsWith(".gz") || lower.endsWith(".gzip") -> "application/gzip"
        lower.endsWith(".zip") -> "application/zip"
        else -> "text/plain"
    }
}
