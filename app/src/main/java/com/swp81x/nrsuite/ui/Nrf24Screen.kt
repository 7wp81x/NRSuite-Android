package com.swp81x.nrsuite.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.nrf24.NRF24_MAX_CHANNEL
import com.swp81x.nrsuite.core.nrf24.NRF24_MAX_PAYLOAD_SIZE
import com.swp81x.nrsuite.core.nrf24.NRF24_MIN_CHANNEL
import com.swp81x.nrsuite.core.nrf24.NRF24_MIN_PAYLOAD_SIZE
import com.swp81x.nrsuite.core.nrf24.NRF24_RATES
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.nrf24.Nrf24ScanResult
import com.swp81x.nrsuite.core.nrf24.Nrf24UiState
import com.swp81x.nrsuite.core.nrf24.normalizeNrf24Address
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed

private fun buildLiveSpectrumLines(channels: List<com.swp81x.nrsuite.core.nrf24.Nrf24LiveChannel>): List<String> {
    val values = CharArray(126) { ' ' }
    channels.forEach { hit ->
        if (hit.channel in values.indices) {
            values[hit.channel] = when {
                hit.rpd && hit.carrier -> '@'
                hit.rpd -> 'R'
                hit.carrier -> 'C'
                else -> '.'
            }
        }
    }
    return (0 until 126 step 42).map { start ->
        val end = (start + 42).coerceAtMost(126)
        val prefix = start.toString().padStart(3, '0')
        "$prefix |${String(values, start, end - start)}|"
    }
}

@Composable
internal fun Nrf24ModuleRoute(
    viewModel: MainViewModel,
    connected: Boolean,
    featureSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.nrf24.collectAsState()
    Nrf24Screen(
        connected = connected,
        featureSupported = featureSupported,
        state = state,
        onRefresh = viewModel::refreshNrf24Status,
        onInit = viewModel::initNrf24,
        onStart = viewModel::startNrf24Listening,
        onStop = { viewModel.stopNrf24() },
        onScan = { viewModel.scanNrf24() },
        onMonitor = { channel -> viewModel.monitorNrf24(channel) },
        onDiagnostics = viewModel::refreshNrf24Diagnostics,
        onClearPackets = viewModel::clearNrf24Packets,
        onClearResults = viewModel::clearNrf24Scan,
        modifier = modifier,
    )
}

private fun spectrumScores(
    liveChannels: List<com.swp81x.nrsuite.core.nrf24.Nrf24LiveChannel>,
    result: Nrf24ScanResult?,
): List<Float> {
    val scores = FloatArray(126)
    if (result != null) {
        result.channels.forEach { channel ->
            if (channel.channel in scores.indices) {
                scores[channel.channel] = channel.score.toFloat()
            }
        }
    } else {
        liveChannels.forEach { hit ->
            if (hit.channel in scores.indices) {
                scores[hit.channel] = when {
                    hit.rpd && hit.carrier -> 3f
                    hit.rpd -> 2f
                    hit.carrier -> 1f
                    else -> 0f
                }
            }
        }
    }
    return scores.toList()
}

@Composable
private fun SpectrumWaveCard(
    state: Nrf24UiState,
    modifier: Modifier = Modifier,
) {
    val scores = spectrumScores(state.liveScanChannels, state.scanResult)
    val peakScore = scores.maxOrNull() ?: 0f
    val activeChannels = scores.count { it > 0f }
    val peakChannel = scores.indexOf(peakScore).takeIf { it >= 0 && peakScore > 0f }
    val primary = MaterialTheme.colorScheme.primary
    val outline = NrOutline
    val statusRed = StatusRed

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(
            1.dp,
            if (state.scanning) StatusGreen.copy(alpha = 0.65f)
            else NrOutline.copy(alpha = 0.30f),
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "2.4 GHz spectrum",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "nRF24 channels 0–125 · RPD + carrier",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                Text(
                    text = when {
                        state.scanning -> "LIVE SCAN"
                        state.monitoring -> "LIVE MONITOR"
                        state.scanResult != null -> "LAST SCAN"
                        else -> "IDLE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = when {
                        state.scanning || state.monitoring -> StatusGreen
                        state.scanResult != null -> MaterialTheme.colorScheme.primary
                        else -> NrOnSurfaceVariant
                    },
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
            ) {
                val chartTop = 6.dp.toPx()
                val chartBottom = size.height - 4.dp.toPx()
                val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
                val slotWidth = size.width / 126f
                val gap = (slotWidth * 0.22f).coerceAtMost(1.5f)
                val barWidth = (slotWidth - gap).coerceAtLeast(1f)

                // Horizontal activity grid.
                repeat(4) { index ->
                    val y = chartTop + chartHeight * index / 3f
                    drawLine(
                        color = outline.copy(alpha = 0.14f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f,
                    )
                }

                val scale = peakScore.coerceAtLeast(1f)
                scores.forEachIndexed { channel, score ->
                    val normalized = (score / scale).coerceIn(0f, 1f)
                    val barHeight = if (score <= 0f) {
                        2.dp.toPx()
                    } else {
                        (chartHeight * (0.10f + normalized * 0.90f)).coerceAtLeast(5.dp.toPx())
                    }
                    val top = chartBottom - barHeight
                    val color = if (score <= 0f) {
                        outline.copy(alpha = 0.18f)
                    } else {
                        lerp(primary, statusRed, normalized * 0.85f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(channel * slotWidth + gap / 2f, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(1.5f, 1.5f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf(0, 25, 50, 75, 100, 125).forEach { channel ->
                    Text(
                        text = channel.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = NrOnSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Active: $activeChannels/126",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (activeChannels > 0) MaterialTheme.colorScheme.primary
                    else NrOnSurfaceVariant,
                )
                Text(
                    text = peakChannel?.let { "Peak: CH $it · ${peakScore.toInt()}" }
                        ?: "Peak: —",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = "RPD/carrier",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun Nrf24Screen(
    connected: Boolean,
    featureSupported: Boolean,
    state: Nrf24UiState,
    onRefresh: () -> Unit,
    onInit: () -> Unit,
    onStart: (channel: Int, rate: String, address: String, payloadSize: Int, dynamicPayload: Boolean) -> Unit,
    onStop: () -> Unit,
    onScan: () -> Unit,
    onMonitor: (channel: Int) -> Unit,
    onDiagnostics: () -> Unit,
    onClearPackets: () -> Unit,
    onClearResults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var configExpanded by remember { mutableStateOf(true) }
    var channelText by remember { mutableStateOf(state.channel.toString()) }
    var addressText by remember { mutableStateOf(state.address) }
    var rate by remember { mutableStateOf(state.rate) }
    var payloadSize by remember { mutableStateOf(state.payloadSize.toFloat()) }
    var dynamicPayload by remember { mutableStateOf(state.dynamicPayload) }
    var scanExpanded by remember { mutableStateOf(true) }
    var monitorExpanded by remember { mutableStateOf(true) }
    var packetsExpanded by remember { mutableStateOf(true) }
    var diagnosticsExpanded by remember { mutableStateOf(true) }
    var serialExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(connected, featureSupported) {
        if (connected && featureSupported) onRefresh()
    }
    LaunchedEffect(state.channel, state.address, state.rate, state.payloadSize, state.dynamicPayload) {
        channelText = state.channel.toString()
        addressText = state.address
        rate = state.rate
        payloadSize = state.payloadSize.toFloat()
        dynamicPayload = state.dynamicPayload
    }
    LaunchedEffect(state.running) {
        if (state.running) configExpanded = false
    }

    val statusState = when {
        !connected || !featureSupported -> ModuleStatusState.DISCONNECTED
        state.errorMessage != null || state.heapGuardOk == false -> ModuleStatusState.ALERT
        state.running -> ModuleStatusState.RUNNING
        else -> ModuleStatusState.READY
    }
    val statusSubtitle = when {
        !connected -> "Connect an NRSuite ESP32 with the C3 NRF24 profile."
        !featureSupported -> "Connected firmware does not advertise NRF24 support."
        state.monitoring -> "Monitoring channel ${state.channel} · ${state.monitorBuckets.size} bucket(s)"
        state.scanning -> "Scanning channels 0–125…"
        state.listening -> "Listening on channel ${state.channel}"
        state.connected -> "NRF24 detected · ${state.packetCount} packet(s)"
        else -> state.statusMessage ?: "NRF24 not initialized."
    }
    val parsedChannel = channelText.toIntOrNull()?.coerceIn(NRF24_MIN_CHANNEL, NRF24_MAX_CHANNEL)
        ?: state.channel
    val normalizedAddress = normalizeNrf24Address(addressText)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ModuleStatusCard(
            icon = Icons.Default.SettingsRemote,
            title = "Spectrum Analyzer",
            subtitle = statusSubtitle,
            state = statusState,
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "SPI ${state.spiHz?.let { "${it / 1_000} kHz" } ?: "1 MHz"} · " +
                    "CSN ${state.pins.csn ?: "—"} · CE ${state.pins.ce ?: "—"}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = NrOnSurfaceVariant,
            )
            if (state.freeHeap != null || state.largestBlock != null) {
                Text(
                    text = "heap ${state.freeHeap ?: "—"} · largest ${state.largestBlock ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (state.heapGuardOk == false) StatusRed else NrOnSurfaceVariant,
                )
            }
        }

        SpectrumWaveCard(
            state = state,
            modifier = Modifier,
        )

        if (!connected || !featureSupported) {
            Text(
                text = if (!connected) {
                    "Connect your NRSuite ESP32 over USB-OTG to use NRF24."
                } else {
                    "Use a C3 firmware build that advertises the nrf24 feature."
                },
                style = MaterialTheme.typography.bodySmall,
                color = StatusAmber,
            )
        }

        state.errorMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = StatusRed,
            )
        }

        Nrf24Panel(
            title = "Configuration",
            expanded = configExpanded,
            onToggle = { configExpanded = !configExpanded },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Channel", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { channelText = (parsedChannel - 1).coerceAtLeast(NRF24_MIN_CHANNEL).toString() },
                    enabled = parsedChannel > NRF24_MIN_CHANNEL,
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease NRF24 channel")
                }
                Text(
                    text = parsedChannel.toString(),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.width(36.dp),
                )
                IconButton(
                    onClick = { channelText = (parsedChannel + 1).coerceAtMost(NRF24_MAX_CHANNEL).toString() },
                    enabled = parsedChannel < NRF24_MAX_CHANNEL,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase NRF24 channel")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NRF24_RATES.forEach { candidate ->
                    NrFilterChip(
                        selected = rate == candidate,
                        onClick = { rate = candidate },
                        label = candidate,
                    )
                }
            }
            OutlinedTextField(
                value = addressText,
                onValueChange = { addressText = it.uppercase().take(14) },
                label = { Text("Pipe address (5 bytes)") },
                supportingText = {
                    Text(
                        if (normalizedAddress.length == 10) {
                            "Normalized: $normalizedAddress"
                        } else {
                            "Enter exactly 10 hex characters."
                        },
                    )
                },
                singleLine = true,
                isError = normalizedAddress.length != 10,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Payload size: ${payloadSize.toInt()} bytes",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = payloadSize,
                onValueChange = { payloadSize = it },
                valueRange = NRF24_MIN_PAYLOAD_SIZE.toFloat()..NRF24_MAX_PAYLOAD_SIZE.toFloat(),
                steps = NRF24_MAX_PAYLOAD_SIZE - NRF24_MIN_PAYLOAD_SIZE - 1,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Dynamic payloads", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Use the length reported by the radio instead of a fixed payload size.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                Switch(
                    checked = dynamicPayload,
                    onCheckedChange = { dynamicPayload = it },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrPrimaryButton(
                    text = if (state.listening) "Listening" else "Start listening",
                    onClick = {
                        onStart(
                            parsedChannel,
                            rate,
                            normalizedAddress,
                            payloadSize.toInt(),
                            dynamicPayload,
                        )
                    },
                    enabled = connected && featureSupported && !state.starting &&
                        !state.listening && !state.scanning && !state.monitoring &&
                        normalizedAddress.length == 10,
                    leadingIcon = Icons.Default.PlayArrow,
                    compact = true,
                )
                NrSecondaryButton(
                    text = "Stop",
                    onClick = onStop,
                    enabled = state.running || state.initialized,
                    leadingIcon = Icons.Default.Stop,
                    compact = true,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrQuietButton(
                    text = "Detect / init",
                    onClick = onInit,
                    enabled = connected && featureSupported && !state.starting,
                    compact = true,
                )
                NrQuietButton(
                    text = "Diagnostics",
                    onClick = onDiagnostics,
                    enabled = connected && featureSupported && !state.starting,
                    compact = true,
                )
            }
        }

        Nrf24Panel(
            title = "Channel scan",
            expanded = scanExpanded,
            onToggle = { scanExpanded = !scanExpanded },
        ) {
            Text(
                text = if (state.scanning) {
                    "Scanning all nRF24 channels 0–125…"
                } else {
                    "RPD/carrier survey across the nRF24 channel range."
                },
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrPrimaryButton(
                    text = if (state.scanning) "Scanning…" else "Start scan",
                    onClick = onScan,
                    enabled = connected && featureSupported && !state.starting &&
                        !state.scanning && !state.monitoring,
                    compact = true,
                )
                NrQuietButton(
                    text = "Clear results",
                    onClick = onClearResults,
                    enabled = state.scanResult != null,
                    compact = true,
                )
            }
            if (state.liveScanChannels.isNotEmpty()) {
                Text(
                    text = "Live RPD/carrier spectrum: @=both R=RPD C=carrier",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                buildLiveSpectrumLines(state.liveScanChannels).forEach { line ->
                    Text(
                        text = line,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                        softWrap = false,
                    )
                }
            }
            state.scanResult?.let { result ->
                Text(
                    text = "${result.activeChannels} active channel(s) · " +
                        "${result.channelsScanned} scanned · ${result.passes} pass(es)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (result.topChannels.isEmpty()) {
                    Text(
                        "No channel activity detected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        result.topChannels.forEach { channel ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "CH ${channel.channel}",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.width(64.dp),
                                )
                                Text(
                                    "RPD ${channel.rpdHits} · carrier ${channel.carrierHits} · score ${channel.score}",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        Nrf24Panel(
            title = "Channel monitor",
            expanded = monitorExpanded,
            onToggle = { monitorExpanded = !monitorExpanded },
        ) {
            Text(
                text = "Sample one channel and aggregate RPD/carrier activity into bounded buckets.",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrPrimaryButton(
                    text = if (state.monitoring) "Monitoring…" else "Monitor channel $parsedChannel",
                    onClick = { onMonitor(parsedChannel) },
                    enabled = connected && featureSupported && !state.starting &&
                        !state.scanning && !state.monitoring,
                    compact = true,
                )
                NrSecondaryButton(
                    text = "Stop",
                    onClick = onStop,
                    enabled = state.monitoring,
                    compact = true,
                )
            }
            state.lastMonitor?.let { complete ->
                Text(
                    text = "Last monitor: CH ${complete.channel} · " +
                        "${complete.rpdHits}/${complete.samples} RPD hits",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.monitorBuckets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    state.monitorBuckets.takeLast(12).reversed().forEach { bucket ->
                        Text(
                            text = "bucket ${bucket.bucket} · ${bucket.elapsedMs} ms · " +
                                "samples ${bucket.samples} · RPD ${bucket.rpdHits} " +
                                "(${"%.1f".format(bucket.rpdPercent)}%)",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }
        }

        Nrf24Panel(
            title = "Recent packets",
            expanded = packetsExpanded,
            onToggle = { packetsExpanded = !packetsExpanded },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${state.packetCount} packet(s) · buffered ${state.packets.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onClearPackets,
                    enabled = state.packets.isNotEmpty(),
                ) {
                    Text("Clear")
                }
            }
            if (state.packets.isEmpty()) {
                Text(
                    text = "No packets received yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    state.packets.take(20).forEach { packet ->
                        Text(
                            text = "#${packet.counter} CH ${packet.channel} pipe ${packet.pipe} " +
                                "len ${packet.length} ${packet.dataHex}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        state.lastEventType?.let { eventType ->
            Nrf24Panel(
                title = "Serial monitor · last NRF24 event",
                expanded = serialExpanded,
                onToggle = { serialExpanded = !serialExpanded },
            ) {
                Text(
                    text = "type=$eventType",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = state.lastEventJson.orEmpty(),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                if (state.recentEvents.size > 1) {
                    Text(
                        text = "Recent events (${state.recentEvents.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    state.recentEvents.takeLast(12).reversed().forEach { line ->
                        Text(
                            text = line,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        state.diagnosticsText?.let { diagnostics ->
            Nrf24Panel(
                title = "Diagnostics",
                expanded = diagnosticsExpanded,
                onToggle = { diagnosticsExpanded = !diagnosticsExpanded },
            ) {
                Text(
                    text = diagnostics,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }

        state.statusMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Nrf24Panel(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(1.dp, NrOutline.copy(alpha = 0.30f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    )
                }
            }
            NrAnimatedVisibility(visible = expanded) {
                content()
            }
        }
    }
}
