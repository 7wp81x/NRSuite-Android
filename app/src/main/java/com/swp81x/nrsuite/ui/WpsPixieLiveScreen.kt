package com.swp81x.nrsuite.ui

import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.WpsPixieLiveLogEntry
import com.swp81x.nrsuite.WpsPixieLiveUiState
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wps.WPS_PIXIE_RSSI_CAP_DBM
import com.swp81x.nrsuite.core.wps.WpsPinSource
import com.swp81x.nrsuite.core.wps.WpsPixieAutoTarget
import com.swp81x.nrsuite.core.wps.WpsPixieAutoTargetStatus
import com.swp81x.nrsuite.core.wps.filterWpsPixieTargets
import com.swp81x.nrsuite.core.wps.isActionableWpsPixieTarget
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

@Composable
fun WpsPixieLiveRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.wpsPixieLive.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    WpsPixieLiveScreen(
        connected = connectionState is ConnectionState.Connected,
        state = state,
        onScan = viewModel::scanWpsTargets,
        onWpsOnlyChange = viewModel::setWpsOnlyFilter,
        onAutoPixieChange = viewModel::setAutoPixieEnabled,
        onSelectTarget = viewModel::selectWpsTarget,
        onCandidatePinChange = viewModel::setWpsCandidatePin,
        onUseGeneratedPin = viewModel::useGeneratedWpsPin,
        onStart = { viewModel.startWpsPixieLiveAttempt() },
        onStartAuto = viewModel::startAutoPixie,
        onStop = viewModel::stopWpsPixieLiveAttempt,
        onClearLogs = viewModel::clearWpsPixieLiveLog,
        modifier = modifier,
    )
}

@Composable
fun WpsPixieLiveScreen(
    connected: Boolean,
    state: WpsPixieLiveUiState,
    onScan: () -> Unit,
    onWpsOnlyChange: (Boolean) -> Unit,
    onAutoPixieChange: (Boolean) -> Unit,
    onSelectTarget: (NetworkTarget) -> Unit,
    onCandidatePinChange: (String) -> Unit,
    onUseGeneratedPin: () -> Unit,
    onStart: () -> Unit,
    onStartAuto: () -> Unit,
    onStop: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val displayedTargets = filterWpsPixieTargets(state.targets, state.wpsOnly)
    val selected = state.selectedTarget
    val candidatePinValid =
        (state.candidatePin.length == 4 || state.candidatePin.length == 8) &&
            state.candidatePin.all { it.isDigit() }
    val active = state.running || state.autoPixieRunning
    val autoQueuedCount = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.QUEUED
    }
    val autoPskRecovered = state.autoPixieTargets.any {
        it.status == WpsPixieAutoTargetStatus.PSK_RECOVERED
    }
    val autoFailedCount = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.FAILED
    }
    val autoQueueFinished = state.autoPixieEnabled &&
        state.autoPixieTargets.isNotEmpty() &&
        !state.autoPixieRunning &&
        state.autoPixieTargets.none {
            it.status == WpsPixieAutoTargetStatus.QUEUED ||
                it.status == WpsPixieAutoTargetStatus.RUNNING ||
                it.status == WpsPixieAutoTargetStatus.PIN_RECOVERED
        }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var configExpanded by rememberSaveable { mutableStateOf(true) }
    var confirmStart by remember { mutableStateOf(false) }
    val logListState = rememberLazyListState()

    LaunchedEffect(active) {
        if (active) configExpanded = false
    }
    LaunchedEffect(state.progressLog.size, selectedTab) {
        if (selectedTab == 1 && state.progressLog.isNotEmpty()) {
            logListState.animateScrollToItem(state.progressLog.lastIndex)
        }
    }

    val statusLabel = when {
        !connected -> "No device connected"
        state.autoPixieRunning && state.running && state.stage == "cracking" ->
            "Auto Pixie · cracking PIN"
        state.autoPixieRunning -> "Auto Pixie · queue running"
        state.autoPixieEnabled && state.error != null -> "Auto Pixie unavailable"
        state.autoPixieEnabled && autoPskRecovered -> "Auto Pixie · PSK recovered"
        state.autoPixieEnabled && autoQueueFinished && autoFailedCount > 0 ->
            "Auto Pixie · queue finished"
        state.autoPixieEnabled && autoQueueFinished -> "Auto Pixie · queue ended"
        state.autoPixieEnabled && state.autoPixieTargets.isEmpty() -> "Auto Pixie · no targets"
        state.autoPixieEnabled -> "Auto Pixie ready"
        state.locked -> "AP may be WPS locked"
        state.psk != null -> "PSK recovered"
        state.running && state.stage == "cracking" -> "Cracking PIN"
        state.running && state.stage == "retry-countdown" -> "Automatic retry countdown"
        state.running && state.stage == "continuing" -> "Continuing active WPS session"
        state.running && state.stage == "retrying" -> "Retrying with recovered PIN"
        state.running -> "WPS attempt running"
        state.recoveredPin != null -> "PIN recovered"
        state.error != null -> "Attempt failed"
        selected != null -> "Target selected"
        else -> "Select a WPS target"
    }
    val statusColor = when {
        !connected -> StatusNeutral
        state.autoPixieRunning -> StatusGreen
        state.autoPixieEnabled && autoPskRecovered -> StatusGreen
        state.autoPixieEnabled && autoQueueFinished && autoFailedCount > 0 -> StatusRed
        state.autoPixieEnabled && autoQueueFinished -> StatusNeutral
        state.autoPixieEnabled && state.autoPixieTargets.isEmpty() -> StatusAmber
        state.locked || state.error != null -> StatusRed
        state.psk != null -> StatusGreen
        state.running -> StatusGreen
        selected != null -> StatusGreen
        else -> StatusNeutral
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RoundedTabRow(
                selectedIndex = selectedTab,
                tabs = listOf("Overview", "Logs (${state.progressLog.size})"),
                onSelect = { selectedTab = it },
            )

            if (selectedTab == 0) {
                TargetConfigCard(
                    connected = connected,
                    running = state.running,
                    scanning = state.scanning,
                    expanded = configExpanded,
                    wpsOnly = state.wpsOnly,
                    autoPixieEnabled = state.autoPixieEnabled,
                    autoPixieRunning = state.autoPixieRunning,
                    autoQueuedCount = autoQueuedCount,
                    targets = displayedTargets,
                    selected = selected,
                    candidatePin = state.candidatePin,
                    candidateSource = state.candidateSource,
                    onToggleExpanded = { configExpanded = !configExpanded },
                    onScan = onScan,
                    onWpsOnlyChange = onWpsOnlyChange,
                    onAutoPixieChange = onAutoPixieChange,
                    onSelectTarget = onSelectTarget,
                    onCandidatePinChange = onCandidatePinChange,
                    onUseGeneratedPin = onUseGeneratedPin,
                )

                if (state.autoPixieEnabled) {
                    AutoPixieQueueCard(
                        state = state,
                        statusLabel = statusLabel,
                        statusColor = statusColor,
                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                    )
                } else if (state.running || state.psk != null || state.recoveredPin != null ||
                    state.error != null || state.locked || state.material != null
                ) {
                    ResultCard(
                        connected = connected,
                        state = state,
                        statusLabel = statusLabel,
                        statusColor = statusColor,
                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                    )
                }
            } else {
                LogsCard(
                    logs = state.progressLog,
                    running = active,
                    listState = logListState,
                    onCopy = { clipboard.setText(AnnotatedString(it)) },
                    onClear = onClearLogs,
                )
            }
        }

        if (connected) {
            ModuleActionFab(
                onClick = {
                    when {
                        active -> onStop()
                        state.autoPixieEnabled -> {
                            if (autoQueuedCount == 0) {
                                Toast.makeText(
                                    context,
                                    "No eligible WPS targets at or stronger than " +
                                        "$WPS_PIXIE_RSSI_CAP_DBM dBm.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                confirmStart = true
                            }
                        }
                        selected == null -> Toast.makeText(
                            context,
                            "Select a WPS target first.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        selected.rssi < WPS_PIXIE_RSSI_CAP_DBM -> Toast.makeText(
                            context,
                            "Target is weaker than the $WPS_PIXIE_RSSI_CAP_DBM dBm hard cap.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        state.locked -> Toast.makeText(
                            context,
                            "AP may be WPS locked. Wait before retrying.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        !candidatePinValid -> Toast.makeText(
                            context,
                            "Enter a 4- or 8-digit WPS PIN.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        else -> confirmStart = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                statusAction = if (active) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                Icon(
                    imageVector = if (active) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (active) {
                        if (state.autoPixieEnabled) "Stop Auto Pixie queue" else "Stop WPS attempt"
                    } else if (state.autoPixieEnabled) {
                        "Start Auto Pixie queue"
                    } else {
                        "Run WPS attempt"
                    },
                )
            }
        }
    }

    if (confirmStart && state.autoPixieEnabled) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Run Auto Pixie queue?") },
            text = {
                Text(
                    "Eligible targets: $autoQueuedCount at or stronger than " +
                        "$WPS_PIXIE_RSSI_CAP_DBM dBm\n" +
                        "Discovered WPS targets: ${state.autoPixieTargets.size}\n" +
                        "Skipped targets: ${state.autoPixieTargets.count { it.status == WpsPixieAutoTargetStatus.SKIPPED }}\n\n" +
                        "Auto Pixie uses only the current scan snapshot, processes one target " +
                        "at a time strongest-first, and stops after the first PSK recovery. " +
                        "It will not rescan automatically.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        onStartAuto()
                    },
                    enabled = autoQueuedCount > 0,
                ) {
                    Text("Run queue")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) {
                    Text("Cancel")
                }
            },
        )
    } else if (confirmStart && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Run WPS Pixie Dust attempt?") },
            text = {
                Text(
                    "Target: ${selected.ssid.ifBlank { "(hidden)" }}\n" +
                        "BSSID: ${selected.bssid}\n" +
                        "Channel: ${selected.channel}\n" +
                        "Candidate PIN: ${state.candidatePin}\n" +
                        "PIN source: ${state.candidateSource?.name?.lowercase() ?: "unknown"}\n\n" +
                        if (state.candidateSource == com.swp81x.nrsuite.core.wps.WpsPinSource.GENERATED) {
                            "An unverified PIN will capture the AP's M3 response without sending M4. " +
                                "The app will crack the PIN offline and continue M4-M8 on the same " +
                                "active WPS session. If the offline search finds no PIN, it will " +
                                "validate the original candidate PIN online in that same session."
                        } else {
                            "The selected PIN will be verified through the full M4-M8 exchange. " +
                                "A wrong PIN or AP lockout can trigger a WPS cool-down."
                        } +
                        if (!candidatePinValid) {
                            "\n\nEnter a 4- or 8-digit numeric PIN before running."
                        } else {
                            ""
                        },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        onStart()
                    },
                    enabled = candidatePinValid,
                ) {
                    Text("Run")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TargetConfigCard(
    connected: Boolean,
    running: Boolean,
    scanning: Boolean,
    expanded: Boolean,
    wpsOnly: Boolean,
    autoPixieEnabled: Boolean,
    autoPixieRunning: Boolean,
    autoQueuedCount: Int,
    targets: List<NetworkTarget>,
    selected: NetworkTarget?,
    candidatePin: String,
    candidateSource: WpsPinSource?,
    onToggleExpanded: () -> Unit,
    onScan: () -> Unit,
    onWpsOnlyChange: (Boolean) -> Unit,
    onAutoPixieChange: (Boolean) -> Unit,
    onSelectTarget: (NetworkTarget) -> Unit,
    onCandidatePinChange: (String) -> Unit,
    onUseGeneratedPin: () -> Unit,
) {
    var pinEditorExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(running, autoPixieRunning) {
        if (running || autoPixieRunning) pinEditorExpanded = false
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.WifiFind,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "WPS Pixie Dust",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                    )
                    Text(
                        text = when {
                            autoPixieEnabled ->
                                "Auto queue · $autoQueuedCount queued · $WPS_PIXIE_RSSI_CAP_DBM dBm cap"
                            selected != null ->
                                "${selected.ssid.ifBlank { "(hidden)" }} · ${selected.bssid} · ch ${selected.channel}"
                            else -> "Select a WPS-enabled target"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onToggleExpanded,
                    enabled = !running && !autoPixieRunning,
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse target selection" else "Expand target selection",
                        tint = NrOnSurfaceVariant,
                    )
                }
            }

            NrAnimatedVisibility(visible = expanded) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onScan,
                        enabled = connected && !scanning && !running && !autoPixieRunning,
                    ) {
                        if (scanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (scanning) "Scanning..." else "Scan WPS targets")
                    }
                    NrFilterChip(
                        selected = wpsOnly,
                        onClick = { onWpsOnlyChange(!wpsOnly) },
                        label = "WPS only",
                        enabled = !running && !autoPixieRunning,
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Auto Pixie",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = "Current scan only · strongest first · " +
                                "$WPS_PIXIE_RSSI_CAP_DBM dBm hard cap",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoPixieEnabled,
                        onCheckedChange = onAutoPixieChange,
                        enabled = !running && !autoPixieRunning && !scanning,
                    )
                }

                if (autoPixieEnabled) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            autoPixieRunning && running ->
                                "Auto Pixie is running the current target. Use Stop to cancel the queue."
                            autoPixieRunning ->
                                "Auto Pixie is advancing the queue. Use Stop to cancel."
                            autoQueuedCount > 0 ->
                                "$autoQueuedCount eligible target(s) queued. Start from the action button."
                            else ->
                                "Queue is finished. Toggle Auto Pixie off and on to rebuild it, " +
                                    "or scan again."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (autoPixieRunning || autoQueuedCount > 0) StatusGreen else StatusAmber,
                    )
                }

                if (selected != null && !autoPixieEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !running) {
                                        pinEditorExpanded = !pinEditorExpanded
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Candidate PIN",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NrOnSurfaceVariant,
                                    )
                                    Text(
                                        text = candidatePin.ifBlank { "—" },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Source: ${candidateSource?.name?.lowercase() ?: "unknown"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = if (pinEditorExpanded) {
                                        Icons.Default.ExpandLess
                                    } else {
                                        Icons.Default.ExpandMore
                                    },
                                    contentDescription = if (pinEditorExpanded) {
                                        "Collapse candidate PIN editor"
                                    } else {
                                        "Expand candidate PIN editor"
                                    },
                                    tint = NrOnSurfaceVariant,
                                )
                            }

                            if (pinEditorExpanded) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = candidatePin,
                                    onValueChange = onCandidatePinChange,
                                    enabled = !running,
                                    singleLine = true,
                                    label = { Text("4- or 8-digit WPS PIN") },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                    ),
                                    isError = candidatePin.isNotEmpty() &&
                                        candidatePin.length != 4 &&
                                        candidatePin.length != 8,
                                    supportingText = {
                                        Text(
                                            "Manual PIN uses full online M4-M8 validation. " +
                                                "A wrong PIN may trigger an AP lockout.",
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Editing replaces the generated candidate.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NrOnSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = onUseGeneratedPin,
                                        enabled = !running,
                                    ) {
                                        Text("Use generated")
                                    }
                                }
                            }
                        }
                    }
                }

                if (!autoPixieEnabled && targets.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(targets, key = { it.bssid }) { target ->
                            NetworkTargetRow(
                                ssid = target.ssid,
                                bssid = target.bssid,
                                channel = target.channel,
                                rssi = target.rssi,
                                security = target.security,
                                selected = selected?.bssid?.equals(target.bssid, ignoreCase = true) == true,
                                wps = target.wps,
                                wpsColor = StatusGreen,
                                wpsLockState = target.wpsLockState,
                                vendor = target.vendor,
                                ouiWhitelisted = target.ouiWhitelisted,
                                ouiBlacklisted = target.ouiBlacklisted,
                                enabled = !running && !scanning && isActionableWpsPixieTarget(target),
                                onClick = { onSelectTarget(target) },
                                modifier = Modifier.padding(vertical = 3.dp),
                            )
                        }
                    }
                } else if (!scanning && !autoPixieEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No matching networks yet. Run a scan to populate this list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoPixieQueueCard(
    state: WpsPixieLiveUiState,
    statusLabel: String,
    statusColor: androidx.compose.ui.graphics.Color,
    onCopy: (String) -> Unit,
) {
    val recovered = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.PSK_RECOVERED
    }
    val failed = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.FAILED
    }
    val skipped = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.SKIPPED
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Auto Pixie queue",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = NrOnSurface,
            )
            StatusIndicator(label = statusLabel, color = statusColor)
            Text(
                text = "Current scan snapshot · one target at a time · strongest RSSI first · " +
                    "$WPS_PIXIE_RSSI_CAP_DBM dBm hard cap",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            Text(
                text = "$recovered recovered · $failed failed · $skipped skipped",
                style = MaterialTheme.typography.labelMedium,
                color = NrOnSurfaceVariant,
            )
            if (state.message.isNotBlank()) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null) StatusRed else NrOnSurfaceVariant,
                )
            }
            if (state.autoPixieTargets.isEmpty()) {
                Text(
                    text = "No actionable WPS targets are available in the current scan snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            } else {
                state.autoPixieTargets.forEach { target ->
                    AutoPixieTargetCard(target = target, onCopy = onCopy)
                }
            }
            if (state.error != null) {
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
private fun AutoPixieTargetCard(
    target: WpsPixieAutoTarget,
    onCopy: (String) -> Unit,
) {
    val statusColor = when (target.status) {
        WpsPixieAutoTargetStatus.FAILED -> StatusRed
        WpsPixieAutoTargetStatus.RUNNING,
        WpsPixieAutoTargetStatus.PIN_RECOVERED,
        WpsPixieAutoTargetStatus.PSK_RECOVERED -> StatusGreen

        WpsPixieAutoTargetStatus.QUEUED,
        WpsPixieAutoTargetStatus.SKIPPED -> StatusNeutral
    }
    val statusLabel = when (target.status) {
        WpsPixieAutoTargetStatus.QUEUED -> "Queued"
        WpsPixieAutoTargetStatus.RUNNING -> "Running"
        WpsPixieAutoTargetStatus.PIN_RECOVERED -> "PIN recovered"
        WpsPixieAutoTargetStatus.PSK_RECOVERED -> "PSK recovered"
        WpsPixieAutoTargetStatus.FAILED -> "Failed"
        WpsPixieAutoTargetStatus.SKIPPED -> "Skipped"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = target.target.ssid.ifBlank { "(hidden)" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                    )
                    Text(
                        text = "${target.target.bssid} · ch ${target.target.channel} · " +
                            "${target.target.rssi} dBm",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }
                StatusIndicator(label = statusLabel, color = statusColor)
            }
            if (target.message.isNotBlank()) {
                Text(
                    text = target.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (target.status == WpsPixieAutoTargetStatus.FAILED) {
                        StatusRed
                    } else {
                        NrOnSurfaceVariant
                    },
                )
            }
            target.pin?.let { pin ->
                AutoPixieCopyValueRow(
                    label = "WPS PIN",
                    value = pin,
                    copyDescription = "Copy recovered WPS PIN",
                    onCopy = onCopy,
                )
            }
            target.psk?.let { psk ->
                AutoPixieCopyValueRow(
                    label = "PASSWORD",
                    value = psk,
                    copyDescription = "Copy recovered WPA password",
                    onCopy = onCopy,
                )
            }
        }
    }
}

@Composable
private fun AutoPixieCopyValueRow(
    label: String,
    value: String,
    copyDescription: String,
    onCopy: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = NrOnSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = StatusGreen,
            )
        }
        IconButton(onClick = { onCopy(value) }) {
            Icon(
                Icons.Default.ContentCopy,
                contentDescription = copyDescription,
                tint = StatusGreen,
            )
        }
    }
}

@Composable
private fun ResultCard(
    connected: Boolean,
    state: WpsPixieLiveUiState,
    statusLabel: String,
    statusColor: androidx.compose.ui.graphics.Color,
    onCopy: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "WPS Pixie status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = NrOnSurface,
            )
            StatusIndicator(label = statusLabel, color = statusColor)
            state.selectedTarget?.let { target ->
                InfoRow("Target", target.ssid.ifBlank { "(hidden)" })
                InfoRow("BSSID", target.bssid)
                InfoRow("Channel", target.channel.toString())
            }
            if (state.stage.isNotBlank()) InfoRow("Stage", state.stage)
            if (state.candidatePin.isNotBlank()) {
                InfoRow("Candidate PIN", state.candidatePin)
                InfoRow("PIN source", state.candidateSource?.name?.lowercase() ?: "unknown")
            }
            state.firstHalfValid?.let {
                InfoRow("First PIN half", if (it) "valid" else "not confirmed")
            }
            if (state.message.isNotBlank()) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null || state.locked) StatusRed else NrOnSurfaceVariant,
                )
            }

            state.recoveredPin?.let { pin ->
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Recovered PIN",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = NrOnSurfaceVariant,
                    )
                    IconButton(onClick = { onCopy(pin) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy PIN", tint = StatusGreen)
                    }
                }
                Text(
                    text = pin,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = StatusGreen,
                )
            }

            state.psk?.let { psk ->
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "WPA PSK",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = NrOnSurfaceVariant,
                    )
                    IconButton(onClick = { onCopy(psk) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy PSK", tint = StatusGreen)
                    }
                }
                Text(
                    text = psk,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = StatusGreen,
                )
                Text(
                    text = "Saved to Credential Manager.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }

            if (!connected) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Connect a device before starting WPS Pixie Dust.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            if (state.locked) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "The AP may be WPS locked. Wait 5–10 minutes and do not auto-retry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
            if (state.error != null &&
                state.error != state.message &&
                !state.locked
            ) {
                Spacer(Modifier.height(8.dp))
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
private fun LogsCard(
    logs: List<WpsPixieLiveLogEntry>,
    running: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onCopy: (String) -> Unit,
    onClear: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "WPS Pixie logs (${logs.size})",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                )
                IconButton(
                    onClick = {
                        if (logs.isNotEmpty()) {
                            onCopy(logs.joinToString("\n") { "${it.time} ${it.message}" })
                        }
                    },
                    enabled = logs.isNotEmpty(),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy logs")
                }
                IconButton(onClick = onClear, enabled = logs.isNotEmpty() && !running) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear logs")
                }
            }
            if (logs.isEmpty()) {
                Text(
                    text = "Scan, target selection, M1–M8 stages, PIN cracking, retries, and PSK recovery will appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(logs) { entry ->
                        ProgressLogRow(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressLogRow(entry: WpsPixieLiveLogEntry) {
    Row {
        Text(
            text = entry.time,
            modifier = Modifier.width(64.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurfaceVariant,
        )
        Text(
            text = entry.message,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = if (entry.message.startsWith("ERROR")) StatusRed else NrOnSurface,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(
            text = label,
            modifier = Modifier.width(112.dp),
            style = MaterialTheme.typography.labelMedium,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurface,
        )
    }
}
