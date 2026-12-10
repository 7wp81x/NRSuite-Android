package com.swp81x.nrsuite.core.wordlist

/**
 * Bounded native counter for cracker progress denominators.
 *
 * Counting is done in C. Files larger than [MAX_COUNT_BYTES] are deliberately
 * left uncounted so opening a very large wordlist never delays or blocks a
 * cracker start for progress-only work.
 */
internal object NativeWordlistCounter {
    const val MAX_COUNT_BYTES = 10L * 1024L * 1024L

    private val nativeReady: Boolean by lazy {
        runCatching { System.loadLibrary("nrsuitelistcount") }.isSuccess
    }

    val isAvailable: Boolean
        get() = nativeReady

    /**
     * Counts non-empty lines from the start of [fd].
     *
     * Returns null when native code is unavailable, the file exceeds the
     * counting limit, or the descriptor cannot be read.
     */
    fun countCandidates(fd: Int, maxBytes: Long = MAX_COUNT_BYTES): Long? {
        if (!nativeReady || fd < 0 || maxBytes <= 0L) return null
        val count = runCatching { countCandidatesNative(fd, maxBytes) }
            .getOrDefault(-1L)
        return count.takeIf { it >= 0L }
    }

    @Suppress("unused")
    private external fun countCandidatesNative(fd: Int, maxBytes: Long): Long
}
