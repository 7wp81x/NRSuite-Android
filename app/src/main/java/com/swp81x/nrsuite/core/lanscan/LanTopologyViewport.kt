package com.swp81x.nrsuite.core.lanscan

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Platform-neutral point used by topology transform helpers and unit tests. */
data class LanTopologyPoint(val x: Float, val y: Float)

/**
 * Zoom/pan state for the interactive topology canvas.
 *
 * Layout coordinates live in a normalized 0..1 square. A zoom of 1 and pan of
 * 0 is the fitted view; larger zoom values expand around the viewport center,
 * with pan offsets measured in canvas pixels.
 */
data class LanTopologyViewport(
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
) {
    fun fit(): LanTopologyViewport = LanTopologyViewport()

    fun panBy(deltaX: Float, deltaY: Float): LanTopologyViewport = copy(
        panX = panX + deltaX,
        panY = panY + deltaY,
    )

    fun zoomedAround(
        zoomChange: Float,
        focusX: Float,
        focusY: Float,
        width: Float,
        height: Float,
        minZoom: Float = LAN_TOPOLOGY_MIN_ZOOM,
        maxZoom: Float = LAN_TOPOLOGY_MAX_ZOOM,
    ): LanTopologyViewport {
        if (width <= 0f || height <= 0f || zoomChange <= 0f) return this
        val clampedZoom = (zoom * zoomChange).coerceIn(minZoom, maxZoom)
        if (clampedZoom == zoom) return this
        val worldBefore = screenToWorld(focusX, focusY, width, height)
        val fit = lanTopologyFitScale(width, height)
        val newPanX = focusX - width / 2f - (worldBefore.x - 0.5f) * fit * clampedZoom
        val newPanY = focusY - height / 2f - (worldBefore.y - 0.5f) * fit * clampedZoom
        return LanTopologyViewport(
            zoom = clampedZoom,
            panX = newPanX,
            panY = newPanY,
        )
    }

    /** Centers a world coordinate at the requested zoom. */
    fun focusedOn(
        worldX: Float,
        worldY: Float,
        targetZoom: Float,
        width: Float,
        height: Float,
        maxZoom: Float = LAN_TOPOLOGY_MAX_ZOOM,
    ): LanTopologyViewport {
        if (width <= 0f || height <= 0f) return this
        val clampedZoom = targetZoom.coerceIn(LAN_TOPOLOGY_MIN_ZOOM, maxZoom)
        val fit = lanTopologyFitScale(width, height)
        return LanTopologyViewport(
            zoom = clampedZoom,
            panX = -(worldX - 0.5f) * fit * clampedZoom,
            panY = -(worldY - 0.5f) * fit * clampedZoom,
        )
    }

    fun worldToScreen(
        worldX: Float,
        worldY: Float,
        width: Float,
        height: Float,
    ): LanTopologyPoint {
        val fit = lanTopologyFitScale(width, height)
        return LanTopologyPoint(
            x = width / 2f + panX + (worldX - 0.5f) * fit * zoom,
            y = height / 2f + panY + (worldY - 0.5f) * fit * zoom,
        )
    }

    fun screenToWorld(
        screenX: Float,
        screenY: Float,
        width: Float,
        height: Float,
    ): LanTopologyPoint {
        val fit = lanTopologyFitScale(width, height).coerceAtLeast(0.001f)
        val renderedScale = fit * zoom.coerceAtLeast(0.001f)
        return LanTopologyPoint(
            x = 0.5f + (screenX - width / 2f - panX) / renderedScale,
            y = 0.5f + (screenY - height / 2f - panY) / renderedScale,
        )
    }
}

fun lanTopologyFitScale(width: Float, height: Float): Float = min(width, height) * 0.92f

/** Axis-aligned normalized world bounds for a topology branch. */
data class LanTopologyBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(0f)
    val height: Float get() = (maxY - minY).coerceAtLeast(0f)
    val centerX: Float get() = (minX + maxX) / 2f
    val centerY: Float get() = (minY + maxY) / 2f
}

/**
 * Returns the focused hop/gateway plus every host node owned by that branch.
 * Parentage is expressed by node id and hop metadata, never IP-only matching.
 */
fun lanTopologyBranchNodeIds(
    layout: LanTopologyLayout,
    focusedNodeId: String,
): Set<String> {
    val focusNode = layout.nodes.firstOrNull {
        it.id == focusedNodeId && (it.isFocusTarget || it.isHostNode)
    } ?: return emptySet()
    if (focusNode.isHostNode) return setOf(focusNode.id)
    return buildSet {
        add(focusNode.id)
        layout.nodes.forEach { node ->
            if (node.parentNodeId == focusNode.id) add(node.id)
        }
    }
}

/** Computes the world-space bounds of a focused hop/gateway branch. */
fun lanTopologyFocusBounds(
    layout: LanTopologyLayout,
    focusedNodeId: String,
    servicePorts: List<Int> = emptyList(),
): LanTopologyBounds? {
    val focusNode = layout.nodes.firstOrNull {
        it.id == focusedNodeId && (it.isFocusTarget || it.isHostNode)
    } ?: return null
    val branchIds = lanTopologyBranchNodeIds(layout, focusedNodeId)
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    fun include(x: Float, y: Float, radius: Float) {
        minX = min(minX, x - radius)
        minY = min(minY, y - radius)
        maxX = max(maxX, x + radius)
        maxY = max(maxY, y + radius)
    }
    branchIds.forEach { id ->
        val node = layout.nodes.firstOrNull { it.id == id } ?: return@forEach
        val radius = if (node.id == focusNode.id) {
            max(node.ringRadius, 0.025f)
        } else {
            0.025f
        }
        include(node.x, node.y, radius)
    }
    layout.groupLabels
        .filter { it.parentNodeId == focusNode.id }
        .forEach { include(it.x, it.y, 0.02f) }
    if (focusNode.isHostNode && servicePorts.isNotEmpty()) {
        lanTopologyServiceSatellitePositions(
            hostX = focusNode.x,
            hostY = focusNode.y,
            ports = servicePorts,
        ).forEach { satellite ->
            include(satellite.x, satellite.y, 0.025f)
        }
    }

    if (!minX.isFinite()) {
        include(focusNode.x, focusNode.y, max(focusNode.ringRadius, 0.05f))
    }

    // Keep a tiny branch from zooming to an unreasonable extent.
    val minSpan = 0.22f
    val centerX = (minX + maxX) / 2f
    val centerY = (minY + maxY) / 2f
    if (maxX - minX < minSpan) {
        minX = centerX - minSpan / 2f
        maxX = centerX + minSpan / 2f
    }
    if (maxY - minY < minSpan) {
        minY = centerY - minSpan / 2f
        maxY = centerY + minSpan / 2f
    }
    return LanTopologyBounds(minX, minY, maxX, maxY)
}

/**
 * Centers and zooms the viewport so a focused hop/gateway branch fills the
 * canvas while leaving room for captions and selected-host details.
 */
fun focusLanTopologyViewport(
    layout: LanTopologyLayout,
    focusedNodeId: String,
    width: Float,
    height: Float,
    servicePorts: List<Int> = emptyList(),
    paddingFraction: Float = 0.82f,
    maxZoom: Float = LAN_TOPOLOGY_FOCUS_MAX_ZOOM,
): LanTopologyViewport? {
    if (width <= 0f || height <= 0f) return null
    val bounds = lanTopologyFocusBounds(layout, focusedNodeId, servicePorts) ?: return null
    val fit = lanTopologyFitScale(width, height).coerceAtLeast(0.001f)
    val worldWidth = bounds.width + 0.06f
    val worldHeight = bounds.height + 0.06f
    val zoomByWidth = width * paddingFraction / (worldWidth * fit)
    val zoomByHeight = height * paddingFraction / (worldHeight * fit)
    val targetZoom = min(zoomByWidth, zoomByHeight).coerceIn(
        LAN_TOPOLOGY_MIN_ZOOM,
        min(maxZoom, LAN_TOPOLOGY_MAX_ZOOM),
    )
    return LanTopologyViewport().focusedOn(
        worldX = bounds.centerX,
        worldY = bounds.centerY,
        targetZoom = targetZoom,
        width = width,
        height = height,
    )
}

/**
 * Finds the nearest selectable topology node for a logical world-space tap
 * point. The phone node is excluded so taps focus discovered hosts.
 *
 * When [focusedNodeId] is set, the focused hop/gateway, its owned hosts, and
 * other hop/gateway focus targets remain hit-testable. That keeps host taps
 * working inside focus mode instead of letting the focus state swallow them,
 * while still allowing a tap on another hop to switch the focused branch.
 */
fun findLanTopologyNode(
    layout: LanTopologyLayout,
    worldX: Float,
    worldY: Float,
    maxDistance: Float = 0.06f,
    focusedNodeId: String? = null,
): LanTopologyNode? {
    val focusNode = focusedNodeId?.let { id -> layout.nodes.firstOrNull { it.id == id } }
    return layout.nodes
        .asSequence()
        .filterNot { it.isPhone }
        .filter { node ->
            when {
                focusedNodeId == null -> true
                focusNode?.isHostNode == true -> node.id == focusedNodeId
                else -> node.id == focusedNodeId ||
                    node.parentNodeId == focusedNodeId ||
                    node.isFocusTarget
            }
        }
        .map { node ->
            node to hypot(node.x - worldX, node.y - worldY)
        }
        .filter { (_, distance) -> distance <= maxDistance }
        .minByOrNull { (_, distance) -> distance }
        ?.first
}
