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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.NrSuiteApplication
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.RemoteWifiNetwork
import com.swp81x.nrsuite.downloadRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteWifiScanImpl
import com.swp81x.nrsuite.startRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannel
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import org.json.JSONObject
import java.util.Locale

@Composable
internal fun RemoteHandshakeCaptureScreen(modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val viewModel = remember(appContext) {
        (appContext as NrSuiteApplication).controller
    }
    val profile by viewModel.networkModeProfile.collectAsState()
    val status by viewModel.remoteHandshakeCapture.collectAsState()
    val busy by viewModel.remoteHandshakeCaptureBusy.collectAsState()
    val downloading by viewModel.remoteHandshakeDownloading.collectAsState()
    val artifact by viewModel.remoteHandshakeArtifact.collectAsState()
    val scanState by viewModel.remoteWifiScan.collectAsState()
    val scanBusy by viewModel.remoteWifiScanBusy.collectAsState()

    var targetBssid by rememberSaveable { mutableStateOf("") }
    var targetSsid by rememberSaveable { mutableStateOf("") }
    var targetChannel by rememberSaveable { mutableIntStateOf(6) }
    var activeCapture by rememberSaveable { mutableStateOf(false) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(30) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }

    val scanJson = remember(scanState.networks) {
        scanState.networks.map { network ->
            JSONObject().apply {
                put("ssid", network.ssid)
                put("bssid", network.bssid)
                put("channel", network.channel)
                put("rssi", network.rssi)
                put("security", network.security)
            }
        }
    }
    val canStart = profile.expectedDeviceId.isNotBlank() &&
        profile.apiUrl.isNotBlank() && targetBssid.isNotBlank() && !busy &&
        !scanState.scanning

    LaunchedEffect(Unit) {
        viewModel.refreshRemoteWifiScanImpl()
        viewModel.refreshRemoteHandshakeCaptureImpl()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CaptureTargetCard(
                scanning = scanState.scanning,
                scanBusy = scanBusy,
                networks = scanJson,
                error = scanState.error,
                targetBssid = targetBssid,
                onScan = viewModel::startRemoteWifiScanImpl,
                onRefreshScan = viewModel::refreshRemoteWifiScanImpl,
                onSelect = { network ->
                    targetBssid = network.optString("bssid")
                    targetSsid = network.optString("ssid")
                    targetChannel = normalizeWifiChannel(network.optInt("channel", 6), 6)
                },
            )

            CaptureModeCard(
                active = activeCapture,
                onActiveChange = { activeCapture = it },
                timeoutSeconds = timeoutSeconds,
                onTimeoutChange = { timeoutSeconds = it },
            )

            RemoteHandshakeStatusCard(
                status = status,
                downloading = downloading,
                artifactPath = artifact?.localPath.orEmpty(),
                onRefresh = viewModel::refreshRemoteHandshakeCaptureImpl,
                onDownload = viewModel::downloadRemoteHandshakeCaptureImpl,
            )

            RemoteAuthorizedUseWarning()
            Spacer(Modifier.height(80.dp))
        }

        if (profile.expectedDeviceId.isNotBlank() && profile.apiUrl.isNotBlank()) {
            ModuleActionFab(
                onClick = { if (canStart) confirmStart = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                enabled = canStart && !status.captureActive,
                statusAction = com.swp81x.nrsuite.ui.components.NrStatusAction.START,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Start remote handshake capture")
                }
            }
        }
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start remote handshake capture?") },
            text = {
                Text(
                    "The device will hide its management AP, run a ${timeoutSeconds}s " +
                        "capture for $targetSsid ($targetBssid), then restore the AP. " +
                        "Your phone may disconnect during this operation.\n\n" +
                        if (activeCapture) {
                            "Active mode sends broadcast deauth frames to force a handshake."
                        } else {
                            "Passive mode listens without sending deauth frames."
                        },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        viewModel.startRemoteHandshakeCaptureImpl(
                            ssid = targetSsid,
                            bssid = targetBssid,
                            channel = targetChannel,
                            active = activeCapture,
                            timeoutMs = timeoutSeconds * 1000,
                        )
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
private fun CaptureTargetCard(
    scanning: Boolean,
    scanBusy: Boolean,
    networks: List<JSONObject>,
    error: String,
    targetBssid: String,
    onScan: () -> Unit,
    onRefreshScan: () -> Unit,
    onSelect: (JSONObject) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Target access point", fontWeight = FontWeight.SemiBold)
                    Text(
                        targetBssid.ifBlank { "Scan and select an access point" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onScan,
                enabled = !scanning && !scanBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ScanButtonContent(scanning = scanning, idleLabel = "Scan WiFi for targets")
            }
            if (error.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(error, style = MaterialTheme.typography.bodySmall, color = StatusRed)
            }
            if (networks.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                ScanTargetList(
                    networks = networks,
                    selectedBssids = setOf(targetBssid),
                    onToggle = onSelect,
                    enabled = !scanning && !scanBusy,
                )
            }
            if (networks.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onRefreshScan, enabled = !scanning && !scanBusy) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh results")
                }
            }
        }
    }
}

@Composable
private fun CaptureModeCard(
    active: Boolean,
    onActiveChange: (Boolean) -> Unit,
    timeoutSeconds: Int,
    onTimeoutChange: (Int) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Capture mode", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrFilterChip(
                    selected = !active,
                    onClick = { onActiveChange(false) },
                    label = "Passive",
                )
                NrFilterChip(
                    selected = active,
                    onClick = { onActiveChange(true) },
                    label = "Active / deauth",
                )
            }
            Text(
                text = if (active) {
                    "Broadcast deauth assist; stops on handshake or timeout."
                } else {
                    "Passive listen; stops on handshake or timeout."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (active) StatusAmber else NrOnSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text("Timeout", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { seconds ->
                    NrFilterChip(
                        selected = timeoutSeconds == seconds,
                        onClick = { onTimeoutChange(seconds) },
                        label = "${seconds}s",
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteHandshakeStatusCard(
    status: RemoteHandshakeCaptureStatus,
    downloading: Boolean,
    artifactPath: String,
    onRefresh: () -> Unit,
    onDownload: () -> Unit,
) {
    val statusColor = when {
        status.handshakeReady -> StatusGreen
        status.captureActive -> StatusAmber
        status.reachable -> StatusNeutral
        else -> StatusRed
    }
    val label = when {
        status.handshakeReady -> "Handshake ready"
        status.captureActive -> "Capturing"
        status.reachable -> "Idle"
        else -> "Reconnect needed"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Remote capture status", fontWeight = FontWeight.SemiBold)
                    Text(
                        status.ssid.ifBlank { status.bssid.ifBlank { "No active capture" } },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                StatusIndicator(label = label, color = statusColor)
            }
            if (status.message.isNotBlank()) {
                Text(status.message, style = MaterialTheme.typography.bodySmall, color = NrOnSurfaceVariant)
            }
            if (status.error.isNotBlank() || status.captureLastError.isNotBlank()) {
                Text(
                    status.error.ifBlank { status.captureLastError },
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RemoteMetric("FRAMES", status.framesSeen.toString(), Modifier.weight(1f))
                RemoteMetric("DROPPED", status.dropped.toString(), Modifier.weight(1f))
                RemoteMetric("FILE", formatRemoteFileSize(status.fileSize), Modifier.weight(1f))
            }
            if (status.captureActive) {
                Text(
                    text = "Remaining: ${status.remainingMs / 1000}s · " +
                        if (status.deauth) "active deauth" else "passive",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            if (artifactPath.isNotBlank()) {
                Text(
                    text = "Saved: $artifactPath",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, enabled = !downloading) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh")
                }
                OutlinedButton(
                    onClick = onDownload,
                    enabled = status.handshakeReady && !downloading,
                ) {
                    if (downloading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Download PCAP")
                }
            }
        }
    }
}

@Composable
private fun RemoteMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(NrSurfaceVariant, RoundedCornerShape(8.dp))
            .border(0.5.dp, NrOutline, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatRemoteFileSize(bytes: Int): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
