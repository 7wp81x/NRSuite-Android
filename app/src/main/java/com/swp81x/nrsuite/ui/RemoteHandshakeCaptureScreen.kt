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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import com.swp81x.nrsuite.cancelRemoteCaptureWaitImpl
import com.swp81x.nrsuite.cancelRemoteWifiScanImpl
import com.swp81x.nrsuite.clearRemoteWifiScanImpl
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.network.RemoteCaptureKind
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationPhase
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationState
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.RemoteReadiness
import com.swp81x.nrsuite.core.network.buildRemoteReadinessInput
import com.swp81x.nrsuite.core.network.resolveRemoteCaptureActionGate
import com.swp81x.nrsuite.core.network.resolveRemoteReadiness
import com.swp81x.nrsuite.core.network.toTargetSelection
import com.swp81x.nrsuite.downloadRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteManagementApConnectivityImpl
import com.swp81x.nrsuite.refreshRemoteWifiScanImpl
import com.swp81x.nrsuite.startRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.takePendingRemoteHandshakeTarget
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.NrSectionLabel
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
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
    val activeDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val status by viewModel.remoteHandshakeCapture.collectAsState()
    val busy by viewModel.remoteHandshakeCaptureBusy.collectAsState()
    val downloading by viewModel.remoteHandshakeDownloading.collectAsState()
    val artifact by viewModel.remoteHandshakeArtifact.collectAsState()
    val scanState by viewModel.remoteWifiScan.collectAsState()
    val scanBusy by viewModel.remoteWifiScanBusy.collectAsState()
    val activeRemoteFeature by viewModel.remotePortalActiveFeature.collectAsState()
    val networkModeStatus by viewModel.networkModeStatus.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val apiKeyPresent by viewModel.networkApiKeyPresent.collectAsState()
    val operation by viewModel.remoteCaptureOperation.collectAsState()
    val connectivity by viewModel.remoteManagementApConnectivity.collectAsState()

    val targetSelection = rememberRemoteTargetSelectionState()
    var activeCapture by rememberSaveable { mutableStateOf(false) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(30) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmRedownload by rememberSaveable { mutableStateOf(false) }
    var targetExpanded by rememberSaveable { mutableStateOf(true) }

    val artifactFileExists = artifact?.localPath
        ?.takeIf { it.isNotBlank() }
        ?.let { File(it).isFile } == true
    val readinessInput = buildRemoteReadinessInput(
        profile = profile,
        activeTargetDeviceId = activeDeviceId,
        networkStatus = networkModeStatus,
        apiCheck = networkApiCheck,
        apiKeyAvailable = apiKeyPresent,
        connectivity = connectivity,
        activeRemoteFeature = activeRemoteFeature != null,
        operation = operation,
        captureStatusReachable = status.reachable,
    )
    val readiness = resolveRemoteReadiness(readinessInput)
    val gate = resolveRemoteCaptureActionGate(
        readiness = readiness,
        operation = operation,
        scanning = scanState.scanning,
        scanBusy = scanBusy,
        captureBusy = busy,
        downloading = downloading,
        hasTarget = targetSelection.value.hasTarget,
        apiCheckDetail = networkApiCheck.detail,
    )
    val canStart = gate.canStart && !status.captureActive
    val hasActiveCaptureOperation =
        operation.phase == RemoteCaptureOperationPhase.CAPTURE_REQUESTED ||
            operation.phase == RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ||
            operation.phase == RemoteCaptureOperationPhase.CAPTURE_RUNNING ||
            operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ||
            operation.phase == RemoteCaptureOperationPhase.RECONNECTED
    val showHandshakeStatus = readiness == RemoteReadiness.READY ||
        hasActiveCaptureOperation ||
        status.captureActive ||
        status.handshakeReady

    LaunchedEffect(Unit) {
        // Consume a one-shot target passed from the Evil Twin screen.
        viewModel.takePendingRemoteHandshakeTarget()?.let { (prefillSsid, prefillBssid, prefillChannel) ->
            targetSelection.value = targetSelection.value.copy(
                ssid = prefillSsid,
                bssid = prefillBssid.uppercase(Locale.US),
                channel = prefillChannel.coerceIn(1, 14),
            )
        }
        viewModel.refreshRemoteManagementApConnectivityImpl()
        // Never reuse a stale scan list from a previous visit.
        viewModel.clearRemoteWifiScanImpl()
        viewModel.refreshRemoteHandshakeCaptureImpl()
    }
    LaunchedEffect(status.captureActive) {
        if (status.captureActive) targetExpanded = false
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
            RemoteCaptureOperationCard(
                operation = operation,
                onOpenWifiSettings = { openRemoteWifiSettings(activityContext) },
                onCancelWait = viewModel::cancelRemoteCaptureWaitImpl,
            )

            RemoteTargetPicker(
                readiness = readiness,
                scanning = scanState.scanning,
                scanBusy = scanBusy,
                scanError = scanState.error,
                networks = scanState.networks,
                selection = targetSelection.value,
                expanded = targetExpanded,
                disabledReason = gate.disabledReason,
                canInitiateScan = gate.canScan,
                onToggleExpanded = { targetExpanded = !targetExpanded },
                onScan = viewModel::startRemoteWifiScanImpl,
                onCancelScan = viewModel::cancelRemoteWifiScanImpl,
                onRefreshScan = viewModel::refreshRemoteWifiScanImpl,
                onSelect = { targetSelection.value = it.toTargetSelection() },
            )

            CaptureModeCard(
                active = activeCapture,
                onActiveChange = { activeCapture = it },
                timeoutSeconds = timeoutSeconds,
                onTimeoutChange = { timeoutSeconds = it },
            )

            if (showHandshakeStatus) {
                RemoteHandshakeStatusCard(
                    status = status,
                    operation = operation,
                    downloading = downloading,
                    onRefresh = viewModel::refreshRemoteHandshakeCaptureImpl,
                    onOpenWifiSettings = { openRemoteWifiSettings(activityContext) },
                )
            }

            RemoteCaptureArtifactPanel(
                kind = RemoteCaptureKind.HANDSHAKE,
                artifact = artifact,
                fileExists = artifactFileExists,
                captureReady = status.handshakeReady,
                sessionId = status.sessionId,
                downloading = downloading,
                onDownload = {
                    if (artifactFileExists) {
                        confirmRedownload = true
                    } else {
                        viewModel.downloadRemoteHandshakeCaptureImpl()
                    }
                },
                onSharePcap = {
                    artifact?.localPath?.let { path ->
                        shareRemoteCaptureFile(
                            context = activityContext,
                            path = path,
                            chooserTitle = "Share handshake PCAP",
                        )
                    }
                },
                onOpenCracker = {
                    artifact?.localPath?.takeIf { File(it).isFile }?.let { path ->
                        val saved = artifact ?: return@let
                        val entry = CapturedHandshakeEntry(
                            bssid = saved.bssid,
                            ssid = saved.ssid.ifBlank { status.ssid },
                            channel = status.channel,
                            pcapPath = path,
                            capturedAt = java.time.Instant.now().toString(),
                            station = saved.station.takeIf { it.isNotBlank() },
                        )
                        viewModel.openCaptureInCracker(entry)
                        onOpenCracker()
                    }
                },
            )

            if (artifact != null && artifactFileExists) {
                OutlinedButton(
                    onClick = { if (artifact != null) onOpenEvilTwin() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Use handshake in Evil Twin")
                }
            }

            Spacer(Modifier.height(80.dp))
        }

        if (profile.expectedDeviceId.isNotBlank() || activeDeviceId != null) {
            ModuleActionFab(
                onClick = { if (canStart) confirmStart = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                enabled = canStart && !status.captureActive && activeRemoteFeature == null,
                statusAction = NrStatusAction.START,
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
        val selection = targetSelection.value
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start remote handshake capture?") },
            text = {
                Text(
                    "The device will take its management AP offline, run a ${timeoutSeconds}s " +
                        "capture for ${selection.ssid.ifBlank { "(hidden)" }} (${selection.bssid}), " +
                        "then restore the AP. Your phone may disconnect during this operation.\n\n" +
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
                            ssid = selection.ssid,
                            bssid = selection.bssid,
                            channel = selection.channel,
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
        RemoteRedownloadConfirmDialog(
            kind = RemoteCaptureKind.HANDSHAKE,
            onConfirm = {
                confirmRedownload = false
                viewModel.downloadRemoteHandshakeCaptureImpl(force = true)
            },
            onDismiss = { confirmRedownload = false },
        )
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
            NrSectionLabel("Capture mode")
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
            NrSectionLabel("Timeout")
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
    operation: RemoteCaptureOperationState,
    downloading: Boolean,
    onRefresh: () -> Unit,
    onOpenWifiSettings: () -> Unit,
) {
    val expectedOffline = operation.isExpectedOffline
    val statusColor = when {
        status.handshakeReady -> StatusGreen
        expectedOffline -> StatusAmber
        status.captureActive -> StatusAmber
        status.reachable -> StatusNeutral
        status.error.isNotBlank() -> StatusRed
        else -> StatusNeutral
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
        operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
            "Waiting for management AP"
        operation.isExpectedOffline -> "Management AP offline (expected)"
        status.handshakeReady -> "Capture ready"
        captureWindowElapsed -> "Reconnect to management AP"
        status.captureActive -> "Capturing handshake"
        status.message.contains("without a handshake", ignoreCase = true) ->
            "No handshake captured"
        status.reachable && status.bssid.isNotBlank() -> "Ready to capture"
        status.reachable -> "Ready"
        else -> "Status unavailable"
    }
    val statusMessage = when {
        operation.isWaitingForReconnect ->
            "Waiting for the management AP to return. Status and artifact sync automatically after reconnect."
        operation.phase == RemoteCaptureOperationPhase.RECONNECTED ->
            "Reconnected. Fetching capture status and artifact…"
        captureWindowElapsed ->
            "The capture window has ended. Reconnect your phone to the management AP, " +
                "then tap Refresh to collect the result."
        else -> status.message
    }
    // Suppress generic API-unreachable errors during the intentional AP outage.
    val distinctErrors = if (expectedOffline) {
        emptyList()
    } else {
        listOf(status.error, status.captureLastError)
            .filter { it.isNotBlank() }
            .distinct()
    }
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
                    color = if (captureWindowElapsed || expectedOffline) {
                        StatusAmber
                    } else {
                        NrOnSurfaceVariant
                    },
                )
            }
            distinctErrors.forEach { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
            val showLiveCaptureDetails = status.captureActive ||
                status.handshakeReady ||
                operation.isExpectedOffline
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
                    NrSectionLabel("Handshake progress")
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
            RemoteCaptureActionButtons(
                refreshing = downloading,
                showWifiSettings = !status.reachable && !operation.isExpectedOffline,
                onRefresh = onRefresh,
                onOpenWifiSettings = onOpenWifiSettings,
            )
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
