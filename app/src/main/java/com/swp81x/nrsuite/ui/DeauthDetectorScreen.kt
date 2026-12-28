package com.swp81x.nrsuite.ui

import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.defense.AlertConfidence
import com.swp81x.nrsuite.core.defense.DeauthAlert
import com.swp81x.nrsuite.core.defense.DeauthChannelMode
import com.swp81x.nrsuite.core.defense.DeauthFeedEntry
import com.swp81x.nrsuite.core.defense.DeauthFeedFilter
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wifi.WifiBand
import com.swp81x.nrsuite.ui.util.rssiToProximity
import com.swp81x.nrsuite.ui.util.threatProximityColor
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.TargetListEmptyCard
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.ChannelModeToggle
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.WifiBandConfigSection
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

@Composable
fun DeauthDetectorScreen(
    connected: Boolean,
    running: Boolean,
    channelMode: DeauthChannelMode,
    onChannelModeChange: (DeauthChannelMode) -> Unit,
    hopIntervalMs: Int,
    onHopIntervalChange: (Int) -> Unit,
    currentHopChannel: Int? = null,
    framesPerSecond: Int,
    totalFrames: Int,
    uniqueSourceCount: Int,
    thresholdFramesPerSecond: Int,
    activeAlert: DeauthAlert?,
    feed: List<DeauthFeedEntry>,
    feedFilter: DeauthFeedFilter,
    scanResults: List<NetworkTarget>,
    selectedTarget: NetworkTarget?,
    channel: Int,
    onSelectTarget: (NetworkTarget) -> Unit,
    onScanClick: () -> Unit,
    onStopScan: () -> Unit,
    isScanning: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    onFeedFilterChange: (DeauthFeedFilter) -> Unit,
    onClearFeed: () -> Unit,
    onStart: (WifiBand) -> Unit,
    onStop: () -> Unit,
    onLocateClick: () -> Unit = {},
    showBandSelector: Boolean = false,
    fiveGhzAvailable: Boolean = false,
    fiveGhzUnavailableMessage: String = "",
    modifier: Modifier = Modifier,
) {
    var configExpanded by remember { mutableStateOf(true) }
    var confirmStart by remember { mutableStateOf(false) }
    var band by rememberSaveable { mutableStateOf(WifiBand.AUTO) }

    LaunchedEffect(running, moduleStartPending) {
        if (running || moduleStartPending) configExpanded = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            DetectorStatusCard(
                running = running,
                connected = connected,
                alert = activeAlert,
                onLocateClick = onLocateClick,
            )
            Spacer(Modifier.height(10.dp))

            if (running || activeAlert != null) {
                LiveStatsRow(
                    framesPerSecond = framesPerSecond,
                    totalFrames = totalFrames,
                    uniqueSourceCount = uniqueSourceCount,
                    thresholdFramesPerSecond = thresholdFramesPerSecond,
                )
                Spacer(Modifier.height(10.dp))
            }

            ConfigZone(
                connected = connected,
                running = running,
                expanded = configExpanded,
                channelMode = channelMode,
                band = band,
                hopIntervalMs = hopIntervalMs,
                currentHopChannel = currentHopChannel,
                scanResults = scanResults,
                selectedTarget = selectedTarget,
                isScanning = isScanning,
                onToggle = { configExpanded = !configExpanded },
                onChannelModeChange = onChannelModeChange,
                onBandSelected = { band = it },
                onHopIntervalChange = onHopIntervalChange,
                showBandSelector = showBandSelector,
                fiveGhzAvailable = fiveGhzAvailable,
                fiveGhzUnavailableMessage = fiveGhzUnavailableMessage,
                onScanClick = onScanClick,
                onStopScan = onStopScan,
                scanActive = scanActive,
                onSelectTarget = onSelectTarget,
            )

            if (!configExpanded && selectedTarget != null) {
                Spacer(Modifier.height(10.dp))
                SelectedTargetInfoCard(
                    ssid = selectedTarget.ssid,
                    bssid = selectedTarget.bssid,
                    channel = selectedTarget.channel,
                    rssi = selectedTarget.rssi,
                    security = selectedTarget.security,
                    wps = selectedTarget.wps,
                    wpsLockState = selectedTarget.wpsLockState,
                    vendor = selectedTarget.vendor,
                    ouiWhitelisted = selectedTarget.ouiWhitelisted,
                    ouiBlacklisted = selectedTarget.ouiBlacklisted,
                )
            }

            Spacer(Modifier.height(10.dp))

            if (feed.isNotEmpty()) {
                DetectionFeedCard(
                    feed = feed,
                    feedFilter = feedFilter,
                    onFeedFilterChange = onFeedFilterChange,
                    onClearFeed = onClearFeed,
                )
            }

            Spacer(Modifier.height(80.dp))
        }

        val canStart = when (channelMode) {
            DeauthChannelMode.TARGETED -> selectedTarget != null
            DeauthChannelMode.HOPPING -> true
        }
        if (connected) {
            ModuleActionFab(
                onClick = {
                    if (moduleStartPending) return@ModuleActionFab
                    if (running) {
                        onStop()
                    } else if (canStart) {
                        confirmStart = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                enabled = running || canStart,
                statusAction = if (running) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (moduleStartPending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                    )
                }
            }
        }
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start monitoring?") },
            text = {
                Text(
                    if (channelMode == DeauthChannelMode.HOPPING) {
                        "The ESP32 will switch to monitor mode and hop across all channels " +
                            "every $hopIntervalMs ms."
                    } else {
                        "The ESP32 will switch to monitor mode on channel $channel " +
                            "to watch ${selectedTarget?.ssid ?: "the selected target"}."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        configExpanded = false
                        onStart(band)
                        confirmStart = false
                    },
                ) {
                    Text("Start")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun DetectorStatusCard(
    running: Boolean,
    connected: Boolean,
    alert: DeauthAlert?,
    onLocateClick: () -> Unit,
) {
    val state = when {
        alert != null && alert.confidence == AlertConfidence.HIGH -> ModuleStatusState.ALERT
        alert != null -> ModuleStatusState.RUNNING
        !connected -> ModuleStatusState.DISCONNECTED
        running -> ModuleStatusState.RUNNING
        else -> ModuleStatusState.READY
    }
    ModuleStatusCard(
        icon = Icons.Default.Shield,
        title = if (alert != null) "Deauth attack detected" else "Deauth Detector",
        subtitle = when {
            alert != null -> "${alert.ssid} · ch ${alert.channel}"
            running -> "Monitoring · no current deauth activity"
            else -> "Ready · start monitoring to watch for deauth activity."
        },
        state = state,
    ) {
        if (alert != null) {
            if (alert.possiblySpoofed) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = StatusAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Source MAC may be spoofed",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "${rssiToProximity(alert.dominantSourceRssi).label} " +
                    "(${alert.dominantSourceRssi} dBm)",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = threatProximityColor(alert.dominantSourceRssi),
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NrSecondaryButton(
                    text = "Locate",
                    onClick = onLocateClick,
                    compact = true,
                )
                Spacer(Modifier.weight(1f))
                ConfidenceBadge(alert.confidence)
            }
        }
    }
}

@Composable
private fun ConfidenceBadge(confidence: AlertConfidence) {
    val (label, color) = when (confidence) {
        AlertConfidence.HIGH -> "High confidence" to StatusRed
        AlertConfidence.MEDIUM -> "Medium confidence" to StatusAmber
        AlertConfidence.LOW -> "Possible false alarm" to StatusNeutral
    }
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun LiveStatsRow(
    framesPerSecond: Int,
    totalFrames: Int,
    uniqueSourceCount: Int,
    thresholdFramesPerSecond: Int,
) {
    val fpsColor = if (framesPerSecond > thresholdFramesPerSecond) StatusRed else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatCell(
            label = "Frames/s",
            value = framesPerSecond.toString(),
            valueColor = fpsColor,
            modifier = Modifier.weight(1f),
        )
        StatCell(
            label = "Total",
            value = totalFrames.toString(),
            modifier = Modifier.weight(1f),
        )
        StatCell(
            label = "Sources",
            value = uniqueSourceCount.toString(),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = valueColor,
            )
        }
    }
}

@Composable
private fun ConfigZone(
    connected: Boolean,
    running: Boolean,
    expanded: Boolean,
    channelMode: DeauthChannelMode,
    band: WifiBand,
    hopIntervalMs: Int,
    currentHopChannel: Int?,
    scanResults: List<NetworkTarget>,
    selectedTarget: NetworkTarget?,
    isScanning: Boolean,
    scanActive: Boolean,
    onToggle: () -> Unit,
    onChannelModeChange: (DeauthChannelMode) -> Unit,
    onBandSelected: (WifiBand) -> Unit,
    onHopIntervalChange: (Int) -> Unit,
    showBandSelector: Boolean,
    fiveGhzAvailable: Boolean,
    fiveGhzUnavailableMessage: String,
    onScanClick: () -> Unit,
    onStopScan: () -> Unit,
    onSelectTarget: (NetworkTarget) -> Unit,
) {
    val controlsEnabled = connected && !running

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.WifiTethering,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Target & channel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            running && channelMode == DeauthChannelMode.HOPPING ->
                                "Hopping · ch ${currentHopChannel ?: "-"}"
                            running -> "Monitoring ${selectedTarget?.ssid ?: "target"}"
                            channelMode == DeauthChannelMode.TARGETED ->
                                selectedTarget?.ssid ?: "No target selected"
                            else -> "Hopping all channels"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                    )
                }
            }

            NrAnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Mode",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(6.dp))
                    ChannelModeToggle(
                        fixed = channelMode == DeauthChannelMode.TARGETED,
                        enabled = controlsEnabled,
                        onFixedChange = { fixed ->
                            onChannelModeChange(
                                if (fixed) DeauthChannelMode.TARGETED else DeauthChannelMode.HOPPING,
                            )
                        },
                    )
                    if (channelMode == DeauthChannelMode.HOPPING) {
                        WifiBandConfigSection(
                            visible = showBandSelector,
                            band = band,
                            fiveGhzAvailable = fiveGhzAvailable,
                            fiveGhzUnavailableMessage = fiveGhzUnavailableMessage,
                            onBandSelected = onBandSelected,
                            enabled = controlsEnabled,
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    if (channelMode == DeauthChannelMode.TARGETED) {
                        TargetScanButton(
                            scanActive = scanActive,
                            scanning = isScanning,
                            enabled = controlsEnabled,
                            onStartScan = onScanClick,
                            onStopScan = onStopScan,
                        )
                        selectedTarget?.let { target ->
                            Spacer(Modifier.height(8.dp))
                            SelectedTargetInfoCard(
                                ssid = target.ssid,
                                bssid = target.bssid,
                                channel = target.channel,
                                rssi = target.rssi,
                                security = target.security,
                                wps = target.wps,
                                wpsLockState = target.wpsLockState,
                                vendor = target.vendor,
                                ouiWhitelisted = target.ouiWhitelisted,
                                ouiBlacklisted = target.ouiBlacklisted,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (scanResults.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(scanResults, key = { it.bssid }) { target ->
                                    NetworkTargetRow(
                                        ssid = target.ssid,
                                        bssid = target.bssid,
                                        channel = target.channel,
                                        rssi = target.rssi,
                                        security = target.security,
                                        wps = target.wps,
                                        wpsLockState = target.wpsLockState,
                                        vendor = target.vendor,
                                        ouiWhitelisted = target.ouiWhitelisted,
                                        ouiBlacklisted = target.ouiBlacklisted,
                                        selected = selectedTarget?.bssid == target.bssid,
                                        enabled = controlsEnabled,
                                        onClick = { onSelectTarget(target) },
                                    )
                                }
                            }
                        } else {
                            TargetListEmptyCard(
                                scanning = scanActive,
                                title = "No target list yet",
                                message = "Scan WiFi networks to populate the list.",
                            )
                        }

                    } else {
                        NumberStepper(
                            label = "Dwell time (ms)",
                            valueText = hopIntervalMs.toString(),
                            enabled = controlsEnabled,
                            onDecrease = {
                                onHopIntervalChange((hopIntervalMs - 100).coerceAtLeast(100))
                            },
                            onIncrease = {
                                onHopIntervalChange((hopIntervalMs + 100).coerceAtMost(2_000))
                            },
                        )

                        if (running) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Currently on ch ${currentHopChannel ?: "-"}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }

                }
            }
        }
    }
}

@Composable
private fun DetectionFeedCard(
    feed: List<DeauthFeedEntry>,
    feedFilter: DeauthFeedFilter,
    onFeedFilterChange: (DeauthFeedFilter) -> Unit,
    onClearFeed: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(feed.size) {
        if (feed.isNotEmpty()) {
            listState.animateScrollToItem(feed.lastIndex)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Detection feed",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${feed.size} shown",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onClearFeed,
                    enabled = feed.isNotEmpty(),
                ) {
                    Text("Clear")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeauthFeedFilter.entries.forEach { filter ->
                    NrFilterChip(
                        selected = feedFilter == filter,
                        onClick = { onFeedFilterChange(filter) },
                        label = when (filter) {
                            DeauthFeedFilter.ALL -> "All"
                            DeauthFeedFilter.BROADCAST -> "Broadcast"
                            DeauthFeedFilter.TARGETED -> "Directed"
                        },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    itemsIndexed(feed) { index, entry ->
                        FeedRow(entry)
                        if (index != feed.lastIndex) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(NrOutline),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedRow(entry: DeauthFeedEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.sourceMac,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = entry.timestamp,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
        val targetAddress = entry.targetMac ?: "FF:FF:FF:FF:FF:FF"
        val targetKind = if (entry.targetMac == null) "broadcast" else "directed"
        Text(
            text = "to $targetAddress ($targetKind) · reason ${entry.reasonCode} · " +
                "${entry.rssi} dBm · ${rssiToProximity(entry.rssi).label}",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = threatProximityColor(entry.rssi),
        )
    }
}

@Composable
private fun NumberStepper(
    label: String,
    valueText: String,
    enabled: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDecrease, enabled = enabled) {
            Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(onClick = onIncrease, enabled = enabled) {
            Icon(Icons.Default.Add, contentDescription = "Increase $label")
        }
    }
}
