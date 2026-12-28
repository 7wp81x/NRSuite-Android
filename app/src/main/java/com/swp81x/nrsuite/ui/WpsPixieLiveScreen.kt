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
import com.swp81x.nrsuite.ContinuousScanMode
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.WpsPixieLiveLogEntry
import com.swp81x.nrsuite.WpsPixieLiveUiState
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wps.WPS_PIXIE_RECOMMENDED_RSSI_DBM
import com.swp81x.nrsuite.core.wps.WpsPixieAutoQueuePolicy
import com.swp81x.nrsuite.core.wps.WpsPinSource
import com.swp81x.nrsuite.core.wps.WpsPixieAutoTarget
import com.swp81x.nrsuite.core.wps.WpsPixieAutoTargetStatus
import com.swp81x.nrsuite.core.wps.buildWpsPixieAutoQueue
import com.swp81x.nrsuite.core.wps.filterWpsPixieTargets
import com.swp81x.nrsuite.core.wps.isActionableWpsPixieTarget
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.TargetListEmptyCard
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
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.WPS_PIXIE)
    val state by viewModel.wpsPixieLive.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    WpsPixieLiveScreen(
        connected = connectionState is ConnectionState.Connected,
        state = state,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        onScan = viewModel::startContinuousWpsPixieScan,
        onStopScan = viewModel::stopContinuousScan,
        onWpsOnlyChange = viewModel::setWpsOnlyFilter,
        onAutoPixieChange = viewModel::setAutoPixieEnabled,
        onSelectTarget = viewModel::selectWpsTarget,
        onCandidatePinChange = viewModel::setWpsCandidatePin,
        onUseGeneratedPin = viewModel::useGeneratedWpsPin,
        onStart = { viewModel.startWpsPixieLiveAttempt() },
        onStartAuto = { includeWeak -> viewModel.startAutoPixie(includeWeak) },
        onStop = viewModel::stopWpsPixieLiveAttempt,
        onClearLogs = viewModel::clearWpsPixieLiveLog,
        modifier = modifier,
    )
}

@Composable
fun WpsPixieLiveScreen(
    connected: Boolean,
    state: WpsPixieLiveUiState,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onWpsOnlyChange: (Boolean) -> Unit,
    onAutoPixieChange: (Boolean) -> Unit,
    onSelectTarget: (NetworkTarget) -> Unit,
    onCandidatePinChange: (String) -> Unit,
    onUseGeneratedPin: () -> Unit,
    onStart: () -> Unit,
    onStartAuto: (Boolean) -> Unit,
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
    val autoQueueFinished = state.autoPixieTargets.isNotEmpty() &&
        !state.autoPixieRunning &&
        state.autoPixieTargets.none {
            it.status == WpsPixieAutoTargetStatus.QUEUED ||
                it.status == WpsPixieAutoTargetStatus.RUNNING ||
                it.status == WpsPixieAutoTargetStatus.PIN_RECOVERED
        }
    val autoSnapshotQueue = remember(state.targets) {
        buildWpsPixieAutoQueue(state.targets)
    }
    val autoSnapshotAllQueue = remember(state.targets) {
        buildWpsPixieAutoQueue(
            targets = state.targets,
            policy = WpsPixieAutoQueuePolicy.INCLUDE_WEAK,
        )
    }
    val autoSnapshotEligibleCount = autoSnapshotQueue.count {
        it.status == WpsPixieAutoTargetStatus.QUEUED
    }
    val autoSnapshotWeakCount = autoSnapshotQueue.count {
        it.status == WpsPixieAutoTargetStatus.SKIPPED
    }
    val autoStatusPillLabel = when {
        state.autoPixieRunning && state.running -> "Running"
        state.autoPixieRunning -> "Advancing"
        state.error != null -> "Unavailable"
        autoPskRecovered -> "PSK recovered"
        autoQueueFinished && autoFailedCount > 0 -> "Finished"
        autoQueueFinished -> "Finished"
        state.autoPixieTargets.isEmpty() -> "No targets"
        else -> "Ready"
    }
    val autoStatusPillColor = when {
        state.autoPixieRunning || autoPskRecovered -> StatusGreen
        state.error != null || (autoQueueFinished && autoFailedCount > 0) -> StatusRed
        state.autoPixieTargets.isEmpty() -> StatusAmber
        else -> StatusNeutral
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var configExpanded by rememberSaveable { mutableStateOf(true) }
    var confirmStart by remember { mutableStateOf(false) }
    var confirmWeakStart by remember { mutableStateOf(false) }
    val logListState = rememberLazyListState()

    LaunchedEffect(active, moduleStartPending) {
        if (active || moduleStartPending) configExpanded = false
    }
    LaunchedEffect(state.progressLog.size, selectedTab) {
        if (selectedTab == 1 && state.progressLog.isNotEmpty()) {
            logListState.animateScrollToItem(state.progressLog.lastIndex)
        }
    }

    val statusLabel = when {
        !connected -> "No device"
        state.locked -> "Locked"
        state.psk != null -> "PSK recovered"
        state.running && state.stage == "cracking" -> "Cracking"
        state.running && state.stage == "continuing" -> "M4–M8"
        state.running -> "Running"
        state.recoveredPin != null -> "PIN recovered"
        state.error != null -> "Failed"
        selected != null -> "Selected"
        else -> "Idle"
    }
    val statusColor = when {
        !connected -> StatusNeutral
        state.locked || state.error != null -> StatusRed
        state.psk != null || state.running || state.recoveredPin != null -> StatusGreen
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
                    scanActive = scanActive,
                    onScan = onScan,
                    onStopScan = onStopScan,
                    onWpsOnlyChange = onWpsOnlyChange,
                    onAutoPixieChange = onAutoPixieChange,
                    onSelectTarget = onSelectTarget,
                    onCandidatePinChange = onCandidatePinChange,
                    onUseGeneratedPin = onUseGeneratedPin,
                )

                if (!configExpanded && selected != null) {
                    SelectedTargetInfoCard(
                        ssid = selected.ssid,
                        bssid = selected.bssid,
                        channel = selected.channel,
                        rssi = selected.rssi,
                        security = selected.security,
                        wps = selected.wps,
                        wpsLockState = selected.wpsLockState,
                        vendor = selected.vendor,
                        ouiWhitelisted = selected.ouiWhitelisted,
                        ouiBlacklisted = selected.ouiBlacklisted,
                        wpsColor = StatusGreen,
                    )
                }

                if (state.autoPixieEnabled || state.autoPixieTargets.isNotEmpty()) {
                    AutoPixieQueueCard(
                        state = state,
                        statusLabel = autoStatusPillLabel,
                        statusColor = autoStatusPillColor,
                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                    )
                } else if (state.running || state.psk != null || state.recoveredPin != null ||
                    state.error != null || state.locked || state.material != null
                ) {
                    ResultCard(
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
                    if (moduleStartPending) return@ModuleActionFab
                    when {
                        active -> onStop()
                        state.autoPixieEnabled -> {
                            if (autoSnapshotAllQueue.isEmpty()) {
                                Toast.makeText(
                                    context,
                                    "No actionable WPS targets in the current scan snapshot.",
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
                        selected.rssi < WPS_PIXIE_RECOMMENDED_RSSI_DBM -> confirmWeakStart = true
                        else -> confirmStart = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                statusAction = if (active) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (moduleStartPending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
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
    }

    if (confirmStart && state.autoPixieEnabled) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Run Auto Pixie queue?") },
            text = {
                Text(
                    "Recommended: $autoSnapshotEligibleCount · " +
                        "Below $WPS_PIXIE_RECOMMENDED_RSSI_DBM dBm: $autoSnapshotWeakCount\n\n" +
                        "Current snapshot only. Strongest first, one at a time, stops after first PSK.\n\n" +
                        if (autoSnapshotWeakCount > 0) {
                            "Weak targets may be unreliable or fail to complete Pixie. " +
                                "Choose whether to include them."
                        } else {
                            "All targets are at or above the recommended signal level."
                        },
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (autoSnapshotWeakCount > 0) {
                        TextButton(
                            onClick = {
                                confirmStart = false
                                configExpanded = false
                                onStartAuto(true)
                            },
                            enabled = autoSnapshotAllQueue.isNotEmpty(),
                        ) {
                            Text("Try all")
                        }
                    }
                    TextButton(
                        onClick = {
                            confirmStart = false
                            configExpanded = false
                            onStartAuto(false)
                        },
                        enabled = autoSnapshotEligibleCount > 0,
                    ) {
                        Text("Recommended only")
                    }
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
                    "${selected.ssid.ifBlank { "(hidden)" }} · ${selected.bssid}\n" +
                        "CH ${selected.channel} · PIN ${state.candidatePin} " +
                        "(${state.candidateSource?.name?.lowercase() ?: "unknown"})\n\n" +
                        if (state.candidateSource == com.swp81x.nrsuite.core.wps.WpsPinSource.GENERATED) {
                            "Captures M3, recovers the PIN, then continues M4–M8."
                        } else {
                            "Validates this PIN online through M4–M8."
                        } +
                        if (!candidatePinValid) {
                            "\n\nEnter a 4- or 8-digit PIN."
                        } else {
                            ""
                        },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        configExpanded = false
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

    if (confirmWeakStart) {
        AlertDialog(
            onDismissRequest = { confirmWeakStart = false },
            title = { Text("Weak WPS signal") },
            text = {
                Text(
                    "Target RSSI is ${selected?.rssi ?: "unknown"} dBm. The recommended minimum is " +
                        "$WPS_PIXIE_RECOMMENDED_RSSI_DBM dBm.\n\n" +
                        "A weak signal can make Pixie Dust unreliable and may cause repeated failures. " +
                        "Do you want to try anyway?",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmWeakStart = false
                    configExpanded = false
                    onStart()
                }) {
                    Text("Try anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWeakStart = false }) {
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
    scanActive: Boolean,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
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
                                "Auto queue · $autoQueuedCount remaining"
                            selected != null -> "WPS target selected"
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
                    TargetScanButton(
                        scanActive = scanActive,
                        scanning = scanning,
                        enabled = connected && !running && !autoPixieRunning,
                        onStartScan = onScan,
                        onStopScan = onStopScan,
                        idleLabel = "Scan WPS targets",
                    )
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
                            text = "Current scan only · recommended ≥ $WPS_PIXIE_RECOMMENDED_RSSI_DBM dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoPixieEnabled,
                        onCheckedChange = onAutoPixieChange,
                        enabled = !running && !autoPixieRunning,
                    )
                }

                if (!autoPixieEnabled) {
                    if (selected != null) {
                        Spacer(Modifier.height(8.dp))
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
                                        horizontalArrangement = Arrangement.End,
                                    ) {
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
                        Spacer(Modifier.height(8.dp))
                        SelectedTargetInfoCard(
                            ssid = selected.ssid,
                            bssid = selected.bssid,
                            channel = selected.channel,
                            rssi = selected.rssi,
                            security = selected.security,
                            wps = selected.wps,
                            wpsLockState = selected.wpsLockState,
                            vendor = selected.vendor,
                            ouiWhitelisted = selected.ouiWhitelisted,
                            ouiBlacklisted = selected.ouiBlacklisted,
                            wpsColor = StatusGreen,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (targets.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                    enabled = !running && isActionableWpsPixieTarget(target),
                                    onClick = { onSelectTarget(target) },
                                )
                            }
                        }
                    } else {
                        TargetListEmptyCard(
                            scanning = scanActive,
                            title = "No target list yet",
                            message = "Scan WPS targets to populate the list.",
                        )
                    }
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
    val queued = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.QUEUED
    }
    val recovered = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.PSK_RECOVERED
    }
    val failed = state.autoPixieTargets.count {
        it.status == WpsPixieAutoTargetStatus.FAILED
    }
    val activeTarget = state.autoPixieTargets.firstOrNull {
        it.status == WpsPixieAutoTargetStatus.RUNNING ||
            it.status == WpsPixieAutoTargetStatus.PIN_RECOVERED
    }
    val detail = when {
        state.autoPixieTargets.isEmpty() -> state.error ?: "No eligible targets in this scan."
        state.autoPixieRunning && activeTarget != null ->
            "${activeTarget.target.ssid.ifBlank { "(hidden)" }} · ${state.stage.ifBlank { "running" }}"
        state.autoPixieRunning -> state.message.ifBlank { "Advancing queue" }
        recovered > 0 -> "Complete · $recovered recovered"
        failed > 0 -> "Finished · $failed failed"
        queued > 0 -> "$queued queued"
        else -> "Idle"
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Auto Pixie",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.error != null) StatusRed else NrOnSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(8.dp))
                NetworkStatusBadge(text = statusLabel, color = statusColor)
            }
            if (state.autoPixieTargets.isNotEmpty()) {
                state.autoPixieTargets.forEach { target ->
                    AutoPixieTargetCard(target = target, onCopy = onCopy)
                }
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
        WpsPixieAutoTargetStatus.PIN_RECOVERED -> "PIN"
        WpsPixieAutoTargetStatus.PSK_RECOVERED -> "PSK"
        WpsPixieAutoTargetStatus.FAILED -> "Failed"
        WpsPixieAutoTargetStatus.SKIPPED -> "Skipped"
    }
    val detail = when (target.status) {
        WpsPixieAutoTargetStatus.FAILED,
        WpsPixieAutoTargetStatus.SKIPPED -> target.message
        else -> null
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = target.target.ssid.ifBlank { "(hidden)" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "${target.target.bssid} · CH ${target.target.channel} · " +
                            "${target.target.rssi} dBm",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(8.dp))
                NetworkStatusBadge(text = statusLabel, color = statusColor)
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (target.status == WpsPixieAutoTargetStatus.FAILED) {
                        StatusRed
                    } else {
                        NrOnSurfaceVariant
                    },
                    maxLines = 2,
                )
            }
            target.pin?.let { pin ->
                PixieCopyValueRow(
                    label = "PIN",
                    value = pin,
                    copyDescription = "Copy WPS PIN",
                    onCopy = onCopy,
                )
            }
            target.psk?.let { psk ->
                PixieCopyValueRow(
                    label = "Password",
                    value = psk,
                    copyDescription = "Copy password",
                    onCopy = onCopy,
                )
            }
        }
    }
}

@Composable
private fun PixieCopyValueRow(
    label: String,
    value: String,
    copyDescription: String,
    onCopy: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            modifier = Modifier.width(72.dp),
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
            color = StatusGreen,
            maxLines = 1,
        )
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
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "WPS Pixie",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                    )
                    state.selectedTarget?.let { target ->
                        Text(
                            text = "${target.ssid.ifBlank { "(hidden)" }} · " +
                                "${target.bssid} · CH ${target.channel}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                NetworkStatusBadge(text = statusLabel, color = statusColor)
            }
            if (state.message.isNotBlank()) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null || state.locked) {
                        StatusRed
                    } else {
                        NrOnSurfaceVariant
                    },
                )
            }
            state.recoveredPin?.let { pin ->
                PixieCopyValueRow(
                    label = "PIN",
                    value = pin,
                    copyDescription = "Copy WPS PIN",
                    onCopy = onCopy,
                )
            }
            state.psk?.let { psk ->
                PixieCopyValueRow(
                    label = "Password",
                    value = psk,
                    copyDescription = "Copy password",
                    onCopy = onCopy,
                )
            }
            if (state.locked) {
                Text(
                    text = "AP may be locked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
            if (state.error != null &&
                state.error != state.message &&
                !state.locked
            ) {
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
                    text = "No activity yet.",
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
