package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.core.content.FileProvider
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.clearRemoteWifiScanImpl
import com.swp81x.nrsuite.core.capture.targetPmkid22000FileName
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.RemoteHandshakeArtifact
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.Wpa22000Exporter
import com.swp81x.nrsuite.downloadRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.refreshRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteHandshakeCaptureImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.ScanTargetList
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
import org.json.JSONObject
import java.io.File
import java.util.Locale

@Composable
internal fun RemotePmkidCaptureRoute(viewModel: MainViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val profile by viewModel.networkModeProfile.collectAsState()
    val networkModeStatus by viewModel.networkModeStatus.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val scanState by viewModel.remoteWifiScan.collectAsState()
    val scanBusy by viewModel.remoteWifiScanBusy.collectAsState()
    val status by viewModel.remoteHandshakeCapture.collectAsState()
    val busy by viewModel.remoteHandshakeCaptureBusy.collectAsState()
    val downloading by viewModel.remoteHandshakeDownloading.collectAsState()
    val artifact by viewModel.remoteHandshakeArtifact.collectAsState()
    val activeRemoteFeature by viewModel.remotePortalActiveFeature.collectAsState()

    var targetBssid by rememberSaveable { mutableStateOf("") }
    var targetSsid by rememberSaveable { mutableStateOf("") }
    var targetChannel by rememberSaveable { mutableIntStateOf(6) }
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(60) }

    val remoteApiReady = profile.expectedDeviceId.isNotBlank() &&
        profile.apiUrl.isNotBlank() &&
        (networkModeStatus.running || networkModeStatus.apiUp ||
            networkApiCheck.kind == NetworkApiCheckKind.READY)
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
    val validTarget = targetBssid.isNotBlank()
    val canStart = remoteApiReady && validTarget && !busy && !scanState.scanning &&
        !downloading && !status.captureActive && activeRemoteFeature == null
    val statusPmkid = if (status.pmkidReady && status.pmkidHex.length == 32) {
        CapturedPmkid(
            pmkidHex = status.pmkidHex.lowercase(Locale.US),
            bssid = status.bssid.ifBlank { targetBssid },
            station = status.station,
            ssid = status.ssid.ifBlank { targetSsid },
            source = "remote",
        )
    } else {
        null
    }
    val pmkid = artifact?.pmkid ?: statusPmkid
    val pmkidArtifact = artifact?.takeIf { it.pmkid != null }

    LaunchedEffect(Unit) {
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
            activeRemoteFeature?.let { active ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = "A Remote ${active.label} session is active. " +
                            "Stop it before starting PMKID Capture.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber,
                        modifier = Modifier.padding(12.dp),
                    )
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
                        Icon(
                            imageVector = Icons.Default.Key,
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
                                text = targetBssid.uppercase(Locale.US)
                                    .ifBlank { "No target selected" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { targetExpanded = !targetExpanded }) {
                            Icon(
                                imageVector = if (targetExpanded) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = if (targetExpanded) {
                                    "Collapse target access point selection"
                                } else {
                                    "Expand target access point selection"
                                },
                            )
                        }
                    }

                    NrAnimatedVisibility(visible = targetExpanded) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = viewModel::startRemoteWifiScanImpl,
                                enabled = remoteApiReady && !scanBusy && !status.captureActive,
                            ) {
                                ScanButtonContent(
                                    scanning = scanState.scanning || scanBusy,
                                    idleLabel = "Scan remote WiFi",
                                )
                            }
                            scanState.error.takeIf { it.isNotBlank() }?.let { error ->
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRed,
                                )
                            }
                            if (scanJson.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                ScanTargetList(
                                    networks = scanJson,
                                    selectedBssids = setOf(targetBssid.uppercase(Locale.US)),
                                    onToggle = { network ->
                                        targetBssid = network.optString("bssid")
                                        targetSsid = network.optString("ssid")
                                        targetChannel = network.optInt("channel", 6).coerceIn(1, 177)
                                    },
                                    enabled = !busy && !scanBusy && !status.captureActive,
                                )
                            }
                            if (targetBssid.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(NrSurfaceVariant, RoundedCornerShape(10.dp))
                                        .border(0.5.dp, NrOutline, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = targetSsid.ifBlank { "(selected target)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${targetBssid.uppercase(Locale.US)} · " +
                                            "channel $targetChannel",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = NrOnSurface,
                                    )
                                }
                            }
                            if (!remoteApiReady) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Connect to the NRSuite Management AP to use Remote PMKID Capture.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusAmber,
                                )
                            }
                            if (activeRemoteFeature != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Stop the active Remote Portal/Evil Twin session first.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusAmber,
                                )
                            } else if (!validTarget) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Select a remote target AP before starting.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusAmber,
                                )
                            }
                        }
                    }
                }
            }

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
                            "request with a randomized MAC to elicit the target AP's M1 PMKID.",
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

            if (status.captureActive || busy || downloading || pmkid != null ||
                status.handshakeReady || status.error.isNotBlank() || pmkidArtifact != null
            ) {
                RemotePmkidResultCard(
                    status = status,
                    artifact = pmkidArtifact,
                    pmkid = pmkid,
                    downloading = downloading,
                    canDownload = status.handshakeReady && status.sessionId != 0L && !downloading,
                    onCopyWpa22000 = { line ->
                        clipboard.copyWithToast(context, line, "WPA*01 line copied")
                    },
                    onSharePcap = { path -> shareRemotePmkidPcap(context, path) },
                    onRefresh = viewModel::refreshRemoteHandshakeCaptureImpl,
                    onDownload = { force ->
                        viewModel.downloadRemoteHandshakeCaptureImpl(force = force)
                    },
                )
            }
        }

        ModuleActionFab(
            onClick = {
                if (canStart) {
                    viewModel.startRemoteHandshakeCaptureImpl(
                        ssid = targetSsid,
                        bssid = targetBssid,
                        channel = targetChannel,
                        active = false,
                        timeoutMs = timeoutSeconds * 1_000,
                        pmkidMode = true,
                    )
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            enabled = canStart,
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Start remote PMKID capture",
            )
        }
    }
}

@Composable
private fun RemotePmkidResultCard(
    status: RemoteHandshakeCaptureStatus,
    artifact: RemoteHandshakeArtifact?,
    pmkid: CapturedPmkid?,
    downloading: Boolean,
    canDownload: Boolean,
    onCopyWpa22000: (String) -> Unit,
    onSharePcap: (String) -> Unit,
    onRefresh: () -> Unit,
    onDownload: (force: Boolean) -> Unit,
) {
    val allZero = pmkid?.isAllZero == true
    val hasUsablePmkid = pmkid != null && !allZero
    val m1Seen = status.m1Seen || pmkid != null
    val notVulnerable = (pmkid != null && allZero) ||
        (pmkid == null && status.m1Seen && !status.captureActive && !downloading)
    val artifactPath = artifact?.localPath?.takeIf { File(it).isFile }
    val wpaLine = if (hasUsablePmkid) {
        pmkid?.let { Wpa22000Exporter.buildPmkidLine(it) }
    } else {
        null
    }
    val statusColor = when {
        status.captureActive || downloading -> StatusInfo
        hasUsablePmkid -> StatusRed
        notVulnerable -> StatusNeutral
        status.error.isNotBlank() -> StatusAmber
        else -> StatusNeutral
    }
    val statusLabel = when {
        downloading -> "Downloading"
        status.captureActive -> "Listening"
        hasUsablePmkid -> "Vulnerable"
        notVulnerable -> "Not vulnerable"
        status.error.isNotBlank() -> "No M1"
        else -> "Idle"
    }
    val verdictMessage = when {
        hasUsablePmkid ->
            "PMKID leaked. The target AP is vulnerable to PMKID capture."
        pmkid != null && allZero ->
            "PMKID not leaked. The AP returned an all-zero PMKID value."
        pmkid == null && status.m1Seen && !status.captureActive && !downloading ->
            "PMKID not leaked. The target AP's M1 frame did not include a PMKID KDE."
        status.captureActive -> "Listening for the target AP's M1 response…"
        status.error.isNotBlank() -> "No M1 response was received; PMKID status is unknown."
        else -> "No PMKID result."
    }
    val verdictColor = when {
        hasUsablePmkid -> StatusRed
        notVulnerable -> NrOnSurfaceVariant
        status.captureActive -> StatusInfo
        else -> NrOnSurfaceVariant
    }
    val targetBssid = pmkid?.bssid?.takeIf { it.isNotBlank() } ?: status.bssid
    val targetSsid = pmkid?.ssid?.takeIf { it.isNotBlank() } ?: status.ssid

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

            if (!status.reachable && status.message.isNotBlank()) {
                Text(
                    text = status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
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
                if (wpaLine != null) {
                    Text(
                        text = "WPA*01 .22000",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = wpaLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if ((hasUsablePmkid && wpaLine != null) || artifactPath != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasUsablePmkid && wpaLine != null) {
                        OutlinedButton(
                            onClick = { onCopyWpa22000(wpaLine) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Copy .22000", maxLines = 1)
                        }
                    }
                    if (artifactPath != null) {
                        OutlinedButton(
                            onClick = { onSharePcap(artifactPath) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share PCAP", maxLines = 1)
                        }
                    }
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
                            color = NrOnSurface,
                        )
                    }
                }
            }

            if (artifactPath != null || (hasUsablePmkid && pmkid != null && pmkid.ssid.isNotBlank())) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "CAPTURE FILES",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    artifactPath?.let { RemoteValueRow("PCAP", File(it).name) }
                    if (hasUsablePmkid && pmkid != null && pmkid.ssid.isNotBlank()) {
                        RemoteValueRow(
                            "22000",
                            "Pcap/22000/" + targetPmkid22000FileName(pmkid.ssid, pmkid.bssid),
                        )
                    }
                }
            }

            val technicalError = status.error.takeIf {
                it.isNotBlank() &&
                    it !in setOf(
                        "no_pmkid_captured",
                        "no_m1_m2_captured",
                        "pmkid_not_leaked",
                    )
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
                    Text("Refresh status")
                }
                if (canDownload) {
                    OutlinedButton(
                        onClick = { onDownload(artifact != null) },
                        enabled = !downloading,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (artifact == null) "Download PCAP" else "Download again")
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
private fun RemoteValueRow(
    label: String,
    value: String,
    valueColor: Color = NrOnSurface,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = valueColor,
        )
    }
}

private fun shareRemotePmkidPcap(context: Context, path: String) {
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
        context.startActivity(Intent.createChooser(intent, "Share PMKID PCAP"))
    }.onFailure {
        Toast.makeText(context, "No app could share this PCAP.", Toast.LENGTH_SHORT).show()
    }
}
