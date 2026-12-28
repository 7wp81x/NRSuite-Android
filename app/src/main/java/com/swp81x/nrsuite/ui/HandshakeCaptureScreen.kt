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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.eapol.EapolHandshake
import com.swp81x.nrsuite.core.sniff.SniffRequest
import com.swp81x.nrsuite.UsbCaptureMode
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.core.wifi.bandForWifiChannel
import com.swp81x.nrsuite.core.wifi.isOpenOrWepWifiSecurity
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannelForAllowed
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.StatusIndicator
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

private val HANDSHAKE_MAC_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")

@Composable
fun HandshakeCaptureScreen(
    connected: Boolean,
    sniffing: Boolean,
    captureMode: UsbCaptureMode = UsbCaptureMode.NONE,
    packetCount: Long,
    captureBytes: Long,
    capturePath: String?,
    handshake: EapolHandshake,
    scanning: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    networks: List<JSONObject>,
    onScanWifi: () -> Unit,
    onStopScan: () -> Unit,
    onStart: (SniffRequest) -> Unit,
    onStop: () -> Unit,
    allowedChannels: List<Int> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var configExpanded by rememberSaveable { mutableStateOf(true) }
    var activeMode by rememberSaveable { mutableStateOf(false) }
    var targetBssid by rememberSaveable { mutableStateOf("") }
    var channel by rememberSaveable { mutableStateOf(6) }
    var deauthCount by rememberSaveable { mutableStateOf(8) }
    var deauthIntervalMs by rememberSaveable { mutableStateOf(50) }
    var retryDuringCapture by rememberSaveable { mutableStateOf(true) }
    var retryIntervalMs by rememberSaveable { mutableStateOf(5_000) }

    val effectiveAllowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    LaunchedEffect(effectiveAllowedChannels) {
        channel = normalizeWifiChannelForAllowed(channel, effectiveAllowedChannels)
    }
    LaunchedEffect(sniffing, moduleStartPending) {
        if (sniffing || moduleStartPending) configExpanded = false
    }

    val compatibleNetworks = remember(networks) {
        networks.filterNot { isOpenOrWepWifiSecurity(it.optString("security")) }
    }
    val selectedTarget = compatibleNetworks.firstOrNull {
        it.optString("bssid").equals(targetBssid.trim(), ignoreCase = true)
    }
    val validTarget = HANDSHAKE_MAC_REGEX.matches(targetBssid.trim()) && selectedTarget != null
    val complete = handshake.isComplete
    val canStart = validTarget && !sniffing

    val ownsSession = captureMode == UsbCaptureMode.HANDSHAKE

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            if (sniffing && !ownsSession) {
                Text(
                    text = "A Packet Capture session is currently using the USB sniffer.",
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
                            imageVector = Icons.Default.WifiFind,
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
                                    text = if (complete) {
                                        "Handshake complete"
                                    } else {
                                        "Listening for target handshake"
                                    },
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
                                    channel = target.optInt("channel", channel),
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
                                networks = compatibleNetworks,
                                selectedBssids = setOf(targetBssid),
                                onToggle = { network ->
                                    targetBssid = network.optString("bssid")
                                    channel = normalizeWifiChannelForAllowed(
                                        network.optInt("channel", channel),
                                        effectiveAllowedChannels,
                                    )
                                },
                                enabled = !sniffing,
                                scanActive = scanActive,
                                emptyTitle = "No target list yet",
                                emptyMessage = if (networks.isNotEmpty() && compatibleNetworks.isEmpty()) {
                                    "No WPA/WPA2/WPA3 targets found in the latest scan."
                                } else {
                                    "Scan WiFi networks to populate the list."
                                },
                            )

                            Spacer(Modifier.height(12.dp))
                            Text("Capture mode", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NrFilterChip(
                                    selected = !activeMode,
                                    onClick = { activeMode = false },
                                    label = "Passive",
                                    enabled = !sniffing,
                                )
                                NrFilterChip(
                                    selected = activeMode,
                                    onClick = { activeMode = true },
                                    label = "Active / deauth",
                                    enabled = !sniffing,
                                )
                            }
                            Text(
                                text = if (activeMode) {
                                    "Broadcast deauth assist. Stops automatically on handshake or manual stop."
                                } else {
                                    "Listen only. Runs until you stop it or a complete handshake is found."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activeMode) StatusAmber else NrOnSurfaceVariant,
                            )

                            if (activeMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Burst count",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { deauthCount = (deauthCount - 5).coerceAtLeast(1) },
                                        enabled = !sniffing && deauthCount > 1,
                                    ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                    Text(
                                        text = deauthCount.toString(),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                    IconButton(
                                        onClick = { deauthCount = (deauthCount + 5).coerceAtMost(200) },
                                        enabled = !sniffing,
                                    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Burst interval",
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { deauthIntervalMs = (deauthIntervalMs - 10).coerceAtLeast(10) },
                                        enabled = !sniffing && deauthIntervalMs > 10,
                                    ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                    Text(
                                        text = "$deauthIntervalMs ms",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                    IconButton(
                                        onClick = { deauthIntervalMs = (deauthIntervalMs + 10).coerceAtMost(10_000) },
                                        enabled = !sniffing && deauthIntervalMs < 10_000,
                                    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Retry while capturing", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Repeat bursts until capture stops.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NrOnSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = retryDuringCapture,
                                        onCheckedChange = { retryDuringCapture = it },
                                        enabled = !sniffing,
                                    )
                                }
                                if (retryDuringCapture) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Retry interval",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { retryIntervalMs = (retryIntervalMs - 1_000).coerceAtLeast(1_000) },
                                            enabled = !sniffing && retryIntervalMs > 1_000,
                                        ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                        Text(
                                            text = "${retryIntervalMs / 1000}s",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                        )
                                        IconButton(
                                            onClick = { retryIntervalMs = (retryIntervalMs + 1_000).coerceAtMost(60_000) },
                                            enabled = !sniffing && retryIntervalMs < 60_000,
                                        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                                    }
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
                    channel = selectedTarget.optInt("channel", channel),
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
                HandshakeResultCard(
                    connected = connected,
                    sniffing = sniffing,
                    packetCount = packetCount,
                    captureBytes = captureBytes,
                    capturePath = capturePath,
                    handshake = handshake,
                    targetBssid = targetBssid,
                    selectedSsid = selectedTarget?.optString("ssid").orEmpty(),
                    channel = channel,
                )
            }
        }

        if (connected) {
            ModuleActionFab(
                onClick = {
                    if (moduleStartPending) return@ModuleActionFab
                    if (sniffing) {
                        onStop()
                    } else if (canStart) {
                        configExpanded = false
                        onStart(
                            SniffRequest(
                                fixedMode = true,
                                channel = channel,
                                intervalMs = 300,
                                deauthBeforeCapture = activeMode,
                                targetBssid = targetBssid.trim(),
                                targetSsid = selectedTarget?.optString("ssid").orEmpty(),
                                client = "FF:FF:FF:FF:FF:FF",
                                deauthCount = deauthCount,
                                deauthIntervalMs = deauthIntervalMs,
                                deauthRetryDuringCapture = retryDuringCapture,
                                deauthRetryIntervalMs = retryIntervalMs,
                                eapolOnly = true,
                                targetNetworkOnly = true,
                                band = bandForWifiChannel(channel).wireName,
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
                        contentDescription = if (sniffing) "Stop handshake capture" else "Start handshake capture",
                    )
                }
            }
        }
    }
}

@Composable
private fun HandshakeResultCard(
    connected: Boolean,
    sniffing: Boolean,
    packetCount: Long,
    captureBytes: Long,
    capturePath: String?,
    handshake: EapolHandshake,
    targetBssid: String,
    selectedSsid: String,
    channel: Int,
) {
    val statusColor = when {
        !connected -> StatusNeutral
        sniffing -> StatusGreen
        handshake.isComplete -> StatusInfo
        else -> StatusNeutral
    }
    val statusLabel = when {
        !connected -> "No device connected"
        sniffing -> "Listening"
        handshake.isComplete -> "Handshake ready"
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
                    imageVector = Icons.Default.WifiFind,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Capture status",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "EAPOL progress",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                StatusIndicator(label = statusLabel, color = statusColor)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HandshakeMetric("PACKETS", packetCount.toString(), Modifier.weight(1f))
                HandshakeMetric("FILE SIZE", formatHandshakeSize(captureBytes), Modifier.weight(1f))
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Handshake progress", style = MaterialTheme.typography.labelLarge, color = NrOnSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HandshakeMilestone("M1", handshake.m1, Modifier.weight(1f))
                    HandshakeMilestone("M2", handshake.m2, Modifier.weight(1f))
                    HandshakeMilestone("M3", handshake.m3, Modifier.weight(1f))
                    HandshakeMilestone("M4", handshake.m4, Modifier.weight(1f))
                }
                Text(
                    text = if (handshake.isComplete) {
                        "Complete 4-way handshake captured. The capture is ready to export."
                    } else {
                        "Waiting for the remaining handshake messages. You can stop manually at any time."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (handshake.isComplete) StatusGreen else NrOnSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("TARGET", style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
                Text(
                    text = if (targetBssid.isBlank()) "No target selected" else targetBssid,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = buildString {
                        if (selectedSsid.isNotBlank()) append(selectedSsid)
                        if (selectedSsid.isNotBlank()) append(" · ")
                        append("channel $channel")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("CAPTURE FILE", style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
                Text(
                    text = capturePath ?: "Not started",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HandshakeMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(NrSurfaceVariant, RoundedCornerShape(10.dp))
            .border(0.5.dp, NrOutline, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun HandshakeMilestone(label: String, present: Boolean, modifier: Modifier = Modifier) {
    val color = if (present) StatusGreen else NrOnSurfaceVariant
    Row(
        modifier = modifier
            .background(
                if (present) StatusGreen.copy(alpha = 0.12f) else NrSurfaceVariant,
                RoundedCornerShape(8.dp),
            )
            .border(
                0.5.dp,
                if (present) StatusGreen.copy(alpha = 0.45f) else NrOutline,
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
            color = color,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.width(4.dp))
        if (present) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = StatusGreen,
                modifier = Modifier.size(14.dp),
            )
        } else {
            Text(
                text = "—",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
        }
    }
}

private fun formatHandshakeSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
