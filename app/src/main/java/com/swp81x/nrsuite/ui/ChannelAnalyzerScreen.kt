package com.swp81x.nrsuite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import com.swp81x.nrsuite.core.wifi.WIFI_5G_CHANNELS
import com.swp81x.nrsuite.core.wifi.bandForWifiChannel
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrAccent
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import org.json.JSONObject

private data class AnalyzerAp(
    val ssid: String,
    val bssid: String,
    val channel: Int,
    val rssi: Int,
    val security: String,
    val wps: Boolean,
    val vendor: String?,
    val ouiWhitelisted: Boolean,
    val ouiBlacklisted: Boolean,
)

private val AnalyzerApPalette = listOf(
    Color(0xFF4FC3F7), Color(0xFF81C784), Color(0xFFFFB74D),
    Color(0xFFBA68C8), Color(0xFF4DB6AC), Color(0xFFFF8A65),
    Color(0xFF7986CB), Color(0xFFDCE775), Color(0xFFF06292),
    Color(0xFF64B5F6), Color(0xFFA1887F), Color(0xFF90A4AE),
)

private fun analyzerApColor(bssid: String): Color =
    AnalyzerApPalette[(bssid.hashCode() and 0x7fffffff) % AnalyzerApPalette.size]

private data class ChannelStat(
    val channel: Int,
    val accessPoints: Int,
    val strongestRssi: Int,
    val openCount: Int,
    val wpsCount: Int,
)

@Composable
fun ChannelAnalyzerScreen(
    connected: Boolean,
    scanning: Boolean,
    networks: List<JSONObject>,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var bandFilter by rememberSaveable { mutableIntStateOf(0) }
    var selectedChannel by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedBssid by rememberSaveable { mutableStateOf<String?>(null) }
    var showSelectedOnly by rememberSaveable { mutableStateOf(false) }

    val aps = remember(networks) {
        networks.mapNotNull { network ->
            val bssid = network.optString("bssid")
            val channel = network.optInt("channel", 0)
            if (bssid.isBlank() || channel <= 0) {
                null
            } else {
                AnalyzerAp(
                    ssid = network.optString("ssid").ifBlank { "(hidden)" },
                    bssid = bssid,
                    channel = channel,
                    rssi = network.optInt("rssi", -127),
                    security = network.optString("security", "?"),
                    wps = network.optBoolean("wps"),
                    vendor = network.optString("vendor").takeIf { it.isNotBlank() },
                    ouiWhitelisted = network.optBoolean("oui_whitelisted"),
                    ouiBlacklisted = network.optBoolean("oui_blacklisted"),
                )
            }
        }.sortedByDescending { it.rssi }
    }
    val stats = remember(aps) {
        aps.groupBy { it.channel }
            .map { (channel, channelAps) ->
                ChannelStat(
                    channel = channel,
                    accessPoints = channelAps.size,
                    strongestRssi = channelAps.maxOf { it.rssi },
                    openCount = channelAps.count {
                        it.security.equals("OPEN", ignoreCase = true) ||
                            it.security.equals("NONE", ignoreCase = true)
                    },
                    wpsCount = channelAps.count { it.wps },
                )
            }
            .sortedBy { it.channel }
    }
    val filteredAps = remember(aps, bandFilter) {
        when (bandFilter) {
            1 -> aps.filter { it.channel <= 14 }
            2 -> aps.filter { it.channel > 14 }
            else -> aps
        }
    }
    val stats2g = stats.filter { it.channel <= 14 }
    val stats5g = stats.filter { it.channel > 14 }
    val selectedStat = stats.firstOrNull { it.channel == selectedChannel }
    val selectedAp = aps.firstOrNull { it.bssid == selectedBssid }
    val displayedAps = if (showSelectedOnly) {
        filteredAps.filter { it.channel == selectedChannel }
    } else {
        filteredAps
    }
    val maxAps = stats.maxOfOrNull { it.accessPoints }?.coerceAtLeast(1) ?: 1
    val strongestRssi = aps.maxOfOrNull { it.rssi }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "WiFi Signal Graph",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NrOnSurface,
                            )
                            Text(
                                text = when {
                                    scanning -> "Scanning allowed channels..."
                                    aps.isEmpty() -> "Tap Scan to populate the analyzer."
                                    else -> "${aps.size} APs across ${stats.size} channels"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                    if (aps.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SummaryMetric("APs", aps.size.toString(), Modifier.weight(1f))
                            SummaryMetric("Strongest", strongestRssi?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                            SummaryMetric("Open", aps.count { it.security.equals("OPEN", true) || it.security.equals("NONE", true) }.toString(), Modifier.weight(1f))
                            SummaryMetric("WPS", aps.count { it.wps }.toString(), Modifier.weight(1f))
                        }
                    }
                }
            }

            when {
                aps.isEmpty() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(
                            Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (scanning) "Scanning..." else "No APs found yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NrOnSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (scanning) {
                                    "Looking for access points on allowed channels."
                                } else {
                                    "Tap the scan button to populate signal and channel data."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    ChannelSpectrumChart(
                        aps = filteredAps,
                        bandFilter = bandFilter,
                        selectedChannel = selectedChannel,
                        selectedBssid = selectedBssid,
                        onSelectChannel = { channel ->
                            selectedChannel = channel
                            selectedBssid = null
                        },
                        onSelectAp = { ap ->
                            selectedChannel = ap.channel
                            selectedBssid = ap.bssid
                        },
                    )
                    selectedAp?.let { ap ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = NrSurface),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(10.dp)
                                        .background(analyzerApColor(ap.bssid), RoundedCornerShape(50)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = ap.ssid,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${ap.bssid} · ch ${ap.channel} · ${ap.rssi} dBm · ${ap.security}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } ?: selectedStat?.let { stat ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = NrSurface),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Selected · Channel ${stat.channel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NrAccent,
                                    )
                                    Text(
                                        text = "${bandForWifiChannel(stat.channel).label} · " +
                                            "${stat.accessPoints} AP(s) · strongest ${stat.strongestRssi} dBm",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "open ${stat.openCount} · WPS ${stat.wpsCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = StatusAmber,
                                )
                            }
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Nearby APs",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    color = NrOnSurface,
                                )
                                Text(
                                    text = "${displayedAps.size}/${aps.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = NrOnSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                NrFilterChip(
                                    selected = !showSelectedOnly && bandFilter == 0,
                                    onClick = {
                                        showSelectedOnly = false
                                        bandFilter = 0
                                    },
                                    label = "All",
                                )
                                NrFilterChip(
                                    selected = showSelectedOnly,
                                    onClick = { showSelectedOnly = true },
                                    label = "Selected",
                                    enabled = selectedChannel != null,
                                )
                                NrFilterChip(
                                    selected = !showSelectedOnly && bandFilter == 1,
                                    onClick = {
                                        showSelectedOnly = false
                                        bandFilter = 1
                                    },
                                    label = "2.4 GHz",
                                )
                                NrFilterChip(
                                    selected = !showSelectedOnly && bandFilter == 2,
                                    onClick = {
                                        showSelectedOnly = false
                                        bandFilter = 2
                                    },
                                    label = "5 GHz",
                                    enabled = stats5g.isNotEmpty(),
                                )
                            }
                            if (displayedAps.isEmpty()) {
                                Text(
                                    text = if (showSelectedOnly) {
                                        "No APs on the selected channel."
                                    } else {
                                        "No APs match this band filter."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 320.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    items(displayedAps, key = { it.bssid }) { ap ->
                                        NetworkTargetRow(
                                            ssid = ap.ssid,
                                            bssid = ap.bssid,
                                            channel = ap.channel,
                                            rssi = ap.rssi,
                                            security = ap.security,
                                            wps = ap.wps,
                                            vendor = ap.vendor,
                                            ouiWhitelisted = ap.ouiWhitelisted,
                                            ouiBlacklisted = ap.ouiBlacklisted,
                                            selected = selectedBssid == ap.bssid,
                                            showSelectionIndicator = true,
                                            onClick = {
                                                selectedChannel = ap.channel
                                                selectedBssid = ap.bssid
                                                showSelectedOnly = true
                                            },
                                            accentColor = analyzerApColor(ap.bssid),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(84.dp))
        }

        if (connected) {
            ModuleActionFab(
                onClick = { if (!scanning) onScan() },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                statusAction = NrStatusAction.START,
            ) {
                if (scanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "Scan channels",
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
            color = NrOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChannelSpectrumChart(
    aps: List<AnalyzerAp>,
    bandFilter: Int,
    selectedChannel: Int?,
    selectedBssid: String?,
    onSelectChannel: (Int) -> Unit,
    onSelectAp: (AnalyzerAp) -> Unit,
) {
    val observed5GChannels = remember(aps) {
        aps.asSequence()
            .map { it.channel }
            .filter { it in WIFI_5G_CHANNELS }
            .distinct()
            .sorted()
            .toList()
    }
    val channels = remember(bandFilter, observed5GChannels) {
        when (bandFilter) {
            1 -> (1..13).toList()
            2 -> observed5GChannels
            else -> (1..13).toList() + observed5GChannels
        }
    }
    if (channels.isEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                text = "No 5 GHz APs found in the latest scan.",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
                modifier = Modifier.padding(14.dp),
            )
        }
        return
    }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var scrollX by rememberSaveable { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val gridColor = NrOutline.copy(alpha = 0.45f)
    val channelLabelColor = NrOnSurfaceVariant.toArgb()
    val baseWidthDp = ((channels.size + 2).coerceAtLeast(4) * 64).dp
    val selectedIndex = selectedChannel?.let { channel ->
        channels.indexOf(channel).takeIf { it >= 0 }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val baseWidthPx = with(density) { baseWidthDp.toPx() }
        val minZoom = 0.25f
        fun widthPxForZoom(value: Float): Float = baseWidthPx * value

        fun maxScrollForZoom(value: Float): Int =
            (widthPxForZoom(value) - viewportWidthPx).roundToInt().coerceAtLeast(0)

        fun applyTransform(newZoom: Float, centroidX: Float, panX: Float) {
            val clamped = newZoom.coerceIn(minZoom, 4f)
            val oldZoom = zoom
            val focusViewportX = centroidX - scrollX
            val zoomedScroll = centroidX * (clamped / oldZoom) - focusViewportX
            val target = (zoomedScroll - panX).roundToInt()
            zoom = clamped
            scrollX = target.coerceIn(0, maxScrollForZoom(clamped))
        }

        fun zoomToSelectedOrCenter(newZoom: Float) {
            val clamped = newZoom.coerceIn(minZoom, 4f)
            val index = selectedIndex
            if (index != null && channels.size > 1) {
                val newWidthPx = widthPxForZoom(clamped)
                val sidePadding = with(density) { 18.dp.toPx() }
                val fraction = index / (channels.size - 1f)
                val selectedX = sidePadding + fraction * (newWidthPx - sidePadding * 2f)
                zoom = clamped
                scrollX = (selectedX - viewportWidthPx / 2f)
                    .roundToInt()
                    .coerceIn(0, maxScrollForZoom(clamped))
            } else {
                val focusChartX = scrollX + viewportWidthPx / 2f
                val focusViewportX = viewportWidthPx / 2f
                val target = focusChartX * (clamped / zoom) - focusViewportX
                zoom = clamped
                scrollX = target.roundToInt().coerceIn(0, maxScrollForZoom(clamped))
            }
        }

        val chartWidthDp = baseWidthDp * zoom
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Signal overlap",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { zoomToSelectedOrCenter(zoom - 0.25f) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                    ) { Text("−") }
                    Text(
                        text = "${"%.2f".format(zoom)}×",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    TextButton(
                        onClick = { zoomToSelectedOrCenter(zoom + 0.25f) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                    ) { Text("+") }
                }
                Text(
                    text = "Each color represents an AP · drag to pan · pinch to zoom · tap to select.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    Canvas(
                        modifier = Modifier
                            .requiredWidth(chartWidthDp)
                            .height(200.dp)
                            .offset { IntOffset(-scrollX, 0) }
                            .pointerInput(Unit) {
                                detectTransformGestures { centroid, pan, zoomChange, _ ->
                                    applyTransform(
                                        newZoom = zoom * zoomChange,
                                        centroidX = centroid.x,
                                        panX = pan.x,
                                    )
                                }
                            }
                            .pointerInput(channels, aps) {
                                detectTapGestures { offset ->
                                    val channelStep = size.width / (channels.size + 1f)
                                    val index = if (channelStep <= 0f) {
                                        0
                                    } else {
                                        (offset.x / channelStep - 1f)
                                            .roundToInt()
                                            .coerceIn(channels.indices)
                                    }
                                    val channel = channels[index]
                                    val top = 12.dp.toPx()
                                    val bottom = size.height - 30.dp.toPx()
                                    val plotHeight = bottom - top
                                    val candidates = aps.filter { it.channel == channel }
                                    val nearestAp = candidates.minByOrNull { ap ->
                                        val amplitude = ((ap.rssi + 100f) / 68f).coerceIn(0.16f, 1f)
                                        val peakY = bottom - amplitude * plotHeight
                                        abs(peakY - offset.y)
                                    }
                                    if (nearestAp != null) {
                                        onSelectAp(nearestAp)
                                    } else {
                                        onSelectChannel(channel)
                                    }
                                }
                            },
                    ) {
                        val channelStep = size.width / (channels.size + 1f)
                        val left = channelStep
                        val right = size.width - channelStep
                        val top = 12.dp.toPx()
                        val bottom = size.height - 30.dp.toPx()
                        val plotHeight = bottom - top
                        val step = channelStep
                        val drawStep = channelStep
                        val channelIndex = channels.withIndex().associate { it.value to it.index }
                        val selectedIndexForDraw = selectedChannel?.let(channelIndex::get)

                        repeat(5) { stripe ->
                            val y = top + plotHeight * stripe / 4f
                            drawLine(
                                color = gridColor,
                                start = Offset(left, y),
                                end = Offset(right, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        if (selectedIndexForDraw != null) {
                            val x = if (channels.size > 1) {
                                left + selectedIndexForDraw * step
                            } else {
                                (left + right) / 2f
                            }
                            drawLine(
                                color = primary.copy(alpha = 0.40f),
                                start = Offset(x, top),
                                end = Offset(x, bottom),
                                strokeWidth = 1.5.dp.toPx(),
                            )
                        }

                        aps.forEach { ap ->
                            val index = channelIndex[ap.channel] ?: return@forEach
                            val centerX = if (channels.size > 1) {
                                left + index * step
                            } else {
                                (left + right) / 2f
                            }
                            val halfWidth = drawStep * 0.95f
                            val amplitude = ((ap.rssi + 100f) / 68f).coerceIn(0.16f, 1f)
                            val peakY = bottom - amplitude * plotHeight
                            val color = analyzerApColor(ap.bssid)
                            val isSelectedAp = ap.bssid == selectedBssid
                            val samples = 22
                            val curve = Path()
                            val fill = Path()
                            fill.moveTo(centerX - halfWidth, bottom)
                            for (sample in 0..samples) {
                                val t = sample / samples.toFloat()
                                val x = centerX - halfWidth + (halfWidth * 2f * t)
                                val normalized = (x - centerX) / (drawStep * 0.48f)
                                val y = bottom - (bottom - peakY) * exp(-0.5f * normalized * normalized)
                                if (sample == 0) {
                                    curve.moveTo(x, y)
                                } else {
                                    curve.lineTo(x, y)
                                }
                                fill.lineTo(x, y)
                            }
                            fill.lineTo(centerX + halfWidth, bottom)
                            fill.close()
                            drawPath(
                                path = fill,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        color.copy(alpha = if (isSelectedAp) 0.32f else 0.20f),
                                        color.copy(alpha = 0.02f),
                                    ),
                                    startY = top,
                                    endY = bottom,
                                ),
                            )
                            drawPath(
                                path = curve,
                                color = color.copy(alpha = if (isSelectedAp) 1f else 0.78f),
                                style = Stroke(width = if (isSelectedAp) 2.8.dp.toPx() else 1.5.dp.toPx()),
                            )
                            drawCircle(
                                color = color,
                                radius = if (isSelectedAp) 3.6.dp.toPx() else 2.4.dp.toPx(),
                                center = Offset(centerX, peakY),
                            )
                        }

                        val labelPaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            textAlign = android.graphics.Paint.Align.CENTER
                            textSize = 10.sp.toPx()
                            color = channelLabelColor
                        }
                        channels.forEachIndexed { index, channel ->
                            drawContext.canvas.nativeCanvas.drawText(
                                "CH $channel",
                                left + index * step,
                                bottom + 20.dp.toPx(),
                                labelPaint,
                            )
                        }

                        // Boundary gutters keep first/last AP profiles from looking clipped.
                        val boundaryPaint = android.graphics.Paint(labelPaint).apply {
                            color = channelLabelColor and 0x60FFFFFF
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            "CH 0",
                            left - step / 2f,
                            bottom + 20.dp.toPx(),
                            boundaryPaint,
                        )
                        val endLabel = if (channels.last() in 1..13) {
                            "CH ${channels.last() + 1}"
                        } else {
                            "—"
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            endLabel,
                            right + step / 2f,
                            bottom + 20.dp.toPx(),
                            boundaryPaint,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpectrumLegendDot(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, RoundedCornerShape(50)),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
    }
}
