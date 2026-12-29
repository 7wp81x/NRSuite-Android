package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_AUTO_MAX_SUBNETS
import com.swp81x.nrsuite.core.lanscan.LanDiscoveredSubnet
import org.junit.Assert.assertEquals
import org.junit.Test

class LanRouteDiscoveryTest {
    @Test
    fun `auto route scan selects at most four private slash 24 candidates`() {
        val candidates = (1..6).map { index ->
            LanDiscoveredSubnet(
                id = "subnet-$index",
                cidr = "192.168.$index.0/24",
                hopIp = "192.168.$index.1",
                hostEstimate = 254,
            )
        }
        val selected = selectRouteCandidatesForScan(candidates)
        assertEquals(LAN_ROUTE_AUTO_MAX_SUBNETS, selected.size)
        assertEquals(listOf("192.168.1.0/24", "192.168.2.0/24", "192.168.3.0/24", "192.168.4.0/24"), selected.map { it.cidr })
    }
}
