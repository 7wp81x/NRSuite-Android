package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Stop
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
import com.swp81x.nrsuite.AutoPmkidTargetResult
import com.swp81x.nrsuite.AutoPmkidTargetStatus
import com.swp81x.nrsuite.AutoPmkidUiState
import com.swp81x.nrsuite.PmkidCaptureRequest
import com.swp81x.nrsuite.PmkidCaptureUiState
import com.swp81x.nrsuite.UsbCaptureMode
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.core.wifi.isOpenOrWepWifiSecurity
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannelForAllowed
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.copyWithToast
import org.json.JSONObject
import java.util.Locale

private val PMKID_MAC_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")

@Composable
internal fun PmkidCaptureScreen(
    connected: Boolean,
    sniffing: Boolean,
    captureMode: UsbCaptureMode = UsbCaptureMode.NONE,
    state: PmkidCaptureUiState,
    scanning: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    networks: List<JSONObject>,
    allowedChannels: List<Int>,
    autoState: AutoPmkidUiState,
    onScanWifi: () -> Unit,
    onStopScan: () -> Unit,
    onAutoEnabledChange: (Boolean) -> Unit,
    onStartAutoPmkid: () -> Unit,
    onStopAutoPmkid: () -> Unit,
    onStart: (PmkidCaptureRequest) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var configExpanded by rememberSaveable { mutableStateOf(true) }
    var targetBssid by rememberSaveable { mutableStateOf("") }
    var channel by rememberSaveable { mutableIntStateOf(1) }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(120) }

    val effectiveAllowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    LaunchedEffect(effectiveAllowedChannels) {
        channel = normalizeWifiChannelForAllowed(channel, effectiveAllowedChannels)
    }
    LaunchedEffect(state.running, autoState.running, moduleStartPending) {
        if (state.running || autoState.running || moduleStartPending) configExpanded = false
    }

    val running = state.running
    val autoActive = autoState.running || autoState.stopping
    val ownsSession = captureMode == UsbCaptureMode.PMKID
    val busyByOther = sniffing && !ownsSession
    val compatibleNetworks = remember(networks) {
        networks.filterNot { isOpenOrWepWifiSecurity(it.optString("security")) }
    }
    val selectedTarget = compatibleNetworks.firstOrNull {
        it.optString("bssid").equals(targetBssid.trim(), ignoreCase = true)
    }
    val selectedSsid = selectedTarget?.optString("ssid").orEmpty()
    val validTarget = PMKID_MAC_REGEX.matches(targetBssid.trim()) && selectedTarget != null
    val canStartAuto = connected && !running && !state.stopping &&
        !busyByOther && !autoActive
    val canStart = connected && validTarget && !running &&
        !state.stopping && !busyByOther && !autoActive
    val showAutoCard = autoState.enabled || autoState.running || autoState.stopping ||
        autoState.targets.isNotEmpty() || autoState.combinedPcapPath != null

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            if (busyByOther) {
                Text(
                    text = "Another capture session is currently using the USB sniffer.",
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
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Capture setup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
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
                                enabled = connected && !running && !autoActive && !state.stopping,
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
                                selectedBssids = setOf(targetBssid.trim().uppercase(Locale.US)),
                                onToggle = { network ->
                                    targetBssid = network.optString("bssid")
                                    channel = normalizeWifiChannelForAllowed(
                                        network.optInt("channel", channel),
                                        effectiveAllowedChannels,
                                    )
                                },
                                enabled = !running && !autoActive && !state.stopping,
                                scanActive = scanActive,
                                emptyTitle = "No target list yet",
                                emptyMessage = if (networks.isNotEmpty() && compatibleNetworks.isEmpty()) {
                                    "No WPA/WPA2/WPA3 targets found in the latest scan."
                                } else {
                                    "Scan WiFi networks to populate the list."
                                },
                            )

                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Association trigger",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Automatically sends an open-system authentication and " +
                                    "association request with a randomized MAC to elicit an M1 " +
                                    "PMKID from the target AP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Capture timeout", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "Stop listening when no M1 PMKID is seen.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { timeoutSeconds = (timeoutSeconds - 30).coerceAtLeast(30) },
                                    enabled = !running && timeoutSeconds > 30,
                                ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                Text(
                                    text = "${timeoutSeconds}s",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = NrOnSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                                IconButton(
                                    onClick = { timeoutSeconds = (timeoutSeconds + 30).coerceAtMost(300) },
                                    enabled = !running && timeoutSeconds < 300,
                                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Auto PMKID", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Scan nearby non-open networks and check each AP. " +
                                            "Valid leaks are combined into one PCAP and one .22000 file.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = autoState.enabled,
                                    onCheckedChange = onAutoEnabledChange,
                                    enabled = !running && !autoActive && !state.stopping,
                                )
                            }

                            if (!ownsSession) {
                                state.error?.let { error ->
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = error,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusRed,
                                    )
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

            if (showAutoCard) {
                Spacer(Modifier.height(10.dp))
                AutoPmkidCard(
                    state = autoState,
                    onSharePcap = { uri -> sharePmkidPcap(context, uri) },
                )
            } else if (ownsSession && (running || state.stopping || state.m1Seen ||
                    state.pmkid != null || state.packetCount > 0L ||
                    state.capturePath != null || state.error != null ||
                    state.status != "Select a target AP to check for PMKID leakage.")
            ) {
                Spacer(Modifier.height(10.dp))
                PmkidResultCard(
                    state = state,
                    running = running,
                    targetBssid = state.targetBssid.ifBlank { targetBssid.trim() },
                    targetSsid = state.targetSsid.ifBlank { selectedSsid },
                    channel = state.channel.takeIf { it > 0 } ?: channel,
                    onCopyWpa22000 = { line ->
                        clipboard.copyWithToast(context, line, "WPA*01 line copied")
                    },
                    onSharePcap = { uri -> sharePmkidPcap(context, uri) },
                )
            }
        }

        if (connected) {
            val captureActive = running || autoActive
            val fabEnabled = when {
                captureActive -> true
                autoState.enabled -> canStartAuto
                else -> canStart
            }
            ModuleActionFab(
                onClick = {
                    if (moduleStartPending) return@ModuleActionFab
                    when {
                        autoActive -> onStopAutoPmkid()
                        running -> onStop()
                        autoState.enabled -> if (canStartAuto) {
                            configExpanded = false
                            onStartAutoPmkid()
                        }
                        canStart -> {
                            configExpanded = false
                            onStart(
                            PmkidCaptureRequest(
                                targetBssid = targetBssid.trim().uppercase(Locale.US),
                                targetSsid = selectedSsid,
                                channel = channel,
                                timeoutSeconds = timeoutSeconds,
                            ),
                            )
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                enabled = fabEnabled && !state.stopping,
                containerColor = if (captureActive) StatusRed else MaterialTheme.colorScheme.primary,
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
                        imageVector = if (captureActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = when {
                            autoActive -> "Stop Auto PMKID"
                            running -> "Stop PMKID capture"
                            autoState.enabled -> "Start Auto PMKID"
                            else -> "Start PMKID capture"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoPmkidCard(
    state: AutoPmkidUiState,
    onSharePcap: (String) -> Unit,
) {
    val statusLabel = when {
        state.scanning -> "Scanning"
        state.stopping -> "Stopping"
        state.running -> "Running"
        state.error != null -> "Failed"
        state.combinedPcapPath != null -> "Complete"
        else -> "Idle"
    }
    val statusColor = when {
        state.scanning || state.running -> StatusInfo
        state.stopping -> StatusAmber
        state.error != null -> StatusRed
        else -> StatusNeutral
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Auto PMKID",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                )
            }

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
                PmkidStatusLabel(statusLabel, statusColor)
            }
            Text(
                text = state.status,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )

            if (state.targets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.targets.forEach { target ->
                        AutoPmkidTargetRow(target)
                    }
                }
            }

            if (state.combinedPcapPath != null || state.combined22000Path != null) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "COMBINED RESULTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    state.combinedPcapPath?.let {
                        Text(
                            text = "PCAP · $it",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurface,
                        )
                    }
                    state.combined22000Path?.let {
                        Text(
                            text = "22000 · $it",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurface,
                        )
                    }
                    state.combinedPcapUri?.let { uri ->
                        OutlinedButton(onClick = { onSharePcap(uri) }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share combined PCAP")
                        }
                    }
                }
            }

            state.error?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
        }
    }
}

@Composable
private fun AutoPmkidTargetRow(target: AutoPmkidTargetResult) {
    val label = when (target.status) {
        AutoPmkidTargetStatus.QUEUED -> "Queued"
        AutoPmkidTargetStatus.RUNNING -> "Checking"
        AutoPmkidTargetStatus.LEAKED -> "Vulnerable"
        AutoPmkidTargetStatus.NOT_LEAKED -> "Not leaked"
        AutoPmkidTargetStatus.FAILED -> "No M1"
        AutoPmkidTargetStatus.CANCELLED -> "Cancelled"
    }
    val color = when (target.status) {
        AutoPmkidTargetStatus.LEAKED -> StatusRed
        AutoPmkidTargetStatus.RUNNING -> StatusInfo
        AutoPmkidTargetStatus.FAILED -> StatusAmber
        AutoPmkidTargetStatus.NOT_LEAKED,
        AutoPmkidTargetStatus.CANCELLED,
        AutoPmkidTargetStatus.QUEUED -> NrOnSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = target.ssid.ifBlank { "(hidden)" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = NrOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${target.bssid} · ch ${target.channel} · ${target.security}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = NrOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun PmkidResultCard(
    state: PmkidCaptureUiState,
    running: Boolean,
    targetBssid: String,
    targetSsid: String,
    channel: Int,
    onCopyWpa22000: (String) -> Unit,
    onSharePcap: (String) -> Unit,
) {
    val pmkid = state.pmkid
    val allZero = pmkid?.isAllZero == true
    val hasUsablePmkid = pmkid != null && !allZero
    val m1Present = state.m1Seen || pmkid != null
    val notVulnerable = (pmkid != null && allZero) ||
        (pmkid == null && state.m1Seen && !running && !state.stopping)
    val wpaLine = if (hasUsablePmkid) state.wpa22000Line else null
    val statusColor = when {
        running -> StatusInfo
        state.stopping -> StatusAmber
        hasUsablePmkid -> StatusRed
        notVulnerable -> StatusNeutral
        state.error != null -> StatusAmber
        else -> StatusNeutral
    }
    val statusLabel = when {
        running -> "Listening"
        state.stopping -> "Saving"
        hasUsablePmkid -> "Vulnerable"
        notVulnerable -> "Not vulnerable"
        state.error != null -> "No M1"
        else -> "Stopped"
    }
    val verdictMessage = when {
        hasUsablePmkid ->
            "PMKID leaked. The target AP is vulnerable to PMKID capture."
        pmkid != null && allZero ->
            "PMKID not leaked. The AP returned an all-zero PMKID value."
        pmkid == null && state.m1Seen && !running && !state.stopping ->
            "PMKID not leaked. The target AP's M1 frame did not include a PMKID KDE."
        running && state.m1Seen -> "M1 received; checking for a PMKID KDE…"
        running -> "Listening for the target AP's M1 response…"
        state.error != null -> state.error
        else -> "No M1 response was received; PMKID status is unknown."
    }
    val verdictColor = when {
        hasUsablePmkid -> StatusRed
        notVulnerable -> NrOnSurfaceVariant
        running -> StatusInfo
        else -> NrOnSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Capture status",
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
                    PmkidStatusLabel(statusLabel, statusColor)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PmkidMilestone("M1", m1Present, Modifier.weight(1f))
                    PmkidMilestone("PMKID", hasUsablePmkid, Modifier.weight(1f))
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
                    PmkidDetailLine("STATION", pmkid.station)
                }

                if (wpaLine != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
            }

            if ((hasUsablePmkid && wpaLine != null) || state.captureUri != null) {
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
                    if (state.captureUri != null) {
                        OutlinedButton(
                            onClick = { onSharePcap(state.captureUri) },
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

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("TARGET", style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
                Text(
                    text = if (targetBssid.isBlank()) "No target selected" else targetBssid,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurface,
                )
                Text(
                    text = buildString {
                        if (targetSsid.isNotBlank()) append(targetSsid)
                        if (targetSsid.isNotBlank()) append(" · ")
                        append("channel $channel")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurface,
                )
            }

            if (state.capturePath != null || state.exportPath != null) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "CAPTURE FILES",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    state.capturePath?.let { PmkidDetailLine("PCAP", it) }
                    state.exportPath?.let { PmkidDetailLine("22000", it) }
                }
            }

            if (state.error != null && (hasUsablePmkid || pmkid != null)) {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
        }
    }
}

@Composable
private fun PmkidStatusLabel(label: String, color: Color) {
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
private fun PmkidMilestone(label: String, present: Boolean, modifier: Modifier = Modifier) {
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
private fun PmkidDetailLine(
    label: String,
    value: String,
    valueColor: Color = NrOnSurface,
) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = valueColor,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun sharePmkidPcap(context: Context, uriString: String) {
    val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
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

