package com.swp81x.nrsuite.core.wordlist

data class ManagedWordlist(
    val name: String,
    val uri: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

val WORDLIST_FILE_EXTENSIONS = setOf("txt", "lst", "dict", "wordlist", "wl")

fun isWordlistFileName(name: String?): Boolean {
    val extension = name
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.lowercase()
        ?: return false
    return extension in WORDLIST_FILE_EXTENSIONS
}
