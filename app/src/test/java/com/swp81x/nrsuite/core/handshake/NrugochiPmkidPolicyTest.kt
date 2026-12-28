package com.swp81x.nrsuite.core.handshake

import com.swp81x.nrsuite.core.wifi.NetworkTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NrugochiPmkidPolicyTest {

    @Test
    fun `selects strongest compatible targets and caps per channel count`() {
        val targets = listOf(
            target("AA:AA:AA:AA:AA:01", -80),
            target("AA:AA:AA:AA:AA:02", -40),
            target("AA:AA:AA:AA:AA:03", -50),
            target("AA:AA:AA:AA:AA:04", -60),
            target("AA:AA:AA:AA:AA:05", -70),
            target("AA:AA:AA:AA:AA:06", -30, status = AutoHandshakeTargetStatus.CAPTURED),
            target("AA:AA:AA:AA:AA:07", -20, inRange = false),
            target("AA:AA:AA:AA:AA:08", -10, ssid = ""),
            target("AA:AA:AA:AA:AA:09", -5, security = "WPA3-PSK"),
        )

        val selected = selectNrugochiPmkidTargets(targets)

        assertEquals(
            listOf(
                "AA:AA:AA:AA:AA:02",
                "AA:AA:AA:AA:AA:03",
                "AA:AA:AA:AA:AA:04",
                "AA:AA:AA:AA:AA:05",
            ),
            selected.map { it.target.bssid },
        )
        assertTrue(selected.all { it.target.ssid.isNotBlank() })
    }

    @Test
    fun `default config enables PMKID first with an eight second channel window`() {
        val config = AutoHandshakeConfig()

        assertTrue(config.pmkidFirst)
        assertEquals(8_000L, config.pmkidWaitMs)
        assertEquals(4, NRUGOCHI_PMKID_MAX_TARGETS_PER_CHANNEL)
    }

    @Test
    fun `PMKID window clamps delay and exits after definitive grace period`() {
        assertEquals(8_000L, clampNrugochiPmkidWaitMs(0L))
        assertEquals(1_000L, clampNrugochiPmkidWaitMs(250L))
        assertEquals(30_000L, clampNrugochiPmkidWaitMs(99_000L))
        assertEquals(8_000L, clampNrugochiPmkidWaitMs(8_000L))

        assertTrue(!shouldExitNrugochiPmkidWindow(false, 1_000L, 5_000L))
        assertTrue(!shouldExitNrugochiPmkidWindow(true, 1_000L, 1_900L))
        assertTrue(shouldExitNrugochiPmkidWindow(true, 1_000L, 2_000L))
    }

    private fun target(
        bssid: String,
        rssi: Int,
        status: AutoHandshakeTargetStatus = AutoHandshakeTargetStatus.PENDING,
        inRange: Boolean = true,
        ssid: String = "Lab-$bssid",
        security: String = "WPA2-PSK",
    ) = AutoHandshakeTarget(
        target = NetworkTarget(
            ssid = ssid,
            bssid = bssid,
            channel = 6,
            rssi = rssi,
            security = security,
        ),
        status = status,
        inRange = inRange,
    )
}
