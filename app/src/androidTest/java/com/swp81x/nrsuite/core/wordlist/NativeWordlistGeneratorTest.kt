package com.swp81x.nrsuite.core.wordlist

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeWordlistGeneratorTest {
    @Test
    fun generatesDeduplicatedCandidates() {
        assertTrue(NativeWordlistGenerator.isAvailable)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val output = File(context.cacheDir, "native-wordlist-test-${System.nanoTime()}.txt")
        try {
            val result = NativeWordlistGenerator.generate(
                options = WordlistGeneratorOptions(
                    tokens = listOf("ab", "ab"),
                    minLength = 4,
                    maxLength = 8,
                    caseVariants = false,
                    leetVariants = false,
                    includeSuffixes = false,
                    deduplicate = true,
                    maxCandidates = 100,
                ),
                outputPath = output.absolutePath,
            )
            assertEquals(WordlistGeneratorStatus.SUCCESS, result.status)
            assertEquals(1L, result.generated)
            assertEquals(listOf("abab"), output.readLines())
        } finally {
            output.delete()
        }
    }
}
