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

        /** First-run tokens shown as ordinary removable token pills. */
        val DEFAULT_STARTER_TOKENS = listOf("password", "12345", "secret")
    }
}

data class WordlistGeneratorEstimate(
    val upperBound: Long,
    val estimatedOutputBytes: Long,
    val exceedsLimit: Boolean,
    val saturated: Boolean = false,
) {
    /** Average bytes per line including the trailing newline, when available. */
    val averageLineBytes: Double
        get() = if (upperBound > 0L && estimatedOutputBytes != Long.MAX_VALUE) {
            estimatedOutputBytes.toDouble() / upperBound.toDouble()
        } else {
            0.0
        }
}

/**
 * Fast combinatorial count and byte estimate for filtered token/variant
 * sequences before output-level duplicate-string removal. The generated output
 * contains every ordered non-empty token subset, plus suffix variants for full
 * token sequences. This mirrors the native generator's traversal and line
 * format, so it is normally exact except for duplicate strings formed by
 * different token combinations.
 */
fun estimateWordlistGeneration(options: WordlistGeneratorOptions): WordlistGeneratorEstimate {
    val normalized = options.normalized()
    if (normalized.tokens.isEmpty()) {
        return WordlistGeneratorEstimate(0L, 0L, false, saturated = false)
    }

    val maxLength = normalized.maxLength.coerceAtMost(MAX_LENGTH_BOUND)
    val tokenStats = normalized.tokens
        .filter { it.length <= maxLength }
        .map { token ->
            val stats = tokenVariantStats(token, normalized)
            Triple(token.length, stats.total, if (normalized.alphaFirst) stats.alphaFirst else stats.total)
        }
    if (tokenStats.isEmpty()) {
        return WordlistGeneratorEstimate(0L, 0L, false, saturated = false)
    }

    val tokenCount = tokenStats.size
    val subsetDp = Array(tokenCount + 1) { LongArray(maxLength + 1) }
    subsetDp[0][0] = 1L
    var saturated = false
    tokenStats.forEach { (length, variants, _) ->
        if (length > maxLength) return@forEach
        for (size in tokenCount - 1 downTo 0) {
            for (totalLength in 0..maxLength - length) {
                val baseCount = subsetDp[size][totalLength]
                if (baseCount == 0L) continue
                val updated = safeAdd(
                    subsetDp[size + 1][totalLength + length],
                    safeMultiply(baseCount, variants),
                )
                if (updated == Long.MAX_VALUE) saturated = true
                subsetDp[size + 1][totalLength + length] = updated
            }
        }
    }

    var baseCandidates = 0L
    var baseBytes = 0L
    val factorial = LongArray(tokenCount + 1).also { it[0] = 1L }
    for (index in 1..tokenCount) {
        factorial[index] = safeMultiply(factorial[index - 1], index.toLong())
        if (factorial[index] == Long.MAX_VALUE) saturated = true
    }

    tokenStats.forEachIndexed { firstIndex, first ->
        val firstLength = first.first
        val alphaVariants = first.third
        if (alphaVariants == 0L) return@forEachIndexed
        val variants = first.second
        // Excluding the first token from the weighted subset polynomial:
        // E[k][L] = G[k][L] - variants(first) * E[k-1][L - length(first)]
        val excluded = Array(tokenCount + 1) { LongArray(maxLength + 1) }
        excluded[0][0] = 1L
        for (size in 1..tokenCount) {
            for (totalLength in 0..maxLength) {
                val withoutFirst = if (totalLength >= firstLength) {
                    safeMultiply(variants, excluded[size - 1][totalLength - firstLength])
                } else {
                    0L
                }
                val coefficient = subsetDp[size][totalLength]
                excluded[size][totalLength] = if (coefficient >= withoutFirst) {
                    coefficient - withoutFirst
                } else {
                    // This only happens after saturation; keep the estimate
                    // conservative rather than returning a negative count.
                    saturated = true
                    0L
                }
            }
        }

        for (depth in 1..tokenCount) {
            val restCount = depth - 1
            val minRest = (normalized.minLength - firstLength).coerceAtLeast(0)
            val maxRest = (maxLength - firstLength).coerceAtMost(maxLength)
            if (minRest > maxRest) continue
            var restSequences = 0L
            var restLineBytes = 0L
            for (length in minRest..maxRest) {
                val count = excluded[restCount][length]
                restSequences = safeAdd(restSequences, count)
                restLineBytes = safeAdd(
                    restLineBytes,
                    safeMultiply(count, (firstLength + length + 1).toLong()),
                )
            }
            if (restSequences == 0L) continue
            val contribution = safeMultiply(
                alphaVariants,
                safeMultiply(factorial[restCount], restSequences),
            )
            baseCandidates = safeAdd(baseCandidates, contribution)
            baseBytes = safeAdd(
                baseBytes,
                safeMultiply(
                    alphaVariants,
                    safeMultiply(factorial[restCount], restLineBytes),
                ),
            )
            if (baseCandidates == Long.MAX_VALUE || baseBytes == Long.MAX_VALUE) {
                saturated = true
            }
        }
    }

    val allTokensFit = tokenStats.size == normalized.tokens.size
    val totalTokenLength = tokenStats.sumOf { it.first.toLong() }
    var suffixCandidates = 0L
    var suffixBytes = 0L
    if (allTokensFit && normalized.includeSuffixes) {
        var validSuffixCount = 0L
        var validSuffixBytes = 0L
        normalized.suffixes.forEach { suffix ->
            val lineLength = totalTokenLength + suffix.length.toLong()
            if (lineLength in normalized.minLength.toLong()..maxLength.toLong()) {
                validSuffixCount = safeAdd(validSuffixCount, 1L)
                validSuffixBytes = safeAdd(validSuffixBytes, lineLength + 1L)
            }
        }
        if (validSuffixCount > 0L) {
            var fullSequences = 0L
            tokenStats.forEachIndexed { firstIndex, first ->
                val alphaVariants = first.third
                if (alphaVariants == 0L) return@forEachIndexed
                var otherVariantProduct = 1L
                tokenStats.forEachIndexed { index, other ->
                    if (index != firstIndex) {
                        otherVariantProduct = safeMultiply(otherVariantProduct, other.second)
                    }
                }
                val withoutFirst = safeMultiply(alphaVariants, otherVariantProduct)
                fullSequences = safeAdd(
                    fullSequences,
                    safeMultiply(factorial[tokenCount - 1], withoutFirst),
                )
            }
            suffixCandidates = safeMultiply(fullSequences, validSuffixCount)
            suffixBytes = safeMultiply(fullSequences, validSuffixBytes)
        }
    }

    val upperBound = safeAdd(baseCandidates, suffixCandidates)
    val estimatedOutputBytes = safeAdd(baseBytes, suffixBytes)
    val isSaturated = saturated ||
        upperBound == Long.MAX_VALUE ||
        estimatedOutputBytes == Long.MAX_VALUE
    return WordlistGeneratorEstimate(
        upperBound = if (isSaturated) Long.MAX_VALUE else upperBound,
        estimatedOutputBytes = if (isSaturated) Long.MAX_VALUE else estimatedOutputBytes,
        exceedsLimit = isSaturated || estimatedOutputBytes > normalized.maxOutputBytes,
        saturated = isSaturated,
    )
}

private data class TokenVariantStats(
    val total: Long,
    val alphaFirst: Long,
)

private fun tokenVariantStats(
    token: String,
    options: WordlistGeneratorOptions,
): TokenVariantStats {
    val base = linkedSetOf<String>()
    base += token
    if (options.caseVariants) {
        base += token.map(::asciiLower).joinToString("")
        base += token.map(::asciiUpper).joinToString("")
        if (token.isNotEmpty()) {
            val lower = token.map(::asciiLower).joinToString("")
            val upper = token.map(::asciiUpper).joinToString("")
            base += lower.replaceFirstChar { asciiUpper(it) }
            base += upper.replaceFirstChar { asciiLower(it) }
        }
    }

    val variants = linkedSetOf<String>()
    base.forEach { candidate ->
        if (!options.leetVariants) {
            variants += candidate
        } else {
            variants += leetVariants(candidate)
        }
    }
    return TokenVariantStats(
        total = variants.size.toLong(),
        alphaFirst = variants.count { it.isNotEmpty() && isAsciiAlpha(it[0]) }.toLong(),
    )
}

private fun leetVariants(token: String): List<String> {
    val positions = buildList {
        token.forEachIndexed { index, character ->
            if (leetReplacement(character) != null && size < 8) add(index)
        }
    }
    if (positions.isEmpty()) return listOf(token)
    val variants = linkedSetOf<String>()
    variants += token
    val combinationCount = 1 shl positions.size
    for (mask in 0 until combinationCount) {
        val chars = token.toCharArray()
        positions.forEachIndexed { bit, index ->
            if (mask and (1 shl bit) != 0) {
                leetReplacement(chars[index])?.let { chars[index] = it }
            }
        }
        variants += String(chars)
    }
    return variants.toList()
}

private fun leetReplacement(character: Char): Char? = when (character) {
    'a', 'A' -> '4'
    'e', 'E' -> '3'
    'i', 'I' -> '1'
    'o', 'O' -> '0'
    's', 'S' -> '5'
    else -> null
}

private fun asciiLower(character: Char): Char =
    if (character in 'A'..'Z') character + 32 else character

private fun asciiUpper(character: Char): Char =
    if (character in 'a'..'z') character - 32 else character

private fun isAsciiAlpha(character: Char): Boolean =
    character in 'a'..'z' || character in 'A'..'Z'

private fun factorial(value: Int): Long {
    var result = 1L
    for (i in 2..value) result = safeMultiply(result, i.toLong())
    return result
}

private const val MAX_LENGTH_BOUND = 1024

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
