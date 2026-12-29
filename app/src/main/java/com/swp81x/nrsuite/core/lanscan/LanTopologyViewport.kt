package com.swp81x.nrsuite.core.lanscan

import kotlin.math.hypot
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

/**
 * Finds the nearest selectable topology node for a logical world-space tap
 * point. The phone node is excluded so taps focus discovered hosts.
 */
fun findLanTopologyNode(
    layout: LanTopologyLayout,
    worldX: Float,
    worldY: Float,
    maxDistance: Float = 0.06f,
): LanTopologyNode? = layout.nodes
    .asSequence()
    .filterNot { it.isPhone }
    .map { node ->
        node to hypot(node.x - worldX, node.y - worldY)
    }
    .filter { (_, distance) -> distance <= maxDistance }
    .minByOrNull { (_, distance) -> distance }
    ?.first
