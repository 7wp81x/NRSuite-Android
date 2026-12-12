package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageStatus
import com.swp81x.nrsuite.core.audit.toAuditReportText
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.SavedItemDropdown
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

private enum class AutoAuditPlanState {
    AVAILABLE,
    UNAVAILABLE,
    RUNNING,
    SUCCEEDED,
    FAILED,
    SKIPPED,
}

@Composable
internal fun WifiAutoAuditScreen(
    state: WifiAutoAuditUiState,
    networks: List<NetworkTarget>,
    managedWordlists: List<ManagedWordlist>,
    onScan: () -> Unit,
    onSelectTarget: (NetworkTarget?) -> Unit,
    onSelectWordlist: (ManagedWordlist?) -> Unit,
    onCaptureTimeoutChange: (Int) -> Unit,
    onRefreshWordlists: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onResumeSession: (String) -> Unit,
    onClearSessions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var timeoutText by rememberSaveable {
        mutableStateOf(state.captureTimeoutSeconds.toString())
    }
    var selectedWordlistUri by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.captureTimeoutSeconds) {
        if (timeoutText.toIntOrNull() != state.captureTimeoutSeconds) {
            timeoutText = state.captureTimeoutSeconds.toString()
        }
    }
    LaunchedEffect(Unit) { onRefreshWordlists() }
    LaunchedEffect(state.running) {
        if (state.running) targetExpanded = false
    }

    Column(
        modifier = modifier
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
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                            text = "Authorized single-target capture and offline crack.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.running) { targetExpanded = !targetExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Target network",
                            style = MaterialTheme.typography.labelLarge,
                            color = NrOnSurface,
                        )
                        Text(
                            text = when {
                                state.running -> state.target?.ssid?.ifBlank { state.target?.bssid.orEmpty() }
                                    ?: "Audit running"
                                state.scanning -> "Scanning nearby networks…"
                                state.target != null -> {
                                    "${state.target.ssid.ifBlank { "(hidden)" }} · " +
                                        "${state.target.bssid} · ch ${state.target.channel}"
                                }
                                else -> "Scan and select an access point"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = if (state.target != null && !state.scanning) {
                                    FontFamily.Monospace
                                } else {
                                    FontFamily.Default
                                },
                            ),
                            color = NrOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = if (targetExpanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = if (targetExpanded) {
                            "Collapse target selection"
                        } else {
                            "Expand target selection"
                        },
                        tint = NrOnSurfaceVariant,
                    )
                }

                NrAnimatedVisibility(visible = targetExpanded && !state.running) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onScan,
                            enabled = !state.scanning,
                        ) {
                            ScanButtonContent(
                                scanning = state.scanning,
                                idleLabel = "Scan WiFi for targets",
                            )
                        }
                        if (state.scanning) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (networks.isNotEmpty()) {
                            Text(
                                text = "Nearby APs (${networks.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = NrOnSurfaceVariant,
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(networks, key = { it.bssid }) { target ->
                                    NetworkTargetRow(
                                        ssid = target.ssid,
                                        bssid = target.bssid,
                                        channel = target.channel,
                                        rssi = target.rssi,
                                        security = target.security,
                                        selected = state.target?.bssid.equals(
                                            target.bssid,
                                            ignoreCase = true,
                                        ),
                                        wps = target.wps,
                                        vendor = target.vendor,
                                        ouiWhitelisted = target.ouiWhitelisted,
                                        ouiBlacklisted = target.ouiBlacklisted,
                                        enabled = !state.scanning,
                                        onClick = { onSelectTarget(target) },
                                    )
                                }
                            }
                        } else if (!state.scanning) {
                            Text(
                                text = "No scan results yet. Run a scan to populate the target list.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                }

                Text(
                    text = "Stage plan",
                    style = MaterialTheme.typography.labelMedium,
                    color = NrOnSurfaceVariant,
                )
                PlanRow(
                    label = "WPS Pixie",
                    detail = if (state.target?.wps == true) {
                        "Pending hardware validation"
                    } else {
                        "Target does not advertise WPS"
                    },
                    state = state.planStateFor(
                        WifiAutoAuditStage.WPS_PIXIE,
                        AutoAuditPlanState.UNAVAILABLE,
                    ),
                )
                PlanRow(
                    label = "PMKID capture",
                    detail = "Firmware support required",
                    state = state.planStateFor(
                        WifiAutoAuditStage.PMKID_CAPTURE,
                        AutoAuditPlanState.UNAVAILABLE,
                    ),
                )
                PlanRow(
                    label = "4-way handshake capture",
                    detail = when {
                        state.target == null -> "Select a target"
                        state.wordlist == null -> "Select a wordlist"
                        else -> "Ready"
                    },
                    state = state.planStateFor(
                        WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                        if (state.target != null && state.wordlist != null) {
                            AutoAuditPlanState.AVAILABLE
                        } else {
                            AutoAuditPlanState.UNAVAILABLE
                        },
                    ),
                )
                PlanRow(
                    label = "Evil Twin fallback",
                    detail = "Optional · explicit confirmation required",
                    state = state.planStateFor(
                        WifiAutoAuditStage.EVIL_TWIN,
                        AutoAuditPlanState.UNAVAILABLE,
                    ),
                )
                PlanRow(
                    label = "WPA/WPA2 Cracker",
                    detail = if (state.wordlist == null) {
                        "Select a wordlist"
                    } else {
                        "Uses ${state.wordlist.name}"
                    },
                    state = state.planStateFor(
                        WifiAutoAuditStage.WPA_CRACKER,
                        if (state.target != null && state.wordlist != null) {
                            AutoAuditPlanState.AVAILABLE
                        } else {
                            AutoAuditPlanState.UNAVAILABLE
                        },
                    ),
                )

                SavedItemDropdown(
                    label = "Cracking wordlist",
                    selectedName = selectedWordlistUri,
                    selectedDisplayName = state.wordlist?.name ?: "Select a wordlist",
                    names = managedWordlists.map { it.uri },
                    enabled = !state.running,
                    sortNames = false,
                    itemLabel = { uri ->
                        managedWordlists.firstOrNull { it.uri == uri }?.name ?: uri
                    },
                    itemSupportingText = { uri ->
                        managedWordlists.firstOrNull { it.uri == uri }?.let {
                            formatAutoAuditBytes(it.sizeBytes)
                        }.orEmpty()
                    },
                    onSelect = { uri ->
                        selectedWordlistUri = uri
                        onSelectWordlist(managedWordlists.firstOrNull { it.uri == uri })
                    },
                )

                OutlinedButton(
                    onClick = { advancedExpanded = !advancedExpanded },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.running,
                ) {
                    Text(if (advancedExpanded) "Hide advanced options" else "Advanced options")
                    Icon(
                        imageVector = if (advancedExpanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = null,
                    )
                }
                NrAnimatedVisibility(visible = advancedExpanded && !state.running) {
                    OutlinedTextField(
                        value = timeoutText,
                        onValueChange = {
                            timeoutText = it.filter(Char::isDigit).take(3)
                            timeoutText.toIntOrNull()?.let(onCaptureTimeoutChange)
                        },
                        label = { Text("Handshake capture timeout (seconds)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                state.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                }
                if (!state.running) {
                    NrPrimaryButton(
                        text = "Start audit",
                        onClick = { confirmStart = true },
                        enabled = state.target != null && state.wordlist != null && !state.scanning,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.status.isNotBlank()) {
                        Text(
                            text = state.status,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (state.running) {
            AuditProgressCard(
                state = state,
                onPause = onPause,
                onResume = onResume,
                onSkip = onSkip,
                onStop = onStop,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Audit sessions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onClearSessions,
                        enabled = state.sessions.isNotEmpty() && !state.running,
                    ) {
                        Text("Clear")
                    }
                }
                if (state.sessions.isEmpty()) {
                    Text(
                        text = "No audit sessions yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                } else {
                    state.sessions.take(20).forEach { session ->
                        AutoAuditSessionRow(
                            session = session,
                            canResume = !state.running &&
                                session.status != WifiAutoAuditSessionStatus.COMPLETED,
                            onResume = { onResumeSession(session.id) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(70.dp))
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start authorized audit?") },
            text = {
                Text(
                    "Only continue if you own this network or have explicit permission to " +
                        "test it. The audit will send deauthentication frames, capture a " +
                        "handshake, and run the local wordlist cracker.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        onStart()
                    },
                ) {
                    Text("Start audit")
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
private fun AuditProgressCard(
    state: WifiAutoAuditUiState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.currentStage?.label ?: "Finishing…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Total ${formatAutoAuditElapsed(state.elapsedMs)} · " +
                            "Stage ${formatAutoAuditElapsed(state.stageElapsedMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }
                NetworkStatusBadge(
                    text = if (state.paused) "Paused" else "Running",
                    color = if (state.paused) StatusAmber else StatusGreen,
                )
            }
            Text(
                text = state.status,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            state.captureName?.let { capture ->
                Text(
                    text = "Capture: $capture",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.currentStage == WifiAutoAuditStage.WPA_CRACKER) {
                    if (state.paused) {
                        NrSecondaryButton(
                            text = "Resume",
                            onClick = onResume,
                            compact = true,
                        )
                    } else {
                        NrSecondaryButton(
                            text = "Pause",
                            onClick = onPause,
                            compact = true,
                        )
                    }
                }
                NrSecondaryButton(
                    text = when (state.currentStage) {
                        WifiAutoAuditStage.HANDSHAKE_CAPTURE -> "Skip capture"
                        WifiAutoAuditStage.WPA_CRACKER -> "Skip cracking"
                        else -> "Skip stage"
                    },
                    onClick = onSkip,
                    compact = true,
                )
                OutlinedButton(onClick = onStop) {
                    Text("Stop", color = StatusRed)
                }
            }
        }
    }
}

@Composable
private fun PlanRow(
    label: String,
    detail: String,
    state: AutoAuditPlanState,
) {
    val icon = when (state) {
        AutoAuditPlanState.SUCCEEDED -> Icons.Default.CheckCircle
        AutoAuditPlanState.RUNNING -> Icons.Default.PlayCircle
        AutoAuditPlanState.FAILED -> Icons.Default.ErrorOutline
        AutoAuditPlanState.UNAVAILABLE -> Icons.Default.Lock
        AutoAuditPlanState.AVAILABLE, AutoAuditPlanState.SKIPPED -> Icons.Default.RadioButtonUnchecked
    }
    val tint = when (state) {
        AutoAuditPlanState.SUCCEEDED -> StatusGreen
        AutoAuditPlanState.RUNNING -> MaterialTheme.colorScheme.primary
        AutoAuditPlanState.FAILED -> StatusRed
        AutoAuditPlanState.AVAILABLE -> MaterialTheme.colorScheme.primary
        AutoAuditPlanState.UNAVAILABLE, AutoAuditPlanState.SKIPPED -> StatusNeutral
    }
    val contentDescription = when (state) {
        AutoAuditPlanState.SUCCEEDED -> "$label succeeded"
        AutoAuditPlanState.RUNNING -> "$label running"
        AutoAuditPlanState.FAILED -> "$label failed"
        AutoAuditPlanState.UNAVAILABLE -> "$label unavailable"
        AutoAuditPlanState.AVAILABLE -> "$label available"
        AutoAuditPlanState.SKIPPED -> "$label skipped"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (state == AutoAuditPlanState.UNAVAILABLE) {
                NrOnSurfaceVariant
            } else {
                NrOnSurface
            },
            modifier = Modifier.weight(1f),
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = when (state) {
                AutoAuditPlanState.FAILED -> StatusRed
                AutoAuditPlanState.RUNNING, AutoAuditPlanState.SUCCEEDED -> StatusGreen
                AutoAuditPlanState.AVAILABLE -> MaterialTheme.colorScheme.primary
                AutoAuditPlanState.UNAVAILABLE, AutoAuditPlanState.SKIPPED -> StatusNeutral
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun WifiAutoAuditUiState.planStateFor(
    stage: WifiAutoAuditStage,
    fallback: AutoAuditPlanState,
): AutoAuditPlanState {
    if (currentStage != stage) return fallback
    return when (stageStatus) {
        WifiAutoAuditStageStatus.RUNNING -> AutoAuditPlanState.RUNNING
        WifiAutoAuditStageStatus.SUCCEEDED -> AutoAuditPlanState.SUCCEEDED
        WifiAutoAuditStageStatus.FAILED,
        WifiAutoAuditStageStatus.TIMED_OUT -> AutoAuditPlanState.FAILED
        WifiAutoAuditStageStatus.SKIPPED,
        WifiAutoAuditStageStatus.CANCELLED -> AutoAuditPlanState.SKIPPED
        WifiAutoAuditStageStatus.PENDING, null -> fallback
    }
}

@Composable
private fun AutoAuditSessionRow(
    session: WifiAutoAuditSession,
    canResume: Boolean,
    onResume: () -> Unit,
) {
    val context = LocalContext.current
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
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NetworkStatusBadge(
                    text = session.statusLabel(),
                    color = session.statusColor(),
                )
                Icon(
                    imageVector = if (expanded) {
                        Icons.Default.ExpandLess
                    } else {
                        Icons.Default.ExpandMore
                    },
                    contentDescription = if (expanded) {
                        "Collapse audit session"
                    } else {
                        "Expand audit session"
                    },
                    tint = NrOnSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            NrAnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Target: ${session.ssid.ifBlank { "(hidden)" }} · " +
                            "${session.bssid} · ch ${session.channel} · " +
                            "${session.targetSecurity}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = "Wordlist: ${session.wordlistName.ifBlank { "—" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    session.captureName?.let {
                        Text(
                            text = "Capture: $it",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    session.resultPassword?.let {
                        Text(
                            text = "Recovered password: $it",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = StatusGreen,
                        )
                    }
                    Text(
                        text = "Timeline",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    session.stages.forEach { record ->
                        SessionTimelineRow(record.stage, record.status, record.startedAt, record.endedAt, record.message)
                    }
                    session.message?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { shareAutoAuditSession(context, session) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        if (canResume) {
                            OutlinedButton(onClick = onResume) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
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
    val icon = when (status) {
        WifiAutoAuditStageStatus.SUCCEEDED -> Icons.Default.CheckCircle
        WifiAutoAuditStageStatus.RUNNING -> Icons.Default.PlayCircle
        WifiAutoAuditStageStatus.FAILED,
        WifiAutoAuditStageStatus.TIMED_OUT -> Icons.Default.ErrorOutline
        WifiAutoAuditStageStatus.SKIPPED,
        WifiAutoAuditStageStatus.CANCELLED,
        WifiAutoAuditStageStatus.PENDING -> Icons.Default.RadioButtonUnchecked
    }
    val tint = when (status) {
        WifiAutoAuditStageStatus.SUCCEEDED -> StatusGreen
        WifiAutoAuditStageStatus.RUNNING -> MaterialTheme.colorScheme.primary
        WifiAutoAuditStageStatus.FAILED,
        WifiAutoAuditStageStatus.TIMED_OUT -> StatusRed
        WifiAutoAuditStageStatus.SKIPPED,
        WifiAutoAuditStageStatus.CANCELLED,
        WifiAutoAuditStageStatus.PENDING -> StatusNeutral
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "${stage.label} ${status.name.lowercase()}",
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stage.label,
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
    return String.format(
        java.util.Locale.US,
        "%02d:%02d",
        totalSeconds / 60L,
        totalSeconds % 60L,
    )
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
