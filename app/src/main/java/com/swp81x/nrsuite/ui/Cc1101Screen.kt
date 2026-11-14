package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.cc1101.CC1101_BINS
import com.swp81x.nrsuite.core.cc1101.Cc1101SpectrumFrame
import com.swp81x.nrsuite.core.cc1101.Cc1101UiState
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.SpectrumActivityHigh
import com.swp81x.nrsuite.ui.theme.SpectrumActivityLow
import com.swp81x.nrsuite.ui.theme.SpectrumActivityMedium
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

private const val CC1101_MAX_ZOOM = 8f
private const val CC1101_BAR_RELEASE_PER_SECOND = 0.35f
private const val CC1101_PEAK_DECAY_PER_SECOND = 0.05f
private const val CC1101_NOISE_FLOOR = 0.02f

@Composable
internal fun Cc1101ModuleRoute(
    viewModel: MainViewModel,
    connected: Boolean,
    featureSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.cc1101.collectAsState()
    LaunchedEffect(connected, featureSupported) {
        if (connected && featureSupported) viewModel.refreshCc1101Status()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.stopCc1101(showStatus = false) }
    }
    Cc1101Screen(
        connected = connected,
        featureSupported = featureSupported,
        state = state,
        onScan = viewModel::startCc1101Spectrum,
        onStop = { viewModel.stopCc1101() },
        modifier = modifier,
    )
}

@Composable
fun Cc1101Screen(
    connected: Boolean,
    featureSupported: Boolean,
    state: Cc1101UiState,
    onScan: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = state.latestFrame
    val canUse = connected && featureSupported
    val live = state.streaming || state.starting
    val busy = state.starting || state.stopping

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (canUse) {
                item {
                    ModuleStatusCard(
                        icon = Icons.Default.SettingsInputAntenna,
                        title = when {
                            state.errorMessage != null -> "CC1101 spectrum stopped"
                            state.streaming -> "Live 433 MHz spectrum"
                            latest != null -> "CC1101 spectrum history"
                            else -> "CC1101 spectrum ready"
                        },
                        subtitle = when {
                            state.stopping -> "Stopping CC1101 stream…"
                            state.starting -> "Starting CC1101 stream…"
                            state.errorMessage != null -> state.errorMessage
                            state.streaming && latest != null ->
                                "RSSI sweep · peak ${latest.peakRssiDbm} dBm @ " +
                                    String.format(Locale.US, "%.3f MHz", latest.peakFreqMhz)
                            state.streaming -> "Waiting for the first Sub-GHz frame…"
                            latest != null -> "Last Sub-GHz spectrum retained while stopped."
                            else -> "Tap Scan to start the 425–450 MHz RSSI sweep."
                        },
                        state = when {
                            state.errorMessage != null -> ModuleStatusState.ALERT
                            state.streaming || state.starting || state.stopping -> ModuleStatusState.RUNNING
                            else -> ModuleStatusState.READY
                        },
                    )
                }
            }

            item { Cc1101BarCard(liveActive = live, frame = latest) }

            if (latest == null && !live) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        border = BorderStroke(0.5.dp, NrOutline),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("No Sub-GHz spectrum yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Connect a CC1101 module and tap Scan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (state.errorMessage != null && canUse) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
        }

        if (connected && featureSupported) {
            ModuleActionFab(
                onClick = { if (state.streaming) onStop() else onScan() },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                enabled = !busy,
                statusAction = if (state.streaming || state.stopping) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                when {
                    busy -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = if (state.stopping) MaterialTheme.colorScheme.onError
                        else MaterialTheme.colorScheme.onPrimary,
                    )
                    state.streaming -> Icon(Icons.Default.Stop, contentDescription = "Stop CC1101 spectrum")
                    else -> Icon(Icons.Default.Search, contentDescription = "Start CC1101 spectrum")
                }
            }
        }
    }
}

@Composable
private fun Cc1101BarCard(
    liveActive: Boolean,
    frame: Cc1101SpectrumFrame?,
) {
    var selectedBin by remember { mutableStateOf<Int?>(null) }
    var displayed by remember { mutableStateOf(FloatArray(CC1101_BINS)) }
    var targets by remember { mutableStateOf(FloatArray(CC1101_BINS)) }
    var peakHold by remember { mutableStateOf(FloatArray(CC1101_BINS)) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var visibleStart by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(frame?.sequence) {
        if (frame == null) return@LaunchedEffect
        val next = FloatArray(CC1101_BINS) { index ->
            (frame.levels.getOrElse(index) { 0 }).coerceIn(0, 100) / 100f
        }
        targets = next
        if (!liveActive) {
            displayed = next
            peakHold = next.copyOf()
        }
    }

    LaunchedEffect(liveActive) {
        if (liveActive && frame == null) {
            displayed = FloatArray(CC1101_BINS)
            targets = FloatArray(CC1101_BINS)
            peakHold = FloatArray(CC1101_BINS)
        }
        if (!liveActive) return@LaunchedEffect
        var previousNs = withFrameNanos { it }
        while (true) {
            withFrameNanos { nowNs ->
                val dt = ((nowNs - previousNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.10f)
                previousNs = nowNs
                if (dt > 0f) {
                    val nextDisplay = FloatArray(CC1101_BINS)
                    var changed = false
                    for (i in 0 until CC1101_BINS) {
                        val target = targets[i]
                        val value = if (target >= displayed[i]) target
                        else maxOf(target, displayed[i] - CC1101_BAR_RELEASE_PER_SECOND * dt)
                        nextDisplay[i] = value
                        if (value != displayed[i]) changed = true
                    }
                    if (changed) displayed = nextDisplay
                    val nextPeak = FloatArray(CC1101_BINS)
                    var peakChanged = false
                    for (i in 0 until CC1101_BINS) {
                        val value = maxOf(targets[i], peakHold[i] - CC1101_PEAK_DECAY_PER_SECOND * dt)
                        nextPeak[i] = value
                        if (value != peakHold[i]) peakChanged = true
                    }
                    if (peakChanged) peakHold = nextPeak
                }
            }
        }
    }

    val visibleSpan = CC1101_BINS / zoom
    val activeBins = frame?.activeBins ?: 0
    val peakBin = frame?.peakBin?.takeIf { it in 0 until CC1101_BINS }
    val chartBackground = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val selectionColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val infoBackground = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sub-GHz spectrum", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("CC1101 RSSI · 425–450 MHz · 128 bins", style = MaterialTheme.typography.bodySmall, color = NrOnSurfaceVariant)
                }
                Text(
                    text = when {
                        liveActive -> "LIVE · ${formatZoom(zoom)}"
                        frame != null -> "LAST · ${formatZoom(zoom)}"
                        else -> formatZoom(zoom)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (liveActive) StatusGreen else NrOnSurfaceVariant,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric("Active", "$activeBins/$CC1101_BINS", if (activeBins > 0) MaterialTheme.colorScheme.primary else NrOnSurfaceVariant, Modifier.weight(1f))
                Metric(
                    "Peak",
                    frame?.let { String.format(Locale.US, "%.2f MHz", it.peakFreqMhz) } ?: "—",
                    if (peakBin != null) StatusAmber else NrOnSurfaceVariant,
                    Modifier.weight(1f),
                )
                Metric("RSSI", frame?.let { "${it.peakRssiDbm} dBm" } ?: "—", NrOnSurfaceVariant, Modifier.weight(1f))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(chartBackground, RoundedCornerShape(6.dp))
                    .border(0.5.dp, NrOutline.copy(alpha = 0.45f), RoundedCornerShape(6.dp)),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(visibleStart, visibleSpan) {
                            detectTapGestures { offset ->
                                selectedBin = binAt(offset.x, size.width, visibleStart, visibleSpan)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                val oldZoom = zoom
                                val oldSpan = CC1101_BINS / oldZoom
                                val focus = visibleStart + (centroid.x / size.width.coerceAtLeast(1)) * oldSpan
                                val newZoom = (oldZoom * gestureZoom).coerceIn(1f, CC1101_MAX_ZOOM)
                                val newSpan = CC1101_BINS / newZoom
                                val panBins = -(pan.x / size.width.coerceAtLeast(1)) * newSpan
                                zoom = newZoom
                                visibleStart = (focus - (centroid.x / size.width.coerceAtLeast(1)) * newSpan + panBins)
                                    .coerceIn(0f, CC1101_BINS - newSpan)
                            }
                        },
                ) {
                    val chartHeight = size.height
                    val pixelsPerBin = size.width / visibleSpan
                    repeat(4) { index ->
                        val y = chartHeight * index / 3f
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    drawLine(gridColor, Offset(0f, chartHeight - 1f), Offset(size.width, chartHeight - 1f), strokeWidth = 1f)

                    val first = floor(visibleStart).toInt().coerceAtLeast(0)
                    val last = ceil(visibleStart + visibleSpan).toInt().coerceAtMost(CC1101_BINS - 1)
                    for (bin in first..last) {
                        val normalized = displayed.getOrElse(bin) { 0f }.coerceIn(0f, 1f)
                        val left = (bin - visibleStart) * pixelsPerBin
                        val barHeight = maxOf(2.dp.toPx(), chartHeight * normalized)
                        val color = when {
                            normalized < 0.35f -> SpectrumActivityLow
                            normalized < 0.65f -> SpectrumActivityMedium
                            else -> SpectrumActivityHigh
                        }
                        drawRect(color, Offset(left, chartHeight - barHeight), Size(pixelsPerBin, barHeight))
                        val peak = peakHold.getOrElse(bin) { 0f }
                        if (peak > CC1101_NOISE_FLOOR) {
                            val y = chartHeight - chartHeight * peak
                            drawLine(
                                SpectrumActivityLow.copy(alpha = 0.55f),
                                Offset(left, y),
                                Offset(left + pixelsPerBin, y),
                                strokeWidth = 1f,
                            )
                        }
                    }
                    selectedBin?.let { bin ->
                        val left = (bin - visibleStart) * pixelsPerBin
                        if (left >= 0f && left <= size.width) {
                            drawRect(
                                selectionColor.copy(alpha = 0.10f),
                                Offset(left, 0f),
                                Size(pixelsPerBin, chartHeight),
                            )
                            drawRect(
                                selectionColor.copy(alpha = 0.85f),
                                Offset(left + 0.5.dp.toPx(), 0.5.dp.toPx()),
                                Size((pixelsPerBin - 1.dp.toPx()).coerceAtLeast(1f), chartHeight - 1.dp.toPx()),
                                style = Stroke(1.dp.toPx()),
                            )
                        }
                    }
                }
            }

            val info = selectedBin?.let { bin ->
                val rssi = frame?.rssiDbm?.getOrNull(bin) ?: -128
                val mhz = binToFrequency(frame, bin)
                "CH $bin   ${String.format(Locale.US, "%.3f", mhz)} MHz   RSSI: $rssi dBm"
            } ?: "Touch a bar to inspect"
            Text(
                text = info,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(infoBackground, RoundedCornerShape(6.dp))
                    .border(0.5.dp, NrOutline.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = if (selectedBin == null) mutedColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )

            val ticks = cc1101Ticks(frame, visibleStart, visibleSpan)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ticks.forEachIndexed { index, bin ->
                    val mhz = binToFrequency(frame, bin)
                    Column(
                        horizontalAlignment = when (index) {
                            0 -> Alignment.Start
                            ticks.lastIndex -> Alignment.End
                            else -> Alignment.CenterHorizontally
                        },
                    ) {
                        Text("${String.format(Locale.US, "%.2f", mhz)}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = NrOnSurfaceVariant)
                        Text("MHz", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = NrOnSurfaceVariant)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Legend(SpectrumActivityLow, "Low")
                Legend(SpectrumActivityMedium, "Medium")
                Legend(SpectrumActivityHigh, "High")
                Legend(SpectrumActivityLow.copy(alpha = 0.55f), "Peak hold")
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(1.dp)))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
    }
}

private fun binAt(x: Float, width: Int, start: Float, span: Float): Int {
    if (width <= 0 || span <= 0f) return 0
    val fraction = (x / width.toFloat()).coerceIn(0f, 0.9999f)
    return (start + fraction * span).toInt().coerceIn(0, CC1101_BINS - 1)
}

private fun binToFrequency(frame: Cc1101SpectrumFrame?, bin: Int): Float {
    val start = frame?.startMhz ?: 425.0f
    val end = frame?.endMhz ?: 450.0f
    return start + (end - start) * bin / (CC1101_BINS - 1).toFloat()
}

private fun cc1101Ticks(frame: Cc1101SpectrumFrame?, start: Float, span: Float): List<Int> {
    val stepBins = when {
        span > 80f -> 16
        span > 40f -> 8
        span > 20f -> 4
        span > 10f -> 2
        else -> 1
    }
    val endBin = (start + span).toInt().coerceAtMost(CC1101_BINS - 1)
    val first = (ceil(start / stepBins).toInt() * stepBins).coerceAtLeast(0)
    return buildList {
        var bin = first
        while (bin <= endBin) {
            add(bin)
            bin += stepBins
        }
        if (endBin == CC1101_BINS - 1 && lastOrNull() != CC1101_BINS - 1) add(CC1101_BINS - 1)
    }.ifEmpty {
        listOf(start.toInt().coerceIn(0, CC1101_BINS - 1))
    }
}

private fun formatZoom(zoom: Float): String = String.format(Locale.US, "%.1f×", zoom)
