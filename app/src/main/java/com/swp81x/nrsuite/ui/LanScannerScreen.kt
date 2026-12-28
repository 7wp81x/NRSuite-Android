package com.swp81x.nrsuite.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.cancelLanScanImpl
import com.swp81x.nrsuite.clearLanScanHistoryImpl
import com.swp81x.nrsuite.clearLanScanResultImpl
import com.swp81x.nrsuite.core.lanscan.LanExportFormat
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanScanPlan
import com.swp81x.nrsuite.core.lanscan.LanScanProfile
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.LanScanUiState
import com.swp81x.nrsuite.core.lanscan.LanTopologyLayout
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.buildLanTopologyLayout
import com.swp81x.nrsuite.core.lanscan.lanServiceName
import com.swp81x.nrsuite.core.lanscan.resolveLanPorts
import com.swp81x.nrsuite.detectLanNetworkImpl
import com.swp81x.nrsuite.exportLanScanImpl
import com.swp81x.nrsuite.loadLanScanHistoryImpl
import com.swp81x.nrsuite.startLanScanImpl
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.updateLanScanConfigImpl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun LanScannerRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.lanScanState.collectAsState()
    val jsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportLanScanImpl(uri, LanExportFormat.JSON)
    }
    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) viewModel.exportLanScanImpl(uri, LanExportFormat.CSV)
    }
    LaunchedEffect(Unit) {
        viewModel.loadLanScanHistoryImpl()
        viewModel.detectLanNetworkImpl()
    }

    LanScannerScreen(
        state = state,
        onSubnetChange = { viewModel.updateLanScanConfigImpl(subnetCidr = it) },
        onProfileChange = { viewModel.updateLanScanConfigImpl(profile = it) },
        onCustomPortsChange = { viewModel.updateLanScanConfigImpl(customPortsInput = it) },
        onTimeoutChange = { viewModel.updateLanScanConfigImpl(timeoutMs = it) },
        onDetectNetwork = viewModel::detectLanNetworkImpl,
        onStart = viewModel::startLanScanImpl,
        onCancel = viewModel::cancelLanScanImpl,
        onClearHistory = viewModel::clearLanScanHistoryImpl,
        onClearResult = viewModel::clearLanScanResultImpl,
        onExportJson = {
            val stamp = exportTimestamp(state.startedAtMs)
            jsonLauncher.launch("nrsuite-lan-scan-$stamp.json")
        },
        onExportCsv = {
            val stamp = exportTimestamp(state.startedAtMs)
            csvLauncher.launch("nrsuite-lan-scan-$stamp.csv")
        },
        modifier = modifier,
    )
}

@Composable
internal fun LanScannerScreen(
    state: LanScanUiState,
    onSubnetChange: (String) -> Unit,
    onProfileChange: (LanScanProfile) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onDetectNetwork: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onClearHistory: () -> Unit,
    onClearResult: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAuthorizedConfirm by rememberSaveable { mutableStateOf(false) }
    var settingsExpanded by rememberSaveable { mutableStateOf(false) }
    val planResult = remember(state.subnetCidr, state.profile, state.customPortsInput, state.timeoutMs) {
        buildLanScanPlan(
            subnetCidr = state.subnetCidr,
            profile = state.profile,
            customPortsInput = state.customPortsInput,
            timeoutMs = state.timeoutMs,
        )
    }
    val plan = planResult.plan

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                LanScanSetupCard(
                    state = state,
                    plan = plan,
                    planError = planResult.error,
                    expanded = settingsExpanded,
                    onToggleExpanded = { settingsExpanded = !settingsExpanded },
                    onSubnetChange = onSubnetChange,
                    onProfileChange = onProfileChange,
                    onCustomPortsChange = onCustomPortsChange,
                    onTimeoutChange = onTimeoutChange,
                    onDetectNetwork = onDetectNetwork,
                )
            }

            if (state.running || state.activeResult != null || state.error.isNotBlank()) {
                item { ScanProgressCard(state = state) }
            }

            if (state.hosts.isNotEmpty() ||
                (state.activeResult != null && (state.gatewayIp.isNotBlank() || state.phoneIp.isNotBlank()))
            ) {
                item {
                    val liveResult = remember(
                        state.activeResult?.id,
                        state.hosts,
                        state.phoneIp,
                        state.gatewayIp,
                        state.subnetCidr,
                    ) {
                        state.activeResult ?: LanScanResult(
                            id = "live",
                            subnetCidr = state.subnetCidr,
                            phoneIp = state.phoneIp,
                            gatewayIp = state.gatewayIp,
                            startedAtMs = state.startedAtMs,
                            finishedAtMs = state.finishedAtMs,
                            totalHosts = state.totalHosts,
                            totalProbes = state.totalProbes,
                            completedProbes = state.completedProbes,
                            hosts = state.hosts,
                            cancelled = state.cancelled,
                            error = state.error,
                        )
                    }
                    LanTopologyCard(result = liveResult)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Discovered hosts (${state.hosts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.openPortCount > 0) {
                        Text(
                            text = "${state.openPortCount} open port${if (state.openPortCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }

            if (state.hosts.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = if (state.running) {
                                "Scanning the subnet. Hosts appear as soon as they respond to a probe."
                            } else {
                                "No hosts discovered yet. Try the Common port profile or a longer timeout."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(state.hosts, key = { it.ip }) { host ->
                    LanHostCard(host)
                }
            }

            if (!state.running && state.activeResult != null) {
                item {
                    ExportScanCard(
                        enabled = state.activeResult.hosts.isNotEmpty(),
                        onExportJson = onExportJson,
                        onExportCsv = onExportCsv,
                        onClearResult = onClearResult,
                    )
                }
            }

            if (state.history.isNotEmpty()) {
                item {
                    ScanHistoryCard(
                        history = state.history.take(5),
                        totalCount = state.history.size,
                        onClear = onClearHistory,
                    )
                }
            }
        }

        ModuleActionFab(
            onClick = {
                if (state.running) {
                    onCancel()
                } else if (plan != null) {
                    settingsExpanded = false
                    showAuthorizedConfirm = true
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            enabled = state.running || plan != null,
            statusAction = if (state.running) NrStatusAction.STOP else NrStatusAction.START,
        ) {
            Icon(
                imageVector = if (state.running) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (state.running) "Stop LAN scan" else "Start LAN scan",
            )
        }
    }

    if (showAuthorizedConfirm) {
        AlertDialog(
            onDismissRequest = { showAuthorizedConfirm = false },
            title = { Text("Start LAN scan?") },
            text = {
                Text(
                    "This sends TCP connect probes to ${plan?.subnet?.cidr ?: state.subnetCidr} " +
                        "(${plan?.totalProbes ?: 0} probes at up to ${plan?.rateLimitPerSecond ?: 200}/sec).\n\n" +
                        "Only scan networks and devices you own or are explicitly authorized to test. " +
                        "No raw sockets, SYN scanning, credential guessing, or automatic exploitation.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAuthorizedConfirm = false
                        onStart()
                    },
                ) { Text("Start scan") }
            },
            dismissButton = {
                TextButton(onClick = { showAuthorizedConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun LanScanSetupCard(
    state: LanScanUiState,
    plan: LanScanPlan?,
    planError: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSubnetChange: (String) -> Unit,
    onProfileChange: (LanScanProfile) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onDetectNetwork: () -> Unit,
) {
    val resolvedPorts = remember(state.profile, state.customPortsInput) {
        resolveLanPorts(state.profile, state.customPortsInput)
    }
    val headerSummary = when {
        plan != null -> "${plan.subnet.cidr} · ${state.profile.label} · ${plan.totalProbes} probes"
        planError.isNotBlank() -> planError
        else -> "Configure target network and ports"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Router,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Scan setup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = headerSummary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (plan == null && planError.isNotBlank()) StatusAmber else NrOnSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleExpanded) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse scan setup" else "Expand scan setup",
                    )
                }
            }

            if (expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when {
                            state.phoneIp.isNotBlank() -> "Phone ${state.phoneIp}" +
                                state.gatewayIp.takeIf { it.isNotBlank() }?.let { " · Gateway $it" }.orEmpty()
                            else -> "No active Wi-Fi/Ethernet IPv4 LAN detected"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = state.subnetCidr,
                        onValueChange = onSubnetChange,
                        label = { Text("Subnet (CIDR)") },
                        placeholder = { Text("192.168.1.0/24") },
                        singleLine = true,
                        enabled = !state.running,
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = {
                            Text(
                                if (plan != null) {
                                    "${plan.subnet.hostCount} addresses · max 1024 hosts per scan"
                                } else {
                                    planError.ifBlank { "Enter a local IPv4 subnet." }
                                },
                            )
                        },
                        isError = plan == null && state.subnetCidr.isNotBlank(),
                    )

                    if (state.detectedSubnetCidr.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Detected: ${state.detectedSubnetCidr}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = NrOnSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            NrQuietButton(
                                text = "Use detected",
                                onClick = { onSubnetChange(state.detectedSubnetCidr) },
                                enabled = !state.running && state.subnetCidr != state.detectedSubnetCidr,
                            )
                            NrQuietButton(
                                text = "Refresh",
                                onClick = onDetectNetwork,
                                enabled = !state.running,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDetectNetwork,
                            enabled = !state.running,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Detect my LAN")
                        }
                    }

                    if (state.networkNotice.isNotBlank()) {
                        Text(
                            text = state.networkNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }

                    Text("Port profile", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LanScanProfile.entries.forEach { profile ->
                            NrFilterChip(
                                selected = state.profile == profile,
                                onClick = { onProfileChange(profile) },
                                label = profile.label,
                                enabled = !state.running,
                            )
                        }
                    }
                    if (state.profile == LanScanProfile.CUSTOM) {
                        OutlinedTextField(
                            value = state.customPortsInput,
                            onValueChange = onCustomPortsChange,
                            label = { Text("Ports / ranges") },
                            placeholder = { Text("22,80,443,8000-8010") },
                            singleLine = true,
                            enabled = !state.running,
                            modifier = Modifier.fillMaxWidth(),
                            isError = resolvedPorts == null,
                            supportingText = {
                                Text(
                                    if (resolvedPorts != null) {
                                        "${resolvedPorts.size} unique TCP port${if (resolvedPorts.size == 1) "" else "s"}"
                                    } else {
                                        "Enter comma-separated ports or inclusive ranges (1-65535, max 128)."
                                    },
                                )
                            },
                        )
                    } else {
                        val ports = resolveLanPorts(state.profile, state.customPortsInput).orEmpty()
                        Text(
                            text = ports.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                    }

                    Text("Per-connect timeout", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(250, 400, 800).forEach { timeout ->
                            NrFilterChip(
                                selected = state.timeoutMs == timeout,
                                onClick = { onTimeoutChange(timeout) },
                                label = "${timeout}ms",
                                enabled = !state.running,
                            )
                        }
                    }
                    Text(
                        text = "TCP connect probes only · up to 64 concurrent · " +
                            "global rate limit 200 probes/sec · no raw sockets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    if (plan != null) {
                        Text(
                            text = "${plan.hosts.size} host${if (plan.hosts.size == 1) "" else "s"} × " +
                                "${plan.ports.size} port${if (plan.ports.size == 1) "" else "s"} = " +
                                "${plan.totalProbes} probes",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurface,
                        )
                    } else if (planError.isNotBlank()) {
                        Text(
                            text = planError,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanProgressCard(state: LanScanUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = state.statusMessage.ifBlank {
                        if (state.running) "Scanning…" else "Scan finished"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        state.error.isNotBlank() -> StatusRed
                        state.cancelled -> StatusAmber
                        else -> NrOnSurface
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            LinearProgressIndicator(
                progress = { state.progressFraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LanMetric("HOSTS", state.hosts.size.toString(), Modifier.weight(1f))
                LanMetric("OPEN PORTS", state.openPortCount.toString(), Modifier.weight(1f))
                LanMetric("PROBES", "${state.completedProbes}/${state.totalProbes}", Modifier.weight(1f))
            }
            if (state.error.isNotBlank()) {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            } else if (state.cancelled) {
                Text(
                    text = "Scan stopped before every probe completed; partial results are shown below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
        }
    }
}

@Composable
private fun LanMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(NrSurfaceVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NrOnSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LanHostCard(host: LanHostResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = host.ip,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (host.isGateway) {
                    HostBadge("GATEWAY", StatusAmber)
                    Spacer(Modifier.width(5.dp))
                }
                HostBadge(host.role.label.uppercase(Locale.US), StatusInfo)
            }
            if (host.hostname.isNotBlank()) {
                Text(
                    text = host.hostname,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            if (host.openPorts.isEmpty()) {
                Text(
                    text = "Host responded, but none of the probed ports are open.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                Text(
                    text = host.openPorts.joinToString(" · ") { port ->
                        "$port ${lanServiceName(port)}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = StatusGreen,
                )
            }
            host.latencyMs?.let { latency ->
                Text(
                    text = "RTT ${latency}ms",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HostBadge(label: String, color: Color) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .border(0.5.dp, color.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

@Composable
private fun LanTopologyCard(result: LanScanResult) {
    val layout = remember(result.id, result.hosts, result.gatewayIp, result.phoneIp) {
        buildLanTopologyLayout(result, maxHosts = 20)
    }
    var dialogExpanded by rememberSaveable(result.id) { mutableStateOf(false) }
    val note = "Phone → gateway → discovered hosts. Edges are logical subnet/gateway links, " +
        "not claimed physical L2 topology."

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Logical topology",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { dialogExpanded = true }) {
                    Text("Expand")
                }
            }
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            LanTopologyCanvas(
                layout = layout,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(NrSurfaceVariant.copy(alpha = 0.42f), RoundedCornerShape(10.dp)),
            )
            if (layout.hiddenHostCount > 0) {
                Text(
                    text = "+${layout.hiddenHostCount} more host${if (layout.hiddenHostCount == 1) "" else "s"} " +
                        "not shown in the graph.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }

    if (dialogExpanded) {
        Dialog(
            onDismissRequest = { dialogExpanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                color = NrSurface,
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Logical topology",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { dialogExpanded = false }) {
                            Text("Close")
                        }
                    }
                    Text(
                        text = "${result.subnetCidr} · Phone ${result.phoneIp.ifBlank { "—" }} · " +
                            "Gateway ${result.gatewayIp.ifBlank { "—" }}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    LanTopologyCanvas(
                        layout = layout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(520.dp)
                            .background(NrSurfaceVariant.copy(alpha = 0.42f), RoundedCornerShape(12.dp)),
                    )
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    if (layout.hiddenHostCount > 0) {
                        Text(
                            text = "+${layout.hiddenHostCount} more host${if (layout.hiddenHostCount == 1) "" else "s"} " +
                                "not shown in the graph.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanTopologyCanvas(
    layout: LanTopologyLayout,
    modifier: Modifier = Modifier,
) {
    val outline = NrOutline
    val labelColor = NrOnSurfaceVariant
    val hostColor = StatusGreen
    val gatewayColor = StatusAmber
    val phoneColor = StatusInfo
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }

    Canvas(modifier = modifier) {
        val nodeById = layout.nodes.associateBy { it.id }
        val scale = (size.height / 300.dp.toPx()).coerceIn(1f, 1.8f)
        layout.edges.forEach { edge ->
            val from = nodeById[edge.fromId] ?: return@forEach
            val to = nodeById[edge.toId] ?: return@forEach
            drawLine(
                color = outline.copy(alpha = 0.75f),
                start = Offset(from.x * size.width, from.y * size.height),
                end = Offset(to.x * size.width, to.y * size.height),
                strokeWidth = 1.5.dp.toPx() * scale,
            )
        }
        layout.nodes.forEach { node ->
            val center = Offset(node.x * size.width, node.y * size.height)
            val color = when {
                node.isPhone -> phoneColor
                node.isGateway -> gatewayColor
                else -> hostColor
            }
            val radius = (if (node.isPhone || node.isGateway) 8.dp.toPx() else 6.dp.toPx()) * scale
            drawCircle(
                color = color.copy(alpha = 0.20f),
                radius = radius * 2.2f,
                center = center,
            )
            drawCircle(color = color, radius = radius, center = center)

            val labelX = center.x.coerceIn(38.dp.toPx(), size.width - 38.dp.toPx())
            val labelY = (center.y + radius + 12.dp.toPx() * scale)
                .coerceAtMost(size.height - 20.dp.toPx() * scale)
            paint.textSize = 10.dp.toPx() * scale.coerceAtMost(1.5f)
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.color = labelColor.toArgb()
            drawContext.canvas.nativeCanvas.drawText(node.label, labelX, labelY, paint)
            paint.textSize = 8.5.dp.toPx() * scale.coerceAtMost(1.4f)
            paint.typeface = Typeface.DEFAULT
            paint.color = labelColor.copy(alpha = 0.85f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                node.subtitle.take(20),
                labelX,
                (labelY + 11.dp.toPx() * scale).coerceAtMost(size.height - 3.dp.toPx()),
                paint,
            )
        }
    }
}

@Composable
private fun ExportScanCard(
    enabled: Boolean,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onClearResult: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Export current result",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) { Text("Export JSON") }
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                ) { Text("Export CSV") }
            }
            if (!enabled) {
                Text(
                    text = "No discovered hosts were found in this scan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            TextButton(onClick = onClearResult) {
                Text("Clear current result")
            }
        }
    }
}

@Composable
private fun ScanHistoryCard(
    history: List<LanScanResult>,
    totalCount: Int,
    onClear: () -> Unit,
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Recent scans" +
                        if (totalCount > history.size) " (latest ${history.size} of $totalCount)" else "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear) {
                    Text("Clear")
                }
            }
            history.forEach { scan ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NrSurfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = scan.subnetCidr.ifBlank { "Unknown subnet" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatter.format(Date(scan.finishedAtMs.takeIf { it > 0L } ?: scan.startedAtMs)),
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${scan.hostCount} host${if (scan.hostCount == 1) "" else "s"} · " +
                            "${scan.openPortCount} open port${if (scan.openPortCount == 1) "" else "s"}" +
                            if (scan.cancelled) " · cancelled" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (scan.cancelled) StatusAmber else NrOnSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun exportTimestamp(epochMs: Long): String {
    val stamp = if (epochMs > 0L) epochMs else System.currentTimeMillis()
    return SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(stamp))
}
