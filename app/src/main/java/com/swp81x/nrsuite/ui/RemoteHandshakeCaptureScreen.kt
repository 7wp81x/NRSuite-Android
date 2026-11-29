package com.swp81x.nrsuite.ui

import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.swp81x.nrsuite.clearRemoteWifiScanImpl
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.RemoteWifiNetwork
import com.swp81x.nrsuite.downloadRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteWifiScanImpl
import com.swp81x.nrsuite.startRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.ui.components.DeviceHeapTelemetryRow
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
import java.io.File
import java.util.Locale

@Composable
internal fun RemoteHandshakeCaptureScreen(
    modifier: Modifier = Modifier,
    onOpenCracker: () -> Unit = {},
    onOpenEvilTwin: () -> Unit = {},
) {
    val activityContext = LocalContext.current
    val appContext = activityContext.applicationContext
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
    val autoOpenWifiSettings by viewModel.remoteAutoOpenWifiSettings.collectAsState()

    var targetBssid by rememberSaveable { mutableStateOf("") }
    var targetSsid by rememberSaveable { mutableStateOf("") }
    var targetChannel by rememberSaveable { mutableIntStateOf(6) }
    var activeCapture by rememberSaveable { mutableStateOf(false) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(30) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmRedownload by rememberSaveable { mutableStateOf(false) }
    var showLoadMenu by rememberSaveable { mutableStateOf(false) }
    var hasSeenRemoteReachable by rememberSaveable { mutableStateOf(false) }
    var autoOpenedWifiSettings by rememberSaveable { mutableStateOf(false) }
    val hasSavedArtifact = artifact?.localPath
        ?.takeIf { it.isNotBlank() }
        ?.let { File(it).isFile } == true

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
        profile.apiUrl.isNotBlank() && status.reachable &&
        targetBssid.isNotBlank() && !busy && !scanState.scanning

    LaunchedEffect(Unit) {
        // Do not fetch a stale previous scan list on entry. Results appear only
        // after the user explicitly runs a scan.
        viewModel.clearRemoteWifiScanImpl()
        viewModel.refreshRemoteHandshakeCaptureImpl()
    }
    LaunchedEffect(status.reachable, autoOpenWifiSettings) {
        if (status.reachable) {
            hasSeenRemoteReachable = true
            autoOpenedWifiSettings = false
        } else if (hasSeenRemoteReachable && autoOpenWifiSettings && !autoOpenedWifiSettings) {
            autoOpenedWifiSettings = true
            runCatching {
                activityContext.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.clearRemoteWifiScanImpl() }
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
                    targetChannel = network.optInt("channel", 6).coerceIn(1, 14)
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
                hasSavedArtifact = hasSavedArtifact,
                onRefresh = viewModel::refreshRemoteHandshakeCaptureImpl,
                onDownload = {
                    if (hasSavedArtifact) {
                        confirmRedownload = true
                    } else {
                        viewModel.downloadRemoteHandshakeCaptureImpl()
                    }
                },
                onOpenWifiSettings = {
                    runCatching {
                        activityContext.startActivity(
                            Intent(Settings.ACTION_WIFI_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                onShare = {
                    artifact?.localPath?.takeIf { File(it).isFile }?.let { path ->
                        shareRemoteHandshakePcap(activityContext, path)
                    }
                },
                onOpenCracker = {
                    artifact?.let { saved ->
                        val entry = CapturedHandshakeEntry(
                            bssid = saved.bssid,
                            ssid = saved.ssid.ifBlank { status.ssid },
                            channel = status.channel,
                            pcapPath = saved.localPath,
                            capturedAt = java.time.Instant.now().toString(),
                        )
                        viewModel.openCaptureInCracker(entry)
                        onOpenCracker()
                    }
                },
                onOpenEvilTwin = {
                    if (artifact != null) onOpenEvilTwin()
                },
                onLoadMenuChange = { showLoadMenu = it },
                showLoadMenu = showLoadMenu,
            )

            RemoteAuthorizedUseWarning()
            Spacer(Modifier.height(80.dp))
        }

        if (profile.expectedDeviceId.isNotBlank() &&
            profile.apiUrl.isNotBlank() &&
            status.reachable
        ) {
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

    if (confirmRedownload) {
        AlertDialog(
            onDismissRequest = { confirmRedownload = false },
            title = { Text("Handshake already saved") },
            text = {
                Text(
                    "A PCAP for this remote handshake is already saved in the app. " +
                        "Downloading again will overwrite that saved file.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRedownload = false
                        viewModel.downloadRemoteHandshakeCaptureImpl(force = true)
                    },
                ) { Text("Overwrite") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRedownload = false }) { Text("Keep existing") }
            },
        )
    }
}

private fun shareRemoteHandshakePcap(context: android.content.Context, path: String) {
    val file = File(path)
    if (!file.isFile) return
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull() ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.tcpdump.pcap"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share handshake PCAP"))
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
        border = BorderStroke(0.5.dp, NrOutline),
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
        border = BorderStroke(0.5.dp, NrOutline),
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
    hasSavedArtifact: Boolean,
    onRefresh: () -> Unit,
    onDownload: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onShare: () -> Unit,
    onOpenCracker: () -> Unit,
    onOpenEvilTwin: () -> Unit,
    showLoadMenu: Boolean,
    onLoadMenuChange: (Boolean) -> Unit,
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
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var localDeadlineMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(status.captureActive) {
        if (!status.captureActive) {
            localDeadlineMs = 0L
        } else if (localDeadlineMs == 0L) {
            val initialRemainingMs = if (status.remainingMs > 0L) {
                status.remainingMs.coerceAtMost(status.timeoutMs.toLong())
            } else {
                status.timeoutMs.toLong()
            }
            localDeadlineMs = System.currentTimeMillis() + initialRemainingMs
        }
        while (status.captureActive) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(250)
        }
    }
    LaunchedEffect(status.updatedAtMs, status.remainingMs, status.captureActive) {
        if (status.captureActive && localDeadlineMs > 0L && status.updatedAtMs > 0L) {
            val serverDeadline = status.updatedAtMs + status.remainingMs
            if (kotlin.math.abs(serverDeadline - localDeadlineMs) > 2_500L) {
                localDeadlineMs = serverDeadline
            }
        }
    }
    val liveRemainingMs = if (status.captureActive && localDeadlineMs > 0L) {
        (localDeadlineMs - nowMs).coerceAtLeast(0L)
    } else {
        0L
    }
    val elapsedMs = if (status.timeoutMs > 0) {
        (status.timeoutMs - liveRemainingMs).coerceAtLeast(0L)
    } else {
        0L
    }
    val distinctErrors = listOf(status.error, status.captureLastError)
        .filter { it.isNotBlank() }
        .distinct()
    val recoveredPrevious = distinctErrors.any { it == "recovered_previous_capture" }
    val displayErrors = distinctErrors.filterNot { it == "recovered_previous_capture" }
    val statusMessage = status.message.takeIf {
        it.isNotBlank() && it !in distinctErrors
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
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
                        status.ssid.ifBlank {
                            status.bssid.ifBlank {
                                if (recoveredPrevious) "Previously captured handshake" else "No active capture"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                StatusIndicator(label = label, color = statusColor)
            }
            if (statusMessage != null) {
                Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = NrOnSurfaceVariant)
            }
            if (recoveredPrevious) {
                Text(
                    text = "A handshake from an earlier capture is stored on the device. " +
                        "It is not a new capture. Download it only if you need that older file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
            displayErrors.forEach { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RemoteMetric("FRAMES", status.framesSeen.toString(), Modifier.weight(1f))
                RemoteMetric("DROPPED", status.dropped.toString(), Modifier.weight(1f))
                RemoteMetric("FILE", formatRemoteFileSize(status.fileSize), Modifier.weight(1f))
            }
            DeviceHeapTelemetryRow(
                heapBytes = status.heapBytes,
                largestBlockBytes = status.heapMaxAllocBytes,
            )
            if (status.heapMinFreeBytes > 0 || status.uptimeMs > 0 || status.resetReason.isNotBlank()) {
                Text(
                    text = "min free ${status.heapMinFreeBytes / 1024} KiB · " +
                        "uptime ${status.uptimeMs / 1000}s" +
                        status.resetReason.takeIf { it.isNotBlank() }
                            ?.let { " · reset $it" }.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text("Handshake progress", style = MaterialTheme.typography.labelLarge, color = NrOnSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RemoteCaptureMilestone("M1", status.m1Seen, Modifier.weight(1f))
                    RemoteCaptureMilestone("M2", status.m2Seen, Modifier.weight(1f))
                    RemoteCaptureMilestone("M3", status.m3Seen, Modifier.weight(1f))
                    RemoteCaptureMilestone("M4", status.m4Seen, Modifier.weight(1f))
                }
            }
            if (status.captureActive) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StatusGreen.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .border(0.5.dp, StatusGreen.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "CAPTURE WINDOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusGreen,
                    )
                    Text(
                        text = "${(liveRemainingMs + 999) / 1000}s remaining",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = StatusGreen,
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (status.timeoutMs > 0) {
                                (elapsedMs.toFloat() / status.timeoutMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = StatusGreen,
                    )
                    Text(
                        text = "${elapsedMs / 1000}s elapsed · " +
                            if (status.deauth) "active deauth" else "passive",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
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
                    Text(if (hasSavedArtifact) "Download again" else "Download PCAP")
                }
            }
            OutlinedButton(onClick = onOpenWifiSettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Wi-Fi settings")
            }
            if (artifactPath.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onShare) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                    Box {
                        OutlinedButton(onClick = { onLoadMenuChange(true) }) {
                            Text("Load to…")
                        }
                        DropdownMenu(
                            expanded = showLoadMenu,
                            onDismissRequest = { onLoadMenuChange(false) },
                        ) {
                            DropdownMenuItem(
                                text = { Text("WPA/WPA2 Cracker") },
                                onClick = {
                                    onLoadMenuChange(false)
                                    onOpenCracker()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Evil Twin") },
                                onClick = {
                                    onLoadMenuChange(false)
                                    onOpenEvilTwin()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteCaptureMilestone(label: String, present: Boolean, modifier: Modifier = Modifier) {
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
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (present) "✓" else "—",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = color,
        )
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
