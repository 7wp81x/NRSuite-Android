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
    fun `custom suffix count contributes to estimate`() {
        val oneSuffix = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("abcd"),
                minLength = 1,
                maxLength = 32,
                suffixes = listOf("123"),
            ),
        ).upperBound
        val twoSuffixes = estimateWordlistGeneration(
            WordlistGeneratorOptions(
                tokens = listOf("abcd"),
                minLength = 1,
                maxLength = 32,
                suffixes = listOf("123", "!"),
            ),
        ).upperBound
        assertTrue(twoSuffixes > oneSuffix)
    }
}
