package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.credentials.CredentialSession
import com.swp81x.nrsuite.core.credentials.CredentialStatus
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.handshake.HandshakeCrackStatus
import com.swp81x.nrsuite.core.wpa.CrackerSessionSnapshot
import com.swp81x.nrsuite.core.wpa.CrackerSessionStatus
import com.swp81x.nrsuite.core.wpa.CrackerSourceType
import com.swp81x.nrsuite.core.wpa.CrackerTargetSnapshot
import com.swp81x.nrsuite.core.wpa.CrackerTargetStatus
import com.swp81x.nrsuite.core.wpa.WpaCrackerBackend
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.core.wpa.WpaCrackerBenchmarkResult
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.SavedItemDropdown
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.copyWithToast
import java.io.File
import java.util.Locale

@Composable
fun WpaCrackerScreen(
    sessions: List<CredentialSession>,
    capturedHandshakes: List<CapturedHandshakeEntry>,
    selectedSession: CredentialSession?,
    selectedCapturedPath: String?,
    sourceType: CrackerSourceType,
    customPcapName: String?,
    imported22000Name: String?,
    targets: List<CrackerTargetSnapshot>,
    targetsLoading: Boolean,
    targetMessage: String?,
    manualMode: Boolean,
    manualSsid: String,
    wordlistName: String?,
    managedWordlists: List<ManagedWordlist>,
    wordlistsLoading: Boolean,
    wordlistsMessage: String?,
    running: Boolean,
    paused: Boolean,
    tested: Long,
    speed: Double,
    recentSpeed: Double,
    result: String?,
    status: String,
    currentTargetIndex: Int,
    selectedTargetCount: Int,
    currentTargetSsid: String,
    progressFraction: Float,
    progressKnown: Boolean,
    etaSeconds: Long?,
    savedSessions: List<CrackerSessionSnapshot>,
    backend: WpaCrackerBackend,
    nativeAvailable: Boolean,
    workers: Int,
    availableProcessors: Int,
    maxWorkers: Int,
    benchmarkRunning: Boolean,
    benchmarkResult: WpaCrackerBenchmarkResult?,
    benchmarkError: String?,
    handshakeScanRunning: Boolean,
    handshakeScanMessage: String?,
    onSourceSelected: (CrackerSourceType) -> Unit,
    onSelectSession: (CredentialSession?) -> Unit,
    onDeleteCredentialSession: (String) -> Unit,
    onSelectCapturedHandshake: (CapturedHandshakeEntry) -> Unit,
    onChooseCustomPcap: () -> Unit,
    onChoose22000: () -> Unit,
    onClearSource: () -> Unit,
    onScanHandshakes: () -> Unit,
    onManualModeChange: (Boolean) -> Unit,
    onManualSsidChange: (String) -> Unit,
    onToggleTarget: (String, Boolean) -> Unit,
    onSelectAllTargets: (Boolean) -> Unit,
    onChooseWordlist: () -> Unit,
    onSelectManagedWordlist: (ManagedWordlist) -> Unit,
    onRefreshWordlists: () -> Unit,
    onOpenWordlistManager: () -> Unit,
    onClearWordlist: () -> Unit,
    onBackendSelected: (WpaCrackerBackend) -> Unit,
    onWorkerCountSelected: (Int) -> Unit,
    onRunBenchmark: (Int, Int) -> Unit,
    onCancelBenchmark: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onResumeSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearCompletedSessions: () -> Unit,
    onOpenCredentialManager: () -> Unit,
    onOpenWordlistGenerator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val candidates = sessions.filter { path ->
        !path.pcapPath.isNullOrBlank() && File(path.pcapPath!!).exists()
    }
    val savedHandshakes = capturedHandshakes.filter { entry ->
        !entry.pcapUri.isNullOrBlank() || File(entry.pcapPath).exists()
    }
    val selectedTargets = targets.filter { it.selected }
    val allSelected = targets.isNotEmpty() && selectedTargets.size == targets.size
    val canStart = !running && selectedTargets.isNotEmpty() && !wordlistName.isNullOrBlank()
    var confirmDeleteSession by remember { mutableStateOf<CrackerSessionSnapshot?>(null) }
    var confirmClearCompleted by remember { mutableStateOf(false) }
    var crackedHandshakeTarget by remember { mutableStateOf<CapturedHandshakeEntry?>(null) }
    var benchmarkTab by rememberSaveable { mutableStateOf(false) }
    var crackedCredentialSession by remember { mutableStateOf<CredentialSession?>(null) }
    var deleteCredentialSession by remember { mutableStateOf<CredentialSession?>(null) }
    val resumableSessions = savedSessions.filter {
        it.status != CrackerSessionStatus.COMPLETED
    }
    val completedSessions = savedSessions.filter {
        it.status == CrackerSessionStatus.COMPLETED
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "WPA Cracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NrFilterChip(
                            selected = !benchmarkTab && sourceType == CrackerSourceType.SAVED_CAPTURE,
                            onClick = {
                                benchmarkTab = false
                                onSourceSelected(CrackerSourceType.SAVED_CAPTURE)
                            },
                            label = "Saved capture",
                            enabled = !running,
                        )
                        NrFilterChip(
                            selected = !benchmarkTab && sourceType == CrackerSourceType.CUSTOM_PCAP,
                            onClick = {
                                benchmarkTab = false
                                onSourceSelected(CrackerSourceType.CUSTOM_PCAP)
                            },
                            label = "Custom PCAP",
                            enabled = !running,
                        )
                        NrFilterChip(
                            selected = !benchmarkTab && sourceType == CrackerSourceType.IMPORTED_22000,
                            onClick = {
                                benchmarkTab = false
                                onSourceSelected(CrackerSourceType.IMPORTED_22000)
                            },
                            label = ".22000",
                            enabled = !running,
                        )
                        NrFilterChip(
                            selected = benchmarkTab,
                            onClick = { benchmarkTab = true },
                            label = "Benchmark",
                            enabled = !running,
                        )
                    }

                    if (!benchmarkTab) {
                    when (sourceType) {
                        CrackerSourceType.SAVED_CAPTURE -> {
                            if (candidates.isNotEmpty()) {
                                Text(
                                    text = "Credential sessions",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NrOnSurfaceVariant,
                                )
                                candidates.forEach { session ->
                                    val alreadyCracked = session.credentials.any {
                                        it.status == CredentialStatus.CORRECT
                                    }
                                    SourceSessionRow(
                                        session = session,
                                        alreadyCracked = alreadyCracked,
                                        selected = session.id == selectedSession?.id,
                                        enabled = !running,
                                        onClick = {
                                            if (alreadyCracked) {
                                                crackedCredentialSession = session
                                            } else {
                                                onSelectSession(session)
                                            }
                                        },
                                        onDelete = { deleteCredentialSession = session },
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Captured handshakes",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NrOnSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onScanHandshakes,
                                    enabled = !running && !handshakeScanRunning,
                                ) {
                                    Text(if (handshakeScanRunning) "Scanning…" else "Scan PCAPs")
                                }
                            }
                            if (handshakeScanRunning) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            handshakeScanMessage?.let { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (message.contains("failed", ignoreCase = true)) {
                                        StatusAmber
                                    } else {
                                        NrOnSurfaceVariant
                                    },
                                )
                            }
                            if (savedHandshakes.isEmpty()) {
                                Text(
                                    text = "No handshake candidates indexed yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            } else {
                                savedHandshakes.forEach { entry ->
                                    val alreadyCracked = isCapturedHandshakeCracked(entry, sessions)
                                    CapturedHandshakeRow(
                                        entry = entry,
                                        alreadyCracked = alreadyCracked,
                                        selected = entry.storageKey == selectedCapturedPath,
                                        enabled = !running,
                                        onClick = {
                                            if (alreadyCracked) {
                                                crackedHandshakeTarget = entry
                                            } else {
                                                onSelectCapturedHandshake(entry)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        CrackerSourceType.CUSTOM_PCAP -> {
                            CaptureSourceControls(
                                name = customPcapName,
                                loading = targetsLoading,
                                chooseLabel = if (customPcapName == null) "Choose PCAP" else "Change PCAP",
                                enabled = !running,
                                onChoose = onChooseCustomPcap,
                                onClear = onClearSource,
                            )
                            if (customPcapName != null) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NrFilterChip(
                                        selected = !manualMode,
                                        onClick = { onManualModeChange(false) },
                                        label = "Detected targets",
                                        enabled = !running,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    NrFilterChip(
                                        selected = manualMode,
                                        onClick = { onManualModeChange(true) },
                                        label = "Manual SSID",
                                        enabled = !running,
                                    )
                                }
                                if (manualMode) {
                                    OutlinedTextField(
                                        value = manualSsid,
                                        onValueChange = onManualSsidChange,
                                        label = { Text("Target SSID") },
                                        singleLine = true,
                                        enabled = !running,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                }
                            }
                        }

                        CrackerSourceType.IMPORTED_22000 -> {
                            CaptureSourceControls(
                                name = imported22000Name,
                                loading = targetsLoading,
                                chooseLabel = if (imported22000Name == null) {
                                    "Choose .22000"
                                } else {
                                    "Change .22000"
                                },
                                enabled = !running,
                                onChoose = onChoose22000,
                                onClear = onClearSource,
                            )
                        }
                    }
                    }
                }
            }

            if (benchmarkTab) {
                BenchmarkWorkspace(
                    running = benchmarkRunning,
                    result = benchmarkResult,
                    error = benchmarkError,
                    nativeAvailable = nativeAvailable,
                    maxWorkers = maxWorkers,
                    defaultWorkers = workers,
                    onRun = onRunBenchmark,
                    onCancel = onCancelBenchmark,
                )
            } else {
            if (targetsLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            targetMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Targets",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (targets.size > 1) {
                            TextButton(
                                onClick = { onSelectAllTargets(!allSelected) },
                                enabled = !running,
                            ) {
                                Text(if (allSelected) "Clear all" else "Select all")
                            }
                        }
                    }
                    if (targets.isEmpty()) {
                        Text(
                            text = "No targets loaded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    } else {
                        targets.forEach { target ->
                            TargetRow(
                                target = target,
                                enabled = !running,
                                showCheckbox = !manualMode,
                                onToggle = { selected ->
                                    onToggleTarget(target.id, selected)
                                },
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Wordlist",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRefreshWordlists, enabled = !running && !wordlistsLoading) {
                            Text("Refresh")
                        }
                        TextButton(onClick = onOpenWordlistManager, enabled = !running) {
                            Text("Manage")
                        }
                    }
                    val managedByUri = managedWordlists.associateBy { it.uri }
                    SavedItemDropdown(
                        label = "Managed wordlists",
                        selectedName = wordlistName?.let { name ->
                            managedWordlists.firstOrNull { it.name == name }?.uri
                        },
                        selectedDisplayName = wordlistName,
                        names = managedWordlists.map { it.uri },
                        enabled = !running,
                        itemLabel = { uri -> managedByUri[uri]?.name ?: uri },
                        itemSupportingText = { uri ->
                            managedByUri[uri]?.let { "${formatWordlistBytes(it.sizeBytes)}" }
                        },
                        onSelect = { uri ->
                            managedByUri[uri]?.let(onSelectManagedWordlist)
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onChooseWordlist, enabled = !running) {
                            Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Custom file")
                        }
                        if (wordlistName != null) {
                            TextButton(onClick = onClearWordlist, enabled = !running) {
                                Text("Remove")
                            }
                        }
                        TextButton(onClick = onOpenWordlistGenerator, enabled = !running) {
                            Text("Generate")
                        }
                    }
                    if (wordlistsLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    wordlistsMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Engine",
                            style = MaterialTheme.typography.labelMedium,
                            color = NrOnSurfaceVariant,
                        )
                        NrFilterChip(
                            selected = backend == WpaCrackerBackend.AUTO,
                            onClick = { onBackendSelected(WpaCrackerBackend.AUTO) },
                            label = "Auto",
                            enabled = !running,
                        )
                        NrFilterChip(
                            selected = backend == WpaCrackerBackend.KOTLIN,
                            onClick = { onBackendSelected(WpaCrackerBackend.KOTLIN) },
                            label = "Kotlin",
                            enabled = !running,
                        )
                        NrFilterChip(
                            selected = backend == WpaCrackerBackend.NATIVE,
                            onClick = { onBackendSelected(WpaCrackerBackend.NATIVE) },
                            label = "Native",
                            enabled = !running && nativeAvailable,
                        )
                    }
                    if (!nativeAvailable) {
                        Text(
                            text = "Native engine unavailable; Kotlin fallback will be used.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Workers",
                            style = MaterialTheme.typography.labelMedium,
                            color = NrOnSurfaceVariant,
                        )
                        for (count in 1..maxWorkers) {
                            NrFilterChip(
                                selected = workers == count,
                                onClick = { onWorkerCountSelected(count) },
                                label = count.toString(),
                                enabled = !running,
                            )
                        }
                    }
                    Text(
                        text = "$availableProcessors logical processors · $workers active worker(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Progress",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            result != null -> StatusGreen
                            running && paused -> StatusAmber
                            else -> NrOnSurfaceVariant
                        },
                    )
                    if (running && selectedTargetCount > 0) {
                        Text(
                            text = "${currentTargetSsid.ifBlank { "Preparing" }} · " +
                                "target ${(currentTargetIndex + 1).coerceAtMost(selectedTargetCount)}" +
                                "/$selectedTargetCount",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    if (running) {
                        when {
                            progressKnown -> {
                                LinearProgressIndicator(
                                    progress = { progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            !paused -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            else -> {
                                Text(
                                    text = "Paused",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StatusAmber,
                                )
                            }
                        }
                    }
                    if (running || tested > 0L) {
                        Text(
                            text = buildString {
                                append("$tested tested · now ${"%.1f".format(recentSpeed)}/s")
                                append(" · avg ${"%.1f".format(speed)}/s")
                                if (running && !paused && etaSeconds != null) {
                                    append(" · ETA ${formatEta(etaSeconds)}")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    if (running) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = if (paused) onResume else onPause) {
                                Text(if (paused) "Resume" else "Pause")
                            }
                        }
                    }
                    result?.let { password ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = password,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = StatusGreen,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = {
                                clipboard.copyWithToast(context, password, "Password copied")
                            }) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy password",
                                    tint = NrOnSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (savedSessions.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NrSurface),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Resume sessions",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (resumableSessions.isEmpty()) {
                            Text(
                                text = "No resumable sessions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        } else {
                            resumableSessions.forEach { session ->
                                SavedSessionRow(
                                    session = session,
                                    enabled = !running,
                                    showResume = true,
                                    onResume = { onResumeSession(session.id) },
                                    onDelete = { confirmDeleteSession = session },
                                )
                            }
                        }

                        if (completedSessions.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Completed history (${completedSessions.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { confirmClearCompleted = true },
                                    enabled = !running,
                                ) {
                                    Text("Clear completed")
                                }
                            }
                            completedSessions.forEach { session ->
                                SavedSessionRow(
                                    session = session,
                                    enabled = !running,
                                    showResume = false,
                                    onResume = {},
                                    onDelete = { confirmDeleteSession = session },
                                )
                            }
                        }
                    }
                }
            }

            }
            Spacer(Modifier.height(80.dp))
        }

        if (!benchmarkTab) {
        ModuleActionFab(
            onClick = if (running) onStop else onStart,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            enabled = running || canStart,
            statusAction = if (running) NrStatusAction.STOP else NrStatusAction.START,
        ) {
            Icon(
                imageVector = if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (running) "Stop cracker" else "Start cracker",
            )
        }
        }
    }

    crackedCredentialSession?.let { session ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { crackedCredentialSession = null },
            title = { Text("Credential already cracked") },
            text = {
                Text(
                    "${session.ssid.ifBlank { "(hidden)" }} · ${session.bssid}\n\n" +
                        "Open the credential result or select this session again?",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        crackedCredentialSession = null
                        onOpenCredentialManager()
                    }) {
                        Text("Credentials")
                    }
                    TextButton(onClick = {
                        crackedCredentialSession = null
                        onSelectSession(session)
                    }) {
                        Text("Continue")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { crackedCredentialSession = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    deleteCredentialSession?.let { session ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteCredentialSession = null },
            title = { Text("Delete credential session?") },
            text = {
                Text(
                    "Delete the saved ${session.ssid.ifBlank { "credential" }} session? " +
                        "Its local PCAP file will be deleted too.",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCredentialSession(session.id)
                    deleteCredentialSession = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCredentialSession = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    crackedHandshakeTarget?.let { entry ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { crackedHandshakeTarget = null },
            title = { Text("Handshake already cracked") },
            text = {
                Text(
                    "${entry.ssid.ifBlank { "(hidden)" }} · ${entry.bssid}\n\n" +
                        "Open the credential result or run the cracker again?",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        crackedHandshakeTarget = null
                        onOpenCredentialManager()
                    }) {
                        Text("Credentials")
                    }
                    TextButton(onClick = {
                        crackedHandshakeTarget = null
                        onSelectCapturedHandshake(entry)
                    }) {
                        Text("Continue")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { crackedHandshakeTarget = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (confirmClearCompleted) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClearCompleted = false },
            title = { Text("Clear completed sessions?") },
            text = {
                Text(
                    "Remove ${completedSessions.size} completed cracker history record(s)? " +
                        "Credential results are not deleted.",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onClearCompletedSessions()
                    confirmClearCompleted = false
                }) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCompleted = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    confirmDeleteSession?.let { session ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDeleteSession = null },
            title = { Text("Delete saved session?") },
            text = { Text("Remove the saved cracker checkpoint for ${session.sourceLabel}?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSession(session.id)
                    confirmDeleteSession = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSession = null }) { Text("Cancel") }
            },
        )
    }
}

private fun formatWordlistBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

@Composable
private fun BenchmarkWorkspace(
    running: Boolean,
    result: WpaCrackerBenchmarkResult?,
    error: String?,
    nativeAvailable: Boolean,
    maxWorkers: Int,
    defaultWorkers: Int,
    onRun: (Int, Int) -> Unit,
    onCancel: () -> Unit,
) {
    var durationText by rememberSaveable { mutableStateOf("3") }
    var selectedWorkers by rememberSaveable(defaultWorkers, maxWorkers) {
        mutableIntStateOf(defaultWorkers.coerceIn(1, maxWorkers.coerceAtLeast(1)))
    }
    val duration = durationText.toIntOrNull()
    val valid = duration != null && duration in 1..30 &&
        selectedWorkers in 1..maxWorkers.coerceAtLeast(1)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Engine benchmark",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = NrOnSurface,
            )
            Text(
                text = "Duration applies to each engine. Maximum 30 seconds.",
                style = MaterialTheme.typography.labelSmall,
                color = NrOnSurfaceVariant,
            )
            OutlinedTextField(
                value = durationText,
                onValueChange = { durationText = it.filter(Char::isDigit).take(2) },
                enabled = !running,
                singleLine = true,
                label = { Text("Duration (seconds)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = durationText.isNotBlank() && !valid,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Processors",
                    style = MaterialTheme.typography.labelMedium,
                    color = NrOnSurfaceVariant,
                )
                for (count in 1..maxWorkers.coerceAtLeast(1)) {
                    NrFilterChip(
                        selected = selectedWorkers == count,
                        onClick = { selectedWorkers = count },
                        label = count.toString(),
                        enabled = !running,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { if (valid) onRun(duration ?: 3, selectedWorkers) },
                    enabled = !running && valid && nativeAvailable,
                ) {
                    Text("Run benchmark")
                }
                if (running) {
                    OutlinedButton(onClick = onCancel) {
                        Text("Cancel")
                    }
                }
            }
            if (!nativeAvailable) {
                Text(
                    text = "Native engine unavailable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
            if (running) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
            result?.let {
                Text(
                    text = "${it.durationSeconds}s per engine · ${it.workers} worker(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = "Kotlin ${formatCandidateRate(it.kotlinCandidatesPerSecond)}" +
                        " · Native ${formatCandidateRate(it.nativeCandidatesPerSecond)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurface,
                )
                val speedup = it.nativeSpeedup
                Text(
                    text = if (speedup >= 1.0) {
                        "Native ${String.format(Locale.US, "%.2f", speedup)}× faster"
                    } else {
                        "Native ${String.format(Locale.US, "%.2f", speedup)}× " +
                            "(Kotlin is faster)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (speedup >= 1.0) StatusGreen else StatusAmber,
                )
            }
        }
    }
}

private fun isCapturedHandshakeCracked(
    entry: CapturedHandshakeEntry,
    sessions: List<CredentialSession>,
): Boolean {
    if (entry.status == HandshakeCrackStatus.CRACKED) return true
    val bssid = entry.bssid.uppercase().replace(":", "").replace("-", "").trim()
    if (bssid.isBlank()) return false
    return sessions.any { session ->
        session.credentials.any { it.status == com.swp81x.nrsuite.core.credentials.CredentialStatus.CORRECT } &&
            session.bssid.uppercase().replace(":", "").replace("-", "").trim() == bssid &&
            (entry.ssid.isBlank() || session.ssid.equals(entry.ssid, ignoreCase = true))
    }
}

private fun formatEta(seconds: Long): String = when {
    seconds <= 0L -> "<1s"
    seconds < 60L -> "${seconds}s"
    seconds < 3600L -> "${seconds / 60L}m ${seconds % 60L}s"
    else -> "${seconds / 3600L}h ${(seconds % 3600L) / 60L}m"
}

private fun formatCandidateRate(rate: Double): String = when {
    rate >= 1_000_000.0 -> String.format(Locale.US, "%.2fM/s", rate / 1_000_000.0)
    rate >= 1_000.0 -> String.format(Locale.US, "%.1fk/s", rate / 1_000.0)
    else -> String.format(Locale.US, "%.0f/s", rate)
}

@Composable
private fun SourceSessionRow(
    session: CredentialSession,
    alreadyCracked: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) NrSurfaceVariant else NrSurface,
        ),
        border = BorderStroke(
            width = if (selected) 1.dp else 0.5.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else NrOutline,
        ),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = session.ssid.ifBlank { "(hidden)" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                NetworkStatusBadge(
                    text = if (alreadyCracked) "Cracked" else "No result",
                    color = if (alreadyCracked) StatusGreen else StatusNeutral,
                )
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete credential session",
                        tint = NrOnSurfaceVariant,
                    )
                }
            }
            Text(
                text = session.pcapPath?.substringAfterLast('/') ?: "no PCAP",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CapturedHandshakeRow(
    entry: CapturedHandshakeEntry,
    alreadyCracked: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) NrSurfaceVariant else NrSurface,
        ),
        border = BorderStroke(
            width = if (selected) 1.dp else 0.5.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else NrOutline,
        ),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.ssid.ifBlank { "(hidden)" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val statusLabel = when {
                    alreadyCracked -> "Cracked"
                    entry.status == HandshakeCrackStatus.FAILED -> "Checked"
                    else -> "New"
                }
                val statusColor = when {
                    alreadyCracked -> StatusGreen
                    entry.status == HandshakeCrackStatus.FAILED -> StatusAmber
                    else -> StatusNeutral
                }
                NetworkStatusBadge(text = statusLabel, color = statusColor)
            }
            Text(
                text = buildString {
                    append(entry.bssid)
                    if (entry.channel > 0) append(" · ch ${entry.channel}")
                    append(" · ${entry.displayName}")
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CaptureSourceControls(
    name: String?,
    loading: Boolean,
    chooseLabel: String,
    enabled: Boolean,
    onChoose: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = onChoose, enabled = enabled && !loading) {
            Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(chooseLabel)
        }
        if (name != null) {
            TextButton(onClick = onClear, enabled = enabled && !loading) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear")
            }
        }
    }
    name?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TargetRow(
    target: CrackerTargetSnapshot,
    enabled: Boolean,
    showCheckbox: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCheckbox) {
            Checkbox(
                checked = target.selected,
                onCheckedChange = onToggle,
                enabled = enabled,
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = target.ssid.ifBlank { "(hidden)" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = targetStatusLabel(target.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = when (target.status) {
                        CrackerTargetStatus.CRACKED -> StatusGreen
                        CrackerTargetStatus.ERROR -> StatusRed
                        CrackerTargetStatus.RUNNING -> StatusAmber
                        else -> NrOnSurfaceVariant
                    },
                )
            }
            Text(
                text = "${target.bssid ?: "?"} → ${target.station ?: "?"}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            target.result?.let { password ->
                Text(
                    text = password,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = StatusGreen,
                )
            }
        }
    }
}

@Composable
private fun SavedSessionRow(
    session: CrackerSessionSnapshot,
    enabled: Boolean,
    showResume: Boolean,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = session.sourceLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = NrOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${session.wordlistName} · ${sessionSessionLabel(session.status)} · " +
                    "${session.targets.size} target(s)",
                style = MaterialTheme.typography.labelSmall,
                color = NrOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showResume) {
            TextButton(
                onClick = onResume,
                enabled = enabled,
            ) {
                Text("Resume")
            }
        }
        IconButton(onClick = onDelete, enabled = enabled) {
            Icon(Icons.Default.Delete, contentDescription = "Delete saved session")
        }
    }
}

private fun targetStatusLabel(status: CrackerTargetStatus): String = when (status) {
    CrackerTargetStatus.PENDING -> "Pending"
    CrackerTargetStatus.RUNNING -> "Cracking"
    CrackerTargetStatus.CRACKED -> "Found"
    CrackerTargetStatus.EXHAUSTED -> "Not found"
    CrackerTargetStatus.STOPPED -> "Stopped"
    CrackerTargetStatus.ERROR -> "Error"
}

private fun sessionSessionLabel(status: CrackerSessionStatus): String = when (status) {
    CrackerSessionStatus.PAUSED -> "Paused"
    CrackerSessionStatus.STOPPED -> "Stopped"
    CrackerSessionStatus.COMPLETED -> "Completed"
    CrackerSessionStatus.INTERRUPTED -> "Interrupted"
}
