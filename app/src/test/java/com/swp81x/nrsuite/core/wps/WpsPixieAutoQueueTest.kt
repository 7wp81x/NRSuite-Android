package com.swp81x.nrsuite.core.wps

import com.swp81x.nrsuite.core.wifi.NetworkTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WpsPixieAutoQueueTest {
    private fun target(
        bssid: String,
        rssi: Int,
        wps: Boolean = true,
        security: String = "WPA2-PSK",
    ): NetworkTarget = NetworkTarget(
        ssid = bssid,
        bssid = bssid,
        channel = 6,
        rssi = rssi,
        security = security,
        wps = wps,
    )

    @Test
    fun `rssi cap is inclusive at minus seventy five dbm`() {
        assertTrue(isWpsPixieRssiEligible(-40))
        assertTrue(isWpsPixieRssiEligible(-75))
        assertFalse(isWpsPixieRssiEligible(-76))
        assertFalse(isWpsPixieRssiEligible(-90))
    }

    @Test
    fun `queue is snapshot filtered sorted and marks weaker targets skipped`() {
        val queue = buildWpsPixieAutoQueue(
            listOf(
                target("AA:AA:AA:AA:AA:01", rssi = -82),
                target("AA:AA:AA:AA:AA:02", rssi = -55),
                target("AA:AA:AA:AA:AA:03", rssi = -75),
                target("AA:AA:AA:AA:AA:04", rssi = -90, wps = false),
                target("AA:AA:AA:AA:AA:05", rssi = -60, security = "OPEN"),
            ),
        )

        assertEquals(3, queue.size)
        assertEquals(
            listOf(
                "AA:AA:AA:AA:AA:02",
                "AA:AA:AA:AA:AA:03",
                "AA:AA:AA:AA:AA:01",
            ),
            queue.map { it.target.bssid },
        )
        assertEquals(WpsPixieAutoTargetStatus.QUEUED, queue[0].status)
        assertEquals(WpsPixieAutoTargetStatus.QUEUED, queue[1].status)
        assertEquals(WpsPixieAutoTargetStatus.SKIPPED, queue[2].status)
        assertTrue(queue[2].message.contains("-75 dBm"))
    }

    @Test
    fun `queue keeps one entry per bssid case insensitively`() {
        val queue = buildWpsPixieAutoQueue(
            listOf(
                target("AA:BB:CC:DD:EE:FF", rssi = -50),
                target("aa:bb:cc:dd:ee:ff", rssi = -70),
            ),
        )

        assertEquals(1, queue.size)
        assertEquals(-50, queue.single().target.rssi)
    }
}
