package com.swp81x.nrsuite.core.wordlist

import java.nio.charset.StandardCharsets
import kotlin.math.min

data class WordlistGeneratorOptions(
    val tokens: List<String>,
    val separator: String = "",
    val minLength: Int = 8,
    val maxLength: Int = 63,
    val caseVariants: Boolean = true,
    val leetVariants: Boolean = false,
    val includeSuffixes: Boolean = true,
    val alphaFirst: Boolean = false,
    val deduplicate: Boolean = true,
    val maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
) {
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
        if (separator.length > MAX_SEPARATOR_LENGTH) {
            return "Separator must be $MAX_SEPARATOR_LENGTH characters or fewer."
        }
        if (separator.contains('\n') || separator.contains('\r')) {
            return "Separator cannot contain line breaks."
        }
        if (minLength !in 1..MAX_OUTPUT_LENGTH) {
            return "Minimum length must be between 1 and $MAX_OUTPUT_LENGTH."
        }
        if (maxLength !in minLength..MAX_OUTPUT_LENGTH) {
            return "Maximum length must be between the minimum and $MAX_OUTPUT_LENGTH."
        }
        if (maxCandidates !in 1..HARD_MAX_CANDIDATES) {
            return "Candidate limit must be between 1 and $HARD_MAX_CANDIDATES."
        }
        return null
    }

    companion object {
        const val MAX_TOKENS = 8
        const val MAX_TOKEN_LENGTH = 128
        const val MAX_SEPARATOR_LENGTH = 32
        const val MAX_OUTPUT_LENGTH = 1024
        const val DEFAULT_MAX_CANDIDATES = 1_000_000
        const val HARD_MAX_CANDIDATES = 5_000_000
    }
}

data class WordlistGeneratorEstimate(
    val upperBound: Long,
    val exceedsLimit: Boolean,
)

/** Conservative upper bound used for pre-run warnings, not an exact output count. */
fun estimateWordlistGeneration(options: WordlistGeneratorOptions): WordlistGeneratorEstimate {
    if (options.tokens.isEmpty()) return WordlistGeneratorEstimate(0L, false)
    val permutations = factorial(options.tokens.size)
    var variantProduct = 1L
    for (token in options.tokens) {
        variantProduct = safeMultiply(variantProduct, estimatedTokenVariants(token, options))
        if (variantProduct >= Long.MAX_VALUE / 2L) break
    }
    val perPath = options.tokens.size.toLong() +
        if (options.includeSuffixes) SUFFIX_COUNT else 0L
    val upperBound = safeMultiply(safeMultiply(permutations, variantProduct), perPath)
    return WordlistGeneratorEstimate(
        upperBound = upperBound,
        exceedsLimit = upperBound > options.maxCandidates,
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

private fun safeMultiply(left: Long, right: Long): Long {
    if (left == 0L || right == 0L) return 0L
    if (left > Long.MAX_VALUE / right) return Long.MAX_VALUE
    return left * right
}

private const val SUFFIX_COUNT = 19L
