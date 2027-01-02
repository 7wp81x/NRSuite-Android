package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.swp81x.nrsuite.core.network.RemoteArtifactFileState
import com.swp81x.nrsuite.core.network.RemoteCaptureFailureKind
import com.swp81x.nrsuite.core.network.RemoteCaptureKind
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationPhase
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationState
import com.swp81x.nrsuite.core.network.RemoteHandshakeArtifact
import com.swp81x.nrsuite.core.network.RemoteReadiness
import com.swp81x.nrsuite.core.network.RemoteTargetSelection
import com.swp81x.nrsuite.core.network.RemoteWifiNetwork
import com.swp81x.nrsuite.core.network.resolveRemoteArtifactPresentation
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.TargetListEmptyCard
import com.swp81x.nrsuite.ui.components.TargetSelectionControl
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.io.File
import java.util.Locale

private val RemoteTargetSelectionSaver = listSaver<RemoteTargetSelection, Any>(
    save = { selection ->
        listOf(
            selection.ssid,
            selection.bssid,
            selection.channel,
            selection.rssi,
            selection.security,
            selection.vendor,
            selection.wps,
        )
    },
    restore = { values ->
        RemoteTargetSelection(
            ssid = values.getOrNull(0) as? String ?: "",
            bssid = values.getOrNull(1) as? String ?: "",
            channel = values.getOrNull(2) as? Int ?: 6,
            rssi = values.getOrNull(3) as? Int ?: -127,
            security = values.getOrNull(4) as? String ?: "",
            vendor = values.getOrNull(5) as? String ?: "",
            wps = values.getOrNull(6) as? Boolean ?: false,
        )
    },
)

@Composable
internal fun rememberRemoteTargetSelectionState(): MutableState<RemoteTargetSelection> =
    rememberSaveable(stateSaver = RemoteTargetSelectionSaver) {
        mutableStateOf(RemoteTargetSelection())
    }

/**
 * One shared target picker for Remote Handshake Capture and Remote PMKID
 * Capture. The parent supplies one consolidated disabled reason.
 */
@Composable
internal fun RemoteTargetPicker(
    readiness: RemoteReadiness,
    scanning: Boolean,
    scanBusy: Boolean,
    scanError: String,
    networks: List<RemoteWifiNetwork>,
    selection: RemoteTargetSelection,
    expanded: Boolean,
    disabledReason: String?,
    canInitiateScan: Boolean,
    onToggleExpanded: () -> Unit,
    onScan: () -> Unit,
    onCancelScan: () -> Unit,
    onRefreshScan: () -> Unit,
    onSelect: (RemoteWifiNetwork) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scanInProgress = scanning || scanBusy
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Target access point",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = selection.summaryLine,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (selection.hasTarget) FontFamily.Monospace else null,
                        ),
                        color = NrOnSurfaceVariant,
                        maxLines = 2,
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

            if (expanded) {
                if (selection.hasTarget) {
                    SelectedTargetInfoCard(
                        ssid = selection.ssid,
                        bssid = selection.bssid.uppercase(Locale.US),
                        channel = selection.channel,
                        rssi = selection.rssi,
                        security = selection.security.ifBlank { "Unknown" },
                        wps = selection.wps,
                        vendor = selection.vendor.takeIf { it.isNotBlank() },
                    )
                }

                if (scanInProgress) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = "Scanning remote Wi-Fi…",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedButton(
                        onClick = onCancelScan,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = StatusRed,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Stop scan", color = StatusRed)
                    }
                } else {
                    OutlinedButton(
                        onClick = onScan,
                        enabled = canInitiateScan,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ScanButtonContent(scanning = false, idleLabel = "Scan WiFi networks")
                    }
                    if (networks.isNotEmpty()) {
                        TextButton(
                            onClick = onRefreshScan,
                            enabled = canInitiateScan,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh results")
                        }
                    }
                }

                if (!disabledReason.isNullOrBlank()) {
                    Text(
                        text = disabledReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (readiness == RemoteReadiness.READY) StatusAmber else StatusAmber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StatusAmber.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }

                if (scanError.isNotBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = StatusRed.copy(alpha = 0.10f),
                        ),
                        border = BorderStroke(0.5.dp, StatusRed.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Remote scan failed",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusRed,
                            )
                            Text(
                                text = scanError,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed,
                            )
                            if (!scanInProgress) {
                                TextButton(onClick = onScan, enabled = canInitiateScan) {
                                    Text("Retry scan")
                                }
                            }
                        }
                    }
                }

                when {
                    scanInProgress && networks.isEmpty() -> {
                        TargetListEmptyCard(
                            scanning = true,
                            title = "Scanning remote Wi-Fi…",
                            message = "Results will appear here automatically. Tap Stop scan to cancel.",
                        )
                    }
                    networks.isEmpty() && scanError.isBlank() -> {
                        TargetListEmptyCard(
                            scanning = false,
                            title = "No remote networks found",
                            message = "Tap Scan WiFi networks to populate the target list.",
                        )
                    }
                    networks.isNotEmpty() -> {
                        Text(
                            text = "${networks.size} network${if (networks.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(
                                items = networks,
                                key = { "${it.bssid}|${it.ssid}|${it.channel}" },
                            ) { network ->
                                NetworkTargetRow(
                                    ssid = network.ssid.ifBlank { "(hidden)" },
                                    bssid = network.bssid.uppercase(Locale.US),
                                    channel = network.channel,
                                    rssi = network.rssi,
                                    security = network.security.ifBlank { "Unknown" },
                                    selected = network.bssid.equals(selection.bssid, ignoreCase = true),
                                    wps = network.wps,
                                    vendor = network.vendor.takeIf { it.isNotBlank() },
                                    showSelectionIndicator = true,
                                    selectionControl = TargetSelectionControl.RADIO,
                                    enabled = !scanInProgress,
                                    onClick = { onSelect(network) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Shared equal-width Refresh / Wi-Fi settings actions for remote capture cards. */
@Composable
internal fun RemoteCaptureActionButtons(
    refreshing: Boolean,
    showWifiSettings: Boolean,
    onRefresh: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onRefresh,
            enabled = !refreshing,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("Refresh", maxLines = 1, softWrap = false)
        }
        if (showWifiSettings) {
            OutlinedButton(
                onClick = onOpenWifiSettings,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Wi-Fi settings", maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Explicit management-AP transition/reconnect card shared by both capture screens. */
@Composable
internal fun RemoteCaptureOperationCard(
    operation: RemoteCaptureOperationState,
    onOpenWifiSettings: () -> Unit,
    onCancelWait: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (operation.phase == RemoteCaptureOperationPhase.READY ||
        operation.phase == RemoteCaptureOperationPhase.CAPTURE_RESULT_SYNCED ||
        operation.phase == RemoteCaptureOperationPhase.CANCELLED ||
        (operation.phase == RemoteCaptureOperationPhase.FAILED &&
            operation.failure == RemoteCaptureFailureKind.REMOTE_MODE_OFF)
    ) {
        return
    }
    val color = when (operation.phase) {
        RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP,
        RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED,
        RemoteCaptureOperationPhase.CAPTURE_RUNNING -> StatusAmber
        RemoteCaptureOperationPhase.RECONNECTED -> StatusInfo
        RemoteCaptureOperationPhase.FAILED -> StatusRed
        else -> StatusInfo
    }
    val kindLabel = operation.kind?.label
    val title = when (operation.phase) {
        RemoteCaptureOperationPhase.CAPTURE_REQUESTED ->
            kindLabel?.let { "Requesting remote ${it.lowercase()} capture…" }
                ?: "Requesting remote capture…"
        RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ->
            kindLabel?.let { "$it capture · management AP going offline" }
                ?: "Management AP going offline as expected"
        RemoteCaptureOperationPhase.CAPTURE_RUNNING ->
            kindLabel?.let { "$it capture running · management AP offline" }
                ?: "Capture running · management AP offline"
        RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
            "Waiting for management AP to return…"
        RemoteCaptureOperationPhase.RECONNECTED ->
            kindLabel?.let { "Reconnected — syncing $it result" }
                ?: "Reconnected — syncing capture result"
        RemoteCaptureOperationPhase.FAILED -> when (operation.failure) {
            RemoteCaptureFailureKind.CAPTURE_TIMEOUT -> "Capture timeout"
            RemoteCaptureFailureKind.API_TIMEOUT -> "Remote API timeout"
            RemoteCaptureFailureKind.AUTH_REJECTED -> "Remote API key rejected"
            RemoteCaptureFailureKind.DOWNLOAD_FAILED -> "Capture download failed"
            RemoteCaptureFailureKind.REMOTE_MODE_OFF -> "Remote Mode stopped"
            RemoteCaptureFailureKind.WRONG_NETWORK -> "Wrong Wi-Fi network"
            else -> "Remote capture failed"
        }
        else -> "Remote capture"
    }
    val detail = when (operation.phase) {
        RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED,
        RemoteCaptureOperationPhase.CAPTURE_RUNNING ->
            "The phone may disconnect from the management AP while the device runs the capture. " +
                "API-unreachable errors are suppressed during this expected outage."
        RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
            "Reconnect your phone to the NRSuite management AP. The app keeps polling with backoff " +
                "and will fetch status and the artifact immediately after reconnect."
        RemoteCaptureOperationPhase.RECONNECTED ->
            "Management AP is back. Fetching capture status and artifact now…"
        else -> operation.message
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
        border = BorderStroke(0.6.dp, color.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (operation.phase == RemoteCaptureOperationPhase.RECONNECTED ||
                    operation.phase == RemoteCaptureOperationPhase.CAPTURE_REQUESTED
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = color,
                    )
                } else {
                    Icon(
                        imageVector = when (operation.phase) {
                            RemoteCaptureOperationPhase.FAILED -> Icons.Default.WarningAmber
                            RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
                                Icons.Default.Wifi
                            else -> Icons.Default.PlayArrow
                        },
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                )
            }
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            if (operation.isInProgress ||
                operation.phase == RemoteCaptureOperationPhase.FAILED
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ||
                        operation.phase == RemoteCaptureOperationPhase.FAILED
                    ) {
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
                            Text("Open Wi-Fi settings", maxLines = 1)
                        }
                    }
                    if (operation.isInProgress) {
                        OutlinedButton(
                            onClick = onCancelWait,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Cancel waiting", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared saved/missing/validation/download/share/cracker panel used by both
 * Remote Handshake Capture and Remote PMKID Capture.
 */
@Composable
internal fun RemoteCaptureArtifactPanel(
    kind: RemoteCaptureKind,
    artifact: RemoteHandshakeArtifact?,
    fileExists: Boolean,
    captureReady: Boolean,
    sessionId: Long,
    downloading: Boolean,
    pmkid: CapturedPmkid? = null,
    pmkid22000Path: String? = null,
    onDownload: () -> Unit,
    onSharePcap: () -> Unit,
    onOpenCracker: () -> Unit,
    onCopy22000: (() -> Unit)? = null,
    onShare22000: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (artifact == null && !captureReady && pmkid == null) return
    val presentation = resolveRemoteArtifactPresentation(
        kind = kind,
        artifact = artifact,
        fileExists = fileExists,
        captureReady = captureReady,
        sessionId = sessionId,
        downloading = downloading,
        pmkid = pmkid,
    )
    val color = when {
        presentation.state == RemoteArtifactFileState.MISSING -> StatusRed
        presentation.showValidationWarning -> StatusAmber
        presentation.isSaved -> StatusGreen
        else -> StatusInfo
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.09f)),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.40f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        presentation.isSaved && !presentation.showValidationWarning ->
                            Icons.Default.CheckCircle
                        else -> Icons.Default.WarningAmber
                    },
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = presentation.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = color,
                    )
                    if (presentation.detail.isNotBlank()) {
                        Text(
                            text = presentation.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }
            if (presentation.showValidationWarning && presentation.validationMessage.isNotBlank()) {
                Text(
                    text = presentation.validationMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
            artifact?.let { saved ->
                if (saved.fileSize > 0 || saved.localPath.isNotBlank()) {
                    Text(
                        text = buildList {
                            if (saved.fileSize > 0) add(formatRemoteFileSize(saved.fileSize))
                            if (saved.localPath.isNotBlank()) {
                                add(File(saved.localPath).name)
                            }
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            if (pmkid22000Path != null && File(pmkid22000Path).isFile) {
                Text(
                    text = "22000: ${File(pmkid22000Path).name}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurfaceVariant,
                )
            }
            if (presentation.canDownload) {
                OutlinedButton(
                    onClick = onDownload,
                    enabled = !downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (downloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (artifact != null) {
                            "Download again"
                        } else {
                            "Download PCAP"
                        },
                    )
                }
            }
            if (presentation.canShare || presentation.canOpenCracker) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (presentation.canShare) {
                        OutlinedButton(
                            onClick = onSharePcap,
                            enabled = !downloading,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Share PCAP", maxLines = 1)
                        }
                    }
                    if (presentation.canOpenCracker) {
                        OutlinedButton(
                            onClick = onOpenCracker,
                            enabled = !downloading,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open in WPA Cracker", maxLines = 1)
                        }
                    }
                }
            }
            if (kind == RemoteCaptureKind.PMKID &&
                pmkid != null &&
                !pmkid.isAllZero &&
                (onCopy22000 != null || onShare22000 != null)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onCopy22000 != null) {
                        OutlinedButton(
                            onClick = onCopy22000,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Copy .22000", maxLines = 1)
                        }
                    }
                    if (onShare22000 != null &&
                        pmkid22000Path != null &&
                        File(pmkid22000Path).isFile
                    ) {
                        OutlinedButton(
                            onClick = onShare22000,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Share .22000", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemoteRedownloadConfirmDialog(
    kind: RemoteCaptureKind,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${kind.label} already saved") },
        text = {
            Text(
                "A PCAP for this remote ${kind.label.lowercase()} is already saved in the app. " +
                    "Downloading again will overwrite that saved file.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Overwrite") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Keep existing") }
        },
    )
}

internal fun openRemoteWifiSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

internal fun shareRemoteCaptureFile(
    context: Context,
    path: String,
    chooserTitle: String,
    mimeType: String = "application/vnd.tcpdump.pcap",
    missingMessage: String = "The capture file is missing.",
) {
    val file = File(path)
    if (!file.isFile) {
        Toast.makeText(context, missingMessage, Toast.LENGTH_SHORT).show()
        return
    }
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "Could not prepare the file for sharing.", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }.onFailure {
        Toast.makeText(context, "No app could share this file.", Toast.LENGTH_SHORT).show()
    }
}

private fun formatRemoteFileSize(bytes: Int): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
