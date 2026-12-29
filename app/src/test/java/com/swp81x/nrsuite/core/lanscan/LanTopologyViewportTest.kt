package com.swp81x.nrsuite.core.lanscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LanTopologyViewportTest {
    @Test
    fun `fit viewport maps all layout coordinates inside the canvas`() {
        val viewport = LanTopologyViewport()
        val topLeft = viewport.worldToScreen(0f, 0f, 300f, 200f)
        val bottomRight = viewport.worldToScreen(1f, 1f, 300f, 200f)
        assertEquals(58f, topLeft.x, 0.01f)
        assertEquals(8f, topLeft.y, 0.01f)
        assertEquals(242f, bottomRight.x, 0.01f)
        assertEquals(192f, bottomRight.y, 0.01f)
    }

    @Test
    fun `screen to world inverts world to screen`() {
        val viewport = LanTopologyViewport(zoom = 2.5f, panX = 22f, panY = -14f)
        val screen = viewport.worldToScreen(0.37f, 0.64f, 360f, 260f)
        val world = viewport.screenToWorld(screen.x, screen.y, 360f, 260f)
        assertEquals(0.37f, world.x, 0.0001f)
        assertEquals(0.64f, world.y, 0.0001f)
    }

    @Test
    fun `zoom around focus keeps the focused world point under the focus`() {
        val initial = LanTopologyViewport()
        val focusX = 240f
        val focusY = 150f
        val before = initial.screenToWorld(focusX, focusY, 360f, 260f)
        val zoomed = initial.zoomedAround(2f, focusX, focusY, 360f, 260f)
        val after = zoomed.worldToScreen(before.x, before.y, 360f, 260f)
        assertEquals(2f, zoomed.zoom, 0.0001f)
        assertEquals(focusX, after.x, 0.01f)
        assertEquals(focusY, after.y, 0.01f)
    }

    @Test
    fun `zoom clamps to configured bounds and pan translates pixels`() {
        val viewport = LanTopologyViewport()
        val maxed = viewport.zoomedAround(99f, 150f, 100f, 300f, 200f)
        assertEquals(LAN_TOPOLOGY_MAX_ZOOM, maxed.zoom, 0.0001f)
        val minimized = maxed.zoomedAround(0.001f, 150f, 100f, 300f, 200f)
        assertEquals(LAN_TOPOLOGY_MIN_ZOOM, minimized.zoom, 0.0001f)
        val panned = viewport.panBy(12f, -8f)
        assertEquals(12f, panned.panX, 0.0001f)
        assertEquals(-8f, panned.panY, 0.0001f)
        assertEquals(LanTopologyViewport(), panned.fit())
    }

    @Test
    fun `hit test finds nearest host and excludes the phone`() {
        val layout = LanTopologyLayout(
            nodes = listOf(
                LanTopologyNode(
                    id = "phone",
                    label = "Phone",
                    subtitle = "Phone",
                    role = LanHostRole.PHONE,
                    isPhone = true,
                    x = 0.5f,
                    y = 0.9f,
                ),
                LanTopologyNode(
                    id = "host-1",
                    hostIp = "192.168.1.10",
                    label = "192.168.1.10",
                    subtitle = "Server",
                    role = LanHostRole.SERVER,
                    x = 0.2f,
                    y = 0.2f,
                ),
                LanTopologyNode(
                    id = "host-2",
                    hostIp = "192.168.1.11",
                    label = "192.168.1.11",
                    subtitle = "Printer",
                    role = LanHostRole.PRINTER,
                    x = 0.8f,
                    y = 0.2f,
                ),
            ),
            edges = emptyList(),
        )
        assertNull(findLanTopologyNode(layout, 0.5f, 0.9f, 0.06f))
        assertEquals("192.168.1.10", findLanTopologyNode(layout, 0.21f, 0.21f, 0.06f)?.hostIp)
        assertEquals("192.168.1.11", findLanTopologyNode(layout, 0.79f, 0.19f, 0.06f)?.hostIp)
        assertNotNull(findLanTopologyNode(layout, 0.5f, 0.5f, 0.45f))
        assertNull(findLanTopologyNode(layout, 0.5f, 0.5f, 0.1f))
    }
    @Test
    fun `focus viewport centers selected world point at requested zoom`() {
        val viewport = LanTopologyViewport().focusedOn(
            worldX = 0.25f,
            worldY = 0.75f,
            targetZoom = 2.4f,
            width = 360f,
            height = 260f,
        )
        val screen = viewport.worldToScreen(0.25f, 0.75f, 360f, 260f)
        assertEquals(2.4f, viewport.zoom, 0.0001f)
        assertEquals(180f, screen.x, 0.01f)
        assertEquals(130f, screen.y, 0.01f)
    }

}
