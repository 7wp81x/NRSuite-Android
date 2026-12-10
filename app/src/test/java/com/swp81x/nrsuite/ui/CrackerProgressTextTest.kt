package com.swp81x.nrsuite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CrackerProgressTextTest {
    @Test
    fun `shows candidate denominator rate and eta when wordlist was counted`() {
        assertEquals(
            "0/10000 - 3000/s - ETA 2m 6s",
            buildCrackerProgressText(
                tested = 0L,
                wordlistCandidateCount = 10_000L,
                recentSpeed = 3000.0,
                averageSpeed = 1200.0,
                etaSeconds = 126L,
                showEta = true,
            ),
        )
    }

    @Test
    fun `falls back to tested and average when file was not counted`() {
        assertEquals(
            "25 tested - 3000/s - avg 1500/s",
            buildCrackerProgressText(
                tested = 25L,
                wordlistCandidateCount = null,
                recentSpeed = 3000.0,
                averageSpeed = 1500.0,
                etaSeconds = 10L,
                showEta = false,
            ),
        )
    }

    @Test
    fun `hides eta while paused`() {
        assertEquals(
            "25/100 - 50/s",
            buildCrackerProgressText(
                tested = 25L,
                wordlistCandidateCount = 100L,
                recentSpeed = 50.0,
                averageSpeed = 40.0,
                etaSeconds = 2L,
                showEta = false,
            ),
        )
    }
}
