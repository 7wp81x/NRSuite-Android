package com.swp81x.nrsuite.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.cancelRemoteCaptureWaitImpl
import com.swp81x.nrsuite.cancelRemoteWifiScanImpl
import com.swp81x.nrsuite.clearRemoteWifiScanImpl
import com.swp81x.nrsuite.core.capture.targetPmkid22000FileName
import com.swp81x.nrsuite.core.network.RemoteCaptureKind
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationPhase
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationState
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.buildRemoteReadinessInput
import com.swp81x.nrsuite.core.network.resolveRemoteCaptureActionGate
import com.swp81x.nrsuite.core.network.resolveRemoteReadiness
import com.swp81x.nrsuite.core.network.toTargetSelection
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.Wpa22000Exporter
import com.swp81x.nrsuite.downloadRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteManagementApConnectivityImpl
import com.swp81x.nrsuite.refreshRemoteWifiScanImpl
import com.swp81x.nrsuite.setCrackerPmkidTargetImpl
import com.swp81x.nrsuite.startRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.copyWithToast
import java.io.File
import java.util.Locale

@Composable
internal fun RemotePmkidCaptureRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit = {},
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val clipboard = LocalClipboardManager.current
    val profile by viewModel.networkModeProfile.collectAsState()
    val activeDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val networkModeStatus by viewModel.networkModeStatus.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val apiKeyPresent by viewModel.networkApiKeyPresent.collectAsState()
    val scanState by viewModel.remoteWifiScan.collectAsState()
    val scanBusy by viewModel.remoteWifiScanBusy.collectAsState()
    val status by viewModel.remoteHandshakeCapture.collectAsState()
    val busy by viewModel.remoteHandshakeCaptureBusy.collectAsState()
    val downloading by viewModel.remoteHandshakeDownloading.collectAsState()
    val artifact by viewModel.remoteHandshakeArtifact.collectAsState()
    val activeRemoteFeature by viewModel.remotePortalActiveFeature.collectAsState()
    val operation by viewModel.remoteCaptureOperation.collectAsState()
    val connectivity by viewModel.remoteManagementApConnectivity.collectAsState()

    val targetSelection = rememberRemoteTargetSelectionState()
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(60) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmRedownload by rememberSaveable { mutableStateOf(false) }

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

    val statusPmkid = if (status.pmkidReady && status.pmkidHex.length == 32) {
        CapturedPmkid(
            pmkidHex = status.pmkidHex.lowercase(Locale.US),
            bssid = status.bssid.ifBlank { targetSelection.value.bssid },
            station = status.station,
            ssid = status.ssid.ifBlank { targetSelection.value.ssid },
            source = "remote",
        )
    } else {
        null
    }
    val pmkid = artifact?.pmkid ?: statusPmkid
    val validPmkid = pmkid?.takeIf { it.hasPmkid && !it.isAllZero }
    val wpaLine = validPmkid?.let { Wpa22000Exporter.buildPmkidLine(it) }
    val pmkid22000Path = validPmkid?.let {
        File(
            appContext.filesDir,
            "Pcap/22000/" + targetPmkid22000FileName(it.ssid, it.bssid),
        ).absolutePath
    }

    LaunchedEffect(Unit) {
        viewModel.refreshRemoteManagementApConnectivityImpl()
        viewModel.clearRemoteWifiScanImpl()
        viewModel.refreshRemoteHandshakeCaptureImpl()
    }
    LaunchedEffect(status.captureActive) {
        if (status.captureActive) targetExpanded = false
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.clearRemoteWifiScanImpl() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RemoteCaptureOperationCard(
                operation = operation,
                onOpenWifiSettings = { openRemoteWifiSettings(context) },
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

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        text = "Association trigger",
                        style = MaterialTheme.typography.labelLarge,
                        color = NrOnSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Automatically sends an authentication and association " +
                            "request with a randomized MAC to elicit the target AP's M1 PMKID. " +
                            "The management AP will be taken offline during capture.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Capture timeout",
                        style = MaterialTheme.typography.labelLarge,
                        color = NrOnSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 120).forEach { seconds ->
                            NrFilterChip(
                                selected = timeoutSeconds == seconds,
                                onClick = { timeoutSeconds = seconds },
                                label = "${seconds}s",
                                enabled = !status.captureActive,
                            )
                        }
                    }
                }
            }

            RemotePmkidResultCard(
                status = status,
                operation = operation,
                pmkid = pmkid,
                downloading = downloading,
                onRefresh = viewModel::refreshRemoteHandshakeCaptureImpl,
                onOpenWifiSettings = { openRemoteWifiSettings(context) },
            )

            RemoteCaptureArtifactPanel(
                kind = RemoteCaptureKind.PMKID,
                artifact = artifact,
                fileExists = artifactFileExists,
                captureReady = status.handshakeReady,
                sessionId = status.sessionId,
                downloading = downloading,
                pmkid = validPmkid,
                pmkid22000Path = pmkid22000Path,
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
                            context = context,
                            path = path,
                            chooserTitle = "Share PMKID PCAP",
                        )
                    }
                },
                onOpenCracker = {
                    if (validPmkid != null) {
                        val withSsid = validPmkid.withSsid(
                            validPmkid.ssid.ifBlank {
                                status.ssid.ifBlank { targetSelection.value.ssid }
                            },
                        )
                        viewModel.setCrackerPmkidTargetImpl(withSsid)
                        onOpenCracker()
                    }
                },
                onCopy22000 = wpaLine?.let { line ->
                    { clipboard.copyWithToast(context, line, "WPA*01 .22000 copied") }
                },
                onShare22000 = pmkid22000Path?.let { path ->
                    {
                        shareRemoteCaptureFile(
                            context = context,
                            path = path,
                            chooserTitle = "Share PMKID .22000",
                            mimeType = "text/plain",
                            missingMessage = "No .22000 file has been saved yet.",
                        )
                    }
                },
            )

            Spacer(Modifier.height(80.dp))
        }

        if (profile.expectedDeviceId.isNotBlank() || activeDeviceId != null) {
            ModuleActionFab(
                onClick = {
                    if (canStart) confirmStart = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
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
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Start remote PMKID capture",
                    )
                }
            }
        }
    }

    if (confirmStart) {
        val selection = targetSelection.value
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start remote PMKID capture?") },
            text = {
                Text(
                    "The device will take its management AP offline, send association triggers " +
                        "to ${selection.ssid.ifBlank { "(hidden)" }} (${selection.bssid}) for up to " +
                        "${timeoutSeconds}s, then restore the AP.\n\n" +
                        "Your phone may disconnect while capture runs. The app waits for the AP " +
                        "to return and then fetches the PMKID result automatically.",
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
                            active = false,
                            timeoutMs = timeoutSeconds * 1_000,
                            pmkidMode = true,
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
            kind = RemoteCaptureKind.PMKID,
            onConfirm = {
                confirmRedownload = false
                viewModel.downloadRemoteHandshakeCaptureImpl(force = true)
            },
            onDismiss = { confirmRedownload = false },
        )
    }
}

@Composable
private fun RemotePmkidResultCard(
    status: RemoteHandshakeCaptureStatus,
    operation: RemoteCaptureOperationState,
    pmkid: CapturedPmkid?,
    downloading: Boolean,
    onRefresh: () -> Unit,
    onOpenWifiSettings: () -> Unit,
) {
    val expectedOffline = operation.isExpectedOffline
    val allZero = pmkid?.isAllZero == true
    val hasUsablePmkid = pmkid != null && !allZero
    val m1Seen = status.m1Seen || pmkid != null
    val notVulnerable = (pmkid != null && allZero) ||
        (pmkid == null && status.m1Seen && !status.captureActive && !downloading)
    val statusColor = when {
        operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP -> StatusAmber
        status.captureActive || downloading -> StatusInfo
        hasUsablePmkid -> StatusRed
        notVulnerable -> StatusNeutral
        expectedOffline -> StatusAmber
        status.error.isNotBlank() && !expectedOffline -> StatusAmber
        else -> StatusNeutral
    }
    val statusLabel = when {
        operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
            "Waiting for AP"
        operation.isExpectedOffline -> "Capture offline"
        downloading -> "Downloading"
        status.captureActive -> "Listening"
        hasUsablePmkid -> "Vulnerable"
        notVulnerable -> "Not vulnerable"
        status.error.isNotBlank() -> "No M1"
        else -> "Idle"
    }
    val verdictMessage = when {
        operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
            "Waiting for the management AP to return. PMKID status will refresh automatically."
        operation.isExpectedOffline ->
            "Capture is running on the device while the management AP is intentionally offline."
        hasUsablePmkid ->
            "PMKID leaked. The target AP is vulnerable to PMKID capture."
        pmkid != null && allZero ->
            "PMKID not leaked. The AP returned an all-zero PMKID value."
        pmkid == null && status.m1Seen && !status.captureActive && !downloading ->
            "PMKID not leaked. The target AP's M1 frame did not include a PMKID KDE."
        status.captureActive -> "Listening for the target AP's M1 response…"
        status.error.isNotBlank() -> "No M1 response was received; PMKID status is unknown."
        else -> "No PMKID result yet."
    }
    val verdictColor = when {
        hasUsablePmkid -> StatusRed
        operation.isExpectedOffline -> StatusAmber
        notVulnerable -> NrOnSurfaceVariant
        status.captureActive -> StatusInfo
        else -> NrOnSurfaceVariant
    }
    val targetBssid = pmkid?.bssid?.takeIf { it.isNotBlank() } ?: status.bssid
    val targetSsid = pmkid?.ssid?.takeIf { it.isNotBlank() } ?: status.ssid
    val technicalError = status.error.takeIf {
        !expectedOffline &&
            it.isNotBlank() &&
            it !in setOf(
                "no_pmkid_captured",
                "no_m1_m2_captured",
                "pmkid_not_leaked",
            )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Remote PMKID status",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "PMKID check",
                        style = MaterialTheme.typography.labelLarge,
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    RemotePmkidStatusLabel(statusLabel, statusColor)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RemotePmkidMilestone("M1", m1Seen, Modifier.weight(1f))
                    RemotePmkidMilestone("PMKID", hasUsablePmkid, Modifier.weight(1f))
                }
                Text(
                    text = verdictMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = verdictColor,
                )
            }

            if (hasUsablePmkid && pmkid != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "CAPTURED PMKID",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = pmkid.pmkidHex,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = StatusRed,
                    )
                }
                if (pmkid.station.isNotBlank()) {
                    RemoteValueRow("STATION", pmkid.station)
                }
            }

            if (targetBssid.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("TARGET", style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
                    Text(
                        text = targetBssid,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurface,
                    )
                    if (targetSsid.isNotBlank()) {
                        Text(
                            text = targetSsid,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }

            if (technicalError != null) {
                Text(
                    text = technicalError,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !downloading,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh status")
                }
                if (!status.reachable && !operation.isExpectedOffline) {
                    OutlinedButton(
                        onClick = onOpenWifiSettings,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Wi-Fi settings", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun RemotePmkidMilestone(label: String, present: Boolean, modifier: Modifier = Modifier) {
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
        }
    }
}

@Composable
private fun RemotePmkidStatusLabel(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun RemoteValueRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurface,
        )
    }
}
