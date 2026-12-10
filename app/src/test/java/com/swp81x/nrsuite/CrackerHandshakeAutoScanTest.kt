package com.swp81x.nrsuite

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrackerHandshakeAutoScanTest {
    @Test
    fun `auto scan runs on first entry and after the stale interval`() {
        assertTrue(
            shouldAutoScanCrackerHandshakes(
                nowMs = 1_000L,
                lastScanAtMs = 0L,
                crackerRunning = false,
                scanRunning = false,
                intervalMs = 60_000L,
            ),
        )
        assertTrue(
            shouldAutoScanCrackerHandshakes(
                nowMs = 61_000L,
                lastScanAtMs = 1_000L,
                crackerRunning = false,
                scanRunning = false,
                intervalMs = 60_000L,
            ),
        )
    }

    @Test
    fun `auto scan is throttled and never overlaps active work`() {
        assertFalse(
            shouldAutoScanCrackerHandshakes(
                nowMs = 30_000L,
                lastScanAtMs = 1_000L,
                crackerRunning = false,
                scanRunning = false,
                intervalMs = 60_000L,
            ),
        )
        assertFalse(
            shouldAutoScanCrackerHandshakes(
                nowMs = 90_000L,
                lastScanAtMs = 1_000L,
                crackerRunning = true,
                scanRunning = false,
                intervalMs = 60_000L,
            ),
        )
        assertFalse(
            shouldAutoScanCrackerHandshakes(
                nowMs = 90_000L,
                lastScanAtMs = 1_000L,
                crackerRunning = false,
                scanRunning = true,
                intervalMs = 60_000L,
            ),
        )
    }
}
