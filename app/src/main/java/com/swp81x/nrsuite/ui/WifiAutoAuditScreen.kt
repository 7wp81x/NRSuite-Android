package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.WifiAutoAuditUiState
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSession
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSessionStatus
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStage
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageRecord
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageStatus
import com.swp81x.nrsuite.core.audit.toAuditReportText
import com.swp81x.nrsuite.core.portal.HtmlTemplate
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.ui.components.HtmlUploadSection
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.SavedItemDropdown
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.TargetScanButton
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.TargetListEmptyCard
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.copyWithToast

private enum class StageVisualState {
    READY,
    RUNNING,
    PAUSED,
    SUCCEEDED,
    FAILED,
    SKIPPED,
    UNAVAILABLE,
    DISABLED,
}

@Composable
internal fun WifiAutoAuditScreen(
    state: WifiAutoAuditUiState,
    connected: Boolean,
    networks: List<NetworkTarget>,
    managedWordlists: List<ManagedWordlist>,
    htmlTemplates: List<HtmlTemplate>,
    evilTwinHtmlName: String?,
    evilTwinHtmlSize: Long?,
    evilTwinHtmlUploading: Boolean,
    evilTwinHtmlProgress: Int,
    evilTwinHtmlComplete: Boolean,
    htmlTemplateMessage: String?,
    htmlTemplateMessageIsError: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectTarget: (NetworkTarget?) -> Unit,
    onSelectWordlist: (ManagedWordlist?) -> Unit,
    onCaptureTimeoutChange: (Int) -> Unit,
    onWpsPixieEnabledChange: (Boolean) -> Unit,
    onWpsTimeoutChange: (Int) -> Unit,
    onPmkidEnabledChange: (Boolean) -> Unit,
    onCrackerEnabledChange: (Boolean) -> Unit,
    onEvilTwinEnabledChange: (Boolean) -> Unit,
    onEvilTwinTimeoutChange: (Int) -> Unit,
    onDeauthAssistEnabledChange: (Boolean) -> Unit,
    onDeauthCountChange: (Int) -> Unit,
    onRefreshWordlists: () -> Unit,
    onRefreshHtmlTemplates: () -> Unit,
    onUseHtmlTemplate: (String) -> Unit,
    onChooseEvilTwinHtml: () -> Unit,
    onChooseCustomWordlist: () -> Unit,
    onClearCustomWordlist: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onResumeSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearSessions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var setupExpanded by rememberSaveable { mutableStateOf(true) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }
    var deleteSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedStageName by rememberSaveable { mutableStateOf<String?>(null) }
    var autoFollowStage by rememberSaveable { mutableStateOf(true) }
    var timeoutText by rememberSaveable { mutableStateOf(state.captureTimeoutSeconds.toString()) }
    var wpsTimeoutText by rememberSaveable { mutableStateOf(state.wpsTimeoutSeconds.toString()) }
    var evilTwinTimeoutText by rememberSaveable { mutableStateOf((state.evilTwinTimeoutSeconds / 60).toString()) }
    var deauthCountText by rememberSaveable { mutableStateOf(state.deauthCount.toString()) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        onRefreshWordlists()
        onRefreshHtmlTemplates()
    }
    LaunchedEffect(state.captureTimeoutSeconds) {
        if (timeoutText.toIntOrNull() != state.captureTimeoutSeconds) {
            timeoutText = state.captureTimeoutSeconds.toString()
        }
    }
    LaunchedEffect(state.wpsTimeoutSeconds) {
        if (wpsTimeoutText.toIntOrNull() != state.wpsTimeoutSeconds) {
            wpsTimeoutText = state.wpsTimeoutSeconds.toString()
        }
    }
    LaunchedEffect(state.evilTwinTimeoutSeconds) {
        val minutes = (state.evilTwinTimeoutSeconds / 60).toString()
        if (evilTwinTimeoutText != minutes) evilTwinTimeoutText = minutes
    }
    LaunchedEffect(state.deauthCount) {
        if (deauthCountText.toIntOrNull() != state.deauthCount) {
            deauthCountText = state.deauthCount.toString()
        }
    }
    LaunchedEffect(state.running, moduleStartPending) {
        if (state.running || moduleStartPending) setupExpanded = false
    }
    LaunchedEffect(state.currentStage, state.running, state.stopping, autoFollowStage) {
        if (state.running && !state.stopping && autoFollowStage) {
            expandedStageName = state.currentStage?.name
        } else if (!state.running && !state.stopping) {
            expandedStageName = null
        }
    }
    LaunchedEffect(state.evilTwinEnabled) {
        if (state.evilTwinEnabled) onRefreshHtmlTemplates()
    }

    val latestSession = state.latestSessionId?.let { id ->
        state.sessions.firstOrNull { it.id == id }
    }
    val anyAttackPlan = state.wpsPixieEnabled || state.pmkidEnabled ||
        state.crackerEnabled || state.evilTwinEnabled

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RoundedTabRow(
                selectedIndex = selectedTab,
                tabs = listOf(
                    "Overview",
                    "Sessions (${state.sessions.size})",
                ),
                onSelect = { selectedTab = it },
            )

                if (selectedTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AuditSetupCard(
                        state = state,
                        connected = connected,
                        networks = networks,
                        managedWordlists = managedWordlists,
                        htmlTemplates = htmlTemplates,
                        evilTwinHtmlName = evilTwinHtmlName,
                        evilTwinHtmlSize = evilTwinHtmlSize,
                        evilTwinHtmlUploading = evilTwinHtmlUploading,
                        evilTwinHtmlProgress = evilTwinHtmlProgress,
                        evilTwinHtmlComplete = evilTwinHtmlComplete,
                        htmlTemplateMessage = htmlTemplateMessage,
                        htmlTemplateMessageIsError = htmlTemplateMessageIsError,
                        scanActive = scanActive,
                        onStopScan = onStopScan,
                        setupExpanded = setupExpanded,
                        onSetupExpandedChange = { setupExpanded = it },
                        advancedExpanded = advancedExpanded,
                        onAdvancedExpandedChange = { advancedExpanded = it },
                        timeoutText = timeoutText,
                        onTimeoutTextChange = { value ->
                            timeoutText = value.filter(Char::isDigit).take(3)
                            timeoutText.toIntOrNull()?.let(onCaptureTimeoutChange)
                        },
                        wpsTimeoutText = wpsTimeoutText,
                        onWpsTimeoutTextChange = { value ->
                            wpsTimeoutText = value.filter(Char::isDigit).take(3)
                            wpsTimeoutText.toIntOrNull()?.let(onWpsTimeoutChange)
                        },
                        evilTwinTimeoutText = evilTwinTimeoutText,
                        onEvilTwinTimeoutTextChange = { value ->
                            evilTwinTimeoutText = value.filter(Char::isDigit).take(2)
                            evilTwinTimeoutText.toIntOrNull()?.let { minutes ->
                                onEvilTwinTimeoutChange((minutes * 60).coerceIn(60, 3_600))
                            }
                        },
                        deauthCountText = deauthCountText,
                        onDeauthCountTextChange = { value ->
                            deauthCountText = value.filter(Char::isDigit).take(2)
                            deauthCountText.toIntOrNull()?.let(onDeauthCountChange)
                        },
                        onScan = onScan,
                        onSelectTarget = onSelectTarget,
                        onSelectWordlist = onSelectWordlist,
                        onWpsPixieEnabledChange = onWpsPixieEnabledChange,
                        onPmkidEnabledChange = onPmkidEnabledChange,
                        onCrackerEnabledChange = onCrackerEnabledChange,
                        onEvilTwinEnabledChange = onEvilTwinEnabledChange,
                        onDeauthAssistEnabledChange = onDeauthAssistEnabledChange,
                        onUseHtmlTemplate = onUseHtmlTemplate,
                        onChooseEvilTwinHtml = onChooseEvilTwinHtml,
                        onChooseCustomWordlist = onChooseCustomWordlist,
                        onClearCustomWordlist = onClearCustomWordlist,
                    )
                    if (!setupExpanded && state.target != null) {
                        val target = state.target
                        SelectedTargetInfoCard(
                            ssid = target.ssid,
                            bssid = target.bssid,
                            channel = target.channel,
                            rssi = target.rssi,
                            security = target.security,
                            wps = target.wps,
                            wpsLockState = target.wpsLockState,
                            vendor = target.vendor,
                            ouiWhitelisted = target.ouiWhitelisted,
                            ouiBlacklisted = target.ouiBlacklisted,
                            onClear = { onSelectTarget(null) },
                        )
                    }
                    AttackStagesCard(
                        state = state,
                        expandedStageName = expandedStageName,
                        autoFollowStage = autoFollowStage,
                        onToggleStage = { stage ->
                            val currentlyExpanded = expandedStageName == stage.name
                            expandedStageName = if (currentlyExpanded) null else stage.name
                            if (state.running &&
                                (currentlyExpanded || stage != state.currentStage)
                            ) {
                                autoFollowStage = false
                            }
                        },
                        onFollowCurrentStage = {
                            autoFollowStage = true
                            expandedStageName = state.currentStage?.name
                        },
                        onPause = onPause,
                        onResume = onResume,
                        onSkip = onSkip,
                    )
                    if (!state.running && !state.stopping && latestSession != null) {
                        AuditResultCard(
                            session = latestSession,
                            onExport = { shareAutoAuditSession(context, latestSession) },
                            canResume = latestSession.status != WifiAutoAuditSessionStatus.COMPLETED,
                            onResume = { onResumeSession(latestSession.id) },
                        )
                    }
                    Spacer(Modifier.height(86.dp))
                }
            } else {
                SessionsTab(
                    sessions = state.sessions,
                    running = state.running || state.stopping,
                    onExport = { session -> shareAutoAuditSession(context, session) },
                    onResume = onResumeSession,
                    onRequestDelete = { session -> deleteSessionId = session.id },
                    onRequestClearAll = { confirmClearAll = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (connected && (selectedTab == 0 || state.running || state.stopping)) {
            ModuleActionFab(
                onClick = {
                    if (state.stopping || moduleStartPending) return@ModuleActionFab
                    if (state.running) {
                        confirmStop = true
                        return@ModuleActionFab
                    }
                    val missing = when {
                        state.scanning -> "Wait for the WiFi scan to finish."
                        state.target == null -> "Select a target first."
                        !anyAttackPlan -> "Enable at least one attack plan."
                        state.crackerEnabled && state.effectiveWordlistUri == null ->
                            "Wordlist is required."
                        state.evilTwinEnabled && evilTwinHtmlName == null ->
                            "Evil Twin portal template is required."
                        else -> null
                    }
                    if (missing != null) {
                        Toast.makeText(context, missing, Toast.LENGTH_SHORT).show()
                    } else {
                        confirmStart = true
                    }
                },
                enabled = !state.stopping,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                statusAction = when {
                    state.stopping -> NrStatusAction.PAUSE
                    state.running -> NrStatusAction.STOP
                    else -> NrStatusAction.START
                },
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                if (state.stopping || moduleStartPending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (state.running) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = when {
                            state.stopping -> "Cleaning up modules"
                            state.running -> "Stop audit"
                            else -> "Start audit"
                        },
                    )
                }
            }
        }
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start authorized audit?") },
            text = {
                Text(
                    buildString {
                        append(
                            "Only continue if you own this network or have explicit permission " +
                                "to test it. The audit may send deauthentication frames, capture " +
                                "a handshake, run the local wordlist cracker",
                        )
                        if (state.evilTwinEnabled) {
                            append(", and start an explicitly enabled Evil Twin fallback")
                        }
                        append(".")
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        setupExpanded = false
                        onStart()
                    },
                ) { Text("Start audit") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop audit and clean up?") },
            text = {
                Text(
                    "This stops the active stage, preserves the current audit result and " +
                        "capture checkpoint, then stops all WiFi and BLE modules on the device.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStop = false
                        onStop()
                    },
                ) { Text("Stop audit") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text("Cancel") }
            },
        )
    }

    deleteSessionId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteSessionId = null },
            title = { Text("Delete audit session?") },
            text = {
                Text(
                    "This removes the saved audit history entry. Capture files and exported " +
                        "reports are not deleted.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteSessionId = null
                        onDeleteSession(id)
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteSessionId = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all audit sessions?") },
            text = {
                Text(
                    "This removes all saved audit history entries. Capture files and exported " +
                        "reports are not deleted.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearSessions()
                    },
                ) { Text("Clear all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AuditSetupCard(
    state: WifiAutoAuditUiState,
    connected: Boolean,
    networks: List<NetworkTarget>,
    managedWordlists: List<ManagedWordlist>,
    htmlTemplates: List<HtmlTemplate>,
    evilTwinHtmlName: String?,
    evilTwinHtmlSize: Long?,
    evilTwinHtmlUploading: Boolean,
    evilTwinHtmlProgress: Int,
    evilTwinHtmlComplete: Boolean,
    htmlTemplateMessage: String?,
    htmlTemplateMessageIsError: Boolean,
    scanActive: Boolean,
    onStopScan: () -> Unit,
    setupExpanded: Boolean,
    onSetupExpandedChange: (Boolean) -> Unit,
    advancedExpanded: Boolean,
    onAdvancedExpandedChange: (Boolean) -> Unit,
    timeoutText: String,
    onTimeoutTextChange: (String) -> Unit,
    wpsTimeoutText: String,
    onWpsTimeoutTextChange: (String) -> Unit,
    evilTwinTimeoutText: String,
    onEvilTwinTimeoutTextChange: (String) -> Unit,
    deauthCountText: String,
    onDeauthCountTextChange: (String) -> Unit,
    onScan: () -> Unit,
    onSelectTarget: (NetworkTarget?) -> Unit,
    onSelectWordlist: (ManagedWordlist?) -> Unit,
    onWpsPixieEnabledChange: (Boolean) -> Unit,
    onPmkidEnabledChange: (Boolean) -> Unit,
    onCrackerEnabledChange: (Boolean) -> Unit,
    onEvilTwinEnabledChange: (Boolean) -> Unit,
    onDeauthAssistEnabledChange: (Boolean) -> Unit,
    onUseHtmlTemplate: (String) -> Unit,
    onChooseEvilTwinHtml: () -> Unit,
    onChooseCustomWordlist: () -> Unit,
    onClearCustomWordlist: () -> Unit,
) {
    val attackPlanCount = listOf(
        state.wpsPixieEnabled,
        state.pmkidEnabled,
        state.crackerEnabled,
        state.evilTwinEnabled,
    ).count { it }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !state.running) {
                        onSetupExpandedChange(!setupExpanded)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Audit setup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                    )
                    Text(
                        text = if (state.running) {
                            "Configuration locked while the audit is running."
                        } else {
                            "Select a target and enable at least one attack plan."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (setupExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (setupExpanded) {
                        "Collapse audit setup"
                    } else {
                        "Expand audit setup"
                    },
                    tint = NrOnSurfaceVariant,
                )
            }

            NrAnimatedVisibility(visible = setupExpanded && !state.running) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Target network",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    TargetScanButton(
                        scanActive = scanActive,
                        scanning = state.scanning,
                        enabled = connected && !state.running,
                        onStartScan = onScan,
                        onStopScan = onStopScan,
                    )
                    state.target?.let { target ->
                        Spacer(Modifier.height(8.dp))
                        SelectedTargetInfoCard(
                            ssid = target.ssid,
                            bssid = target.bssid,
                            channel = target.channel,
                            rssi = target.rssi,
                            security = target.security,
                            wps = target.wps,
                            wpsLockState = target.wpsLockState,
                            vendor = target.vendor,
                            ouiWhitelisted = target.ouiWhitelisted,
                            ouiBlacklisted = target.ouiBlacklisted,
                            onClear = { onSelectTarget(null) },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (networks.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(networks, key = { it.bssid }) { target ->
                                NetworkTargetRow(
                                    ssid = target.ssid,
                                    bssid = target.bssid,
                                    channel = target.channel,
                                    rssi = target.rssi,
                                    security = target.security,
                                    selected = state.target?.bssid.equals(target.bssid, ignoreCase = true),
                                    wps = target.wps,
                                    wpsLockState = target.wpsLockState,
                                    vendor = target.vendor,
                                    ouiWhitelisted = target.ouiWhitelisted,
                                    ouiBlacklisted = target.ouiBlacklisted,
                                    enabled = connected && !state.running,
                                    onClick = { onSelectTarget(target) },
                                )
                            }
                        }
                    } else {
                        TargetListEmptyCard(
                            scanning = scanActive,
                            title = "No target list yet",
                            message = "Scan WiFi networks to populate the list.",
                        )
                    }


                    Text(
                        text = "Attack plans",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    ConfigSwitchRow(
                        title = "WPS Pixie",
                        supporting = if (state.target?.wps == true) {
                            "Try WPS Pixie when the target advertises WPS."
                        } else {
                            "Select a WPS-enabled target to enable this plan."
                        },
                        checked = state.wpsPixieEnabled,
                        onCheckedChange = onWpsPixieEnabledChange,
                        enabled = state.target?.wps == true,
                    )

                    ConfigSwitchRow(
                        title = "PMKID capture",
                        supporting = "Run a 60-second M1 PMKID capture before handshake capture. " +
                            "A valid non-zero PMKID skips handshake capture and is verified by the cracker.",
                        checked = state.pmkidEnabled,
                        onCheckedChange = onPmkidEnabledChange,
                        enabled = true,
                    )

                    ConfigSwitchRow(
                        title = "WPA/WPA2 cracker",
                        supporting = "Handshake capture followed by the local offline cracker.",
                        checked = state.crackerEnabled,
                        onCheckedChange = onCrackerEnabledChange,
                        enabled = true,
                    )
                    if (state.crackerEnabled) {
                        WordlistSelector(
                            selectedName = state.effectiveWordlistName.takeIf { it.isNotBlank() },
                            customSelected = !state.customWordlistName.isNullOrBlank(),
                            managedWordlists = managedWordlists,
                            onSelectManaged = onSelectWordlist,
                            onChooseCustom = onChooseCustomWordlist,
                            onClearCustom = onClearCustomWordlist,
                        )
                    }

                    ConfigSwitchRow(
                        title = "Evil Twin fallback",
                        supporting = "Fallback only · validates captured credentials · requires confirmation.",
                        checked = state.evilTwinEnabled,
                        onCheckedChange = onEvilTwinEnabledChange,
                        enabled = true,
                    )
                    if (state.evilTwinEnabled) {
                        HtmlUploadSection(
                            selectedName = evilTwinHtmlName,
                            selectedSizeBytes = evilTwinHtmlSize,
                            uploading = evilTwinHtmlUploading,
                            progress = evilTwinHtmlProgress,
                            completed = evilTwinHtmlComplete,
                            enabled = true,
                            templates = htmlTemplates,
                            onSelectTemplate = onUseHtmlTemplate,
                            onChoose = onChooseEvilTwinHtml,
                        )
                        if (htmlTemplateMessageIsError) {
                            htmlTemplateMessage?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRed,
                                )
                            }
                        }
                    }

                    if (attackPlanCount == 0) {
                        Text(
                            text = "Enable at least one attack plan: WPS Pixie, PMKID, Evil Twin, or WPA/WPA2 cracker.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onAdvancedExpandedChange(!advancedExpanded) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Advanced options",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.weight(1f))
                        Icon(
                            imageVector = if (advancedExpanded) {
                                Icons.Default.ExpandLess
                            } else {
                                Icons.Default.ExpandMore
                            },
                            contentDescription = if (advancedExpanded) {
                                "Collapse advanced options"
                            } else {
                                "Expand advanced options"
                            },
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    NrAnimatedVisibility(visible = advancedExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = wpsTimeoutText,
                                onValueChange = onWpsTimeoutTextChange,
                                label = { Text("WPS Pixie timeout (seconds)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = timeoutText,
                                onValueChange = onTimeoutTextChange,
                                label = { Text("Handshake capture timeout (seconds)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ConfigSwitchRow(
                                title = "Deauth assist",
                                supporting = if (state.deauthAssistEnabled) {
                                    "Actively sends a targeted deauth burst and retries during capture."
                                } else {
                                    "Passive capture only. No deauthentication frames are sent."
                                },
                                checked = state.deauthAssistEnabled,
                                onCheckedChange = onDeauthAssistEnabledChange,
                                enabled = true,
                            )
                            if (state.deauthAssistEnabled) {
                                OutlinedTextField(
                                    value = deauthCountText,
                                    onValueChange = onDeauthCountTextChange,
                                    label = { Text("Deauth burst frames") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            OutlinedTextField(
                                value = evilTwinTimeoutText,
                                onValueChange = onEvilTwinTimeoutTextChange,
                                label = { Text("Evil Twin validation window (minutes)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Cracker backend: Kotlin (default) · " +
                                    "deauth retry every ${state.deauthRetryIntervalMs / 1000} s",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }

                    state.error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                    }
                    Text(
                        text = state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun WordlistSelector(
    selectedName: String?,
    customSelected: Boolean,
    managedWordlists: List<ManagedWordlist>,
    onSelectManaged: (ManagedWordlist?) -> Unit,
    onChooseCustom: () -> Unit,
    onClearCustom: () -> Unit,
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "Wordlist",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                        Text(
                            text = selectedName ?: "Select wordlist",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (selectedName != null) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = "Open managed wordlist list",
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (managedWordlists.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No managed wordlists found") },
                            onClick = { menuExpanded = false },
                        )
                    } else {
                        managedWordlists.forEach { wordlist ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(wordlist.name, maxLines = 1)
                                        Text(
                                            text = formatAutoAuditBytes(wordlist.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = NrOnSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSelectManaged(wordlist)
                                },
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onChooseCustom,
            ) {
                Text("Choose wordlist")
            }
        }
        if (customSelected) {
            TextButton(onClick = onClearCustom) {
                Text("Clear custom wordlist")
            }
        }
    }

}

@Composable
private fun ConfigSwitchRow(
    title: String,
    supporting: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) NrOnSurface else NrOnSurfaceVariant,
            )
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun AttackStagesCard(
    state: WifiAutoAuditUiState,
    expandedStageName: String?,
    autoFollowStage: Boolean,
    onToggleStage: (WifiAutoAuditStage) -> Unit,
    onFollowCurrentStage: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
) {
    val stageOrder = listOf(
        WifiAutoAuditStage.WPS_PIXIE,
        WifiAutoAuditStage.PMKID_CAPTURE,
        WifiAutoAuditStage.HANDSHAKE_CAPTURE,
        WifiAutoAuditStage.WPA_CRACKER,
        WifiAutoAuditStage.EVIL_TWIN,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Attack stages",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            state.stopping -> "Cleaning up modules…"
                            state.running -> state.currentStage?.label ?: "Finishing…"
                            state.stages.any() -> "Stage results and diagnostics"
                            else -> "The workflow expands the active stage automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                if (state.running && !autoFollowStage && !state.stopping) {
                    TextButton(onClick = onFollowCurrentStage) {
                        Text("Follow")
                    }
                }
            }

            stageOrder.forEach { stage ->
                val visual = stageVisual(state, stage)
                val visualDetail = stageVisualDetail(state, stage, visual)
                val expanded = expandedStageName == stage.name
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleStage(stage) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StageStatusIcon(visual)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stage.displayLabel(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (visual == StageVisualState.UNAVAILABLE) {
                                        NrOnSurfaceVariant
                                    } else {
                                        NrOnSurface
                                    },
                                )
                                Text(
                                    text = visualDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = visual.color(),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = if (expanded) {
                                    "Collapse ${stage.label}"
                                } else {
                                    "Expand ${stage.label}"
                                },
                                tint = NrOnSurfaceVariant,
                            )
                        }
                        NrAnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StageDetails(state = state, stage = stage)
                                if (state.running && !state.stopping && stage == state.currentStage) {
                                    StageControlRow(
                                        state = state,
                                        stage = stage,
                                        onPause = onPause,
                                        onResume = onResume,
                                        onSkip = onSkip,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageDetails(state: WifiAutoAuditUiState, stage: WifiAutoAuditStage) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.running && !state.stopping && state.currentStage == stage) {
            Text(
                text = "Stage elapsed: ${formatAutoAuditElapsed(state.stageElapsedMs)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
            if (stage != WifiAutoAuditStage.WPA_CRACKER) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        when (stage) {
        WifiAutoAuditStage.WPS_PIXIE -> StageInfoRows(
            listOf(
                "Configured" to if (state.wpsPixieEnabled) "On" else "Off",
                "Attempt timeout" to "${state.wpsTimeoutSeconds} s",
                "PIN strategy" to "Stored → generated → fallback",
                "Current status" to state.status,
            ),
        )
        WifiAutoAuditStage.HANDSHAKE_CAPTURE -> StageInfoRows(
            listOf(
                "Capture timeout" to "${state.captureTimeoutSeconds} s",
                "Deauth assist" to if (state.deauthAssistEnabled) {
                    "On · ${state.deauthCount} frames · retry every ${state.deauthRetryIntervalMs / 1000} s"
                } else {
                    "Off · passive capture"
                },
                "Capture file" to (state.captureName ?: "Not created yet"),
                "Current status" to state.status,
            ),
        )
        WifiAutoAuditStage.PMKID_CAPTURE -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StageInfoRows(
                listOf(
                    "Configured" to if (state.pmkidEnabled) "On · 60 second window" else "Off",
                    "Capture" to "M1 PMKID KDE · minimal beacon + M1 PCAP",
                    "Result" to when {
                        state.pmkid == null -> "Not captured"
                        state.pmkid!!.isAllZero -> "PMKID not leaked (handshake fallback)"
                        else -> "PMKID leaked (vulnerable)"
                    },
                ),
            )
            state.pmkid?.takeIf { !it.isAllZero }?.let { pmkid ->
                Text(
                    text = "PMKID: ${pmkid.pmkidHex}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurfaceVariant,
                )
            }
            Text(
                text = "A valid non-zero PMKID means the AP is vulnerable: handshake capture is " +
                    "skipped and the PMKID is verified by the cracker. All-zero PMKIDs are treated " +
                    "as not leaked and handshake capture continues.",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
        WifiAutoAuditStage.EVIL_TWIN -> StageInfoRows(
            listOf(
                "Configured" to if (state.evilTwinEnabled) "On" else "Off",
                "Portal template" to (state.sessions.firstOrNull {
                    it.id == state.latestSessionId
                }?.portalTemplateName ?: "Select in Audit setup"),
                "Validation window" to "${state.evilTwinTimeoutSeconds / 60} min",
                "Credential candidates" to state.evilTwinCredentialCount.toString(),
                "Current status" to state.status,
            ),
        )
        WifiAutoAuditStage.WPA_CRACKER -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CrackerProgress(state)
            StageInfoRows(
                listOf(
                    "Wordlist" to state.effectiveWordlistName.ifBlank { "Not selected" },
                    "Backend" to "Kotlin (default)",
                    "Current status" to state.status,
                ),
            )
        }
        }
    }
}

@Composable
private fun CrackerProgress(state: WifiAutoAuditUiState) {
    val candidateText = state.crackerCandidateCount?.let { total ->
        "${formatAutoAuditCount(state.crackerTested)} / ${formatAutoAuditCount(total)} candidates"
    } ?: "${formatAutoAuditCount(state.crackerTested)} candidates tested"
    if (state.crackerProgressKnown) {
        LinearProgressIndicator(
            progress = { state.crackerProgressFraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    } else if (state.currentStage == WifiAutoAuditStage.WPA_CRACKER && state.running) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    Text(
        text = candidateText,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = NrOnSurfaceVariant,
    )
    if (state.crackerProgressKnown) {
        Text(
            text = String.format(
                java.util.Locale.US,
                "%.1f%% · %.1f candidates/s · ETA %s",
                state.crackerProgressFraction * 100f,
                state.crackerSpeed,
                formatAutoAuditEta(state.crackerEtaSeconds),
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurfaceVariant,
        )
    }
    if (state.crackerSelectedTargetCount > 0) {
        Text(
            text = "Target ${state.crackerCurrentTargetIndex + 1}/${state.crackerSelectedTargetCount}" +
                state.crackerCurrentTargetSsid.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurfaceVariant,
        )
    }
}

@Composable
private fun StageInfoRows(rows: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (label, value) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                    modifier = Modifier.width(150.dp),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StageControlRow(
    state: WifiAutoAuditUiState,
    stage: WifiAutoAuditStage,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (stage == WifiAutoAuditStage.WPA_CRACKER) {
            if (state.paused) {
                NrSecondaryButton(
                    text = "Resume",
                    onClick = onResume,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            } else {
                NrSecondaryButton(
                    text = "Pause",
                    onClick = onPause,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        NrSecondaryButton(
            text = "Skip",
            onClick = onSkip,
            compact = true,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StageStatusIcon(visual: StageVisualState) {
    when (visual) {
        StageVisualState.RUNNING -> CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        else -> Icon(
            imageVector = visual.icon(),
            contentDescription = visual.contentDescription(),
            tint = visual.color(),
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun WifiAutoAuditStage.displayLabel(): String = when (this) {
    WifiAutoAuditStage.WPS_PIXIE -> "WPS Pixie"
    WifiAutoAuditStage.PMKID_CAPTURE -> "PMKID capture"
    WifiAutoAuditStage.HANDSHAKE_CAPTURE -> "Handshake capture"
    WifiAutoAuditStage.EVIL_TWIN -> "Evil Twin fallback"
    WifiAutoAuditStage.WPA_CRACKER -> "WPA/WPA2 cracker"
}

private fun stageVisual(
    state: WifiAutoAuditUiState,
    stage: WifiAutoAuditStage,
): StageVisualState {
    if (stage == WifiAutoAuditStage.WPS_PIXIE && state.target?.wps != true) {
        return StageVisualState.UNAVAILABLE
    }
    if (stage == WifiAutoAuditStage.WPS_PIXIE && !state.wpsPixieEnabled) {
        return StageVisualState.DISABLED
    }
    if (stage == WifiAutoAuditStage.PMKID_CAPTURE && !state.pmkidEnabled) {
        return StageVisualState.DISABLED
    }
    if ((stage == WifiAutoAuditStage.HANDSHAKE_CAPTURE ||
            stage == WifiAutoAuditStage.WPA_CRACKER) && !state.crackerEnabled
    ) {
        return StageVisualState.DISABLED
    }
    if (stage == WifiAutoAuditStage.EVIL_TWIN && !state.evilTwinEnabled) {
        return StageVisualState.DISABLED
    }
    if (state.running && !state.stopping && state.currentStage == stage) {
        return if (state.paused) StageVisualState.PAUSED else StageVisualState.RUNNING
    }
    val record = state.stages.firstOrNull { it.stage == stage }
    return when (record?.status) {
        WifiAutoAuditStageStatus.RUNNING -> StageVisualState.RUNNING
        WifiAutoAuditStageStatus.SUCCEEDED -> StageVisualState.SUCCEEDED
        WifiAutoAuditStageStatus.FAILED,
        WifiAutoAuditStageStatus.TIMED_OUT -> StageVisualState.FAILED
        WifiAutoAuditStageStatus.SKIPPED,
        WifiAutoAuditStageStatus.CANCELLED -> StageVisualState.SKIPPED
        WifiAutoAuditStageStatus.PENDING, null -> StageVisualState.READY
    }
}

private fun stageVisualDetail(
    state: WifiAutoAuditUiState,
    stage: WifiAutoAuditStage,
    visual: StageVisualState,
): String = when (visual) {
    StageVisualState.RUNNING -> state.status
    StageVisualState.PAUSED -> state.status
    StageVisualState.SUCCEEDED -> state.stages.firstOrNull { it.stage == stage }?.message ?: "Completed"
    StageVisualState.FAILED -> state.stages.firstOrNull { it.stage == stage }?.message ?: "Failed"
    StageVisualState.SKIPPED -> state.stages.firstOrNull { it.stage == stage }?.message ?: "Skipped"
    StageVisualState.UNAVAILABLE -> when (stage) {
        WifiAutoAuditStage.WPS_PIXIE -> "Target does not advertise WPS"
        else -> "Unavailable"
    }
    StageVisualState.DISABLED -> "Disabled in Audit setup"
    StageVisualState.READY -> when (stage) {
        WifiAutoAuditStage.PMKID_CAPTURE -> "Ready · 60-second M1 PMKID capture"
        WifiAutoAuditStage.WPA_CRACKER -> "Ready after PMKID or handshake capture"
        WifiAutoAuditStage.EVIL_TWIN -> "Ready after earlier stages fail"
        else -> "Pending"
    }
}

private fun StageVisualState.icon() = when (this) {
    StageVisualState.SUCCEEDED -> Icons.Default.CheckCircle
    StageVisualState.PAUSED -> Icons.Default.PlayCircle
    StageVisualState.FAILED -> Icons.Default.ErrorOutline
    StageVisualState.SKIPPED -> Icons.Default.SkipNext
    StageVisualState.UNAVAILABLE -> Icons.Default.Lock
    StageVisualState.DISABLED -> Icons.Default.RadioButtonUnchecked
    StageVisualState.READY, StageVisualState.RUNNING, StageVisualState.PAUSED ->
        Icons.Default.RadioButtonUnchecked
}

@Composable
private fun StageVisualState.color(): androidx.compose.ui.graphics.Color = when (this) {
    StageVisualState.SUCCEEDED -> StatusGreen
    StageVisualState.RUNNING -> MaterialTheme.colorScheme.primary
    StageVisualState.PAUSED -> StatusAmber
    StageVisualState.FAILED -> StatusRed
    StageVisualState.READY -> MaterialTheme.colorScheme.primary
    StageVisualState.SKIPPED,
    StageVisualState.UNAVAILABLE,
    StageVisualState.DISABLED -> StatusNeutral
}

private fun StageVisualState.contentDescription(): String = when (this) {
    StageVisualState.SUCCEEDED -> "Stage succeeded"
    StageVisualState.RUNNING -> "Stage running"
    StageVisualState.PAUSED -> "Stage paused"
    StageVisualState.FAILED -> "Stage failed"
    StageVisualState.SKIPPED -> "Stage skipped"
    StageVisualState.UNAVAILABLE -> "Stage unavailable"
    StageVisualState.DISABLED -> "Stage disabled"
    StageVisualState.READY -> "Stage pending"
}

@Composable
private fun AuditResultCard(
    session: WifiAutoAuditSession,
    onExport: () -> Unit,
    canResume: Boolean,
    onResume: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Audit result",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Completed ${formatAutoAuditTimestamp(session.endedAt ?: session.startedAt)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }
                NetworkStatusBadge(text = session.statusLabel(), color = session.statusColor())
            }

            DetailRow("Target", session.ssid.ifBlank { "(hidden)" })
            DetailRow("BSSID", session.bssid, monospace = true)
            DetailRow("Channel", session.channel.toString(), monospace = true)
            DetailRow(
                label = "Duration",
                value = formatAutoAuditDuration(
                    (session.endedAt ?: session.startedAt) - session.startedAt,
                ),
                monospace = true,
            )
            session.resultSource?.let { source -> DetailRow("Result source", source) }
            session.message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (session.status == WifiAutoAuditSessionStatus.FAILED) {
                        StatusRed
                    } else {
                        NrOnSurfaceVariant
                    },
                )
            }

            if (session.resultPassword != null && session.resultSource != "Evil Twin") {
                CopyableValueRow(label = "Password", value = session.resultPassword)
            }
            session.resultPin?.let { CopyableValueRow(label = "WPS PIN", value = it) }
            EvilTwinCandidatesSection(session.evilTwinCandidates)

            DetailSectionTitle("Artifacts")
            session.captureName?.let { DetailRow("Capture file", it, monospace = true) }
            session.wordlistName.takeIf { it.isNotBlank() }?.let {
                DetailRow("Wordlist", it, monospace = true)
            }
            session.portalTemplateName?.let { DetailRow("Portal template", it, monospace = true) }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onExport) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export")
                }
                if (canResume) {
                    OutlinedButton(onClick = onResume) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resume")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
            modifier = Modifier.width(110.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            ),
            color = NrOnSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EvilTwinCandidatesSection(
    candidates: List<com.swp81x.nrsuite.core.audit.WifiAutoAuditPasswordCandidate>,
) {
    if (candidates.isEmpty()) return
    DetailSectionTitle("Evil Twin password attempts")
    candidates.forEach { candidate ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = candidate.password,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (candidate.validated) StatusGreen else NrOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                candidate.status?.takeIf { it.isNotBlank() }?.let { status ->
                    Text(
                        text = "Validation: ${status.replace('_', ' ')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            NetworkStatusBadge(
                text = if (candidate.validated) "Validated" else "Not validated",
                color = if (candidate.validated) StatusGreen else StatusAmber,
            )
            CopyIconButton(
                value = candidate.password,
                contentDescription = "Copy Evil Twin password attempt",
            )
        }
    }
}

@Composable
private fun CopyIconButton(value: String, contentDescription: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    IconButton(
        onClick = { clipboard.copyWithToast(context, value, "Password copied") },
    ) {
        Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = contentDescription,
            tint = StatusGreen,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun CopyableValueRow(label: String, value: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = StatusGreen,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {
                clipboard.copyWithToast(context, value, "$label copied")
            },
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                tint = StatusGreen,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SessionsTab(
    sessions: List<WifiAutoAuditSession>,
    running: Boolean,
    onExport: (WifiAutoAuditSession) -> Unit,
    onResume: (String) -> Unit,
    onRequestDelete: (WifiAutoAuditSession) -> Unit,
    onRequestClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Audit sessions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onRequestClearAll,
                    enabled = sessions.isNotEmpty() && !running,
                ) {
                    Text("Clear all")
                }
            }
        }
        if (sessions.isEmpty()) {
            item {
                Text(
                    text = "No audit sessions yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        } else {
            items(sessions.take(50), key = { it.id }) { session ->
                AuditSessionCard(
                    session = session,
                    running = running,
                    onExport = { onExport(session) },
                    onResume = { onResume(session.id) },
                    onRequestDelete = { onRequestDelete(session) },
                )
            }
        }
        item { Spacer(Modifier.height(86.dp)) }
    }
}

@Composable
private fun AuditSessionCard(
    session: WifiAutoAuditSession,
    running: Boolean,
    onExport: () -> Unit,
    onResume: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    var expanded by rememberSaveable(session.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = session.ssid.ifBlank { session.bssid },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${session.bssid} · ch ${session.channel} · " +
                            formatAutoAuditTimestamp(session.startedAt),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NetworkStatusBadge(text = session.statusLabel(), color = session.statusColor())
                IconButton(onClick = onRequestDelete, enabled = !running) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete audit session",
                        tint = if (running) NrOnSurfaceVariant else StatusRed,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse session" else "Expand session",
                    tint = NrOnSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            NrAnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DetailSectionTitle("Target")
                    DetailRow("SSID", session.ssid.ifBlank { "(hidden)" })
                    DetailRow("BSSID", session.bssid, monospace = true)
                    DetailRow("Channel", session.channel.toString(), monospace = true)
                    DetailRow("Security", session.targetSecurity, monospace = true)

                    DetailSectionTitle("Outcome")
                    DetailRow("Status", session.statusLabel())
                    DetailRow(
                        label = "Duration",
                        value = formatAutoAuditDuration(
                            (session.endedAt ?: session.startedAt) - session.startedAt,
                        ),
                        monospace = true,
                    )
                    session.resultSource?.let { DetailRow("Result source", it) }
                    session.message?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (session.status == WifiAutoAuditSessionStatus.FAILED) {
                                StatusRed
                            } else {
                                NrOnSurfaceVariant
                            },
                        )
                    }
                    if (session.resultPassword != null && session.resultSource != "Evil Twin") {
                        CopyableValueRow(label = "Password", value = session.resultPassword)
                    }
                    session.resultPin?.let {
                        CopyableValueRow(label = "WPS PIN", value = it)
                    }
                    EvilTwinCandidatesSection(session.evilTwinCandidates)

                    DetailSectionTitle("Artifacts")
                    session.wordlistName.takeIf { it.isNotBlank() }?.let {
                        DetailRow("Wordlist", it, monospace = true)
                    }
                    session.portalTemplateName?.let {
                        DetailRow("Portal template", it, monospace = true)
                    }
                    session.captureName?.let {
                        DetailRow("Capture file", it, monospace = true)
                    }

                    DetailSectionTitle("Timeline")
                    session.stages.forEach { record ->
                        SessionTimelineRow(
                            stage = record.stage,
                            status = record.status,
                            startedAt = record.startedAt,
                            endedAt = record.endedAt,
                            message = record.message,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onExport) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        if (!running && session.status != WifiAutoAuditSessionStatus.COMPLETED) {
                            OutlinedButton(onClick = onResume) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Resume")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionTimelineRow(
    stage: WifiAutoAuditStage,
    status: WifiAutoAuditStageStatus,
    startedAt: Long?,
    endedAt: Long?,
    message: String?,
) {
    val visual = when (status) {
        WifiAutoAuditStageStatus.SUCCEEDED -> StageVisualState.SUCCEEDED
        WifiAutoAuditStageStatus.RUNNING -> StageVisualState.RUNNING
        WifiAutoAuditStageStatus.FAILED,
        WifiAutoAuditStageStatus.TIMED_OUT -> StageVisualState.FAILED
        WifiAutoAuditStageStatus.SKIPPED,
        WifiAutoAuditStageStatus.CANCELLED -> StageVisualState.SKIPPED
        WifiAutoAuditStageStatus.PENDING -> StageVisualState.READY
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StageStatusIcon(visual)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stage.displayLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurface,
            )
            val detail = buildList {
                add(status.name.lowercase().replace('_', ' '))
                if (startedAt != null && endedAt != null) {
                    add(formatAutoAuditDuration(endedAt - startedAt))
                }
                message?.takeIf { it.isNotBlank() }?.let(::add)
            }.joinToString(" · ")
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = NrOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun shareAutoAuditSession(context: Context, session: WifiAutoAuditSession) {
    val title = "NRSuite WiFi Auto Audit · ${session.ssid.ifBlank { session.bssid }}"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, session.toAuditReportText())
    }
    context.startActivity(Intent.createChooser(intent, "Export audit report"))
}

private fun WifiAutoAuditSession.statusLabel(): String = when (status) {
    WifiAutoAuditSessionStatus.COMPLETED -> "Complete"
    WifiAutoAuditSessionStatus.RUNNING -> "Running"
    WifiAutoAuditSessionStatus.STOPPED -> "Stopped"
    WifiAutoAuditSessionStatus.FAILED -> "Failed"
}

@Composable
private fun WifiAutoAuditSession.statusColor(): androidx.compose.ui.graphics.Color = when (status) {
    WifiAutoAuditSessionStatus.COMPLETED -> StatusGreen
    WifiAutoAuditSessionStatus.RUNNING -> StatusGreen
    WifiAutoAuditSessionStatus.STOPPED -> StatusNeutral
    WifiAutoAuditSessionStatus.FAILED -> StatusRed
}

private fun formatAutoAuditElapsed(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    return String.format(java.util.Locale.US, "%02d:%02d", totalSeconds / 60L, totalSeconds % 60L)
}

private fun formatAutoAuditDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    return when {
        totalSeconds >= 60L -> "${totalSeconds / 60L}m ${totalSeconds % 60L}s"
        else -> "${totalSeconds}s"
    }
}

private fun formatAutoAuditTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
        .format(java.util.Date(timestamp))
}

private fun formatAutoAuditBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatAutoAuditCount(value: Long): String = String.format(java.util.Locale.US, "%,d", value)

private fun formatAutoAuditEta(seconds: Long?): String {
    if (seconds == null || seconds < 0L) return "—"
    return formatAutoAuditDuration(seconds * 1000L)
}
