package com.swp81x.nrsuite.core.handshake

import org.junit.Assert.assertEquals
import org.junit.Test

class PwnModeCandidateLimitTest {
    @Test
    fun candidateLimitsScaleWithLogicalCores() {
        assertEquals(1_000, PwnModeStore.candidateLimitForCores(4))
        assertEquals(5_000, PwnModeStore.candidateLimitForCores(5))
        assertEquals(5_000, PwnModeStore.candidateLimitForCores(7))
        assertEquals(10_000, PwnModeStore.candidateLimitForCores(8))
        assertEquals(10_000, PwnModeStore.candidateLimitForCores(12))
    }
}
