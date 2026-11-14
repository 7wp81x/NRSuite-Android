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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Search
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
import com.swp81x.nrsuite.core.nrf24.NRF24_LIVE_CHANNEL_LIMIT
import com.swp81x.nrsuite.core.nrf24.Nrf24SpectrumFrame
import com.swp81x.nrsuite.core.nrf24.Nrf24UiState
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

private const val MAX_SPECTRUM_ZOOM = 8f
private const val BAR_RELEASE_PER_SECOND = 0.35f
private const val PEAK_HOLD_DECAY_PER_SECOND = 0.05f
private const val NOISE_FLOOR = 0.02f

@Composable
internal fun Nrf24ModuleRoute(
    viewModel: MainViewModel,
    connected: Boolean,
    featureSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.nrf24.collectAsState()
    LaunchedEffect(connected, featureSupported) {
        if (connected && featureSupported) viewModel.refreshNrf24Status()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.stopNrf24(showStatus = false) }
    }
    Nrf24Screen(
        connected = connected,
        featureSupported = featureSupported,
        state = state,
        onScan = viewModel::startNrf24RealtimeScan,
        onStop = { viewModel.stopNrf24() },
        modifier = modifier,
    )
}

@Composable
fun Nrf24Screen(
    connected: Boolean,
    featureSupported: Boolean,
    state: Nrf24UiState,
    onScan: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestFrame = state.latestSpectrumFrame
    val canUseModule = connected && featureSupported
    val liveActive = state.continuousScanning || state.scanning
    val fabBusy = state.starting || state.stopping

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (canUseModule) {
                item {
                    ModuleStatusCard(
                        icon = Icons.Default.BarChart,
                        title = when {
                            state.errorMessage != null -> "Spectrum stream stopped"
                            state.continuousScanning -> "Live 2.4 GHz spectrum"
                            latestFrame != null -> "Spectrum history"
                            else -> "NRF24 spectrum ready"
                        },
                        subtitle = when {
                            state.stopping -> "Stopping spectrum stream…"
                            state.starting -> "Starting spectrum stream…"
                            state.errorMessage != null -> state.errorMessage
                            state.continuousScanning && latestFrame != null ->
                                if (latestFrame.activeChannels > 0) {
                                    "RPD/carrier stream · ${latestFrame.activeChannels} active · " +
                                        "peak CH ${latestFrame.peakChannel}"
                                } else {
                                    "RPD/carrier stream · no active channels"
                                }
                            state.continuousScanning -> "Waiting for the first spectrum frame…"
                            latestFrame != null -> "Last spectrum retained while stopped."
                            else -> "Tap Scan to start the live 2.4 GHz spectrum."
                        },
                        state = when {
                            state.errorMessage != null || state.heapGuardOk == false -> ModuleStatusState.ALERT
                            state.continuousScanning || state.scanning || fabBusy -> ModuleStatusState.RUNNING
                            else -> ModuleStatusState.READY
                        },
                    )
                }
            }

            item {
                SpectrumBarCard(
                    liveActive = liveActive,
                    frame = latestFrame,
                )
            }

            if (latestFrame == null && !liveActive) {
                item { EmptySpectrumCard(connected = connected, featureSupported = featureSupported) }
            }

            if (state.errorMessage != null && canUseModule) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = state.errorMessage,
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
                onClick = {
                    if (state.continuousScanning) onStop() else onScan()
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                enabled = !fabBusy,
                statusAction = if (state.continuousScanning || state.stopping) {
                    NrStatusAction.STOP
                } else {
                    NrStatusAction.START
                },
            ) {
                when {
                    fabBusy -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = if (state.stopping) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                    )
                    state.continuousScanning -> Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop NRF24 live spectrum stream",
                    )
                    else -> Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Start NRF24 live spectrum stream",
                    )
                }
            }
        }
    }
}

@Composable
private fun SpectrumBarCard(
    liveActive: Boolean,
    frame: Nrf24SpectrumFrame?,
) {
    var selectedChannel by remember { mutableStateOf<Int?>(null) }
    var displayedLevels by remember { mutableStateOf(FloatArray(NRF24_LIVE_CHANNEL_LIMIT)) }
    var targetLevels by remember { mutableStateOf(FloatArray(NRF24_LIVE_CHANNEL_LIMIT)) }
    var peakHold by remember { mutableStateOf(FloatArray(NRF24_LIVE_CHANNEL_LIMIT)) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var visibleStart by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(frame?.sequence) {
        if (frame == null) return@LaunchedEffect
        val next = FloatArray(NRF24_LIVE_CHANNEL_LIMIT) { channel ->
            (frame.levels.getOrElse(channel) { 0 }).coerceIn(0, 100) / 100f
        }
        targetLevels = next
        if (!liveActive) {
            displayedLevels = next
            peakHold = next.copyOf()
        }
    }

    LaunchedEffect(liveActive) {
        if (liveActive && frame == null) {
            displayedLevels = FloatArray(NRF24_LIVE_CHANNEL_LIMIT)
            targetLevels = FloatArray(NRF24_LIVE_CHANNEL_LIMIT)
            peakHold = FloatArray(NRF24_LIVE_CHANNEL_LIMIT)
        }
        if (!liveActive) return@LaunchedEffect

        var previousFrameNs = withFrameNanos { it }
        while (true) {
            withFrameNanos { nowNs ->
                val deltaSeconds = ((nowNs - previousFrameNs) / 1_000_000_000.0)
                    .toFloat()
                    .coerceIn(0f, 0.10f)
                previousFrameNs = nowNs
                if (deltaSeconds > 0f) {
                    val targets = targetLevels
                    val current = displayedLevels
                    val nextDisplay = FloatArray(NRF24_LIVE_CHANNEL_LIMIT)
                    var displayChanged = false
                    for (channel in 0 until NRF24_LIVE_CHANNEL_LIMIT) {
                        val target = targets[channel]
                        val value = if (target >= current[channel]) {
                            target
                        } else {
                            maxOf(target, current[channel] - BAR_RELEASE_PER_SECOND * deltaSeconds)
                        }
                        nextDisplay[channel] = value
                        if (value != current[channel]) displayChanged = true
                    }
                    if (displayChanged) displayedLevels = nextDisplay

                    val nextPeak = FloatArray(NRF24_LIVE_CHANNEL_LIMIT)
                    var peakChanged = false
                    for (channel in 0 until NRF24_LIVE_CHANNEL_LIMIT) {
                        val value = maxOf(
                            targets[channel],
                            peakHold[channel] - PEAK_HOLD_DECAY_PER_SECOND * deltaSeconds,
                        )
                        nextPeak[channel] = value
                        if (value != peakHold[channel]) peakChanged = true
                    }
                    if (peakChanged) peakHold = nextPeak
                }
            }
        }
    }

    val visibleSpan = NRF24_LIVE_CHANNEL_LIMIT / zoom
    val activeChannels = frame?.activeChannels ?: 0
    val peakChannel = frame?.peakChannel?.takeIf { it >= 0 && activeChannels > 0 }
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
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Spectrum bar visualizer",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "RPD + carrier activity · 126 nRF24 channels",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                Text(
                    text = when {
                        liveActive -> "LIVE · ${formatZoom(zoom)}"
                        frame != null -> "LAST · ${formatZoom(zoom)}"
                        else -> formatZoom(zoom)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = when {
                        liveActive -> StatusGreen
                        frame != null -> MaterialTheme.colorScheme.primary
                        else -> NrOnSurfaceVariant
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpectrumMetric(
                    label = "Active",
                    value = "$activeChannels/$NRF24_LIVE_CHANNEL_LIMIT",
                    valueColor = if (activeChannels > 0) MaterialTheme.colorScheme.primary
                    else NrOnSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                SpectrumMetric(
                    label = "Peak",
                    value = peakChannel?.let { "CH $it" } ?: "—",
                    valueColor = if (peakChannel != null) StatusAmber else NrOnSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                SpectrumMetric(
                    label = "Zoom",
                    value = formatZoom(zoom),
                    valueColor = NrOnSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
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
                                selectedChannel = channelAt(
                                    x = offset.x,
                                    width = size.width,
                                    start = visibleStart,
                                    span = visibleSpan,
                                )
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                val oldZoom = zoom
                                val oldSpan = NRF24_LIVE_CHANNEL_LIMIT / oldZoom
                                val focusChannel = visibleStart +
                                    (centroid.x / size.width.coerceAtLeast(1)) * oldSpan
                                val newZoom = (oldZoom * gestureZoom)
                                    .coerceIn(1f, MAX_SPECTRUM_ZOOM)
                                val newSpan = NRF24_LIVE_CHANNEL_LIMIT / newZoom
                                val panChannels = -(pan.x / size.width.coerceAtLeast(1)) * newSpan
                                zoom = newZoom
                                visibleStart = (
                                    focusChannel -
                                        (centroid.x / size.width.coerceAtLeast(1)) * newSpan +
                                        panChannels
                                    ).coerceIn(0f, NRF24_LIVE_CHANNEL_LIMIT - newSpan)
                            }
                        },
                ) {
                    val chartHeight = size.height
                    val pixelsPerChannel = size.width / visibleSpan
                    val barHeightMin = 2.dp.toPx()

                    repeat(4) { index ->
                        val y = chartHeight * index / 3f
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f,
                        )
                    }
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, chartHeight - 1f),
                        end = Offset(size.width, chartHeight - 1f),
                        strokeWidth = 1f,
                    )

                    val firstChannel = floor(visibleStart).toInt().coerceAtLeast(0)
                    val lastChannel = ceil(visibleStart + visibleSpan).toInt()
                        .coerceAtMost(NRF24_LIVE_CHANNEL_LIMIT - 1)
                    for (channel in firstChannel..lastChannel) {
                        val normalized = displayedLevels.getOrElse(channel) { 0f }
                            .coerceIn(0f, 1f)
                        val left = (channel - visibleStart) * pixelsPerChannel
                        val barHeight = maxOf(barHeightMin, chartHeight * normalized)
                        val top = chartHeight - barHeight
                        val color = when {
                            normalized < 0.35f -> SpectrumActivityLow
                            normalized < 0.65f -> SpectrumActivityMedium
                            else -> SpectrumActivityHigh
                        }
                        drawRect(
                            color = color,
                            topLeft = Offset(left, top),
                            size = Size(pixelsPerChannel, barHeight),
                        )

                        val peak = peakHold.getOrElse(channel) { 0f }
                        if (peak > NOISE_FLOOR) {
                            val lineY = chartHeight - chartHeight * peak
                            drawLine(
                                color = SpectrumActivityLow.copy(alpha = 0.55f),
                                start = Offset(left, lineY),
                                end = Offset(left + pixelsPerChannel, lineY),
                                strokeWidth = 1f,
                            )
                        }
                    }

                    selectedChannel?.let { channel ->
                        val left = (channel - visibleStart) * pixelsPerChannel
                        if (left >= 0f && left <= size.width) {
                            drawRect(
                                color = selectionColor.copy(alpha = 0.10f),
                                topLeft = Offset(left, 0f),
                                size = Size(pixelsPerChannel, chartHeight),
                            )
                            drawRect(
                                color = selectionColor.copy(alpha = 0.85f),
                                topLeft = Offset(left + 0.5.dp.toPx(), 0.5.dp.toPx()),
                                size = Size(
                                    (pixelsPerChannel - 1.dp.toPx()).coerceAtLeast(1f),
                                    chartHeight - 1.dp.toPx(),
                                ),
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                    }
                }
            }

            val infoText = selectedChannel?.let { channel ->
                val level = frame?.levels?.getOrNull(channel)?.coerceIn(0, 100) ?: 0
                "CH $channel   ${formatFrequency(channel)}   activity: $level%"
            } ?: "Touch a bar to inspect"
            Text(
                text = infoText,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(infoBackground, RoundedCornerShape(6.dp))
                    .border(0.5.dp, NrOutline.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = if (selectedChannel == null) mutedColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )

            val ticks = spectrumTicks(visibleStart, visibleSpan)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ticks.forEachIndexed { index, channel ->
                    Column(
                        horizontalAlignment = when (index) {
                            0 -> Alignment.Start
                            ticks.lastIndex -> Alignment.End
                            else -> Alignment.CenterHorizontally
                        },
                    ) {
                        Text(
                            text = "CH $channel",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = NrOnSurfaceVariant,
                        )
                        Text(
                            text = formatFrequencyShort(channel),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpectrumLegend(color = SpectrumActivityLow, label = "Low")
                SpectrumLegend(color = SpectrumActivityMedium, label = "Medium")
                SpectrumLegend(color = SpectrumActivityHigh, label = "High")
                SpectrumLegend(
                    color = SpectrumActivityLow.copy(alpha = 0.55f),
                    label = "Peak hold",
                )
            }
        }
    }
}

@Composable
private fun SpectrumMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun SpectrumLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(1.dp)),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
    }
}

@Composable
private fun EmptySpectrumCard(
    connected: Boolean,
    featureSupported: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = null,
                tint = NrOnSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "No spectrum yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = when {
                    !connected -> "Connect your NRSuite ESP32 over USB-OTG to use NRF24."
                    !featureSupported -> "Use a firmware build that advertises the nrf24 feature."
                    else -> "Tap Scan to start the live 2.4 GHz spectrum."
                },
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
    }
}

private fun channelAt(x: Float, width: Int, start: Float, span: Float): Int {
    if (width <= 0 || span <= 0f) return 0
    val fraction = (x / width.toFloat()).coerceIn(0f, 0.9999f)
    return (start + fraction * span).toInt().coerceIn(0, NRF24_LIVE_CHANNEL_LIMIT - 1)
}

private fun spectrumTicks(start: Float, span: Float): List<Int> {
    val step = when {
        span > 80f -> 16
        span > 40f -> 8
        span > 20f -> 4
        span > 10f -> 2
        else -> 1
    }
    val endChannel = (start + span).toInt().coerceAtMost(NRF24_LIVE_CHANNEL_LIMIT - 1)
    val firstTick = (ceil(start / step).toInt() * step).coerceAtLeast(0)
    val ticks = buildList {
        var channel = firstTick
        while (channel <= endChannel) {
            if (channel >= 0) add(channel)
            channel += step
        }
        if (endChannel == NRF24_LIVE_CHANNEL_LIMIT - 1 && lastOrNull() != NRF24_LIVE_CHANNEL_LIMIT - 1) {
            add(NRF24_LIVE_CHANNEL_LIMIT - 1)
        }
    }
    return ticks.ifEmpty { listOf(start.toInt().coerceIn(0, NRF24_LIVE_CHANNEL_LIMIT - 1)) }
}

private fun formatZoom(zoom: Float): String =
    String.format(Locale.US, "%.1f×", zoom)

private fun formatFrequency(channel: Int): String =
    String.format(Locale.US, "%.3f GHz", 2.400f + channel * 0.001f)

private fun formatFrequencyShort(channel: Int): String =
    String.format(Locale.US, "%.3f", 2.400f + channel * 0.001f)
