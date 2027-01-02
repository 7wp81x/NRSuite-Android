package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.lanscan.LanScanProfile
import com.swp81x.nrsuite.core.lanscan.LanScanUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanScannerConfigTest {
    @Test
    fun `scan configuration edits are detected without treating mode as result invalidation`() {
        val state = LanScanUiState(
            subnetCidr = "192.168.1.0/24",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            timeoutMs = 400,
        )
        assertFalse(hasLanScanConfigChanged(state))
        assertTrue(
            hasLanScanConfigChanged(
                state = state,
                profile = LanScanProfile.CUSTOM,
            ),
        )
        assertTrue(
            hasLanScanConfigChanged(
                state = state,
                customPortsInput = "8000-8010",
            ),
        )
        assertTrue(
            hasLanScanConfigChanged(
                state = state,
                subnetCidr = "192.168.2.0/24",
            ),
        )
    }
}
