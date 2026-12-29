package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.cancelLanScanImpl
import com.swp81x.nrsuite.clearLanScanHistoryImpl
import com.swp81x.nrsuite.clearLanScanResultImpl
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_DEFAULT_MAX_HOPS
import com.swp81x.nrsuite.core.lanscan.LanExportFormat
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanRouteClass
import com.swp81x.nrsuite.core.lanscan.LanScanMode
import com.swp81x.nrsuite.core.lanscan.LanScanPlan
import com.swp81x.nrsuite.core.lanscan.LanScanProfile
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.LanScanUiState
import com.swp81x.nrsuite.core.lanscan.LanTargetGroup
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.exportLanScanCsv
import com.swp81x.nrsuite.core.lanscan.exportLanScanJson
import com.swp81x.nrsuite.core.lanscan.formatLanScanDuration
import com.swp81x.nrsuite.core.lanscan.resolveLanPorts
import com.swp81x.nrsuite.detectLanNetworkImpl
import com.swp81x.nrsuite.loadLanScanHistoryImpl
import com.swp81x.nrsuite.startLanScanImpl
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.updateLanScanConfigImpl
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private sealed interface LanHostListItem {
    data class GroupHeader(
        val group: LanTargetGroup,
        val visibleCount: Int,
        val totalCount: Int,
        val openPortCount: Int,
        val expanded: Boolean,
    ) : LanHostListItem

    data class Host(val host: LanHostResult) : LanHostListItem
}

private data class LanHostSection(
    val group: LanTargetGroup,
    val hosts: List<LanHostResult>,
)

@Composable
internal fun LanScannerRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.lanScanState.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.loadLanScanHistoryImpl()
        viewModel.detectLanNetworkImpl()
    }

    LanScannerScreen(
        state = state,
        onModeChange = { viewModel.updateLanScanConfigImpl(scanMode = it) },
        onTargetsChange = { viewModel.updateLanScanConfigImpl(subnetCidr = it) },
        onProfileChange = { viewModel.updateLanScanConfigImpl(profile = it) },
        onCustomPortsChange = { viewModel.updateLanScanConfigImpl(customPortsInput = it) },
        onTimeoutChange = { viewModel.updateLanScanConfigImpl(timeoutMs = it) },
        onDiscoveryFirstChange = { viewModel.updateLanScanConfigImpl(discoveryFirst = it) },
        onOnlyHostsWithOpenPortsChange = { enabled ->
            viewModel.updateLanScanConfigImpl(
                onlyHostsWithOpenPorts = enabled,
                requiredPortsInput = if (enabled) "" else null,
            )
        },
        onRequiredPortsChange = { viewModel.updateLanScanConfigImpl(requiredPortsInput = it) },
        onDetectNetwork = viewModel::detectLanNetworkImpl,
        onStart = viewModel::startLanScanImpl,
        onCancel = viewModel::cancelLanScanImpl,
        onClearHistory = viewModel::clearLanScanHistoryImpl,
        onClearResult = viewModel::clearLanScanResultImpl,
        onShareJson = {
            state.activeResult?.let { shareLanScanResult(context, it, LanExportFormat.JSON) }
        },
        onShareCsv = {
            state.activeResult?.let { shareLanScanResult(context, it, LanExportFormat.CSV) }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanScannerScreen(
    state: LanScanUiState,
    onModeChange: (LanScanMode) -> Unit,
    onTargetsChange: (String) -> Unit,
    onProfileChange: (LanScanProfile) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onDiscoveryFirstChange: (Boolean) -> Unit,
    onOnlyHostsWithOpenPortsChange: (Boolean) -> Unit,
    onRequiredPortsChange: (String) -> Unit,
    onDetectNetwork: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onClearHistory: () -> Unit,
    onClearResult: () -> Unit,
    onShareJson: () -> Unit,
    onShareCsv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAuthorizedConfirm by rememberSaveable { mutableStateOf(false) }
    var settingsExpanded by rememberSaveable { mutableStateOf(false) }
    var shareSheetVisible by rememberSaveable { mutableStateOf(false) }
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    var fullScreenTopology by rememberSaveable { mutableStateOf(false) }
    var topologyExpanded by rememberSaveable { mutableStateOf(true) }
    var selectedHostIp by rememberSaveable { mutableStateOf<String?>(null) }
    var topologyFilter by rememberSaveable { mutableStateOf(LanTopologyFilter.ALL) }
    var expandedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingHostScrollIp by remember { mutableStateOf<String?>(null) }
    var topologyFocusToken by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val customPortsFocusRequester = remember { FocusRequester() }
    val customPortsBringIntoView = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val routeMode = state.scanMode == LanScanMode.ROUTE_DISCOVERY
    val manualPlanResult = remember(
        state.subnetCidr,
        state.profile,
        state.customPortsInput,
        state.timeoutMs,
        state.discoveryFirst,
        state.detectedSubnetCidr,
        state.phoneIp,
        state.onlyHostsWithOpenPorts,
        state.requiredPortsInput,
    ) {
        buildLanScanPlan(
            subnetCidr = state.subnetCidr,
            profile = state.profile,
            customPortsInput = state.customPortsInput,
            timeoutMs = state.timeoutMs,
            discoveryFirst = state.discoveryFirst,
            localSubnetCidr = state.detectedSubnetCidr,
            networkAvailable = state.phoneIp.isNotBlank(),
            onlyHostsWithOpenPorts = state.onlyHostsWithOpenPorts,
            requiredPortsInput = state.requiredPortsInput,
        )
    }
    val routeConfigResult = remember(
        state.profile,
        state.customPortsInput,
        state.timeoutMs,
        state.discoveryFirst,
        state.onlyHostsWithOpenPorts,
        state.requiredPortsInput,
    ) {
        buildLanScanPlan(
            subnetCidr = "127.0.0.1",
            profile = state.profile,
            customPortsInput = state.customPortsInput,
            timeoutMs = state.timeoutMs,
            discoveryFirst = state.discoveryFirst,
            localSubnetCidr = state.detectedSubnetCidr,
            networkAvailable = state.phoneIp.isNotBlank(),
            onlyHostsWithOpenPorts = state.onlyHostsWithOpenPorts,
            requiredPortsInput = state.requiredPortsInput,
        )
    }
    val activePlan: LanScanPlan? = if (routeMode) null else manualPlanResult.plan
    val planError = if (routeMode) routeConfigResult.error else manualPlanResult.error
    val configReady = if (routeMode) routeConfigResult.plan != null else manualPlanResult.plan != null
    val filteredHosts = remember(state.hosts, topologyFilter) {
        filterLanHosts(state.hosts, topologyFilter)
    }
    val showGroupHeaders = state.targetGroups.size > 1
    val hostSections = remember(state.targetGroups, state.hosts, filteredHosts, topologyFilter) {
        if (state.targetGroups.size <= 1) {
            emptyList()
        } else {
            buildList {
                state.targetGroups.forEach { group ->
                    val matches = filteredHosts.filter { it.subnetGroupId == group.id }
                    if (topologyFilter == LanTopologyFilter.ALL || matches.isNotEmpty()) {
                        add(LanHostSection(group, matches))
                    }
                }
                val ungrouped = filteredHosts.filter { host ->
                    state.targetGroups.none { it.id == host.subnetGroupId }
                }
                if (ungrouped.isNotEmpty()) {
                    add(LanHostSection(LanTargetGroup("__ungrouped", "Other hosts"), ungrouped))
                }
            }
        }
    }
    val hostListItems = remember(
        showGroupHeaders,
        hostSections,
        filteredHosts,
        expandedGroupId,
        state.hosts,
    ) {
        buildList {
            if (!showGroupHeaders) {
                filteredHosts.forEach { add(LanHostListItem.Host(it)) }
            } else {
                hostSections.forEach { section ->
                    val allForGroup = state.hosts.filter { it.subnetGroupId == section.group.id }
                    add(
                        LanHostListItem.GroupHeader(
                            group = section.group,
                            visibleCount = section.hosts.size,
                            totalCount = allForGroup.size,
                            openPortCount = allForGroup.sumOf { it.openPorts.size },
                            expanded = expandedGroupId == section.group.id,
                        ),
                    )
                    if (expandedGroupId == section.group.id) {
                        section.hosts.forEach { add(LanHostListItem.Host(it)) }
                    }
                }
            }
        }
    }

    LaunchedEffect(state.running) {
        if (state.running) settingsExpanded = false
    }
    LaunchedEffect(state.scanMode) {
        selectedHostIp = null
        expandedGroupId = null
        pendingHostScrollIp = null
    }
    LaunchedEffect(state.activeResult?.id) {
        selectedHostIp = null
        expandedGroupId = null
        pendingHostScrollIp = null
    }
    LaunchedEffect(state.profile) {
        if (state.profile == LanScanProfile.CUSTOM) {
            focusManager.clearFocus()
            withFrameNanos { }
            runCatching { customPortsFocusRequester.requestFocus() }
            keyboardController?.show()
            delay(120)
            runCatching { customPortsBringIntoView.bringIntoView() }
        }
    }
    LaunchedEffect(topologyFilter, state.hosts) {
        val selected = selectedHostIp ?: return@LaunchedEffect
        if (filteredHosts.none { it.ip == selected }) {
            selectedHostIp = null
        }
    }
    LaunchedEffect(pendingHostScrollIp, hostListItems) {
        val pending = pendingHostScrollIp ?: return@LaunchedEffect
        val index = hostListItems.indexOfFirst { item ->
            item is LanHostListItem.Host && item.host.ip == pending
        }
        if (index >= 0) {
            listState.animateScrollToItem(index)
            pendingHostScrollIp = null
        }
    }

    val baseResult = remember(
        state.activeResult?.id,
        state.hosts,
        state.phoneIp,
        state.gatewayIp,
        state.subnetCidr,
        state.startedAtMs,
        state.finishedAtMs,
        state.totalHosts,
        state.totalProbes,
        state.completedProbes,
        state.cancelled,
        state.error,
        state.targetGroups,
        state.hiddenHostCount,
        state.routeHops,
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
            targetGroups = state.targetGroups,
            hiddenHostCount = state.hiddenHostCount,
            routeHops = state.routeHops,
        )
    }
    val filteredResult = remember(baseResult, topologyFilter) {
        baseResult.copy(hosts = filterLanHosts(baseResult.hosts, topologyFilter))
    }
    val showStatus = state.running || state.error.isNotBlank()
    val showTopology = state.hosts.isNotEmpty() || state.running ||
        state.activeResult != null || state.routeHops.isNotEmpty()
    val routePhase = state.running && routeMode && state.totalProbes == 0

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            LanScanSetupCard(
                state = state,
                plan = activePlan,
                planError = planError,
                routeMode = routeMode,
                expanded = settingsExpanded,
                customPortsFocusRequester = customPortsFocusRequester,
                customPortsBringIntoView = customPortsBringIntoView,
                onToggleExpanded = { settingsExpanded = !settingsExpanded },
                onTargetsChange = onTargetsChange,
                onProfileChange = onProfileChange,
                onCustomPortsChange = onCustomPortsChange,
                onTimeoutChange = onTimeoutChange,
                onDiscoveryFirstChange = onDiscoveryFirstChange,
                onOnlyHostsWithOpenPortsChange = onOnlyHostsWithOpenPortsChange,
                onRequiredPortsChange = onRequiredPortsChange,
                onDetectNetwork = onDetectNetwork,
                onModeChange = onModeChange,
            )

            if (showStatus) {
                Spacer(Modifier.height(6.dp))
                LanCompactStatusRow(state = state)
            }

            if (showTopology) {
                Spacer(Modifier.height(8.dp))
                LanTopologyCard(
                    result = filteredResult,
                    totalHostCount = state.hosts.size,
                    selectedHostIp = selectedHostIp,
                    expanded = topologyExpanded,
                    onToggleExpanded = { topologyExpanded = !topologyExpanded },
                    focusToken = topologyFocusToken,
                    onSelectHost = { ip ->
                        val next = if (selectedHostIp == ip) null else ip
                        selectedHostIp = next
                        if (next != null) {
                            val host = state.hosts.firstOrNull { it.ip == next }
                            if (showGroupHeaders && host != null) {
                                expandedGroupId = host.subnetGroupId
                            }
                            pendingHostScrollIp = next
                        }
                    },
                    onFullScreen = { fullScreenTopology = true },
                )
            }

            Spacer(Modifier.height(8.dp))
            LanHostsHeader(
                totalCount = state.hosts.size,
                visibleCount = filteredHosts.size,
                openPortCount = state.openPortCount,
                hiddenHostCount = state.hiddenHostCount,
                activeFilter = topologyFilter,
                filter = topologyFilter,
                shareEnabled = state.activeResult != null,
                onFilterChange = { topologyFilter = it },
                onShareClick = { shareSheetVisible = true },
            )
            Spacer(Modifier.height(4.dp))

            if (filteredHosts.isEmpty()) {
                LanEmptyHostsCard(
                    running = state.running,
                    routePhase = routePhase,
                    hasAnyHosts = state.hosts.isNotEmpty(),
                    filter = topologyFilter,
                    hiddenHostCount = state.hiddenHostCount,
                )
            }

            if (hostListItems.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    items(
                        items = hostListItems,
                        key = { item ->
                            when (item) {
                                is LanHostListItem.GroupHeader -> "group-${item.group.id}"
                                is LanHostListItem.Host -> "host-${item.host.ip}"
                            }
                        },
                    ) { item ->
                        when (item) {
                            is LanHostListItem.GroupHeader -> LanHostGroupHeader(
                                item = item,
                                onClick = {
                                    expandedGroupId = if (expandedGroupId == item.group.id) {
                                        null
                                    } else {
                                        item.group.id
                                    }
                                },
                            )
                            is LanHostListItem.Host -> LanHostRow(
                                host = item.host,
                                selected = item.host.ip == selectedHostIp,
                                onClick = {
                                    val next = if (selectedHostIp == item.host.ip) null else item.host.ip
                                    selectedHostIp = next
                                    if (next != null) {
                                        topologyExpanded = true
                                        topologyFocusToken += 1
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (state.history.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LanRecentScansCard(
                    history = state.history,
                    expanded = historyExpanded,
                    onToggleExpanded = { historyExpanded = !historyExpanded },
                    onClear = onClearHistory,
                )
            }
            Spacer(Modifier.height(86.dp))
        }

        ModuleActionFab(
            onClick = {
                if (state.running) {
                    onCancel()
                } else if (configReady) {
                    settingsExpanded = false
                    showAuthorizedConfirm = true
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            enabled = state.running || configReady,
            statusAction = if (state.running) NrStatusAction.STOP else NrStatusAction.START,
        ) {
            Icon(
                imageVector = if (state.running) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (state.running) "Stop LAN scan" else "Start LAN scan",
            )
        }
    }

    if (showAuthorizedConfirm) {
        val body = if (routeMode) {
            "This traces a route to Google (max $LAN_ROUTE_DEFAULT_MAX_HOPS hops), then scans discovered " +
                "private /24 subnets with the ${state.profile.label} profile (up to 4 subnets / 1,024 hosts).\n\n" +
                "Only scan networks and devices you own or are explicitly authorized to test. " +
                "No raw sockets, SYN scanning, credential guessing, or automatic exploitation."
        } else {
            val targetLabel = activePlan?.targetExpression?.ifBlank { state.subnetCidr } ?: state.subnetCidr
            val probeSummary = if (activePlan == null) {
                ""
            } else if (activePlan.discoveryFirst) {
                "Discovery-first: ${activePlan.discoveryProbes} probes " +
                    "(~${formatLanScanDuration(activePlan.discoveryDurationMs)}), then " +
                    "${activePlan.ports.size} selected port${if (activePlan.ports.size == 1) "" else "s"} on responsive hosts."
            } else {
                "${activePlan.totalProbes} probes (~${formatLanScanDuration(activePlan.estimatedDurationMs)} at " +
                    "${activePlan.rateLimitPerSecond}/sec)."
            }
            "This sends TCP connect probes to $targetLabel. $probeSummary\n\n" +
                "Only scan networks and devices you own or are explicitly authorized to test. " +
                "No raw sockets, SYN scanning, credential guessing, or automatic exploitation."
        }
        AlertDialog(
            onDismissRequest = { showAuthorizedConfirm = false },
            title = { Text(if (routeMode) "Start route discovery and scan?" else "Start LAN scan?") },
            text = { Text(body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAuthorizedConfirm = false
                        onStart()
                    },
                ) { Text(if (routeMode) "Start" else "Start scan") }
            },
            dismissButton = {
                TextButton(onClick = { showAuthorizedConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (shareSheetVisible) {
        ModalBottomSheet(onDismissRequest = { shareSheetVisible = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Current LAN scan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                LanSheetAction(
                    label = "Share JSON",
                    enabled = state.activeResult != null,
                    onClick = {
                        shareSheetVisible = false
                        onShareJson()
                    },
                )
                LanSheetAction(
                    label = "Share CSV",
                    enabled = state.activeResult != null,
                    onClick = {
                        shareSheetVisible = false
                        onShareCsv()
                    },
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                LanSheetAction(
                    label = "Clear current result",
                    enabled = state.activeResult != null && !state.running,
                    color = StatusRed,
                    onClick = {
                        shareSheetVisible = false
                        onClearResult()
                    },
                )
            }
        }
    }

    if (fullScreenTopology) {
        Dialog(
            onDismissRequest = { fullScreenTopology = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Topology",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = filteredResult.subnetCidr.ifBlank { "LAN scan" } +
                                    " · ${filteredResult.hosts.size} host" +
                                    if (filteredResult.hosts.size == 1) "" else "s",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { fullScreenTopology = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close topology")
                        }
                    }
                    LanTopologyGraph(
                        result = filteredResult,
                        selectedHostIp = selectedHostIp,
                        focusToken = topologyFocusToken,
                        onSelectHost = { ip ->
                            val next = if (selectedHostIp == ip) null else ip
                            selectedHostIp = next
                            if (next != null) {
                                val host = state.hosts.firstOrNull { it.ip == next }
                                if (showGroupHeaders && host != null) {
                                    expandedGroupId = host.subnetGroupId
                                }
                                pendingHostScrollIp = next
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        canvasModifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        showFullScreenButton = false,
                    )
                    LanTopologyFilterRow(
                        filter = topologyFilter,
                        onFilterChange = { topologyFilter = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanModeSelector(
    selected: LanScanMode,
    enabled: Boolean,
    onSelect: (LanScanMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanScanMode.entries.forEach { mode ->
            NrFilterChip(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                label = mode.label,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun LanHostsHeader(
    totalCount: Int,
    visibleCount: Int,
    openPortCount: Int,
    hiddenHostCount: Int,
    activeFilter: LanTopologyFilter,
    filter: LanTopologyFilter,
    shareEnabled: Boolean,
    onFilterChange: (LanTopologyFilter) -> Unit,
    onShareClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (visibleCount == totalCount) {
                        "Hosts ($totalCount)"
                    } else {
                        "Hosts ($visibleCount/$totalCount)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val meta = buildList {
                    if (openPortCount > 0) {
                        add("$openPortCount open port${if (openPortCount == 1) "" else "s"}")
                    }
                    if (hiddenHostCount > 0) {
                        add("$hiddenHostCount hidden by port filter")
                    }
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = onShareClick,
                enabled = shareEnabled,
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share LAN scan result",
                )
            }
        }
        if (totalCount > 0 || activeFilter != LanTopologyFilter.ALL) {
            LanTopologyFilterRow(
                filter = filter,
                onFilterChange = onFilterChange,
            )
        }
    }
}

@Composable
private fun LanScanSetupCard(
    state: LanScanUiState,
    plan: LanScanPlan?,
    planError: String,
    routeMode: Boolean,
    expanded: Boolean,
    customPortsFocusRequester: FocusRequester,
    customPortsBringIntoView: BringIntoViewRequester,
    onToggleExpanded: () -> Unit,
    onTargetsChange: (String) -> Unit,
    onProfileChange: (LanScanProfile) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onDiscoveryFirstChange: (Boolean) -> Unit,
    onOnlyHostsWithOpenPortsChange: (Boolean) -> Unit,
    onRequiredPortsChange: (String) -> Unit,
    onDetectNetwork: () -> Unit,
    onModeChange: (LanScanMode) -> Unit,
) {
    val resolvedPorts = remember(state.profile, state.customPortsInput) {
        resolveLanPorts(state.profile, state.customPortsInput)
    }
    val headerSummary = when {
        plan != null -> buildString {
            append(plan.targetSummary)
            append(" · ")
            if (plan.discoveryFirst) {
                append("discovery ~")
                append(formatLanScanDuration(plan.discoveryDurationMs))
            } else {
                append("~")
                append(formatLanScanDuration(plan.estimatedDurationMs))
            }
        }
        routeMode && planError.isNotBlank() -> planError
        routeMode -> "Auto-discover private subnets · ${state.profile.label}"
        planError.isNotBlank() -> planError
        else -> "Configure targets and ports"
    }
    val networkLine = buildList {
        if (state.phoneIp.isNotBlank()) add("Phone ${state.phoneIp}")
        if (state.gatewayIp.isNotBlank()) add("GW ${state.gatewayIp}")
        if (state.detectedSubnetCidr.isNotBlank()) add("LAN ${state.detectedSubnetCidr}")
    }.joinToString(" · ")

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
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
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = headerSummary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = when {
                            planError.isNotBlank() -> StatusAmber
                            plan != null && plan.isLargeTarget && !plan.discoveryFirst -> StatusAmber
                            else -> NrOnSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse scan setup" else "Expand scan setup",
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            LanModeSelector(
                selected = state.scanMode,
                enabled = !state.running,
                onSelect = onModeChange,
            )

            NrAnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = networkLine.ifBlank { "No active Wi-Fi/Ethernet IPv4 LAN detected" },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!routeMode && state.detectedSubnetCidr.isNotBlank()) {
                            NrQuietButton(
                                text = "Use detected",
                                onClick = { onTargetsChange(state.detectedSubnetCidr) },
                                enabled = !state.running && state.subnetCidr != state.detectedSubnetCidr,
                                compact = true,
                            )
                        }
                        NrQuietButton(
                            text = "Refresh",
                            onClick = onDetectNetwork,
                            enabled = !state.running,
                            leadingIcon = Icons.Default.Refresh,
                            compact = true,
                        )
                    }
                    if (state.networkNotice.isNotBlank()) {
                        Text(
                            text = state.networkNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }

                    if (routeMode) {
                        Surface(
                            color = NrSurfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Anchor: Google (google.com) · max $LAN_ROUTE_DEFAULT_MAX_HOPS hops",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Automatically traces private route hops, selects up to 4 private /24 " +
                                        "subnets (≤1,024 hosts), then runs the selected port profile.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = state.subnetCidr,
                            onValueChange = onTargetsChange,
                            label = { Text("Targets") },
                            placeholder = {
                                Text("192.168.1.0/24, 192.168.1.10-50\n192.168.0-225.1, 10.0.0.5")
                            },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !state.running,
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = {
                                val message = if (plan != null) {
                                    val estimate = if (plan.discoveryFirst) {
                                        "discovery ~${formatLanScanDuration(plan.discoveryDurationMs)}, " +
                                            "then ${plan.ports.size} ports on responders"
                                    } else {
                                        "~${formatLanScanDuration(plan.estimatedDurationMs)} at " +
                                            "${plan.rateLimitPerSecond}/s · ${plan.totalProbes} probes"
                                    }
                                    val groupText = if (plan.targetGroups.size > 1) {
                                        " · ${plan.targetGroups.size} groups"
                                    } else {
                                        ""
                                    }
                                    "${plan.targetSummary}$groupText · $estimate"
                                } else {
                                    planError.ifBlank {
                                        "CIDR, single IP, full/last-octet/third-octet ranges, or comma/newline-separated entries."
                                    }
                                }
                                Text(message)
                            },
                            isError = plan == null && state.subnetCidr.isNotBlank(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NrFilterChip(
                            selected = state.discoveryFirst,
                            onClick = { onDiscoveryFirstChange(!state.discoveryFirst) },
                            label = "Discovery-first",
                            enabled = !state.running,
                        )
                        if (plan != null && plan.discoveryFirst) {
                            Text(
                                text = "${plan.discoveryProbes} discovery probes",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }

                    if (!routeMode && plan != null && plan.isLargeTarget) {
                        Text(
                            text = if (plan.discoveryFirst) {
                                "Large target: discovery probes ${plan.discoveryPorts.size} ports " +
                                    "across ${plan.hosts.size} hosts (~${formatLanScanDuration(plan.discoveryDurationMs)}), " +
                                    "then the selected profile only on responding hosts."
                            } else {
                                "Large target (~${formatLanScanDuration(plan.estimatedDurationMs)}). " +
                                    "Enable Discovery-first to probe ${plan.discoveryPorts.size} discovery ports " +
                                    "first and run the selected profile only on responding hosts."
                            },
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
                            label = { Text("Custom ports / ranges") },
                            placeholder = { Text("22,80,443,8000-8010") },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !state.running,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(customPortsBringIntoView)
                                .focusRequester(customPortsFocusRequester),
                            isError = resolvedPorts == null && state.customPortsInput.isNotBlank(),
                            supportingText = {
                                Text(
                                    if (resolvedPorts != null) {
                                        "${resolvedPorts.size} unique TCP port${if (resolvedPorts.size == 1) "" else "s"}"
                                    } else if (state.customPortsInput.isBlank()) {
                                        "Custom ports are required. Enter ports or ranges (1-65535, max 128)."
                                    } else {
                                        "Enter comma-separated ports or inclusive ranges (1-65535, max 128)."
                                    },
                                )
                            },
                        )
                    } else {
                        Text(
                            text = resolveLanPorts(state.profile, state.customPortsInput)
                                .orEmpty()
                                .joinToString(", "),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text("Host inclusion", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NrFilterChip(
                            selected = state.onlyHostsWithOpenPorts,
                            onClick = { onOnlyHostsWithOpenPortsChange(!state.onlyHostsWithOpenPorts) },
                            label = "Only hosts with open ports",
                            enabled = !state.running,
                        )
                    }
                    OutlinedTextField(
                        value = state.requiredPortsInput,
                        onValueChange = onRequiredPortsChange,
                        label = { Text("Require open port(s) — optional") },
                        placeholder = { Text("e.g. 554, 9100") },
                        singleLine = true,
                        enabled = !state.running && !state.onlyHostsWithOpenPorts,
                        modifier = Modifier.fillMaxWidth(),
                        isError = planError.contains("Required", ignoreCase = true) &&
                            state.requiredPortsInput.isNotBlank(),
                        supportingText = {
                            Text(
                                if (state.onlyHostsWithOpenPorts) {
                                    "Hosts with no open ports are ignored."
                                } else {
                                    "Only include hosts where at least one listed port is open."
                                },
                            )
                        },
                    )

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
                }
            }
        }
    }
}

@Composable
private fun LanCompactStatusRow(state: LanScanUiState) {
    val statusColor = when {
        state.error.isNotBlank() -> StatusRed
        state.cancelled -> StatusAmber
        else -> NrOnSurface
    }
    val routePhase = state.running &&
        state.scanMode == LanScanMode.ROUTE_DISCOVERY &&
        state.totalProbes == 0
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text = when {
                        state.error.isNotBlank() -> "Scan failed"
                        state.statusMessage.isNotBlank() -> state.statusMessage
                        state.running -> "Scanning…"
                        else -> "Scan interrupted"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (routePhase) {
                Text(
                    text = "Route hops: ${state.routeHops.count { it.hasResponse }} / " +
                        "$LAN_ROUTE_DEFAULT_MAX_HOPS",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            } else if (state.running && state.totalProbes > 0) {
                LinearProgressIndicator(
                    progress = { state.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
                Text(
                    text = "${state.hosts.size} hosts · ${state.openPortCount} open ports · " +
                        "${state.completedProbes}/${state.totalProbes} probes",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            if (state.error.isNotBlank()) {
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
private fun LanHostGroupHeader(
    item: LanHostListItem.GroupHeader,
    onClick: () -> Unit,
) {
    val group = item.group
    val routeColor = if (group.routeClass == LanRouteClass.ON_LINK) StatusGreen else StatusAmber
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = group.label,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    LanValuePill(text = group.routeClass.label, color = routeColor)
                }
                val details = buildString {
                    if (item.visibleCount != item.totalCount) {
                        append("${item.visibleCount}/${item.totalCount} hosts")
                    } else {
                        append("${item.totalCount} host${if (item.totalCount == 1) "" else "s"}")
                    }
                    if (item.openPortCount > 0) {
                        append(" · ${item.openPortCount} open port${if (item.openPortCount == 1) "" else "s"}")
                    }
                    if (group.viaHopIp.isNotBlank()) {
                        append(" · via ")
                        if (group.hopIndex != null) append("#${group.hopIndex} ")
                        append(group.viaHopIp)
                    }
                }
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (item.expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (item.expanded) "Collapse subnet hosts" else "Expand subnet hosts",
                tint = NrOnSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LanHostRow(
    host: LanHostResult,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        androidx.compose.ui.graphics.lerp(
            NrSurfaceVariant,
            MaterialTheme.colorScheme.primary,
            0.14f,
        )
    } else {
        MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = host.ip,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                LanRolePill(role = host.role)
                if (host.openPorts.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    LanValuePill(
                        text = lanHostPortCountLabel(host.openPorts.size),
                        color = StatusGreen,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = lanHostPortsSummary(host),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (host.openPorts.isEmpty()) NrOnSurfaceVariant else StatusGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                host.latencyMs?.let { latency ->
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${latency}ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LanEmptyHostsCard(
    running: Boolean,
    routePhase: Boolean,
    hasAnyHosts: Boolean,
    filter: LanTopologyFilter,
    hiddenHostCount: Int,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (running && !routePhase) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                )
            } else {
                Icon(
                    imageVector = if (hasAnyHosts && filter != LanTopologyFilter.ALL) {
                        Icons.Default.Search
                    } else {
                        Icons.Default.Router
                    },
                    contentDescription = null,
                    tint = NrOnSurfaceVariant,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = when {
                    hasAnyHosts && filter != LanTopologyFilter.ALL ->
                        "No hosts match the ${filter.label.lowercase(Locale.US)} filter."
                    hiddenHostCount > 0 ->
                        "All responsive hosts were hidden by the open-port filter."
                    routePhase -> "Discovering route subnets…"
                    running -> "Waiting for hosts to respond…"
                    else -> "No hosts discovered yet."
                },
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            if (!running && hiddenHostCount > 0) {
                Text(
                    text = "$hiddenHostCount responsive host${if (hiddenHostCount == 1) "" else "s"} " +
                        "hidden by the port filter.",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusAmber,
                )
            }
        }
    }
}

@Composable
private fun LanSheetAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    color: Color = NrOnSurface,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) color else NrOnSurfaceVariant.copy(alpha = 0.45f),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LanRecentScansCard(
    history: List<LanScanResult>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recent scans (${history.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear) { Text("Clear history") }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse recent scans" else "Expand recent scans",
                    modifier = Modifier.size(20.dp),
                )
            }
            if (expanded) {
                history.take(5).forEach { scan ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 5.dp)
                            .background(NrSurfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = scan.subnetCidr.ifBlank { "Unknown target" },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatter.format(
                                    Date(scan.finishedAtMs.takeIf { it > 0L } ?: scan.startedAtMs),
                                ),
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
}

private fun shareLanScanResult(
    context: Context,
    result: LanScanResult,
    format: LanExportFormat,
) {
    val content = when (format) {
        LanExportFormat.JSON -> exportLanScanJson(result)
        LanExportFormat.CSV -> exportLanScanCsv(result)
    }
    runCatching {
        val directory = File(context.cacheDir, "lan-share").apply { mkdirs() }
        val stamp = exportTimestamp(result.startedAtMs)
        val file = File(directory, "nrsuite-lan-scan-$stamp.${format.extension}")
        file.writeText(content)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "NRSuite LAN scan")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share LAN scan"))
    }.onFailure {
        Toast.makeText(
            context,
            "Could not share the LAN scan result.",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

private fun exportTimestamp(epochMs: Long): String {
    val stamp = if (epochMs > 0L) epochMs else System.currentTimeMillis()
    return SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(stamp))
}
