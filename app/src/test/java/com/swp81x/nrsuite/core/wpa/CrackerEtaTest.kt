package com.swp81x.nrsuite.core.wpa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrackerEtaTest {
    @Test
    fun `estimates current and remaining targets`() {
        assertEquals(
            275L,
            estimateCrackerEtaSeconds(
                tested = 500,
                targetFraction = 0.25,
                currentTargetIndex = 0,
                targetCount = 3,
                candidatesPerSecond = 20.0,
            ),
        )
    }

    @Test
    fun `returns null when progress or throughput is unavailable`() {
        assertNull(estimateCrackerEtaSeconds(0, 0.5, 0, 1, 10.0))
        assertNull(estimateCrackerEtaSeconds(100, 0.001, 0, 1, 10.0))
        assertNull(estimateCrackerEtaSeconds(100, 0.5, 0, 1, 0.0))
    }
}
