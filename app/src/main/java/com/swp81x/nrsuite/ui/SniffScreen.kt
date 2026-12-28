package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.sniff.SniffRequest
import com.swp81x.nrsuite.UsbCaptureMode
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.core.wifi.WifiBand
import com.swp81x.nrsuite.core.wifi.bandForWifiChannel
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannel
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannelForAllowed
import com.swp81x.nrsuite.ui.components.ChannelModeToggle
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.WifiBandConfigSection
import com.swp81x.nrsuite.ui.components.WifiChannelStepper
import com.swp81x.nrsuite.ui.components.WifiChannelSummaryPill
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import org.json.JSONObject
import java.util.Locale

private val GENERIC_CAPTURE_MAC_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")

@Composable
fun SniffScreen(
    connected: Boolean,
    sniffing: Boolean,
    captureMode: UsbCaptureMode = UsbCaptureMode.NONE,
    packetCount: Long,
    captureBytes: Long,
    capturePath: String?,
    scanning: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    networks: List<JSONObject>,
    onScanWifi: () -> Unit,
    onStopScan: () -> Unit,
    onStart: (SniffRequest) -> Unit,
    onStop: () -> Unit,
    showBandSelector: Boolean = false,
    fiveGhzAvailable: Boolean = false,
    fiveGhzUnavailableMessage: String = "",
    allowedChannels: List<Int> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var configExpanded by remember { mutableStateOf(true) }
    var fixedMode by rememberSaveable { mutableStateOf(true) }
    var channel by rememberSaveable { mutableStateOf(6) }
    var band by rememberSaveable { mutableStateOf(WifiBand.AUTO) }
    var intervalMs by rememberSaveable { mutableStateOf(300) }
    var targetMode by rememberSaveable { mutableStateOf(false) }
    var targetBssid by rememberSaveable { mutableStateOf("") }
    var targetChannel by rememberSaveable { mutableStateOf(6) }

    val effectiveAllowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    val selectedTarget = networks.firstOrNull {
        it.optString("bssid").equals(targetBssid.trim(), ignoreCase = true)
    }
    val validTarget = !targetMode || GENERIC_CAPTURE_MAC_REGEX.matches(targetBssid.trim())
    LaunchedEffect(effectiveAllowedChannels) {
        channel = normalizeWifiChannelForAllowed(channel, effectiveAllowedChannels)
    }
    LaunchedEffect(sniffing, moduleStartPending) {
        if (sniffing || moduleStartPending) configExpanded = false
    }

    val ownsSession = captureMode == UsbCaptureMode.PACKET

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            if (sniffing && !ownsSession) {
                Text(
                    text = "A Handshake Capture session is currently using the USB sniffer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
                Spacer(Modifier.height(8.dp))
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
                            imageVector = Icons.Default.FilterCenterFocus,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Capture setup",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (sniffing) {
                                Text(
                                    text = "Capture running",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { configExpanded = !configExpanded }) {
                            Icon(
                                imageVector = if (configExpanded) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = if (configExpanded) "Collapse" else "Expand",
                            )
                        }
                    }

                    NrAnimatedVisibility(visible = configExpanded) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            Text("Capture scope", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NrFilterChip(
                                    selected = !targetMode,
                                    onClick = { targetMode = false },
                                    label = "All traffic",
                                    enabled = !sniffing,
                                )
                                NrFilterChip(
                                    selected = targetMode,
                                    onClick = { targetMode = true },
                                    label = "Target AP",
                                    enabled = !sniffing,
                                )
                            }

                            if (targetMode) {
                                Spacer(Modifier.height(10.dp))
                                TargetScanButton(
                                    scanActive = scanActive,
                                    scanning = scanning,
                                    enabled = connected && !sniffing,
                                    onStartScan = onScanWifi,
                                    onStopScan = onStopScan,
                                )
                                selectedTarget?.let { target ->
                                    Spacer(Modifier.height(8.dp))
                                    SelectedTargetInfoCard(
                                        ssid = target.optString("ssid"),
                                        bssid = target.optString("bssid"),
                                        channel = target.optInt("channel", targetChannel),
                                        rssi = target.optInt("rssi", -100),
                                        security = target.optString("security").ifBlank { "?" },
                                        wps = target.optBoolean("wps"),
                                        vendor = target.optString("vendor").takeIf { it.isNotBlank() },
                                        ouiWhitelisted = target.optBoolean("oui_whitelisted"),
                                        ouiBlacklisted = target.optBoolean("oui_blacklisted"),
                                        onClear = { targetBssid = "" },
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                ScanTargetList(
                                    networks = networks,
                                    selectedBssids = setOf(targetBssid),
                                    onToggle = { network ->
                                        targetBssid = network.optString("bssid")
                                        targetChannel = normalizeWifiChannelForAllowed(
                                            network.optInt("channel", targetChannel),
                                            effectiveAllowedChannels,
                                        )
                                    },
                                    enabled = !sniffing,
                                    scanActive = scanActive,
                                    emptyTitle = "No target list yet",
                                    emptyMessage = "Scan WiFi networks to populate the list.",
                                )
                            } else {
                                Spacer(Modifier.height(10.dp))
                                Text("Channel mode", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.height(6.dp))
                                ChannelModeToggle(
                                    fixed = fixedMode,
                                    enabled = !sniffing,
                                    onFixedChange = { fixedMode = it },
                                )
                            }

                            if (!targetMode && fixedMode) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Channel",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    WifiChannelSummaryPill(channel)
                                }
                                Spacer(Modifier.height(6.dp))
                                WifiChannelStepper(
                                    value = channel,
                                    enabled = !sniffing,
                                    onChannelChange = { channel = normalizeWifiChannel(it) },
                                    allowedChannels = effectiveAllowedChannels,
                                )
                            } else if (!targetMode) {
                                WifiBandConfigSection(
                                    visible = showBandSelector,
                                    band = band,
                                    fiveGhzAvailable = fiveGhzAvailable,
                                    fiveGhzUnavailableMessage = fiveGhzUnavailableMessage,
                                    onBandSelected = { band = it },
                                    enabled = !sniffing,
                                )
                                Spacer(Modifier.height(10.dp))
                                Text("Hop interval", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { intervalMs = (intervalMs - 50).coerceAtLeast(50) },
                                        enabled = !sniffing && intervalMs > 50,
                                    ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                    Text(
                                        text = "$intervalMs ms",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    )
                                    IconButton(
                                        onClick = { intervalMs = (intervalMs + 50).coerceAtMost(1_000) },
                                        enabled = !sniffing && intervalMs < 1_000,
                                    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                                }
                            }
                        }
                    }
                }
            }

            if (!configExpanded && selectedTarget != null) {
                Spacer(Modifier.height(10.dp))
                SelectedTargetInfoCard(
                    ssid = selectedTarget.optString("ssid"),
                    bssid = selectedTarget.optString("bssid"),
                    channel = selectedTarget.optInt("channel", targetChannel),
                    rssi = selectedTarget.optInt("rssi", -100),
                    security = selectedTarget.optString("security").ifBlank { "?" },
                    wps = selectedTarget.optBoolean("wps"),
                    vendor = selectedTarget.optString("vendor").takeIf { it.isNotBlank() },
                    ouiWhitelisted = selectedTarget.optBoolean("oui_whitelisted"),
                    ouiBlacklisted = selectedTarget.optBoolean("oui_blacklisted"),
                    onClear = { targetBssid = "" },
                )
            }

            if (ownsSession && (sniffing || packetCount > 0 || capturePath != null)) {
                Spacer(Modifier.height(10.dp))
                CaptureResultCard(
                    connected = connected,
                    sniffing = sniffing,
                    packetCount = packetCount,
                    captureBytes = captureBytes,
                    capturePath = capturePath,
                )
            }
        }

        if (connected) {
            ModuleActionFab(
                onClick = {
                    if (moduleStartPending) return@ModuleActionFab
                    if (sniffing) {
                        onStop()
                    } else if (validTarget) {
                        configExpanded = false
                        val captureChannel = if (targetMode) targetChannel else channel
                        onStart(
                            SniffRequest(
                                fixedMode = targetMode || fixedMode,
                                channel = normalizeWifiChannel(captureChannel),
                                intervalMs = intervalMs,
                                targetBssid = if (targetMode) targetBssid.trim() else "",
                                targetSsid = if (targetMode) {
                                    selectedTarget?.optString("ssid").orEmpty()
                                } else {
                                    ""
                                },
                                targetNetworkOnly = targetMode,
                                band = if (targetMode || fixedMode) {
                                    bandForWifiChannel(captureChannel).wireName
                                } else {
                                    band.wireName
                                },
                            ),
                        )
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                containerColor = if (sniffing) StatusRed else MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                if (moduleStartPending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (sniffing) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (sniffing) "Stop capture" else "Start capture",
                    )
                }
            }
        }
    }
}

@Composable
private fun CaptureResultCard(
    connected: Boolean,
    sniffing: Boolean,
    packetCount: Long,
    captureBytes: Long,
    capturePath: String?,
) {
    val statusColor = when {
        !connected -> StatusNeutral
        sniffing -> StatusGreen
        packetCount > 0 -> StatusInfo
        else -> StatusNeutral
    }
    val statusLabel = when {
        !connected -> "No device connected"
        sniffing -> "Capturing"
        packetCount > 0 -> "Stopped"
        else -> "Idle"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.FilterCenterFocus,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Packet capture",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                StatusIndicator(label = statusLabel, color = statusColor)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CaptureMetric(
                    label = "PACKETS",
                    value = packetCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                CaptureMetric(
                    label = "FILE SIZE",
                    value = formatCaptureSize(captureBytes),
                    modifier = Modifier.weight(1f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "CAPTURE FILE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = capturePath ?: "Not started",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }

            if (connected && !sniffing && packetCount == 0L && capturePath == null) {
                Text(
                    text = "Tap the play button to start a capture.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CaptureMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(NrSurfaceVariant, RoundedCornerShape(10.dp))
            .border(0.5.dp, NrOutline, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatCaptureSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
