package com.swp81x.nrsuite.core.lanscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanTopologyPresentationTest {
    @Test
    fun `caption formatting compacts cidr labels and isolates the prefix`() {
        val compact = lanTopologyCaptionParts("192.168.50.0/24", 3)
        assertEquals("#3 192.168.50", compact.primary)
        assertEquals("/24", compact.suffix)

        val otherPrefix = lanTopologyCaptionParts("10.0.0.0/8", 2)
        assertEquals("#2 10.0.0.0", otherPrefix.primary)
        assertEquals("/8", otherPrefix.suffix)

        val plain = lanTopologyCaptionParts("isolated-target", null)
        assertEquals("isolated-target", plain.primary)
        assertEquals("", plain.suffix)
    }

    @Test
    fun `spoke alpha and label policy respect zoom density and selection`() {
        val overviewDense = lanTopologyHostSpokeAlpha(
            zoom = 1f,
            focused = false,
            selected = false,
            hostCountInGroup = 100,
        )
        val zoomed = lanTopologyHostSpokeAlpha(
            zoom = 2f,
            focused = false,
            selected = false,
            hostCountInGroup = 10,
        )
        val focused = lanTopologyHostSpokeAlpha(
            zoom = 1f,
            focused = true,
            selected = false,
            hostCountInGroup = 100,
        )
        val selected = lanTopologyHostSpokeAlpha(
            zoom = 1f,
            focused = false,
            selected = true,
            hostCountInGroup = 100,
        )
        assertTrue(overviewDense < zoomed)
        assertTrue(zoomed < focused)
        assertTrue(focused < selected)

        assertEquals(
            0f,
            lanTopologyHostLabelAlpha(
                zoom = 1f,
                distanceFromCenterPx = 0f,
                viewportRadiusPx = 100f,
                selected = false,
                focused = false,
            ),
            0.0001f,
        )
        val near = lanTopologyHostLabelAlpha(
            zoom = 2.4f,
            distanceFromCenterPx = 20f,
            viewportRadiusPx = 100f,
            selected = false,
            focused = false,
        )
        val far = lanTopologyHostLabelAlpha(
            zoom = 2.4f,
            distanceFromCenterPx = 110f,
            viewportRadiusPx = 100f,
            selected = false,
            focused = false,
        )
        assertTrue(near > far)
        assertEquals(
            1f,
            lanTopologyHostLabelAlpha(
                zoom = 1f,
                distanceFromCenterPx = 200f,
                viewportRadiusPx = 100f,
                selected = true,
                focused = false,
            ),
            0.0001f,
        )
        assertEquals(
            1f,
            lanTopologyHostLabelAlpha(
                zoom = 1f,
                distanceFromCenterPx = 200f,
                viewportRadiusPx = 100f,
                selected = false,
                focused = true,
            ),
            0.0001f,
        )
    }

    @Test
    fun `subnet prefix helper extracts only the cidr suffix`() {
        assertEquals("/24", lanSubnetPrefixLabel("192.168.50.0/24"))
        assertEquals("/16", lanSubnetPrefixLabel("10.0.0.0/16"))
        assertEquals("", lanSubnetPrefixLabel("LAN"))
        assertEquals("", lanSubnetPrefixLabel("192.168.50.10"))
    }

    @Test
    fun `service satellites are deterministic and fit on concentric rings`() {
        val ports = listOf(22, 80, 443, 554, 8080, 9100, 3389, 445).sorted()
        val satellites = lanTopologyServiceSatellitePositions(
            hostX = 0.5f,
            hostY = 0.5f,
            ports = ports,
        )
        assertEquals(ports.size, satellites.size)
        assertEquals(ports, satellites.map { it.port })
        assertEquals(
            satellites,
            lanTopologyServiceSatellitePositions(0.5f, 0.5f, ports),
        )
        satellites.forEach { satellite ->
            val distance = kotlin.math.hypot(
                satellite.x - 0.5f,
                satellite.y - 0.5f,
            )
            assertTrue(distance > 0.04f)
        }
    }
}
