package com.swp81x.nrsuite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.core.lanscan.LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD
import com.swp81x.nrsuite.core.lanscan.LAN_TOPOLOGY_ROLE_SPOKE_ZOOM_THRESHOLD
import com.swp81x.nrsuite.core.lanscan.LanHostPingState
import com.swp81x.nrsuite.core.lanscan.LanHostPortScanState
import com.swp81x.nrsuite.core.lanscan.LanRouteClass
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.LanTopologyEdgeKind
import com.swp81x.nrsuite.core.lanscan.LanTopologyNode
import com.swp81x.nrsuite.core.lanscan.LanTopologyViewport
import com.swp81x.nrsuite.core.lanscan.lanServiceName
import com.swp81x.nrsuite.core.lanscan.lanSubnetPrefixLabel
import com.swp81x.nrsuite.core.lanscan.lanTopologyCaptionParts
import com.swp81x.nrsuite.core.lanscan.lanTopologyHostLabelAlpha
import com.swp81x.nrsuite.core.lanscan.lanTopologyHostSpokeAlpha
import com.swp81x.nrsuite.core.lanscan.lanTopologyServiceSatellitePositions
import com.swp81x.nrsuite.core.lanscan.buildLanTopologyLayout
import com.swp81x.nrsuite.core.lanscan.focusLanTopologyViewport
import com.swp81x.nrsuite.core.lanscan.lanTopologyBranchNodeIds
import com.swp81x.nrsuite.core.lanscan.lanTopologyFitScale
import com.swp81x.nrsuite.core.lanscan.findLanTopologyNode
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlin.math.hypot
import kotlin.math.max

private data class LanTopologyLabelCandidate(
    val node: LanTopologyNode,
    val center: Offset,
    val radius: Float,
    val nodeAlpha: Float,
    val infrastructure: Boolean,
    val selected: Boolean,
    val focused: Boolean,
    val labelAlpha: Float,
    val distanceFromCenter: Float,
)

@Composable
internal fun LanTopologyFilterRow(
    filter: LanTopologyFilter,
    onFilterChange: (LanTopologyFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LanTopologyFilter.entries.forEach { option ->
            NrFilterChip(
                selected = filter == option,
                onClick = { onFilterChange(option) },
                label = option.label,
            )
        }
    }
}

internal fun lanTopologyFocusSummary(
    result: LanScanResult,
    focusedNodeId: String?,
): String? {
    if (focusedNodeId.isNullOrBlank()) return null
    if (focusedNodeId.startsWith("host-")) {
        val host = result.hosts.firstOrNull { "host-${it.ip}" == focusedNodeId }
            ?: return "Focused: ${focusedNodeId.removePrefix("host-")}"
        return "Focused: ${host.ip} · ${host.role.shortLabel}"
    }
    val hopNumber = focusedNodeId.removePrefix("hop-").toIntOrNull()
    val hop = hopNumber?.let { target ->
        result.routeHops.firstOrNull { it.hopNumber == target }
    }
    if (hop != null) {
        val subnet = result.targetGroups.firstOrNull { it.hopIndex == hop.hopNumber }?.label
            ?: result.targetGroups.firstOrNull { it.hosts.isNotEmpty() }?.label
        return buildString {
            append("Focused: #${hop.hopNumber} ${hop.ip}")
            if (!subnet.isNullOrBlank()) append(" · $subnet")
        }
    }
    if (focusedNodeId == "gateway") {
        val gateway = result.gatewayIp.ifBlank { "Gateway" }
        val subnet = result.targetGroups.firstOrNull {
            it.routeClass == LanRouteClass.ON_LINK && it.hosts.isNotEmpty()
        }?.label
        return buildString {
            append("Focused: $gateway")
            if (!subnet.isNullOrBlank()) append(" · $subnet")
        }
    }
    return "Focused"
}

@Composable
internal fun LanTopologyFocusIndicator(
    summary: String,
    onClearFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(NrSurfaceVariant.copy(alpha = 0.76f))
            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = summary,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClearFocus)
                .semantics { contentDescription = "Clear topology focus" }
                .padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Clear",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = StatusAmber,
            )
        }
    }
}

@Composable
internal fun LanTopologyCard(
    result: LanScanResult,
    totalHostCount: Int,
    hasTopologyData: Boolean,
    selectedHostIp: String?,
    focusedNodeId: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    focusToken: Int,
    onSelectHost: (String) -> Unit,
    onToggleFocus: (String) -> Unit,
    onClearFocus: () -> Unit,
    hostPortScan: LanHostPortScanState,
    hostPortScanEnabled: Boolean,
    onRequestPortScan: (String) -> Unit,
    onCancelPortScan: () -> Unit,
    hostPing: LanHostPingState,
    hostPingEnabled: Boolean,
    onPingHost: (String) -> Unit,
    onFullScreen: () -> Unit,
) {
    val responsiveHops = result.routeHops.count { it.hasResponse }
    val groupCount = result.targetGroups.count { it.hosts.isNotEmpty() }
    val focusSummary = lanTopologyFocusSummary(result, focusedNodeId)
    val countSummary = buildList {
        if (responsiveHops > 0) {
            add("$responsiveHops hop${if (responsiveHops == 1) "" else "s"}")
        }
        if (groupCount > 1) {
            add("$groupCount subnets")
        }
        if (responsiveHops == 0 || groupCount <= 1) {
            val shown = result.hosts.size
            add(
                if (shown == totalHostCount) {
                    "$shown host${if (shown == 1) "" else "s"}"
                } else {
                    "$shown of $totalHostCount hosts"
                },
            )
        }
    }.joinToString(" · ")

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Topology",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = countSummary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse topology" else "Expand topology",
                    tint = NrOnSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }

            if (focusSummary != null && hasTopologyData) {
                LanTopologyFocusIndicator(
                    summary = focusSummary,
                    onClearFocus = onClearFocus,
                )
            }

            if (expanded) {
                if (!hasTopologyData) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = NrOnSurfaceVariant,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "No topology yet",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Run a scan to map discovered devices.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                } else {
                    val canvasHeight = when {
                        result.hosts.size > 80 -> 450.dp
                        result.hosts.size > 40 -> 400.dp
                        result.hosts.size > 18 || responsiveHops >= 5 -> 360.dp
                        responsiveHops >= 3 || groupCount >= 3 -> 330.dp
                        responsiveHops >= 2 || groupCount >= 2 -> 290.dp
                        else -> 260.dp
                    }
                    LanTopologyGraph(
                        result = result,
                        selectedHostIp = selectedHostIp,
                        focusToken = focusToken,
                        onSelectHost = onSelectHost,
                        focusedNodeId = focusedNodeId,
                        onToggleFocus = onToggleFocus,
                        onClearFocus = onClearFocus,
                        hostPortScan = hostPortScan,
                        hostPortScanEnabled = hostPortScanEnabled,
                        onRequestPortScan = onRequestPortScan,
                        onCancelPortScan = onCancelPortScan,
                        hostPing = hostPing,
                        hostPingEnabled = hostPingEnabled,
                        onPingHost = onPingHost,
                        canvasModifier = Modifier
                            .fillMaxWidth()
                            .height(canvasHeight),
                        showFullScreenButton = true,
                        onFullScreen = onFullScreen,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LanTopologyGraph(
    result: LanScanResult,
    selectedHostIp: String?,
    focusToken: Int,
    onSelectHost: (String) -> Unit,
    focusedNodeId: String? = null,
    onToggleFocus: (String) -> Unit = {},
    onClearFocus: () -> Unit = {},
    hostPortScan: LanHostPortScanState = LanHostPortScanState(),
    hostPortScanEnabled: Boolean = true,
    onRequestPortScan: (String) -> Unit = {},
    onCancelPortScan: () -> Unit = {},
    hostPing: LanHostPingState = LanHostPingState(),
    hostPingEnabled: Boolean = true,
    onPingHost: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    canvasModifier: Modifier = Modifier
        .fillMaxWidth()
        .height(250.dp),
    showFullScreenButton: Boolean = true,
    onFullScreen: () -> Unit = {},
) {
    val layout = remember(
        result.id,
        result.hosts,
        result.gatewayIp,
        result.phoneIp,
        result.targetGroups,
        result.routeHops,
    ) {
        buildLanTopologyLayout(result)
    }
    var viewport by remember(result.id) { mutableStateOf(LanTopologyViewport()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val currentOnSelectHost by rememberUpdatedState(onSelectHost)
    val currentOnToggleFocus by rememberUpdatedState(onToggleFocus)
    val currentOnClearFocus by rememberUpdatedState(onClearFocus)
    val currentLayout by rememberUpdatedState(layout)
    val selectedHost = result.hosts.firstOrNull { it.ip == selectedHostIp }
    val selectedNode = layout.nodes.firstOrNull { it.hostIp == selectedHostIp }
    val selectedHostNode = layout.nodes.firstOrNull {
        it.isHostNode && it.hostIp == selectedHostIp
    }
    val resolvedFocusId = remember(layout, focusedNodeId) {
        focusedNodeId?.takeIf { id ->
            layout.nodes.any { it.id == id && (it.isFocusTarget || it.isHostNode) }
        }
    }
    val focusedHost = remember(layout, resolvedFocusId, result.hosts) {
        val isHostFocusNode = layout.nodes.any {
            it.id == resolvedFocusId && it.isHostNode
        }
        if (isHostFocusNode) {
            result.hosts.firstOrNull { "host-${it.ip}" == resolvedFocusId }
        } else {
            null
        }
    }
    val servicePorts = focusedHost?.openPorts.orEmpty()
    val focusedHostNode = remember(layout, resolvedFocusId) {
        layout.nodes.firstOrNull { it.id == resolvedFocusId && it.isHostNode }
    }
    val serviceSatellites = remember(focusedHostNode, servicePorts) {
        if (focusedHostNode != null && servicePorts.isNotEmpty()) {
            lanTopologyServiceSatellitePositions(
                hostX = focusedHostNode.x,
                hostY = focusedHostNode.y,
                ports = servicePorts,
            )
        } else {
            emptyList()
        }
    }
    val isHostFocus = resolvedFocusId != null && focusedHostNode != null
    val branchIds = remember(layout, resolvedFocusId) {
        if (resolvedFocusId != null) lanTopologyBranchNodeIds(layout, resolvedFocusId) else null
    }
    val visibleHostCount = remember(layout, branchIds) {
        layout.nodes.count { node ->
            node.isHostNode && (branchIds == null || node.id in branchIds)
        }
    }
    val currentFocusedNodeId by rememberUpdatedState(resolvedFocusId)
    val scanningHostIp = hostPortScan.hostIp.takeIf { hostPortScan.isActive }
    val pulseTransition = rememberInfiniteTransition(label = "hostPortScanPulse")
    val scanPulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "hostPortScanPulseValue",
    )
    val context = LocalContext.current
    val outline = NrOutline
    val onSurface = NrOnSurface
    val labelColor = NrOnSurfaceVariant
    val selectionRingColor = MaterialTheme.colorScheme.onSurface
    val routedEdgeColor = StatusAmber
    val focusRingColor = StatusAmber
    val overlayColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }
    val captionPrimaryPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.DEFAULT_BOLD
        }
    }
    val captionSuffixPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.DEFAULT
        }
    }

    val focusStructureKey = remember(layout, resolvedFocusId, servicePorts) {
        if (resolvedFocusId == null) {
            ""
        } else {
            buildString {
                append(resolvedFocusId)
                lanTopologyBranchNodeIds(layout, resolvedFocusId).sorted().forEach { id ->
                    append('|').append(id)
                }
                servicePorts.sorted().forEach { port ->
                    append(':').append(port)
                }
            }
        }
    }
    var lastFocusToken by remember(result.id) { mutableStateOf(0) }
    var lastFocusedNodeId by remember(result.id) { mutableStateOf<String?>(null) }
    var lastFocusStructureKey by remember(result.id) { mutableStateOf<String?>(null) }
    var viewportBeforeFocus by remember(result.id) { mutableStateOf<LanTopologyViewport?>(null) }
    LaunchedEffect(
        resolvedFocusId,
        focusToken,
        layout,
        servicePorts,
        canvasSize.width,
        canvasSize.height,
    ) {
        val width = canvasSize.width.toFloat()
        val height = canvasSize.height.toFloat()
        if (width <= 0f || height <= 0f) return@LaunchedEffect
        val selectionRequested = focusToken > lastFocusToken && selectedHostIp != null
        val selectedNodeForZoom = selectedHostIp?.let { ip ->
            layout.nodes.firstOrNull { it.hostIp == ip && it.isHostNode }
                ?: layout.nodes.firstOrNull { it.hostIp == ip }
        }
        when {
            selectionRequested -> {
                if (selectedNodeForZoom != null) {
                    viewport = viewport.focusedOn(
                        worldX = selectedNodeForZoom.x,
                        worldY = selectedNodeForZoom.y,
                        targetZoom = max(viewport.zoom, 2.4f),
                        width = width,
                        height = height,
                    )
                }
                viewportBeforeFocus = null
            }
            resolvedFocusId != null -> {
                // Preserve the pre-focus camera so exiting focus returns to the
                // user's previous pan/zoom instead of jumping back to Fit.
                if (lastFocusedNodeId == null) {
                    viewportBeforeFocus = viewport
                }
                if (resolvedFocusId != lastFocusedNodeId || focusStructureKey != lastFocusStructureKey) {
                    viewport = focusLanTopologyViewport(
                        layout = layout,
                        focusedNodeId = resolvedFocusId,
                        width = width,
                        height = height,
                        servicePorts = servicePorts,
                    ) ?: viewport
                }
            }
            lastFocusedNodeId != null -> {
                viewport = viewportBeforeFocus ?: viewport.fit()
                viewportBeforeFocus = null
            }
        }
        lastFocusToken = focusToken
        lastFocusedNodeId = resolvedFocusId
        lastFocusStructureKey = focusStructureKey
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = canvasModifier
                .clip(RoundedCornerShape(10.dp))
                .background(NrSurfaceVariant.copy(alpha = 0.42f)),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(result.id) {
                        detectTapGestures { tap ->
                            if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                            val world = viewport.screenToWorld(
                                tap.x,
                                tap.y,
                                size.width.toFloat(),
                                size.height.toFloat(),
                            )
                            val maxDistance = (0.085f / viewport.zoom.coerceAtLeast(1f))
                                .coerceAtLeast(0.025f)
                            val node = findLanTopologyNode(
                                layout = currentLayout,
                                worldX = world.x,
                                worldY = world.y,
                                maxDistance = maxDistance,
                                focusedNodeId = currentFocusedNodeId,
                            )
                            when {
                                node == null -> {
                                    if (currentFocusedNodeId != null) currentOnClearFocus()
                                }
                                node.isFocusTarget -> currentOnToggleFocus(node.id)
                                node.id == currentFocusedNodeId -> currentOnToggleFocus(node.id)
                                node.hostIp.isNotBlank() -> currentOnSelectHost(node.hostIp)
                            }
                        }
                    }
                    .pointerInput(result.id) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            if (size.width <= 0 || size.height <= 0) return@detectTransformGestures
                            viewport = viewport
                                .zoomedAround(
                                    zoomChange = zoom,
                                    focusX = centroid.x,
                                    focusY = centroid.y,
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                )
                                .panBy(pan.x, pan.y)
                        }
                    },
            ) {
                val width = size.width
                val height = size.height
                val fitScale = lanTopologyFitScale(width, height)
                val nodeById = layout.nodes.associateBy { it.id }
                val screenById = HashMap<String, Offset>(layout.nodes.size)
                layout.nodes.forEach { node ->
                    val point = viewport.worldToScreen(node.x, node.y, width, height)
                    screenById[node.id] = Offset(point.x, point.y)
                }
                val hostDensityByParent = layout.nodes
                    .filter { it.isHostNode }
                    .groupingBy { it.parentNodeId }
                    .eachCount()

                // Subtle ring outlines visually attach each subnet caption to
                // the host group orbiting its hop/gateway.
                val drawnRings = HashSet<String>()
                layout.groupLabels.forEach { caption ->
                    if (branchIds != null && caption.parentNodeId !in branchIds) return@forEach
                    if (caption.radius <= 0f) return@forEach
                    val ownerScreen = screenById[caption.parentNodeId] ?: return@forEach
                    val ringKey = "${caption.parentNodeId}:${(caption.radius * 1000f).toInt()}"
                    if (!drawnRings.add(ringKey)) return@forEach
                    val radiusPx = caption.radius * fitScale * viewport.zoom
                    if (radiusPx < 4.dp.toPx() || radiusPx > max(width, height) * 2f) {
                        return@forEach
                    }
                    drawCircle(
                        color = outline.copy(alpha = if (branchIds != null) 0.20f else 0.11f),
                        radius = radiusPx,
                        center = ownerScreen,
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f),
                        ),
                    )
                }

                // Host spokes: neutral/faint in the overview, role-colored as
                // the user zooms in or enters focus mode.
                if (!isHostFocus) {
                    layout.edges.forEach { edge ->
                        val fromNode = nodeById[edge.fromId] ?: return@forEach
                        val toNode = nodeById[edge.toId] ?: return@forEach
                        val fromInfrastructure = fromNode.isPhone || fromNode.isHop ||
                            fromNode.isGateway || fromNode.isCluster
                        val toInfrastructure = toNode.isPhone || toNode.isHop ||
                            toNode.isGateway || toNode.isCluster
                        if (!(fromInfrastructure && !toInfrastructure)) return@forEach
                        if (branchIds != null && toNode.id !in branchIds) return@forEach
                        val start = screenById[edge.fromId] ?: return@forEach
                        val end = screenById[edge.toId] ?: return@forEach
                        val groupCount = hostDensityByParent[toNode.parentNodeId] ?: visibleHostCount
                        val selected = toNode.hostIp.isNotBlank() &&
                            toNode.hostIp == selectedHostIp
                        val focused = branchIds != null && toNode.id in branchIds
                        val alpha = lanTopologyHostSpokeAlpha(
                            zoom = viewport.zoom,
                            focused = focused,
                            selected = selected,
                            hostCountInGroup = groupCount,
                        )
                        val roleColored = focused || selected ||
                            viewport.zoom >= LAN_TOPOLOGY_ROLE_SPOKE_ZOOM_THRESHOLD
                        val spokeColor = if (roleColored) {
                            lanRoleColor(toNode.role).copy(alpha = alpha)
                        } else {
                            outline.copy(alpha = alpha)
                        }
                        drawLine(
                            color = spokeColor,
                            start = start,
                            end = end,
                            strokeWidth = when {
                                selected -> 1.6.dp.toPx()
                                focused -> 1.05.dp.toPx()
                                else -> 0.78.dp.toPx()
                            },
                        )
                    }
                }

                // Route-chain and infrastructure edges stay distinct in the
                // overview and become muted gray in focus mode.
                layout.edges.forEach { edge ->
                    val fromNode = nodeById[edge.fromId] ?: return@forEach
                    val toNode = nodeById[edge.toId] ?: return@forEach
                    val fromInfrastructure = fromNode.isPhone || fromNode.isHop ||
                        fromNode.isGateway || fromNode.isCluster
                    val toInfrastructure = toNode.isPhone || toNode.isHop ||
                        toNode.isGateway || toNode.isCluster
                    if (!(fromInfrastructure && toInfrastructure)) return@forEach
                    val start = screenById[edge.fromId] ?: return@forEach
                    val end = screenById[edge.toId] ?: return@forEach
                    val isRouteEdge = edge.kind == LanTopologyEdgeKind.ROUTED
                    val touchesFocusedBranch = branchIds != null && (
                        edge.fromId in branchIds || edge.toId in branchIds
                        )
                    val color = when {
                        branchIds != null -> outline.copy(
                            alpha = if (isRouteEdge) {
                                if (touchesFocusedBranch) 0.62f else 0.28f
                            } else {
                                0.22f
                            },
                        )
                        isRouteEdge -> routedEdgeColor.copy(alpha = 0.76f)
                        else -> outline.copy(alpha = 0.62f)
                    }
                    drawLine(
                        color = color,
                        start = start,
                        end = end,
                        strokeWidth = if (isRouteEdge) 1.45.dp.toPx() else 1.dp.toPx(),
                        pathEffect = if (isRouteEdge && branchIds == null) {
                            PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        } else {
                            null
                        },
                    )
                }

                // Two-tone subnet captions stay attached to their host rings:
                // #3 192.168.50 in the normal label color, /24 muted.
                layout.groupLabels.forEach { caption ->
                    if (branchIds != null && caption.parentNodeId !in branchIds) return@forEach
                    val point = viewport.worldToScreen(caption.x, caption.y, width, height)
                    val parts = lanTopologyCaptionParts(caption.label, caption.parentHopIndex)
                    captionPrimaryPaint.textSize = 9.5.sp.toPx()
                    captionSuffixPaint.textSize = 8.5.sp.toPx()
                    val primaryWidth = captionPrimaryPaint.measureText(parts.primary)
                    val suffixWidth = if (parts.suffix.isNotBlank()) {
                        captionSuffixPaint.measureText(parts.suffix)
                    } else {
                        0f
                    }
                    val suffixGap = if (parts.suffix.isNotBlank()) 3.dp.toPx() else 0f
                    val totalWidth = primaryWidth + suffixGap + suffixWidth
                    val maxStart = (width - totalWidth - 4.dp.toPx()).coerceAtLeast(4.dp.toPx())
                    val startX = (point.x - totalWidth / 2f).coerceIn(4.dp.toPx(), maxStart)
                    val captionY = point.y.coerceIn(12.dp.toPx(), height - 4.dp.toPx())
                    captionPrimaryPaint.color = onSurface.copy(
                        alpha = if (branchIds != null) 0.96f else 0.90f,
                    ).toArgb()
                    captionSuffixPaint.color = labelColor.copy(alpha = 0.72f).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        parts.primary,
                        startX,
                        captionY,
                        captionPrimaryPaint,
                    )
                    if (parts.suffix.isNotBlank()) {
                        drawContext.canvas.nativeCanvas.drawText(
                            parts.suffix,
                            startX + primaryWidth + suffixGap,
                            captionY,
                            captionSuffixPaint,
                        )
                    }
                }

                // Host focus: open ports become small color-coded service
                // satellites connected to the focused host.
                val serviceLabelRects = mutableListOf<RectF>()
                if (isHostFocus && focusedHostNode != null) {
                    val hostScreen = screenById[focusedHostNode.id]
                    if (hostScreen != null) {
                        serviceSatellites.forEach { satellite ->
                            val satPoint = viewport.worldToScreen(
                                satellite.x,
                                satellite.y,
                                width,
                                height,
                            )
                            val satScreen = Offset(satPoint.x, satPoint.y)
                            val color = lanServiceColor(satellite.port)
                            drawLine(
                                color = color.copy(alpha = 0.58f),
                                start = hostScreen,
                                end = satScreen,
                                strokeWidth = 1.15.dp.toPx(),
                            )
                            drawCircle(
                                color = color.copy(alpha = 0.18f),
                                radius = 7.5.dp.toPx(),
                                center = satScreen,
                            )
                            drawCircle(
                                color = color,
                                radius = 4.3.dp.toPx(),
                                center = satScreen,
                            )
                            val label = "${satellite.port} ${lanServiceName(satellite.port)}"
                            paint.textSize = 8.5.sp.toPx()
                            paint.typeface = Typeface.DEFAULT_BOLD
                            paint.color = color.copy(alpha = 0.96f).toArgb()
                            val textWidth = paint.measureText(label)
                            val labelX = satPoint.x.coerceIn(
                                textWidth / 2f + 3.dp.toPx(),
                                (width - textWidth / 2f - 3.dp.toPx())
                                    .coerceAtLeast(textWidth / 2f + 3.dp.toPx()),
                            )
                            val labelY = (satPoint.y + 16.dp.toPx())
                                .coerceAtMost((height - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                            val rect = RectF(
                                labelX - textWidth / 2f - 2.dp.toPx(),
                                labelY - 9.sp.toPx(),
                                labelX + textWidth / 2f + 2.dp.toPx(),
                                labelY + 3.dp.toPx(),
                            )
                            if (serviceLabelRects.none { RectF.intersects(it, rect) }) {
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    labelX,
                                    labelY,
                                    paint,
                                )
                                serviceLabelRects += rect
                            }
                        }
                    }
                }

                val displayedNodeCount = layout.nodes.count { node ->
                    branchIds == null || node.id in branchIds
                }
                val labelZoomThreshold = when {
                    displayedNodeCount > 120 -> 2.8f
                    displayedNodeCount > 60 -> 2.2f
                    else -> LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD
                }
                val viewportRadiusPx = hypot(width / 2f, height / 2f).coerceAtLeast(1f)
                val drawnLabelRects = mutableListOf<RectF>()
                val nodeRadiusById = HashMap<String, Float>(layout.nodes.size)

                // Pass 1: draw node circles, focus/selection rings, and the
                // breathing halo for an active single-host port scan.
                layout.nodes.forEach { node ->
                    val inBranch = branchIds == null || node.id in branchIds
                    val infrastructure = node.isPhone || node.isGateway ||
                        node.isHop || node.isCluster
                    if (!inBranch && !infrastructure) return@forEach
                    val center = screenById[node.id] ?: return@forEach
                    val nodeAlpha = if (inBranch) 1f else 0.18f
                    val color = lanRoleColor(node.role)
                    val baseRadius = if (infrastructure) {
                        6.dp.toPx()
                    } else {
                        val ownerHostCount = hostDensityByParent[node.parentNodeId] ?: visibleHostCount
                        when {
                            ownerHostCount > 60 -> 2.5.dp.toPx()
                            ownerHostCount > 24 -> 3.1.dp.toPx()
                            else -> 3.8.dp.toPx()
                        }
                    }
                    val radius = baseRadius * (0.86f + 0.14f * viewport.zoom.coerceAtMost(2.5f))
                    nodeRadiusById[node.id] = radius
                    val isScanningHost = scanningHostIp != null &&
                        node.hostIp.isNotBlank() && node.hostIp == scanningHostIp
                    if (isScanningHost) {
                        val pulse = scanPulse.coerceIn(0f, 1f)
                        drawCircle(
                            color = color.copy(alpha = 0.10f + 0.22f * pulse),
                            radius = radius * (2.5f + 0.8f * pulse),
                            center = center,
                        )
                        drawCircle(
                            color = color.copy(alpha = 0.48f),
                            radius = radius * 2.12f,
                            center = center,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }
                    drawCircle(
                        color = color.copy(alpha = 0.18f * nodeAlpha),
                        radius = radius * 2.2f,
                        center = center,
                    )
                    drawCircle(
                        color = color.copy(alpha = nodeAlpha),
                        radius = radius,
                        center = center,
                    )
                    val selected = inBranch && node.hostIp.isNotBlank() &&
                        node.hostIp == selectedHostIp
                    if (selected) {
                        drawCircle(
                            color = selectionRingColor,
                            radius = radius * 2.55f,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    if (node.id == resolvedFocusId) {
                        drawCircle(
                            color = focusRingColor,
                            radius = radius * 2.6f,
                            center = center,
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                }

                // Pass 2: screen-space LOD label selection. Labels are drawn
                // nearest-first so visible hosts win collision culling; offscreen
                // hosts never get clamped onto the canvas edge.
                val labelCandidates = layout.nodes.mapNotNull { node ->
                    val inBranch = branchIds == null || node.id in branchIds
                    val infrastructure = node.isPhone || node.isGateway ||
                        node.isHop || node.isCluster
                    if (!inBranch) return@mapNotNull null
                    val center = screenById[node.id] ?: return@mapNotNull null
                    val radius = nodeRadiusById[node.id] ?: return@mapNotNull null
                    val onCanvas = center.x in 0f..width && center.y in 0f..height
                    if (!infrastructure && !onCanvas) return@mapNotNull null
                    if (center.x < -width * 0.15f || center.x > width * 1.15f ||
                        center.y < -height * 0.15f || center.y > height * 1.15f
                    ) {
                        return@mapNotNull null
                    }
                    val selected = node.hostIp.isNotBlank() && node.hostIp == selectedHostIp
                    val focused = node.id == resolvedFocusId
                    val distance = hypot(center.x - width / 2f, center.y - height / 2f)
                    val labelAlpha = if (infrastructure) {
                        1f
                    } else {
                        lanTopologyHostLabelAlpha(
                            zoom = viewport.zoom,
                            distanceFromCenterPx = distance,
                            viewportRadiusPx = viewportRadiusPx,
                            selected = selected,
                            focused = focused,
                        )
                    }
                    if (!infrastructure && labelAlpha <= 0.03f) return@mapNotNull null
                    LanTopologyLabelCandidate(
                        node = node,
                        center = center,
                        radius = radius,
                        nodeAlpha = if (inBranch) 1f else 0.18f,
                        infrastructure = infrastructure,
                        selected = selected,
                        focused = focused,
                        labelAlpha = labelAlpha,
                        distanceFromCenter = distance,
                    )
                }.sortedWith(
                    compareBy<LanTopologyLabelCandidate> { candidate ->
                        when {
                            candidate.selected || candidate.focused -> 0
                            candidate.infrastructure -> 1
                            else -> 2
                        }
                    }.thenBy { it.distanceFromCenter },
                )

                labelCandidates.forEach { candidate ->
                    val node = candidate.node
                    val center = candidate.center
                    val radius = candidate.radius
                    val nodeAlpha = candidate.nodeAlpha
                    val selected = candidate.selected
                    val focused = candidate.focused
                    val labelAlpha = candidate.labelAlpha
                    val drawSubtitle = selected || focused || candidate.infrastructure ||
                        (labelAlpha >= 0.85f && viewport.zoom >= labelZoomThreshold + 0.7f)

                    val hopParts = if (node.isHop && node.networkLabel.isNotBlank()) {
                        lanTopologyCaptionParts(node.networkLabel, node.hopNumber)
                    } else {
                        null
                    }
                    val primaryText = hopParts?.primary
                        ?: node.hopNumber?.let { "#${it} ${node.label}" }
                        ?: node.label
                    val suffixText = hopParts?.suffix.orEmpty()
                    val subtitleText = if (drawSubtitle) node.subtitle else ""

                    captionPrimaryPaint.textSize = 10.sp.toPx()
                    captionPrimaryPaint.typeface = Typeface.DEFAULT_BOLD
                    val primaryWidth = captionPrimaryPaint.measureText(primaryText)
                    captionSuffixPaint.textSize = 8.5.sp.toPx()
                    captionSuffixPaint.typeface = Typeface.DEFAULT
                    val suffixWidth = if (suffixText.isNotBlank()) {
                        captionSuffixPaint.measureText(suffixText)
                    } else {
                        0f
                    }
                    val suffixGap = if (suffixText.isNotBlank()) 3.dp.toPx() else 0f
                    val labelTotalWidth = primaryWidth + suffixGap + suffixWidth

                    paint.textSize = 8.5.sp.toPx()
                    val subtitleWidth = if (subtitleText.isNotBlank()) {
                        paint.measureText(subtitleText)
                    } else {
                        0f
                    }
                    val textWidth = max(labelTotalWidth, subtitleWidth)
                    val horizontalInset = (textWidth / 2f + 3.dp.toPx())
                        .coerceAtMost(width / 2f)
                    val rightInset = (width - horizontalInset).coerceAtLeast(horizontalInset)
                    val labelX = center.x.coerceIn(horizontalInset, rightInset)
                    val maxLabelY = (height - 20.dp.toPx()).coerceAtLeast(1.dp.toPx())
                    val labelY = (center.y + radius + 11.dp.toPx()).coerceAtMost(maxLabelY)

                    val rectTop = labelY - 10.sp.toPx()
                    val rectBottom = labelY +
                        if (drawSubtitle) 11.sp.toPx() else 2.dp.toPx()
                    val rect = RectF(
                        labelX - textWidth / 2f - 2.dp.toPx(),
                        rectTop,
                        labelX + textWidth / 2f + 2.dp.toPx(),
                        rectBottom,
                    )
                    val overlaps = drawnLabelRects.any { existing ->
                        RectF.intersects(existing, rect)
                    }
                    if (!overlaps || selected || focused || candidate.infrastructure) {
                        val effectiveAlpha = if (selected || focused) {
                            1f
                        } else {
                            nodeAlpha * labelAlpha
                        }
                        val primaryColor = if (selected) {
                            selectionRingColor.toArgb()
                        } else {
                            onSurface.copy(alpha = effectiveAlpha).toArgb()
                        }
                        val suffixColor = if (selected) {
                            selectionRingColor.copy(alpha = 0.72f).toArgb()
                        } else {
                            labelColor.copy(alpha = effectiveAlpha * 0.72f).toArgb()
                        }
                        val primaryStartX = labelX - labelTotalWidth / 2f
                        captionPrimaryPaint.color = primaryColor
                        drawContext.canvas.nativeCanvas.drawText(
                            primaryText,
                            primaryStartX,
                            labelY,
                            captionPrimaryPaint,
                        )
                        if (suffixText.isNotBlank()) {
                            captionSuffixPaint.color = suffixColor
                            drawContext.canvas.nativeCanvas.drawText(
                                suffixText,
                                primaryStartX + primaryWidth + suffixGap,
                                labelY,
                                captionSuffixPaint,
                            )
                        }
                        if (drawSubtitle) {
                            paint.textSize = 8.5.sp.toPx()
                            paint.typeface = Typeface.DEFAULT
                            paint.color = labelColor.copy(alpha = effectiveAlpha).toArgb()
                            val subtitleY = (labelY + 10.sp.toPx())
                                .coerceAtMost((height - 3.dp.toPx()).coerceAtLeast(1.dp.toPx()))
                            drawContext.canvas.nativeCanvas.drawText(
                                subtitleText,
                                labelX,
                                subtitleY,
                                paint,
                            )
                        }
                        drawnLabelRects += rect
                    }
                }

                if (resolvedFocusId != null) {
                    val hint = if (isHostFocus) {
                        if (serviceSatellites.isEmpty()) "No open ports" else ""
                    } else {
                        val branchHasHosts = layout.nodes.any { node ->
                            node.isHostNode && node.parentNodeId == resolvedFocusId
                        }
                        if (branchHasHosts) "" else "No matching hosts"
                    }
                    if (hint.isNotBlank()) {
                        val focusCenter = screenById[resolvedFocusId]
                        if (focusCenter != null) {
                            paint.textSize = 9.5.sp.toPx()
                            paint.typeface = Typeface.DEFAULT_BOLD
                            paint.color = labelColor.toArgb()
                            val hintY = (focusCenter.y + 42.dp.toPx()).coerceIn(
                                12.dp.toPx(),
                                (height - 6.dp.toPx()).coerceAtLeast(12.dp.toPx()),
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                hint,
                                focusCenter.x,
                                hintY,
                                paint,
                            )
                        }
                    }
                }
            }

            if (showFullScreenButton) {
                LanGraphOverlayIconButton(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    icon = Icons.Default.Fullscreen,
                    contentDescription = "Full screen topology",
                    background = overlayColor,
                    onClick = onFullScreen,
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LanGraphControlButton(
                    text = "−",
                    contentDescription = "Zoom out",
                    enabled = viewport.zoom > 1f,
                    background = overlayColor,
                    onClick = {
                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                            viewport = viewport.zoomedAround(
                                zoomChange = 0.8f,
                                focusX = canvasSize.width / 2f,
                                focusY = canvasSize.height / 2f,
                                width = canvasSize.width.toFloat(),
                                height = canvasSize.height.toFloat(),
                            )
                        }
                    },
                )
                LanGraphControlButton(
                    text = "+",
                    contentDescription = "Zoom in",
                    enabled = viewport.zoom < 8f,
                    background = overlayColor,
                    onClick = {
                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                            viewport = viewport.zoomedAround(
                                zoomChange = 1.25f,
                                focusX = canvasSize.width / 2f,
                                focusY = canvasSize.height / 2f,
                                width = canvasSize.width.toFloat(),
                                height = canvasSize.height.toFloat(),
                            )
                        }
                    },
                )
                LanGraphControlButton(
                    text = "Fit",
                    contentDescription = "Fit topology",
                    background = overlayColor,
                    onClick = {
                        viewport = if (
                            resolvedFocusId != null &&
                            canvasSize.width > 0 &&
                            canvasSize.height > 0
                        ) {
                            focusLanTopologyViewport(
                                layout = layout,
                                focusedNodeId = resolvedFocusId,
                                width = canvasSize.width.toFloat(),
                                height = canvasSize.height.toFloat(),
                                servicePorts = servicePorts,
                            ) ?: viewport.fit()
                        } else {
                            viewport.fit()
                        }
                    },
                )
            }
        }

        if (selectedHostIp != null) {
            LanSelectedHostDetails(
                selectedHost = selectedHost,
                selectedNode = selectedNode,
                selectedHostNode = selectedHostNode,
                selectedIp = selectedHostIp,
                hostFocusActive = resolvedFocusId != null &&
                    resolvedFocusId == selectedHostNode?.id,
                portScanState = hostPortScan,
                portScanEnabled = hostPortScanEnabled,
                pingState = hostPing,
                pingEnabled = hostPingEnabled,
                onToggleHostFocus = {
                    selectedHostNode?.let { node -> onToggleFocus(node.id) }
                },
                onRequestPortScan = { onRequestPortScan(selectedHostIp) },
                onCancelPortScan = onCancelPortScan,
                onPingHost = { onPingHost(selectedHostIp) },
            )
        }
    }
}

@Composable
private fun LanGraphControlButton(
    text: String,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    background: Color = NrSurfaceVariant,
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) background else background.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
            ),
            color = if (enabled) NrOnSurface else NrOnSurfaceVariant.copy(alpha = 0.45f),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LanGraphOverlayIconButton(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    background: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NrOnSurface,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun LanSelectedHostDetails(
    selectedHost: LanHostResult?,
    selectedNode: LanTopologyNode?,
    selectedHostNode: LanTopologyNode?,
    selectedIp: String,
    hostFocusActive: Boolean,
    portScanState: LanHostPortScanState,
    portScanEnabled: Boolean,
    pingState: LanHostPingState,
    pingEnabled: Boolean,
    onToggleHostFocus: () -> Unit,
    onRequestPortScan: () -> Unit,
    onCancelPortScan: () -> Unit,
    onPingHost: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(selectedIp) { mutableStateOf(true) }
    LaunchedEffect(selectedIp) { expanded = true }
    val scanForSelected = portScanState.takeIf { it.hostIp == selectedIp }
    val activeScan = scanForSelected?.takeIf { it.isActive }
    val completedScan = scanForSelected?.takeIf {
        !it.isActive && (it.message.isNotBlank() || it.error.isNotBlank())
    }
    val pingForSelected = pingState.takeIf { it.hostIp == selectedIp }
    val pingRunning = pingForSelected?.running == true
    val pingFailed = pingForSelected != null && !pingRunning &&
        pingForSelected.error.isNotBlank()
    val displayedLatency = pingForSelected?.latencyMs ?: selectedHost?.latencyMs
    val isExpanded = expanded || activeScan != null
    val role = selectedHost?.role
        ?: selectedNode?.role
        ?: com.swp81x.nrsuite.core.lanscan.LanHostRole.UNKNOWN
    val copyIp: () -> Unit = {
        runCatching {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("IP address", selectedIp))
            Toast.makeText(context, "IP copied", Toast.LENGTH_SHORT).show()
        }
        Unit
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = activeScan == null) { expanded = !expanded }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = selectedIp,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        selectedHost?.subnetLabel
                            ?.let(::lanSubnetPrefixLabel)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { prefix ->
                                LanValuePill(text = prefix, color = NrOnSurfaceVariant)
                            }
                        LanRolePill(role = role)
                        when {
                            pingRunning -> LanValuePill(text = "-ms", color = StatusAmber)
                            pingFailed -> LanValuePill(text = "timeout", color = StatusRed)
                            displayedLatency != null -> LanValuePill(
                                text = "${displayedLatency}ms",
                                color = lanLatencyPillColor(displayedLatency),
                            )
                        }
                    }
                    Text(
                        text = selectedHost?.let { lanHostPortsSummary(it) } ?: "No open ports",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = if (selectedHost?.openPorts?.isNotEmpty() == true) {
                            StatusGreen
                        } else {
                            NrOnSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (activeScan == null) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) {
                            "Collapse host details"
                        } else {
                            "Expand host details"
                        },
                        tint = NrOnSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (activeScan != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp)
                        .padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (activeScan.totalProbes > 0) {
                        LinearProgressIndicator(
                            progress = { activeScan.progressFraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (activeScan.stopping) {
                                "Stopping port scan…"
                            } else {
                                "Scanning ports… ${activeScan.completedProbes}/${activeScan.totalProbes}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = StatusAmber,
                            modifier = Modifier.weight(1f),
                        )
                        LanDetailsActionButton(
                            text = "Stop",
                            enabled = !activeScan.stopping,
                            onClick = onCancelPortScan,
                        )
                    }
                }
            } else if (completedScan != null) {
                Text(
                    text = completedScan.error.ifBlank { completedScan.message },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = when {
                        completedScan.error.isNotBlank() -> StatusRed
                        completedScan.message.contains("new open port", ignoreCase = true) -> StatusGreen
                        completedScan.message.contains("stopped", ignoreCase = true) -> StatusAmber
                        else -> NrOnSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 9.dp).padding(bottom = 5.dp),
                )
            }

            if (isExpanded) {
                HorizontalDivider(Modifier.padding(horizontal = 9.dp))
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = if (selectedHost == null || selectedHost.openPorts.isEmpty()) {
                            "Open ports"
                        } else {
                            "Open ports (${selectedHost.openPorts.size})"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurfaceVariant,
                    )
                    if (selectedHost == null || selectedHost.openPorts.isEmpty()) {
                        Text(
                            text = "No open ports",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            selectedHost.openPorts.forEach { port ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(lanServiceColor(port)),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "$port/tcp",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = lanServiceName(port),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LanDetailsActionButton(
                            text = "Copy IP",
                            onClick = copyIp,
                        )
                        if (selectedHostNode != null) {
                            LanDetailsActionButton(
                                text = if (hostFocusActive) "Unfocus" else "Focus",
                                onClick = onToggleHostFocus,
                                accentColor = if (hostFocusActive) StatusAmber else null,
                            )
                        }
                        LanDetailsActionButton(
                            text = if (pingRunning) "Pinging…" else "Ping",
                            enabled = pingEnabled && !pingRunning && activeScan == null,
                            onClick = onPingHost,
                        )
                        LanDetailsActionButton(
                            text = if (activeScan != null) "Scanning…" else "Scan ports",
                            enabled = portScanEnabled && activeScan == null,
                            onClick = onRequestPortScan,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanDetailsActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    accentColor: Color? = null,
) {
    val resolvedAccent = accentColor ?: MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (enabled) {
                    resolvedAccent.copy(alpha = 0.16f)
                } else {
                    NrSurfaceVariant.copy(alpha = 0.35f)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (enabled) {
                resolvedAccent
            } else {
                NrOnSurfaceVariant.copy(alpha = 0.5f)
            },
        )
    }
}
