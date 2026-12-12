package com.swp81x.nrsuite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayCircle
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.SavedItemDropdown
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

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
    onClearSessions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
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
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(1.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(
                            text = "WiFi Auto Audit",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = "Authorized handshake capture and cracking workflow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onScan, enabled = !state.scanning && !state.running) {
                        Text(if (state.scanning) "Scanning…" else "Scan")
                    }
                }
                if (state.scanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                SavedItemDropdown(
                    label = "Target",
                    selectedName = state.target?.bssid,
                    selectedDisplayName = state.target?.let { target ->
                        "${target.ssid.ifBlank { "(hidden)" }} · ${target.bssid}"
                    } ?: "Select a target",
                    names = networks.map { it.bssid },
                    enabled = !state.running,
                    sortNames = false,
                    itemLabel = { bssid ->
                        networks.firstOrNull { it.bssid == bssid }?.let { target ->
                            "${target.ssid.ifBlank { "(hidden)" }} · ch ${target.channel} · ${target.rssi} dBm"
                        } ?: bssid
                    },
                    onSelect = { bssid ->
                        onSelectTarget(networks.firstOrNull { it.bssid == bssid })
                    },
                )
                state.target?.let { target ->
                    Text(
                        text = "Target: ${target.bssid} · channel ${target.channel}" +
                            if (target.wps) " · WPS" else "",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }

                Text(
                    text = "Stage plan",
                    style = MaterialTheme.typography.labelMedium,
                    color = NrOnSurfaceVariant,
                )
                PlanRow(
                    label = "WPS Pixie",
                    detail = "Phase 2",
                    enabled = false,
                )
                PlanRow(
                    label = "PMKID capture",
                    detail = "Firmware support required",
                    enabled = false,
                )
                PlanRow(
                    label = "4-way handshake capture",
                    detail = "Required",
                    enabled = true,
                )
                PlanRow(
                    label = "Evil Twin fallback",
                    detail = "Phase 2",
                    enabled = false,
                )
                PlanRow(
                    label = "WPA/WPA2 Cracker",
                    detail = "Uses selected wordlist",
                    enabled = true,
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
                NrAnimatedVisibility(visible = advancedExpanded) {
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
                        onClick = onStart,
                        enabled = state.target != null && state.wordlist != null && !state.scanning,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = state.currentStage?.label ?: "Finishing…",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = formatAutoAuditElapsed(state.elapsedMs),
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
                                    text = "Skip",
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
            }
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
                        AutoAuditSessionRow(session)
                    }
                }
            }
        }
        Spacer(Modifier.height(70.dp))
    }
}

@Composable
private fun PlanRow(label: String, detail: String, enabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (enabled) "✓" else "○",
            color = if (enabled) StatusGreen else StatusNeutral,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) NrOnSurface else NrOnSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) StatusGreen else StatusAmber,
        )
    }
}

@Composable
private fun AutoAuditSessionRow(session: WifiAutoAuditSession) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
                text = "${session.wordlistName} · " +
                    session.stages.joinToString(" · ") { record ->
                        "${record.stage.label}: ${record.status.name.lowercase()}"
                    },
                style = MaterialTheme.typography.labelSmall,
                color = NrOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        NetworkStatusBadge(
            text = when (session.status) {
                WifiAutoAuditSessionStatus.COMPLETED -> "Complete"
                WifiAutoAuditSessionStatus.RUNNING -> "Running"
                WifiAutoAuditSessionStatus.STOPPED -> "Stopped"
                WifiAutoAuditSessionStatus.FAILED -> "Failed"
            },
            color = when (session.status) {
                WifiAutoAuditSessionStatus.COMPLETED -> StatusGreen
                WifiAutoAuditSessionStatus.RUNNING -> StatusGreen
                WifiAutoAuditSessionStatus.STOPPED -> StatusNeutral
                WifiAutoAuditSessionStatus.FAILED -> StatusRed
            },
        )
    }
}

private fun formatAutoAuditElapsed(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000L
    return String.format(
        java.util.Locale.US,
        "%02d:%02d",
        totalSeconds / 60L,
        totalSeconds % 60L,
    )
}

private fun formatAutoAuditBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}
