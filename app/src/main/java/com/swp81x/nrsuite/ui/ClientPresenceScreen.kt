package com.swp81x.nrsuite.ui

import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.defense.ClientObservation
import com.swp81x.nrsuite.core.defense.ClientPresenceMode
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.core.wifi.WifiBand
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannelForAllowed
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.ChannelModeToggle
import com.swp81x.nrsuite.ui.components.WifiBandConfigSection
import com.swp81x.nrsuite.ui.components.WifiChannelStepper
import com.swp81x.nrsuite.ui.components.WifiChannelSummaryPill
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.util.copyWithToast
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.rssiToProximity
import com.swp81x.nrsuite.ui.util.signalQualityColor
import org.json.JSONObject

@Composable
fun ClientPresenceScreen(
    connected: Boolean,
    running: Boolean,
    mode: ClientPresenceMode,
    fixed: Boolean,
    channel: Int,
    targetBssid: String,
    scanning: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    networks: List<JSONObject>,
    clients: List<ClientObservation>,
    frameCount: Long,
    lastTriggerAt: String?,
    onModeChange: (ClientPresenceMode) -> Unit,
    onFixedChange: (Boolean) -> Unit,
    onChannelChange: (Int) -> Unit,
    onScanWifi: () -> Unit,
    onStopScan: () -> Unit,
    onSelectTarget: (NetworkTarget) -> Unit,
    onStart: (WifiBand) -> Unit,
    onStop: () -> Unit,
    onTriggerReconnect: () -> Unit,
    onClear: () -> Unit,
    showBandSelector: Boolean = false,
    fiveGhzAvailable: Boolean = false,
    fiveGhzUnavailableMessage: String = "",
    allowedChannels: List<Int> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var configExpanded by remember { mutableStateOf(true) }
    var confirmStart by remember { mutableStateOf(false) }
    var band by rememberSaveable { mutableStateOf(WifiBand.AUTO) }
    val effectiveAllowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    LaunchedEffect(effectiveAllowedChannels, channel) {
        if (channel !in effectiveAllowedChannels) {
            onChannelChange(normalizeWifiChannelForAllowed(channel, effectiveAllowedChannels))
        }
    }
    val validTarget = targetBssid.isNotBlank()
    val canStart = connected &&
        (mode == ClientPresenceMode.PASSIVE || validTarget)
    val selectedTarget = networks.firstOrNull {
        it.optString("bssid").equals(targetBssid, ignoreCase = true)
    }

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
            ClientPresenceStatusCard(
                connected = connected,
                running = running,
                mode = mode,
                targetBssid = targetBssid,
                frameCount = frameCount,
                lastTriggerAt = lastTriggerAt,
            )
            if (running && mode == ClientPresenceMode.ACTIVE) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onTriggerReconnect,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Force reconnect burst")
                }
            }
            Spacer(Modifier.height(10.dp))

            ConfigZone(
                connected = connected,
                running = running,
                expanded = configExpanded,
                mode = mode,
                fixed = fixed,
                channel = channel,
                band = band,
                targetBssid = targetBssid,
                scanning = scanning,
                scanActive = scanActive,
                networks = networks,
                onToggle = { configExpanded = !configExpanded },
                onModeChange = onModeChange,
                onFixedChange = onFixedChange,
                onChannelChange = onChannelChange,
                onBandSelected = { band = it },
                onScanWifi = onScanWifi,
                onStopScan = onStopScan,
                onSelectTarget = onSelectTarget,
                showBandSelector = showBandSelector,
                fiveGhzAvailable = fiveGhzAvailable,
                fiveGhzUnavailableMessage = fiveGhzUnavailableMessage,
                allowedChannels = allowedChannels,
            )
            if (!configExpanded && selectedTarget != null) {
                SelectedTargetInfoCard(
                    ssid = selectedTarget.optString("ssid"),
                    bssid = selectedTarget.optString("bssid"),
                    channel = selectedTarget.optInt("channel", channel),
                    rssi = selectedTarget.optInt("rssi", -100),
                    security = selectedTarget.optString("security").ifBlank { "?" },
                    wps = selectedTarget.optBoolean("wps"),
                    vendor = selectedTarget.optString("vendor").takeIf { it.isNotBlank() },
                    ouiWhitelisted = selectedTarget.optBoolean("oui_whitelisted"),
                    ouiBlacklisted = selectedTarget.optBoolean("oui_blacklisted"),
                )
            }
            Spacer(Modifier.height(10.dp))

            ClientListCard(
                clients = clients,
                running = running,
                onClear = onClear,
            )

            Spacer(Modifier.height(80.dp))
        }

        if (connected) {
            ModuleActionFab(
                onClick = {
                    if (moduleStartPending) return@ModuleActionFab
                    if (running) onStop() else if (canStart) confirmStart = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .alpha(if (!canStart && !running) 0.4f else 1f),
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
            title = { Text("Start client detection?") },
            text = {
                Text(
                    if (mode == ClientPresenceMode.ACTIVE) {
                        "Active mode sends a short deauth burst to $targetBssid " +
                            "to force clients to re-announce, then monitors their frames. " +
                            "Only use this on networks you own or are authorized to test."
                    } else {
                        "Passive mode monitors probe, association, reassociation, " +
                            "and authentication frames without transmitting."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        configExpanded = false
                        onStart(band)
                    },
                ) { Text("Start") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ClientPresenceStatusCard(
    connected: Boolean,
    running: Boolean,
    mode: ClientPresenceMode,
    targetBssid: String,
    frameCount: Long,
    lastTriggerAt: String?,
) {
    val state = when {
        !connected -> ModuleStatusState.DISCONNECTED
        running -> ModuleStatusState.RUNNING
        else -> ModuleStatusState.READY
    }
    ModuleStatusCard(
        icon = Icons.Default.PersonSearch,
        title = "Client Presence",
        subtitle = when {
            running -> "Monitoring · ${mode.name.lowercase().replaceFirstChar { it.uppercase() }} mode · $frameCount frames"
            else -> "Ready · start monitoring to detect nearby clients."
        },
        state = state,
    ) {
        if (mode == ClientPresenceMode.ACTIVE && targetBssid.isNotBlank()) {
            Text(
                text = "Target: $targetBssid",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
        }
        if (running && lastTriggerAt != null) {
            Text(
                text = "Last force trigger: $lastTriggerAt",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConfigZone(
    connected: Boolean,
    running: Boolean,
    expanded: Boolean,
    mode: ClientPresenceMode,
    fixed: Boolean,
    channel: Int,
    band: WifiBand,
    targetBssid: String,
    scanning: Boolean,
    scanActive: Boolean,
    networks: List<JSONObject>,
    onToggle: () -> Unit,
    onModeChange: (ClientPresenceMode) -> Unit,
    onFixedChange: (Boolean) -> Unit,
    onChannelChange: (Int) -> Unit,
    onBandSelected: (WifiBand) -> Unit,
    onScanWifi: () -> Unit,
    onStopScan: () -> Unit,
    onSelectTarget: (NetworkTarget) -> Unit,
    showBandSelector: Boolean,
    fiveGhzAvailable: Boolean,
    fiveGhzUnavailableMessage: String,
    allowedChannels: List<Int>,
) {
    val controlsEnabled = connected && !running
    val selectedTarget = networks.firstOrNull {
        it.optString("bssid").equals(targetBssid, ignoreCase = true)
    }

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
                    imageVector = Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Detection settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (running) "Detection running" else "Passive or active mode",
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
                    Text("Mode", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NrFilterChip(
                            selected = mode == ClientPresenceMode.PASSIVE,
                            onClick = { onModeChange(ClientPresenceMode.PASSIVE) },
                            label = "Passive",
                            enabled = controlsEnabled,
                        )
                        NrFilterChip(
                            selected = mode == ClientPresenceMode.ACTIVE,
                            onClick = { onModeChange(ClientPresenceMode.ACTIVE) },
                            label = "Active (deauth)",
                            enabled = controlsEnabled,
                        )
                    }

                    if (mode == ClientPresenceMode.ACTIVE) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Active mode sends a short deauth burst to force clients to reconnect " +
                                "and reveal themselves. Use only on authorized networks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                        Spacer(Modifier.height(8.dp))
                        TargetScanButton(
                            scanActive = scanActive,
                            scanning = scanning,
                            enabled = controlsEnabled,
                            onStartScan = onScanWifi,
                            onStopScan = onStopScan,
                        )
                        selectedTarget?.let { target ->
                            Spacer(Modifier.height(8.dp))
                            SelectedTargetInfoCard(
                                ssid = target.optString("ssid"),
                                bssid = target.optString("bssid"),
                                channel = target.optInt("channel", channel),
                                rssi = target.optInt("rssi", -100),
                                security = target.optString("security").ifBlank { "?" },
                                wps = target.optBoolean("wps"),
                                vendor = target.optString("vendor").takeIf { it.isNotBlank() },
                                ouiWhitelisted = target.optBoolean("oui_whitelisted"),
                                ouiBlacklisted = target.optBoolean("oui_blacklisted"),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        ScanTargetList(
                            networks = networks,
                            selectedBssids = setOf(targetBssid),
                            onToggle = { network ->
                                val bssid = network.optString("bssid")
                                onSelectTarget(
                                    NetworkTarget(
                                        ssid = network.optString("ssid").ifBlank { "(hidden)" },
                                        bssid = bssid,
                                        channel = network.optInt("channel", 1),
                                        rssi = network.optInt("rssi", -100),
                                        security = network.optString("security", "?"),
                                        wps = network.optBoolean("wps"),
                                        vendor = network.optString("vendor").takeIf { it.isNotBlank() },
                                        ouiWhitelisted = network.optBoolean("oui_whitelisted"),
                                        ouiBlacklisted = network.optBoolean("oui_blacklisted"),
                                    )
                                )
                            },
                            enabled = controlsEnabled,
                            scanActive = scanActive,
                            emptyTitle = "No target list yet",
                            emptyMessage = "Scan WiFi networks to populate the list.",
                        )
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Text("Channel mode", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        ChannelModeToggle(
                            fixed = fixed,
                            enabled = controlsEnabled,
                            onFixedChange = onFixedChange,
                        )
                        if (fixed) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Channel",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                WifiChannelSummaryPill(channel)
                            }
                            Spacer(Modifier.height(4.dp))
                            WifiChannelStepper(
                                value = channel,
                                enabled = controlsEnabled,
                                onChannelChange = onChannelChange,
                                allowedChannels = allowedChannels.ifEmpty {
                                    com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
                                },
                            )
                        } else {
                            WifiBandConfigSection(
                                visible = showBandSelector,
                                band = band,
                                fiveGhzAvailable = fiveGhzAvailable,
                                fiveGhzUnavailableMessage = fiveGhzUnavailableMessage,
                                onBandSelected = onBandSelected,
                                enabled = controlsEnabled,
                            )
                        }
                    }

                }
            }
        }
    }
}

@Composable
private fun ClientListCard(
    clients: List<ClientObservation>,
    running: Boolean,
    onClear: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Detected clients",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (clients.isEmpty()) "No clients detected yet" else "${clients.size} unique client(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                if (clients.isNotEmpty()) {
                    OutlinedButton(onClick = onClear, enabled = !running) {
                        Text("Clear")
                    }
                }
            }

            if (clients.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(clients, key = { it.mac }) { client ->
                        ClientRow(client)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientRow(client: ClientObservation) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val signalColor = signalQualityColor(client.rssi)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = client.mac,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            clipboard.copyWithToast(context, client.mac, "MAC copied")
                        },
                )
                NetworkStatusBadge(text = client.subtype.replace('_', ' '), color = signalColor)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "ch ${client.channel} · ${client.rssi} dBm · ${rssiToProximity(client.rssi).label} · " +
                    "${client.sightings} sighting(s)",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = signalColor,
            )
            if (!client.vendor.isNullOrBlank()) {
                Text(
                    text = "Vendor: ${client.vendor}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            if (!client.ssid.isNullOrBlank()) {
                Text(
                    text = "SSID: ${client.ssid}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            Text(
                text = "Last seen: ${client.lastSeen}",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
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
