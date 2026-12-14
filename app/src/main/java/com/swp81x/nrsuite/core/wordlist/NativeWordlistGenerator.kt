package com.swp81x.nrsuite.core.wordlist

internal enum class WordlistGeneratorStatus {
    SUCCESS,
    CANCELLED,
    LIMIT_REACHED,
    INVALID_INPUT,
    IO_ERROR,
    BUSY,
    MEMORY_ERROR,
    UNAVAILABLE,
}

internal data class WordlistGeneratorProgress(
    val generated: Long,
    val processed: Long,
    val duplicates: Long,
    val skipped: Long,
    val bytesWritten: Long,
)

internal data class WordlistGeneratorResult(
    val status: WordlistGeneratorStatus,
    val generated: Long,
    val processed: Long,
    val duplicates: Long,
    val skipped: Long,
    val bytesWritten: Long,
)

internal object NativeWordlistGenerator {
    private val nativeReady: Boolean by lazy {
        runCatching { System.loadLibrary("nrsuitelistgen") }.isSuccess
    }

    val isAvailable: Boolean
        get() = nativeReady

    fun generate(
        options: WordlistGeneratorOptions,
        outputPath: String,
        countOnly: Boolean = false,
    ): WordlistGeneratorResult {
        if (!nativeReady) {
            return WordlistGeneratorResult(
                status = WordlistGeneratorStatus.UNAVAILABLE,
                generated = 0,
                processed = 0,
                duplicates = 0,
                skipped = 0,
                bytesWritten = 0,
            )
        }
        val normalized = options.normalized()
        val status = generateNative(
            tokens = normalized.tokens.toTypedArray(),
            minLength = normalized.minLength,
            maxLength = normalized.maxLength,
            caseVariants = normalized.caseVariants,
            leetVariants = normalized.leetVariants,
            suffixes = if (normalized.includeSuffixes) {
                normalized.suffixes.toTypedArray()
            } else {
                emptyArray()
            },
            alphaFirst = normalized.alphaFirst,
            maxOutputBytes = normalized.maxOutputBytes,
            outputPath = outputPath,
            countOnly = countOnly,
        )
        return WordlistGeneratorResult(
            status = statusFromNative(status),
            generated = generatedCountNative(),
            processed = processedCountNative(),
            duplicates = duplicateCountNative(),
            skipped = skippedCountNative(),
            bytesWritten = bytesWrittenNative(),
        )
    }

    fun cancel() {
        if (nativeReady) runCatching { cancelNative() }
    }

    fun progress(): WordlistGeneratorProgress =
        if (!nativeReady) {
            WordlistGeneratorProgress(0, 0, 0, 0, 0)
        } else {
            WordlistGeneratorProgress(
                generated = generatedCountNative(),
                processed = processedCountNative(),
                duplicates = duplicateCountNative(),
                skipped = skippedCountNative(),
                bytesWritten = bytesWrittenNative(),
            )
        }

    private fun statusFromNative(value: Int): WordlistGeneratorStatus = when (value) {
        0 -> WordlistGeneratorStatus.SUCCESS
        1 -> WordlistGeneratorStatus.CANCELLED
        2 -> WordlistGeneratorStatus.INVALID_INPUT
        3 -> WordlistGeneratorStatus.IO_ERROR
        4 -> WordlistGeneratorStatus.BUSY
        5 -> WordlistGeneratorStatus.LIMIT_REACHED
        else -> WordlistGeneratorStatus.MEMORY_ERROR
    }

    @Suppress("unused")
    private external fun generateNative(
        tokens: Array<String>,
        minLength: Int,
        maxLength: Int,
        caseVariants: Boolean,
        leetVariants: Boolean,
        suffixes: Array<String>,
        alphaFirst: Boolean,
        maxOutputBytes: Long,
        outputPath: String,
        countOnly: Boolean,
    ): Int

    @Suppress("unused")
    private external fun cancelNative()

    @Suppress("unused")
    private external fun generatedCountNative(): Long

    @Suppress("unused")
    private external fun processedCountNative(): Long

    @Suppress("unused")
    private external fun duplicateCountNative(): Long

    @Suppress("unused")
    private external fun skippedCountNative(): Long

    @Suppress("unused")
    private external fun bytesWrittenNative(): Long
}
