package com.swp81x.nrsuite.core.lanscan

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Two-tone caption pieces for a host-ring subnet label. */
data class LanTopologyCaptionParts(
    val primary: String,
    val suffix: String,
)

/**
 * Formats a ring caption as `#hop network /prefix`, with the prefix returned
 * separately so the UI can draw it in a muted color.
 */
fun lanTopologyCaptionParts(
    groupLabel: String,
    hopNumber: Int?,
): LanTopologyCaptionParts {
    val trimmed = groupLabel.trim()
    if (trimmed.isBlank()) {
        return LanTopologyCaptionParts(
            primary = hopNumber?.let { "#$it" } ?: "",
            suffix = "",
        )
    }
    val slashIndex = trimmed.lastIndexOf('/')
    val network: String
    val suffix: String
    if (slashIndex > 0 && slashIndex < trimmed.lastIndex) {
        val address = trimmed.substring(0, slashIndex).trim()
        val prefix = trimmed.substring(slashIndex + 1).trim()
        // Keep /24 captions compact: 192.168.50.0/24 -> 192.168.50 /24.
        network = if (prefix == "24" && address.endsWith(".0")) {
            address.dropLast(2)
        } else {
            address
        }
        suffix = "/$prefix"
    } else {
        network = trimmed
        suffix = ""
    }
    val primary = if (hopNumber != null) "#$hopNumber $network" else network
    return LanTopologyCaptionParts(primary = primary, suffix = suffix)
}

/**
 * Host-spoke opacity scales with zoom, branch focus, selection, and group
 * density so large overview groups do not become a dense fan of bright lines.
 */
fun lanTopologyHostSpokeAlpha(
    zoom: Float,
    focused: Boolean,
    selected: Boolean,
    hostCountInGroup: Int,
): Float = when {
    selected -> 0.90f
    focused -> 0.44f
    zoom >= LAN_TOPOLOGY_ROLE_SPOKE_ZOOM_THRESHOLD -> {
        val progress = (
            (zoom - LAN_TOPOLOGY_ROLE_SPOKE_ZOOM_THRESHOLD) /
                (2.0f - LAN_TOPOLOGY_ROLE_SPOKE_ZOOM_THRESHOLD)
            ).coerceIn(0f, 1f)
        val base = 0.10f + 0.26f * progress
        if (hostCountInGroup > 60) base * 0.70f else base
    }
    hostCountInGroup > 40 -> 0.04f
    else -> 0.09f
}

/**
 * Screen-space level-of-detail alpha for host IP labels.
 *
 * Labels appear progressively as the user zooms in and fade out for hosts far
 * from the current viewport center. Selected/focused hosts stay fully opaque.
 */
fun lanTopologyHostLabelAlpha(
    zoom: Float,
    distanceFromCenterPx: Float,
    viewportRadiusPx: Float,
    selected: Boolean,
    focused: Boolean,
): Float {
    if (selected || focused) return 1f
    if (zoom < LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD) return 0f
    val zoomProgress = (
        (zoom - LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD) /
            (LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD + 0.7f - LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD)
        ).coerceIn(0f, 1f)
    val safeRadius = viewportRadiusPx.coerceAtLeast(1f)
    val normalizedDistance = (distanceFromCenterPx / safeRadius).coerceIn(0f, 2f)
    val proximity = (
        1f - (normalizedDistance - 0.55f) / 0.55f
        ).coerceIn(0f, 1f)
    return ((0.10f + 0.90f * zoomProgress) * proximity).coerceIn(0f, 1f)
}

/** Extracts just the prefix portion of a subnet label: 192.168.50.0/24 -> /24. */
fun lanSubnetPrefixLabel(subnetLabel: String): String {
    val trimmed = subnetLabel.trim()
    val slashIndex = trimmed.lastIndexOf('/')
    if (slashIndex < 0 || slashIndex >= trimmed.lastIndex) return ""
    val prefix = trimmed.substring(slashIndex + 1).trim()
    return if (prefix.isNotEmpty()) "/$prefix" else ""
}

/** One open-port service satellite positioned around a focused host. */
data class LanTopologyServiceSatellite(
    val port: Int,
    val x: Float,
    val y: Float,
)

/**
 * Places open-port service satellites on concentric rings around a focused
 * host. Coordinates are in normalized topology world units.
 */
fun lanTopologyServiceSatellitePositions(
    hostX: Float,
    hostY: Float,
    ports: List<Int>,
    innerRadius: Float = 0.060f,
    ringStep: Float = 0.055f,
    minArcSpacing: Float = 0.050f,
): List<LanTopologyServiceSatellite> {
    val sortedPorts = ports.distinct().sorted()
    if (sortedPorts.isEmpty()) return emptyList()
    val radii = mutableListOf<Float>()
    val capacities = mutableListOf<Int>()
    var totalCapacity = 0
    var ring = 0
    while (totalCapacity < sortedPorts.size && ring < 16) {
        val radius = innerRadius + ring * ringStep
        val capacity = floor(2.0 * PI * radius / minArcSpacing).toInt().coerceAtLeast(1)
        radii += radius
        capacities += capacity
        totalCapacity += capacity
        ring++
    }
    val hostCounts = distributeSatelliteCounts(sortedPorts.size, capacities)
    val result = ArrayList<LanTopologyServiceSatellite>(sortedPorts.size)
    var index = 0
    for (ringIndex in radii.indices) {
        val count = hostCounts.getOrElse(ringIndex) { 0 }
        if (count <= 0) continue
        val radius = radii[ringIndex]
        for (position in 0 until count) {
            val port = sortedPorts.getOrNull(index++) ?: break
            val angle = -PI / 2.0 + 2.0 * PI * (position + 0.5) / count
            result += LanTopologyServiceSatellite(
                port = port,
                x = hostX + cos(angle).toFloat() * radius,
                y = hostY + sin(angle).toFloat() * radius,
            )
        }
    }
    return result
}

private fun distributeSatelliteCounts(
    total: Int,
    capacities: List<Int>,
): List<Int> {
    if (capacities.isEmpty()) return emptyList()
    if (total <= 0) return List(capacities.size) { 0 }
    val capacityTotal = capacities.sum().coerceAtLeast(1)
    val result = IntArray(capacities.size)
    val fractions = ArrayList<Pair<Int, Double>>(capacities.size)
    var assigned = 0
    for (index in capacities.indices) {
        val exact = total.toDouble() * capacities[index].toDouble() / capacityTotal.toDouble()
        val base = exact.toInt().coerceAtMost(capacities[index])
        result[index] = base
        assigned += base
        fractions += index to (exact - base)
    }
    var remaining = total - assigned
    fractions.sortedWith(
        compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first },
    ).forEach { (index, _) ->
        if (remaining > 0 && result[index] < capacities[index]) {
            result[index]++
            remaining--
        }
    }
    var index = 0
    while (remaining > 0 && index < result.size) {
        while (remaining > 0 && result[index] < capacities[index]) {
            result[index]++
            remaining--
        }
        index++
    }
    return result.toList()
}
