package com.swp81x.nrsuite.core.lanscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `focus viewport centers and frames the focused branch`() {
        val layout = LanTopologyLayout(
            nodes = listOf(
                LanTopologyNode(
                    id = "phone",
                    label = "Phone",
                    subtitle = "Phone",
                    role = LanHostRole.PHONE,
                    isPhone = true,
                    x = 0.5f,
                    y = 0.05f,
                ),
                LanTopologyNode(
                    id = "hop-1",
                    hostIp = "192.168.0.1",
                    label = "192.168.0.1",
                    subtitle = "Gateway",
                    role = LanHostRole.GATEWAY,
                    isGateway = true,
                    isHop = true,
                    hopNumber = 1,
                    x = 0.5f,
                    y = 0.28f,
                    ringRadius = 0.08f,
                ),
                LanTopologyNode(
                    id = "host-a",
                    hostIp = "192.168.0.10",
                    label = "192.168.0.10",
                    subtitle = "Unknown",
                    role = LanHostRole.UNKNOWN,
                    parentNodeId = "hop-1",
                    parentHopIndex = 1,
                    x = 0.44f,
                    y = 0.24f,
                ),
                LanTopologyNode(
                    id = "hop-2",
                    hostIp = "192.168.50.1",
                    label = "192.168.50.1",
                    subtitle = "Router hop",
                    role = LanHostRole.ROUTER,
                    isHop = true,
                    hopNumber = 2,
                    x = 0.5f,
                    y = 0.72f,
                    ringRadius = 0.18f,
                ),
                LanTopologyNode(
                    id = "host-b1",
                    hostIp = "192.168.50.10",
                    label = "192.168.50.10",
                    subtitle = "Camera",
                    role = LanHostRole.CAMERA,
                    parentNodeId = "hop-2",
                    parentHopIndex = 2,
                    x = 0.34f,
                    y = 0.72f,
                ),
                LanTopologyNode(
                    id = "host-b2",
                    hostIp = "192.168.50.11",
                    label = "192.168.50.11",
                    subtitle = "Server",
                    role = LanHostRole.SERVER,
                    parentNodeId = "hop-2",
                    parentHopIndex = 2,
                    x = 0.66f,
                    y = 0.72f,
                ),
            ),
            edges = emptyList(),
            groupLabels = listOf(
                LanTopologyGroupLabel(
                    groupId = "g50",
                    label = "192.168.50.0/24",
                    x = 0.5f,
                    y = 0.52f,
                    parentNodeId = "hop-2",
                    parentHopIndex = 2,
                    radius = 0.18f,
                ),
            ),
        )
        val bounds = lanTopologyFocusBounds(layout, "hop-2")
        assertNotNull(bounds)
        val viewport = focusLanTopologyViewport(layout, "hop-2", 360f, 260f)
        assertNotNull(viewport)
        assertTrue(viewport!!.zoom > 1f)
        val centered = viewport.worldToScreen(bounds!!.centerX, bounds.centerY, 360f, 260f)
        assertEquals(180f, centered.x, 0.5f)
        assertEquals(130f, centered.y, 0.5f)

        val branchIds = lanTopologyBranchNodeIds(layout, "hop-2")
        assertEquals(setOf("hop-2", "host-b1", "host-b2"), branchIds)
        branchIds.forEach { id ->
            val node = layout.nodes.first { it.id == id }
            val screen = viewport.worldToScreen(node.x, node.y, 360f, 260f)
            assertTrue(screen.x in 0f..360f)
            assertTrue(screen.y in 0f..260f)
        }
    }

    @Test
    fun `focus hit testing keeps branch host taps selectable`() {
        val layout = LanTopologyLayout(
            nodes = listOf(
                LanTopologyNode(
                    id = "hop-1",
                    label = "192.168.0.1",
                    subtitle = "Gateway",
                    role = LanHostRole.GATEWAY,
                    isGateway = true,
                    isHop = true,
                    hopNumber = 1,
                    x = 0.3f,
                    y = 0.3f,
                ),
                LanTopologyNode(
                    id = "host-a",
                    hostIp = "192.168.0.10",
                    label = "192.168.0.10",
                    subtitle = "Unknown",
                    role = LanHostRole.UNKNOWN,
                    parentNodeId = "hop-1",
                    parentHopIndex = 1,
                    x = 0.2f,
                    y = 0.3f,
                ),
                LanTopologyNode(
                    id = "hop-2",
                    label = "192.168.50.1",
                    subtitle = "Router hop",
                    role = LanHostRole.ROUTER,
                    isHop = true,
                    hopNumber = 2,
                    x = 0.7f,
                    y = 0.7f,
                ),
                LanTopologyNode(
                    id = "host-b",
                    hostIp = "192.168.50.10",
                    label = "192.168.50.10",
                    subtitle = "Camera",
                    role = LanHostRole.CAMERA,
                    parentNodeId = "hop-2",
                    parentHopIndex = 2,
                    x = 0.8f,
                    y = 0.7f,
                ),
            ),
            edges = emptyList(),
        )
        assertEquals(
            "host-b",
            findLanTopologyNode(layout, 0.8f, 0.7f, 0.08f, focusedNodeId = "hop-2")?.id,
        )
        assertEquals(
            "hop-2",
            findLanTopologyNode(layout, 0.7f, 0.7f, 0.08f, focusedNodeId = "hop-2")?.id,
        )
        // Another branch's host stays hidden while its hop remains a focus switch target.
        assertNull(findLanTopologyNode(layout, 0.2f, 0.3f, 0.08f, focusedNodeId = "hop-2"))
        assertEquals(
            "hop-1",
            findLanTopologyNode(layout, 0.3f, 0.3f, 0.08f, focusedNodeId = "hop-2")?.id,
        )
    }

    @Test
    fun `host focus bounds include service satellites and frame the host`() {
        val hostNode = LanTopologyNode(
            id = "host-192.168.50.10",
            hostIp = "192.168.50.10",
            label = "192.168.50.10",
            subtitle = "Camera",
            role = LanHostRole.CAMERA,
            parentNodeId = "hop-1",
            parentHopIndex = 1,
            x = 0.5f,
            y = 0.5f,
        )
        val layout = LanTopologyLayout(
            nodes = listOf(
                LanTopologyNode(
                    id = "hop-1",
                    label = "192.168.50.1",
                    subtitle = "Router",
                    role = LanHostRole.ROUTER,
                    isHop = true,
                    hopNumber = 1,
                    x = 0.5f,
                    y = 0.25f,
                ),
                hostNode,
                LanTopologyNode(
                    id = "host-192.168.50.11",
                    hostIp = "192.168.50.11",
                    label = "192.168.50.11",
                    subtitle = "Unknown",
                    role = LanHostRole.UNKNOWN,
                    parentNodeId = "hop-1",
                    parentHopIndex = 1,
                    x = 0.75f,
                    y = 0.5f,
                ),
            ),
            edges = emptyList(),
        )
        val ports = listOf(80, 443, 554, 22)
        val bounds = lanTopologyFocusBounds(layout, hostNode.id, servicePorts = ports)
        assertNotNull(bounds)
        val viewport = focusLanTopologyViewport(
            layout = layout,
            focusedNodeId = hostNode.id,
            width = 360f,
            height = 260f,
            servicePorts = ports,
        )
        assertNotNull(viewport)
        assertTrue(viewport!!.zoom > 1f)
        val centered = viewport.worldToScreen(hostNode.x, hostNode.y, 360f, 260f)
        assertEquals(180f, centered.x, 1.0f)
        assertEquals(130f, centered.y, 1.0f)
        assertEquals(setOf(hostNode.id), lanTopologyBranchNodeIds(layout, hostNode.id))

        // Host focus only allows the focused host to remain hit-testable.
        assertEquals(
            hostNode.id,
            findLanTopologyNode(layout, 0.5f, 0.5f, 0.08f, focusedNodeId = hostNode.id)?.id,
        )
        assertNull(findLanTopologyNode(layout, 0.75f, 0.5f, 0.08f, focusedNodeId = hostNode.id))
        assertNull(findLanTopologyNode(layout, 0.5f, 0.25f, 0.08f, focusedNodeId = hostNode.id))
    }

}
