package com.swp81x.nrsuite.core.wordlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordlistGeneratorTest {
    @Test
    fun `valid options pass validation`() {
        assertNull(
            WordlistGeneratorOptions(
                tokens = listOf("family", "dog"),
                minLength = 8,
                maxLength = 24,
            ).validationError(),
        )
    }

    @Test
    fun `invalid tokens and limits are rejected`() {
        assertNotNull(WordlistGeneratorOptions(tokens = emptyList()).validationError())
        assertNotNull(
            WordlistGeneratorOptions(tokens = listOf("bad\ntoken")).validationError(),
        )
        assertNotNull(
            WordlistGeneratorOptions(
                tokens = listOf("family"),
                minLength = 30,
                maxLength = 20,
            ).validationError(),
        )
        assertNotNull(
            WordlistGeneratorOptions(
                tokens = listOf("family"),
                maxOutputBytes = WordlistGeneratorOptions.MAX_OUTPUT_BYTES + 1,
            ).validationError(),
        )
    }

    @Test
    fun `saved generator defaults include removable starter tokens`() {
        assertEquals(
            listOf("password", "12345", "secret"),
            SavedWordlistGeneratorConfig().tokens,
        )
    }

    @Test
    fun `common defaults target short alpha first candidates`() {
        val defaults = WordlistGeneratorOptions(tokens = listOf("family", "dog"))
        assertEquals(8, defaults.minLength)
        assertEquals(20, defaults.maxLength)
        assertTrue(defaults.alphaFirst)
        assertTrue(defaults.includeSuffixes)
        assertTrue(!defaults.caseVariants)
        assertTrue(!defaults.leetVariants)
    }

    @Test
    fun `upper bound grows with variants and remains bounded`() {
        val plain = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("ab", "cd"),
                minLength = 1,
                maxLength = 63,
                caseVariants = false,
                leetVariants = false,
                includeSuffixes = false,
            ),
        )
        assertEquals(4L, plain.upperBound)
        // "ab\n", "cd\n", "abcd\n", "cdab\n"
        assertEquals(16L, plain.estimatedOutputBytes)

        val transformed = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("password", "2026"),
                minLength = 8,
                maxLength = 63,
            ),
        )
        assertTrue(transformed.upperBound > plain.upperBound)
    }

    @Test
    fun `supports the maximum token count and validates custom suffixes`() {
        val maximumTokens = (1..WordlistGeneratorOptions.MAX_TOKENS).map { "token$it" }
        assertNull(
            WordlistGeneratorOptions(
                tokens = maximumTokens,
                minLength = 1,
                maxLength = WordlistGeneratorOptions.MAX_OUTPUT_LENGTH,
                suffixes = listOf("123"),
            ).validationError(),
        )
        assertNotNull(
            WordlistGeneratorOptions(
                tokens = listOf("family"),
                suffixes = emptyList(),
            ).validationError(),
        )
        assertNotNull(
            WordlistGeneratorOptions(
                tokens = listOf("family"),
                suffixes = listOf("bad\nsuffix"),
            ).validationError(),
        )
    }

    @Test
    fun `duplicate tokens and suffixes are normalized before estimation`() {
        val duplicated = WordlistGeneratorOptions(
            tokens = listOf("family", "family", "dog", "family"),
            suffixes = listOf("123", "123", "!"),
            minLength = 1,
            maxLength = 32,
        )
        val normalized = duplicated.normalized()
        assertEquals(listOf("family", "dog"), normalized.tokens)
        assertEquals(listOf("123", "!"), normalized.suffixes)
        assertEquals(
            estimateWordlistGeneration(normalized),
            estimateWordlistGeneration(duplicated),
        )
    }

    @Test
    fun `custom suffix count and bytes contribute to estimate`() {
        val oneSuffix = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("abcd"),
                minLength = 1,
                maxLength = 32,
                suffixes = listOf("123"),
            ),
        )
        val twoSuffixes = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("abcd"),
                minLength = 1,
                maxLength = 32,
                suffixes = listOf("123", "!"),
            ),
        )
        assertTrue(twoSuffixes.upperBound > oneSuffix.upperBound)
        // Base "abcd\n" plus suffix lines "abcd123\n" and "abcd!\n".
        assertEquals(2L, oneSuffix.upperBound)
        assertEquals(13L, oneSuffix.estimatedOutputBytes)
        assertEquals(3L, twoSuffixes.upperBound)
        assertEquals(19L, twoSuffixes.estimatedOutputBytes)
    }

    @Test
    fun `estimate is capped by length filters and excludes impossible full suffix sequences`() {
        val estimate = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("abcd", "toolongfortheconfiguredmax"),
                minLength = 1,
                maxLength = 8,
                includeSuffixes = true,
                suffixes = listOf("123"),
            ),
        )
        // Only ordered subsets containing "abcd" can fit; no full sequence can
        // exist because the second token is longer than maxLength.
        assertEquals(1L, estimate.upperBound)
        assertEquals(5L, estimate.estimatedOutputBytes)
    }
}
