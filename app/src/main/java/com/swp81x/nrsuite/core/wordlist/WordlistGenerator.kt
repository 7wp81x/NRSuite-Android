package com.swp81x.nrsuite.core.wordlist

import java.nio.charset.StandardCharsets
import kotlin.math.min

data class WordlistGeneratorOptions(
    val tokens: List<String>,
    val minLength: Int = 8,
    val maxLength: Int = 20,
    val caseVariants: Boolean = false,
    val leetVariants: Boolean = false,
    val includeSuffixes: Boolean = true,
    val suffixes: List<String> = DEFAULT_SUFFIXES,
    val alphaFirst: Boolean = true,
    val maxOutputBytes: Long = DEFAULT_MAX_OUTPUT_BYTES,
) {
    fun normalized(): WordlistGeneratorOptions = copy(
        tokens = tokens.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        suffixes = suffixes.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
    )

    fun validationError(): String? {
        if (tokens.isEmpty()) return "Add at least one token."
        if (tokens.size > MAX_TOKENS) return "Use at most $MAX_TOKENS tokens."
        if (tokens.any { it.isBlank() }) return "Tokens cannot be blank."
        if (tokens.any { it.length > MAX_TOKEN_LENGTH }) {
            return "Tokens must be $MAX_TOKEN_LENGTH characters or fewer."
        }
        if (tokens.any { it.contains('\n') || it.contains('\r') }) {
            return "Tokens cannot contain line breaks."
        }
        if (includeSuffixes) {
            if (suffixes.isEmpty()) return "Add at least one suffix or disable common suffixes."
            if (suffixes.size > MAX_SUFFIXES) {
                return "Use at most $MAX_SUFFIXES suffixes."
            }
            if (suffixes.any { it.isBlank() }) return "Suffixes cannot be blank."
            if (suffixes.any { it.length > MAX_SUFFIX_LENGTH }) {
                return "Suffixes must be $MAX_SUFFIX_LENGTH characters or fewer."
            }
            if (suffixes.any { it.contains('\n') || it.contains('\r') }) {
                return "Suffixes cannot contain line breaks."
            }
        }
        if (minLength !in 1..MAX_OUTPUT_LENGTH) {
            return "Minimum length must be between 1 and $MAX_OUTPUT_LENGTH."
        }
        if (maxLength !in minLength..MAX_OUTPUT_LENGTH) {
            return "Maximum length must be between the minimum and $MAX_OUTPUT_LENGTH."
        }
        if (maxOutputBytes !in 1..MAX_OUTPUT_BYTES) {
            return "Output size must be between 1 byte and ${MAX_OUTPUT_BYTES / (1024 * 1024)} MB."
        }
        return null
    }

    companion object {
        const val MAX_TOKENS = 64
        const val MAX_TOKEN_LENGTH = 128
        const val MAX_SUFFIX_LENGTH = 32
        const val MAX_SUFFIXES = 64
        const val MAX_OUTPUT_LENGTH = 1024
        const val MAX_OUTPUT_BYTES = 500L * 1024L * 1024L
        const val DEFAULT_MAX_OUTPUT_BYTES = MAX_OUTPUT_BYTES

        val DEFAULT_SUFFIXES = listOf(
            "!", "@", "#", "123", "1234", "12345", "01", "007",
            "2020", "2021", "2022", "2023", "2024", "2025", "2026",
            "!!", "99", "01!",
        )
    }
}

data class WordlistGeneratorEstimate(
    val upperBound: Long,
    val estimatedOutputBytes: Long,
    val exceedsLimit: Boolean,
)

/**
 * Conservative raw-traversal estimate. It counts token/variant sequences before
 * length and alpha-first filtering, and before output-level deduplication.
 */
fun estimateWordlistGeneration(options: WordlistGeneratorOptions): WordlistGeneratorEstimate {
    val normalized = options.normalized()
    if (normalized.tokens.isEmpty()) {
        return WordlistGeneratorEstimate(0L, 0L, false)
    }

    val variantCounts = normalized.tokens.map { token ->
        estimatedTokenVariants(token, normalized)
    }
    val elementary = LongArray(variantCounts.size + 1).also { it[0] = 1L }
    for (variantCount in variantCounts) {
        for (size in variantCounts.size downTo 1) {
            elementary[size] = safeAdd(
                elementary[size],
                safeMultiply(variantCount, elementary[size - 1]),
            )
        }
    }

    // Base candidates include every ordered prefix of every length.
    var baseCandidates = 0L
    for (size in 1..variantCounts.size) {
        baseCandidates = safeAdd(
            baseCandidates,
            safeMultiply(factorial(size), elementary[size]),
        )
    }

    // Suffix variants are emitted only for complete token sequences.
    val fullSequences = safeMultiply(
        factorial(variantCounts.size),
        elementary[variantCounts.size],
    )
    val suffixCount = if (normalized.includeSuffixes) normalized.suffixes.size.toLong() else 0L
    val upperBound = safeAdd(
        baseCandidates,
        safeMultiply(fullSequences, suffixCount),
    )
    val estimatedOutputBytes = safeMultiply(
        upperBound,
        normalized.maxLength.toLong() + 1L,
    )
    return WordlistGeneratorEstimate(
        upperBound = upperBound,
        estimatedOutputBytes = estimatedOutputBytes,
        exceedsLimit = estimatedOutputBytes > normalized.maxOutputBytes,
    )
}

private fun estimatedTokenVariants(token: String, options: WordlistGeneratorOptions): Long {
    val caseCount = if (options.caseVariants) {
        buildSet {
            add(token)
            add(token.lowercase())
            add(token.uppercase())
            if (token.isNotEmpty()) {
                add(token.lowercase().replaceFirstChar { it.uppercase() })
                add(token.uppercase().replaceFirstChar { it.lowercase() })
            }
        }.size.toLong()
    } else {
        1L
    }
    if (!options.leetVariants) return caseCount
    val leetPositions = token.takeWhileLeetPositions().coerceAtMost(8)
    return safeMultiply(caseCount, 1L shl leetPositions)
}

private fun String.takeWhileLeetPositions(): Int =
    count { it.lowercaseChar() in setOf('a', 'e', 'i', 'o', 's') }

private fun factorial(value: Int): Long {
    var result = 1L
    for (i in 2..value) result = safeMultiply(result, i.toLong())
    return result
}

private fun safeAdd(left: Long, right: Long): Long {
    if (left == Long.MAX_VALUE || right == Long.MAX_VALUE) return Long.MAX_VALUE
    if (left > Long.MAX_VALUE - right) return Long.MAX_VALUE
    return left + right
}

private fun safeMultiply(left: Long, right: Long): Long {
    if (left == 0L || right == 0L) return 0L
    if (left > Long.MAX_VALUE / right) return Long.MAX_VALUE
    return left * right
}
