package com.swp81x.nrsuite.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.swp81x.nrsuite.takePendingRemoteHandshakeTarget
import com.swp81x.nrsuite.clearRemoteWifiScanImpl
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.network.RemoteHandshakeArtifact
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.RemoteWifiNetwork
import com.swp81x.nrsuite.downloadRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteWifiScanImpl
import com.swp81x.nrsuite.startRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.ScanTargetList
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
    val activeRemoteFeature by viewModel.remotePortalActiveFeature.collectAsState()
    val networkModeStatus by viewModel.networkModeStatus.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val remoteApiReady = profile.expectedDeviceId.isNotBlank() &&
        profile.apiUrl.isNotBlank() &&
        (networkModeStatus.running || networkModeStatus.apiUp ||
            networkApiCheck.kind == NetworkApiCheckKind.READY)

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
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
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
    val canStart = remoteApiReady && status.reachable &&
        targetBssid.isNotBlank() && !busy && !scanState.scanning &&
        activeRemoteFeature == null

    LaunchedEffect(Unit) {
        // Consume a one-shot target passed from the Evil Twin screen.
        viewModel.takePendingRemoteHandshakeTarget()?.let { (prefillSsid, prefillBssid, prefillChannel) ->
            targetSsid = prefillSsid
            targetBssid = prefillBssid
            targetChannel = prefillChannel
        }
        // Do not fetch a stale previous scan list on entry. Results appear only
        // after the user explicitly runs a scan.
        viewModel.clearRemoteWifiScanImpl()
        viewModel.refreshRemoteHandshakeCaptureImpl()
    }
    LaunchedEffect(status.captureActive) {
        if (status.captureActive) targetExpanded = false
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
            activeRemoteFeature?.let { active ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.55f)),
                    border = BorderStroke(0.5.dp, StatusAmber.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = "A Remote ${active.label} session is active. " +
                            "Stop it before starting Handshake Capture.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            CaptureTargetCard(
                scanning = scanState.scanning,
                scanBusy = scanBusy,
                scanEnabled = remoteApiReady && activeRemoteFeature == null,
                scanDisabledMessage = if (!remoteApiReady) {
                    "Connect to the NRSuite Management AP to use Remote Handshake Capture."
                } else if (activeRemoteFeature != null) {
                    "Another Remote session is active. Stop it before scanning."
                } else {
                    null
                },
                networks = scanJson,
                error = scanState.error,
                targetBssid = targetBssid,
                expanded = targetExpanded,
                onToggleExpanded = { targetExpanded = !targetExpanded },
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
                savedArtifact = artifact,
                hasSavedArtifact = hasSavedArtifact,
                artifactValid = artifact?.valid ?: true,
                artifactValidationMessage = artifact?.validationMessage.orEmpty(),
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
                enabled = canStart && !status.captureActive && activeRemoteFeature == null,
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
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "Could not prepare the PCAP for sharing.", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.tcpdump.pcap"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share handshake PCAP"))
    }.onFailure {
        Toast.makeText(context, "No app could share this PCAP.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun CaptureTargetCard(
    scanning: Boolean,
    scanBusy: Boolean,
    scanEnabled: Boolean,
    scanDisabledMessage: String? = null,
    networks: List<JSONObject>,
    error: String,
    targetBssid: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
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
                        text = targetBssid.ifBlank { "No target selected" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleExpanded) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) {
                            "Collapse target access point selection"
                        } else {
                            "Expand target access point selection"
                        },
                    )
                }
            }
            NrAnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onScan,
                        enabled = scanEnabled && !scanning && !scanBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ScanButtonContent(scanning = scanning, idleLabel = "Scan WiFi networks")
                    }
                    if (scanDisabledMessage != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = scanDisabledMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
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
                            enabled = scanEnabled && !scanning && !scanBusy,
                        )
                    }
                    if (networks.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = onRefreshScan,
                            enabled = scanEnabled && !scanning && !scanBusy,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh results")
                        }
                    }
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
    savedArtifact: RemoteHandshakeArtifact?,
    hasSavedArtifact: Boolean,
    artifactValid: Boolean,
    artifactValidationMessage: String,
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
        hasSavedArtifact -> if (artifactValid) StatusGreen else StatusAmber
        status.handshakeReady -> StatusGreen
        status.captureActive -> StatusAmber
        status.reachable -> StatusNeutral
        else -> StatusRed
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
    LaunchedEffect(
        status.updatedAtMs,
        status.remainingMs,
        status.captureActive,
        status.sessionId,
    ) {
        if (status.captureActive && localDeadlineMs > 0L && status.updatedAtMs > 0L) {
            val serverDeadline = status.updatedAtMs + status.remainingMs
            // The server samples remaining_ms before the response is delivered.
            // Only correct downward; polling must never move the countdown forward.
            if (serverDeadline < localDeadlineMs - 2_500L) {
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
    val captureWindowElapsed = status.captureActive && liveRemainingMs <= 0L
    val label = when {
        hasSavedArtifact -> if (artifactValid) "Handshake saved" else "PCAP saved · validation warning"
        status.handshakeReady -> "Capture ready"
        captureWindowElapsed -> "Reconnect to management AP"
        status.captureActive -> "Capturing handshake"
        status.message.contains("without a handshake", ignoreCase = true) ->
            "No handshake captured"
        status.reachable -> "Ready to capture"
        else -> "Reconnect needed"
    }
    val statusMessage = if (captureWindowElapsed) {
        "The capture window has ended. Reconnect your phone to the management AP, " +
            "then tap Refresh to collect the result."
    } else {
        status.message
    }
    val distinctErrors = listOf(status.error, status.captureLastError)
        .filter { it.isNotBlank() }
        .distinct()
    val displayErrors = distinctErrors
    val visibleStatusMessage = statusMessage.takeIf {
        it.isNotBlank() && it !in distinctErrors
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
                    Text(label, fontWeight = FontWeight.SemiBold, color = statusColor)
                    Text(
                        status.ssid.ifBlank {
                            status.bssid.ifBlank { "Select a target and start a capture." }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            visibleStatusMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (captureWindowElapsed) StatusAmber else NrOnSurfaceVariant,
                )
            }
            displayErrors.forEach { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
            val showLiveCaptureDetails = status.captureActive || status.handshakeReady
            if (showLiveCaptureDetails) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteMetric("FRAMES", status.framesSeen.toString(), Modifier.weight(1f))
                    RemoteMetric("DROPPED", status.dropped.toString(), Modifier.weight(1f))
                    RemoteMetric("FILE", formatRemoteFileSize(status.fileSize), Modifier.weight(1f))
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "Handshake progress",
                        style = MaterialTheme.typography.labelLarge,
                        color = NrOnSurfaceVariant,
                    )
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
            }
            if (status.captureActive) {
                val alertColor = if (captureWindowElapsed) StatusAmber else StatusGreen
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(alertColor.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .border(0.5.dp, alertColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = if (captureWindowElapsed) "CAPTURE WINDOW ENDED" else "CAPTURE WINDOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = alertColor,
                    )
                    Text(
                        text = if (captureWindowElapsed) {
                            "Reconnect required"
                        } else {
                            "${(liveRemainingMs + 999) / 1000}s remaining"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = alertColor,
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
                        color = alertColor,
                    )
                    Text(
                        text = if (captureWindowElapsed) {
                            "Reconnect to the management AP and tap Refresh."
                        } else {
                            "${elapsedMs / 1000}s elapsed · " +
                                if (status.deauth) "active deauth" else "passive"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            if (hasSavedArtifact) {
                val successColor = if (artifactValid) StatusGreen else StatusAmber
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(successColor.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                        .border(0.5.dp, successColor.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (artifactValid) {
                                Icons.Default.CheckCircle
                            } else {
                                Icons.Default.WarningAmber
                            },
                            contentDescription = null,
                            tint = successColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (artifactValid) "Handshake captured" else "PCAP saved",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (artifactValid) {
                                    "Downloaded and validated locally."
                                } else {
                                    "Saved, but no complete handshake was validated."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                    savedArtifact?.let { saved ->
                        Text(
                            text = listOf(
                                saved.ssid.takeIf { it.isNotBlank() }?.let { "SSID $it" },
                                saved.bssid.takeIf { it.isNotBlank() }?.let { "BSSID $it" },
                            ).filterNotNull().joinToString(" · ").ifBlank { "Saved handshake PCAP" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                        if (saved.fileSize > 0) {
                            Text(
                                text = "${formatRemoteFileSize(saved.fileSize)} · ${File(saved.localPath).name}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                    if (!artifactValid) {
                        Text(
                            text = artifactValidationMessage.ifBlank {
                                "Downloaded handshake could not be validated."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }
                }
            } else if (artifactPath.isNotBlank()) {
                Text(
                    text = "Saved: ${File(artifactPath).name}",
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
                if (status.handshakeReady) {
                    OutlinedButton(
                        onClick = onDownload,
                        enabled = status.sessionId != 0L && !downloading,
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
            }
            if (!status.reachable || captureWindowElapsed) {
                OutlinedButton(onClick = onOpenWifiSettings, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Wi-Fi settings")
                }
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
