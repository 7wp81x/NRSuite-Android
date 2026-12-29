package com.swp81x.nrsuite.ui

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.core.lanscan.LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.LanTopologyEdgeKind
import com.swp81x.nrsuite.core.lanscan.LanTopologyNode
import com.swp81x.nrsuite.core.lanscan.LanTopologyViewport
import com.swp81x.nrsuite.core.lanscan.buildLanTopologyLayout
import com.swp81x.nrsuite.core.lanscan.findLanTopologyNode
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import kotlin.math.max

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

@Composable
internal fun LanTopologyCard(
    result: LanScanResult,
    totalHostCount: Int,
    selectedHostIp: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    focusToken: Int,
    onSelectHost: (String) -> Unit,
    onFullScreen: () -> Unit,
) {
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
                    val routeSummary = result.routeHops
                        .sortedBy { it.hopNumber }
                        .joinToString(" → ") { hop -> if (hop.hasResponse) hop.ip else "*" }
                    Text(
                        text = if (routeSummary.isNotBlank()) {
                            routeSummary
                        } else {
                            val groupCount = result.targetGroups.count { it.hosts.isNotEmpty() }
                            buildString {
                                if (result.hosts.size == totalHostCount) {
                                    append("${result.hosts.size} host${if (result.hosts.size == 1) "" else "s"}")
                                } else {
                                    append("${result.hosts.size} of $totalHostCount")
                                }
                                if (groupCount > 1) append(" · $groupCount subnets")
                            }
                        },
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

            if (expanded) {
                val responsiveHops = result.routeHops.count { it.hasResponse }
                val groupCount = result.targetGroups.count { it.hosts.isNotEmpty() }
                val canvasHeight = when {
                    responsiveHops >= 4 || groupCount >= 4 -> 330.dp
                    responsiveHops >= 2 || groupCount >= 2 -> 290.dp
                    else -> 250.dp
                }
                LanTopologyGraph(
                    result = result,
                    selectedHostIp = selectedHostIp,
                    focusToken = focusToken,
                    onSelectHost = onSelectHost,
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

@Composable
internal fun LanTopologyGraph(
    result: LanScanResult,
    selectedHostIp: String?,
    focusToken: Int,
    onSelectHost: (String) -> Unit,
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
    val currentLayout by rememberUpdatedState(layout)
    val selectedHost = result.hosts.firstOrNull { it.ip == selectedHostIp }
    val selectedNode = layout.nodes.firstOrNull { it.hostIp == selectedHostIp }
    val outline = NrOutline
    val onSurface = NrOnSurface
    val labelColor = NrOnSurfaceVariant
    val selectionRingColor = MaterialTheme.colorScheme.onSurface
    val routedEdgeColor = StatusAmber
    val overlayColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }
    val groupLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }

    LaunchedEffect(focusToken, selectedHostIp, canvasSize.width, canvasSize.height) {
        if (focusToken <= 0 || selectedHostIp == null ||
            canvasSize.width <= 0 || canvasSize.height <= 0
        ) {
            return@LaunchedEffect
        }
        val node = layout.nodes.firstOrNull { it.hostIp == selectedHostIp }
            ?: return@LaunchedEffect
        viewport = viewport.focusedOn(
            worldX = node.x,
            worldY = node.y,
            targetZoom = max(viewport.zoom, 2.4f),
            width = canvasSize.width.toFloat(),
            height = canvasSize.height.toFloat(),
        )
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
                            val maxDistance = 0.09f / viewport.zoom.coerceAtLeast(1f)
                            val node = findLanTopologyNode(currentLayout, world.x, world.y, maxDistance)
                            if (node != null && node.hostIp.isNotBlank()) {
                                currentOnSelectHost(node.hostIp)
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
                val screenById = HashMap<String, Offset>(layout.nodes.size)
                layout.nodes.forEach { node ->
                    val point = viewport.worldToScreen(node.x, node.y, width, height)
                    screenById[node.id] = Offset(point.x, point.y)
                }

                layout.edges.forEach { edge ->
                    val start = screenById[edge.fromId] ?: return@forEach
                    val end = screenById[edge.toId] ?: return@forEach
                    val isRouted = edge.kind == LanTopologyEdgeKind.ROUTED
                    drawLine(
                        color = if (isRouted) {
                            routedEdgeColor.copy(alpha = 0.65f)
                        } else {
                            outline.copy(alpha = 0.65f)
                        },
                        start = start,
                        end = end,
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (isRouted) {
                            PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        } else {
                            null
                        },
                    )
                }

                // Non-interactive subnet captions sit above their host rings;
                // hosts still connect directly to the parent hop.
                layout.groupLabels.forEach { caption ->
                    val point = viewport.worldToScreen(caption.x, caption.y, width, height)
                    groupLabelPaint.textSize = 9.sp.toPx()
                    groupLabelPaint.color = labelColor.copy(alpha = 0.92f).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        caption.label,
                        point.x.coerceIn(34.dp.toPx(), width - 34.dp.toPx()),
                        point.y.coerceIn(12.dp.toPx(), height - 4.dp.toPx()),
                        groupLabelPaint,
                    )
                }

                val labelZoomThreshold = when {
                    layout.nodes.size > 120 -> 2.8f
                    layout.nodes.size > 60 -> 2.2f
                    else -> LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD
                }
                val showAllLabels = viewport.zoom >= labelZoomThreshold
                val highDensity = layout.nodes.size > 160
                val drawnLabelRects = mutableListOf<RectF>()

                layout.nodes.forEach { node ->
                    val center = screenById[node.id] ?: return@forEach
                    val color = lanRoleColor(node.role)
                    val baseRadius = when {
                        node.isPhone || node.isGateway || node.isHop || node.isCluster -> 6.dp.toPx()
                        highDensity -> 3.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val radius = baseRadius * (0.86f + 0.14f * viewport.zoom.coerceAtMost(2.5f))
                    drawCircle(
                        color = color.copy(alpha = 0.18f),
                        radius = radius * 2.2f,
                        center = center,
                    )
                    drawCircle(color = color, radius = radius, center = center)

                    val selected = node.hostIp.isNotBlank() && node.hostIp == selectedHostIp
                    if (selected) {
                        drawCircle(
                            color = selectionRingColor,
                            radius = radius * 2.55f,
                            center = center,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                        )
                    }

                    val coreNode = node.isPhone || node.isGateway || node.isHop || node.isCluster
                    val showLabel = selected || coreNode || showAllLabels
                    if (showLabel) {
                        val drawSubtitle = selected || coreNode ||
                            viewport.zoom >= labelZoomThreshold + 0.7f
                        val labelText = node.hopNumber?.let { "#${it} ${node.label}" } ?: node.label
                        paint.textSize = 10.sp.toPx()
                        val labelWidth = paint.measureText(labelText)
                        val subtitleText = if (drawSubtitle) node.subtitle else ""
                        paint.textSize = 8.5.sp.toPx()
                        val subtitleWidth = if (subtitleText.isNotBlank()) {
                            paint.measureText(subtitleText)
                        } else {
                            0f
                        }
                        val textWidth = max(labelWidth, subtitleWidth)
                        val horizontalInset = (textWidth / 2f + 3.dp.toPx()).coerceAtMost(width / 2f)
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
                        val overlaps = drawnLabelRects.any { existing -> RectF.intersects(existing, rect) }
                        if (!overlaps || selected || coreNode) {
                            paint.textSize = 10.sp.toPx()
                            paint.typeface = Typeface.DEFAULT_BOLD
                            paint.color = if (selected) {
                                selectionRingColor.toArgb()
                            } else {
                                onSurface.toArgb()
                            }
                            drawContext.canvas.nativeCanvas.drawText(labelText, labelX, labelY, paint)
                            if (drawSubtitle) {
                                paint.textSize = 8.5.sp.toPx()
                                paint.typeface = Typeface.DEFAULT
                                paint.color = labelColor.toArgb()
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
                    onClick = { viewport = viewport.fit() },
                )
            }
        }

        if (selectedHostIp != null) {
            LanSelectedHostDetails(
                selectedHost = selectedHost,
                selectedNode = selectedNode,
                selectedIp = selectedHostIp,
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
    selectedIp: String,
) {
    val role = selectedHost?.role
        ?: selectedNode?.role
        ?: com.swp81x.nrsuite.core.lanscan.LanHostRole.UNKNOWN
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = selectedIp,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                selectedHost?.subnetLabel?.takeIf { it.isNotBlank() }?.let { subnet ->
                    LanValuePill(text = subnet, color = NrOnSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                }
                LanRolePill(role = role)
                selectedHost?.latencyMs?.let { latency ->
                    Spacer(Modifier.width(4.dp))
                    LanValuePill(text = "${latency}ms", color = NrOnSurfaceVariant)
                }
            }
            Text(
                text = when {
                    selectedHost != null -> lanHostPortsSummary(selectedHost)
                    selectedNode?.isGateway == true -> "Gateway"
                    selectedNode?.isHop == true -> "Route hop"
                    else -> "No open ports"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (selectedHost?.openPorts?.isNotEmpty() == true) StatusGreen else NrOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
