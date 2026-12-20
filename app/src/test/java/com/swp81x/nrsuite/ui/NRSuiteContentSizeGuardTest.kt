package com.swp81x.nrsuite.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard for the startup VerifyError caused by an oversized
 * NRSuiteContent composable. Feature screens must live in their own route
 * composables rather than accumulating state in the navigation shell.
 */
class NRSuiteContentSizeGuardTest {
    @Test
    fun nRSuiteContentStaysAThinNavigationShell() {
        val source = File("src/main/java/com/swp81x/nrsuite/ui/NRSuiteContent.kt")
        assertTrue("NRSuiteContent.kt should exist at ${source.absolutePath}", source.isFile)
        val text = source.readText()

        val functionStart = text.indexOf("internal fun NRSuiteContent(viewModel: MainViewModel)")
        assertTrue("NRSuiteContent() declaration should exist", functionStart >= 0)
        val functionEnd = text.indexOf(
            "@OptIn(ExperimentalMaterial3Api::class)\n@Composable\ninternal fun NRSuiteTopBar",
            functionStart,
        )
        assertTrue("NRSuiteContent() should end before NRSuiteTopBar", functionEnd > functionStart)

        val functionText = text.substring(functionStart, functionEnd)
        val functionLines = functionText.lines().size
        val collectCalls = Regex("""\bcollectAsState\(\)""").findAll(functionText).count()

        assertTrue(
            "NRSuiteContent() grew to $functionLines lines; keep it under 500 lines and extract routes.",
            functionLines <= 500,
        )
        assertTrue(
            "NRSuiteContent() grew to $collectCalls collectAsState() calls; route composables must own their state.",
            collectCalls <= 20,
        )
        assertTrue(
            "NRSuiteContent.kt grew to ${text.lines().size} lines; keep navigation shell and bars compact.",
            text.lines().size <= 800,
        )
    }
}
