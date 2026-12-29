package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.cancelLanRouteDiscoveryImpl
import com.swp81x.nrsuite.cancelLanScanImpl
import com.swp81x.nrsuite.clearLanScanHistoryImpl
import com.swp81x.nrsuite.clearLanScanResultImpl
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_MAX_SCAN_HOSTS
import com.swp81x.nrsuite.core.lanscan.LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD
import com.swp81x.nrsuite.core.lanscan.LanExportFormat
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanRouteClass
import com.swp81x.nrsuite.core.lanscan.LanRouteHop
import com.swp81x.nrsuite.core.lanscan.LanRouteTraceStatus
import com.swp81x.nrsuite.core.lanscan.LanRouteUiState
import com.swp81x.nrsuite.core.lanscan.LanScanPlan
import com.swp81x.nrsuite.core.lanscan.LanScanProfile
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.LanScanUiState
import com.swp81x.nrsuite.core.lanscan.LanScannerTab
import com.swp81x.nrsuite.core.lanscan.LanTopologyEdgeKind
import com.swp81x.nrsuite.core.lanscan.LanTopologyNode
import com.swp81x.nrsuite.core.lanscan.LanTopologyViewport
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.buildLanTopologyLayout
import com.swp81x.nrsuite.core.lanscan.exportLanScanCsv
import com.swp81x.nrsuite.core.lanscan.exportLanScanJson
import com.swp81x.nrsuite.core.lanscan.findLanTopologyNode
import com.swp81x.nrsuite.core.lanscan.formatLanScanDuration
import com.swp81x.nrsuite.core.lanscan.resolveLanPorts
import com.swp81x.nrsuite.detectLanNetworkImpl
import com.swp81x.nrsuite.loadLanScanHistoryImpl
import com.swp81x.nrsuite.scanSelectedLanRouteSubnetsImpl
import com.swp81x.nrsuite.startLanRouteDiscoveryImpl
import com.swp81x.nrsuite.startLanScanImpl
import com.swp81x.nrsuite.toggleLanRouteCandidateImpl
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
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
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.updateLanScanConfigImpl
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun LanScannerRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.lanScanState.collectAsState()
    val routeState by viewModel.lanRouteState.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.loadLanScanHistoryImpl()
        viewModel.detectLanNetworkImpl()
    }

    LanScannerScreen(
        state = state,
        routeState = routeState,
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
        onRequiredPortsChange = {
            viewModel.updateLanScanConfigImpl(requiredPortsInput = it)
        },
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
        onStartRouteDiscovery = viewModel::startLanRouteDiscoveryImpl,
        onCancelRouteDiscovery = viewModel::cancelLanRouteDiscoveryImpl,
        onToggleRouteCandidate = viewModel::toggleLanRouteCandidateImpl,
        onScanSelectedRouteSubnets = { viewModel.scanSelectedLanRouteSubnetsImpl() },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanScannerScreen(
    state: LanScanUiState,
    routeState: LanRouteUiState,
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
    onStartRouteDiscovery: () -> Unit,
    onCancelRouteDiscovery: () -> Unit,
    onToggleRouteCandidate: (String, Boolean) -> Unit,
    onScanSelectedRouteSubnets: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableStateOf(LanScannerTab.TARGET_SCAN) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab.ordinal,
            containerColor = Color.Transparent,
            divider = {},
        ) {
            LanScannerTab.entries.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selectedTab == tab) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    },
                )
            }
        }
        when (selectedTab) {
            LanScannerTab.TARGET_SCAN -> {
                LanTargetScanContent(
                    state = state,
                    onTargetsChange = onTargetsChange,
                    onProfileChange = onProfileChange,
                    onCustomPortsChange = onCustomPortsChange,
                    onTimeoutChange = onTimeoutChange,
                    onDiscoveryFirstChange = onDiscoveryFirstChange,
                    onOnlyHostsWithOpenPortsChange = onOnlyHostsWithOpenPortsChange,
                    onRequiredPortsChange = onRequiredPortsChange,
                    onDetectNetwork = onDetectNetwork,
                    onStart = onStart,
                    onCancel = onCancel,
                    onClearHistory = onClearHistory,
                    onClearResult = onClearResult,
                    onShareJson = onShareJson,
                    onShareCsv = onShareCsv,
                )
            }
            LanScannerTab.ROUTE_DISCOVERY -> {
                LanRouteDiscoveryContent(
                    routeState = routeState,
                    scanState = state,
                    onStart = onStartRouteDiscovery,
                    onCancel = onCancelRouteDiscovery,
                    onToggleCandidate = onToggleRouteCandidate,
                    onScanSelected = {
                        if (onScanSelectedRouteSubnets()) {
                            selectedTab = LanScannerTab.TARGET_SCAN
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanTargetScanContent(
    state: LanScanUiState,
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
) {
    var showAuthorizedConfirm by rememberSaveable { mutableStateOf(false) }
    var settingsExpanded by rememberSaveable { mutableStateOf(false) }
    var shareSheetVisible by rememberSaveable { mutableStateOf(false) }
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    var fullScreenTopology by rememberSaveable { mutableStateOf(false) }
    var selectedHostIp by rememberSaveable { mutableStateOf<String?>(null) }
    var topologyFilter by rememberSaveable { mutableStateOf(LanTopologyFilter.ALL) }
    val listState = rememberLazyListState()
    val customPortsFocusRequester = remember { FocusRequester() }
    val customPortsBringIntoView = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val planResult = remember(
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
    val plan = planResult.plan
    val filteredHosts = remember(state.hosts, topologyFilter) {
        filterLanHosts(state.hosts, topologyFilter)
    }

    LaunchedEffect(state.running) {
        if (state.running) settingsExpanded = false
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
    LaunchedEffect(state.activeResult?.id) {
        selectedHostIp = null
    }
    LaunchedEffect(topologyFilter, state.hosts) {
        val selected = selectedHostIp ?: return@LaunchedEffect
        if (filteredHosts.none { it.ip == selected }) {
            selectedHostIp = null
        }
    }
    LaunchedEffect(selectedHostIp) {
        val selected = selectedHostIp ?: return@LaunchedEffect
        val index = filteredHosts.indexOfFirst { it.ip == selected }
        if (index >= 0) {
            val hostStartIndex = 2 +
                (if (state.running || state.error.isNotBlank()) 1 else 0) +
                (if (state.hosts.isNotEmpty() || state.running || state.activeResult != null) 1 else 0)
            listState.animateScrollToItem(hostStartIndex + index)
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
        )
    }
    val filteredResult = remember(baseResult, topologyFilter) {
        baseResult.copy(hosts = filterLanHosts(baseResult.hosts, topologyFilter))
    }
    val showStatus = state.running || state.error.isNotBlank()
    val showTopology = state.hosts.isNotEmpty() || state.running || state.activeResult != null

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 98.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "setup") {
                LanScanSetupCard(
                    state = state,
                    plan = plan,
                    planError = planResult.error,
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
                )
            }

            if (showStatus) {
                item(key = "status") { LanCompactStatusRow(state = state) }
            }

            if (showTopology) {
                item(key = "topology") {
                    LanTopologyCard(
                        result = filteredResult,
                        totalHostCount = state.hosts.size,
                        selectedHostIp = selectedHostIp,
                        onSelectHost = { ip ->
                            selectedHostIp = if (selectedHostIp == ip) null else ip
                        },
                        onFullScreen = { fullScreenTopology = true },
                    )
                }
            }

            item(key = "hosts-header") {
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
            }

            if (filteredHosts.isEmpty()) {
                item(key = "empty") {
                    LanEmptyHostsCard(
                        running = state.running,
                        hasAnyHosts = state.hosts.isNotEmpty(),
                        filter = topologyFilter,
                        hiddenHostCount = state.hiddenHostCount,
                    )
                }
            } else {
                items(filteredHosts, key = { it.ip }) { host ->
                    LanHostRow(
                        host = host,
                        selected = host.ip == selectedHostIp,
                        showSubnet = state.targetGroups.size > 1,
                        onClick = {
                            selectedHostIp = if (selectedHostIp == host.ip) null else host.ip
                        },
                    )
                }
            }

            if (state.history.isNotEmpty()) {
                item(key = "history") {
                    LanRecentScansCard(
                        history = state.history,
                        expanded = historyExpanded,
                        onToggleExpanded = { historyExpanded = !historyExpanded },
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
        val targetLabel = plan?.targetExpression?.ifBlank { state.subnetCidr } ?: state.subnetCidr
        val probeSummary = if (plan == null) {
            ""
        } else if (plan.discoveryFirst) {
            "Discovery-first: ${plan.discoveryProbes} probes (~${formatLanScanDuration(plan.discoveryDurationMs)}), " +
                "then ${plan.ports.size} selected port${if (plan.ports.size == 1) "" else "s"} on responsive hosts."
        } else {
            "${plan.totalProbes} probes (~${formatLanScanDuration(plan.estimatedDurationMs)} at " +
                "${plan.rateLimitPerSecond}/sec)."
        }
        AlertDialog(
            onDismissRequest = { showAuthorizedConfirm = false },
            title = { Text("Start LAN scan?") },
            text = {
                Text(
                    "This sends TCP connect probes to $targetLabel. $probeSummary\n\n" +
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
                        onSelectHost = { ip ->
                            selectedHostIp = if (selectedHostIp == ip) null else ip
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
                            plan == null && planError.isNotBlank() -> StatusAmber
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

            NrAnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        if (state.detectedSubnetCidr.isNotBlank()) {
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

                    if (plan != null && plan.isLargeTarget) {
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
                        isError = plan == null &&
                            state.requiredPortsInput.isNotBlank() &&
                            planError.contains("Required", ignoreCase = true),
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
            if (state.running) {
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
private fun LanHostRow(
    host: LanHostResult,
    selected: Boolean,
    showSubnet: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        lerp(NrSurfaceVariant, MaterialTheme.colorScheme.primary, 0.14f)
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
                val portsSummary = lanHostPortsSummary(host)
                Text(
                    text = if (showSubnet && host.subnetLabel.isNotBlank()) {
                        "${host.subnetLabel} · $portsSummary"
                    } else {
                        portsSummary
                    },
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
            if (running) {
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
private fun LanTopologyCard(
    result: LanScanResult,
    totalHostCount: Int,
    selectedHostIp: String?,
    onSelectHost: (String) -> Unit,
    onFullScreen: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Topology",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                val groupCount = result.targetGroups.count { it.hosts.isNotEmpty() }
                Text(
                    text = buildString {
                        if (result.hosts.size == totalHostCount) {
                            append("${result.hosts.size} host${if (result.hosts.size == 1) "" else "s"}")
                        } else {
                            append("${result.hosts.size} of $totalHostCount")
                        }
                        if (groupCount > 1) append(" · $groupCount groups")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            LanTopologyGraph(
                result = result,
                selectedHostIp = selectedHostIp,
                onSelectHost = onSelectHost,
                canvasModifier = Modifier
                    .fillMaxWidth()
                    .height(174.dp),
                showFullScreenButton = true,
                onFullScreen = onFullScreen,
            )
        }
    }
}

@Composable
private fun LanTopologyFilterRow(
    filter: LanTopologyFilter,
    onFilterChange: (LanTopologyFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LanTopologyFilter.entries.forEach { option ->
            NrFilterChip(
                selected = filter == option,
                onClick = { onFilterChange(option) },
                label = option.label,
            )
        }
    }
}

@Composable
private fun LanTopologyGraph(
    result: LanScanResult,
    selectedHostIp: String?,
    onSelectHost: (String) -> Unit,
    modifier: Modifier = Modifier,
    canvasModifier: Modifier = Modifier
        .fillMaxWidth()
        .height(174.dp),
    showFullScreenButton: Boolean = true,
    onFullScreen: () -> Unit = {},
) {
    val layout = remember(result.id, result.hosts, result.gatewayIp, result.phoneIp, result.targetGroups) {
        buildLanTopologyLayout(result)
    }
    var viewport by remember(result.id) { mutableStateOf(LanTopologyViewport()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val currentOnSelectHost by rememberUpdatedState(onSelectHost)
    val currentLayout by rememberUpdatedState(layout)
    val selectedHost = result.hosts.firstOrNull { it.ip == selectedHostIp }
    val selectedNode = layout.nodes.firstOrNull { it.hostIp == selectedHostIp }
    val outline = NrOutline
    val onSurface = NrOnSurface
    val labelColor = NrOnSurfaceVariant
    val selectionRingColor = MaterialTheme.colorScheme.onSurface
    val routedEdgeColor = StatusAmber
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = canvasModifier
                .clip(RoundedCornerShape(10.dp))
                .background(NrSurfaceVariant.copy(alpha = 0.42f)),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(result.id) {
                        detectTapGestures { tap ->
                            if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                            val world = viewport.screenToWorld(
                                tap.x,
                                tap.y,
                                size.width.toFloat(),
                                size.height.toFloat(),
                            )
                            val maxDistance = 0.09f / viewport.zoom.coerceAtLeast(1f)
                            val node = findLanTopologyNode(currentLayout, world.x, world.y, maxDistance)
                            if (node != null && node.hostIp.isNotBlank()) {
                                currentOnSelectHost(node.hostIp)
                            }
                        }
                    }
                    .pointerInput(result.id) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            if (size.width <= 0 || size.height <= 0) return@detectTransformGestures
                            viewport = viewport
                                .zoomedAround(
                                    zoomChange = zoom,
                                    focusX = centroid.x,
                                    focusY = centroid.y,
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                )
                                .panBy(pan.x, pan.y)
                        }
                    },
            ) {
                val width = size.width
                val height = size.height
                val screenById = HashMap<String, Offset>(layout.nodes.size)
                layout.nodes.forEach { node ->
                    val point = viewport.worldToScreen(node.x, node.y, width, height)
                    screenById[node.id] = Offset(point.x, point.y)
                }

                layout.edges.forEach { edge ->
                    val start = screenById[edge.fromId] ?: return@forEach
                    val end = screenById[edge.toId] ?: return@forEach
                    val isRouted = edge.kind == LanTopologyEdgeKind.ROUTED
                    drawLine(
                        color = if (isRouted) routedEdgeColor.copy(alpha = 0.65f) else outline.copy(alpha = 0.65f),
                        start = start,
                        end = end,
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (isRouted) {
                            PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        } else {
                            null
                        },
                    )
                }

                val showAllLabels = viewport.zoom >= LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD
                val highDensity = layout.nodes.size > 160
                layout.nodes.forEach { node ->
                    val center = screenById[node.id] ?: return@forEach
                    val color = lanRoleColor(node.role)
                    val baseRadius = when {
                        node.isPhone || node.isGateway || node.isCluster -> 6.dp.toPx()
                        highDensity -> 3.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val radius = baseRadius * (0.86f + 0.14f * viewport.zoom.coerceAtMost(2.5f))
                    drawCircle(
                        color = color.copy(alpha = 0.18f),
                        radius = radius * 2.2f,
                        center = center,
                    )
                    drawCircle(color = color, radius = radius, center = center)
                    val selected = node.hostIp.isNotBlank() && node.hostIp == selectedHostIp
                    if (selected) {
                        drawCircle(
                            color = selectionRingColor,
                            radius = radius * 2.55f,
                            center = center,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                        )
                    }

                    val showLabel = selected || node.isGateway || node.isPhone || node.isCluster || showAllLabels
                    if (showLabel) {
                        val horizontalInset = 42.dp.toPx().coerceAtMost(width / 2f)
                        val rightInset = (width - horizontalInset).coerceAtLeast(horizontalInset)
                        val labelX = center.x.coerceIn(horizontalInset, rightInset)
                        val maxLabelY = (height - 18.dp.toPx()).coerceAtLeast(1.dp.toPx())
                        val labelY = (center.y + radius + 11.dp.toPx()).coerceAtMost(maxLabelY)
                        paint.textSize = 10.sp.toPx()
                        paint.typeface = Typeface.DEFAULT_BOLD
                        paint.color = if (selected) selectionRingColor.toArgb() else onSurface.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(node.label, labelX, labelY, paint)
                        paint.textSize = 8.5.sp.toPx()
                        paint.typeface = Typeface.DEFAULT
                        paint.color = labelColor.toArgb()
                        val subtitleY = (labelY + 10.sp.toPx())
                            .coerceAtMost((height - 3.dp.toPx()).coerceAtLeast(1.dp.toPx()))
                        drawContext.canvas.nativeCanvas.drawText(node.subtitle, labelX, subtitleY, paint)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            LanGraphControlButton(
                text = "−",
                contentDescription = "Zoom out",
                enabled = viewport.zoom > 1f,
                onClick = {
                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                        viewport = viewport.zoomedAround(
                            zoomChange = 0.8f,
                            focusX = canvasSize.width / 2f,
                            focusY = canvasSize.height / 2f,
                            width = canvasSize.width.toFloat(),
                            height = canvasSize.height.toFloat(),
                        )
                    }
                },
            )
            LanGraphControlButton(
                text = "+",
                contentDescription = "Zoom in",
                enabled = viewport.zoom < 8f,
                onClick = {
                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                        viewport = viewport.zoomedAround(
                            zoomChange = 1.25f,
                            focusX = canvasSize.width / 2f,
                            focusY = canvasSize.height / 2f,
                            width = canvasSize.width.toFloat(),
                            height = canvasSize.height.toFloat(),
                        )
                    }
                },
            )
            LanGraphControlButton(
                text = "Fit",
                contentDescription = "Fit topology",
                onClick = { viewport = viewport.fit() },
            )
            Spacer(Modifier.weight(1f))
            if (showFullScreenButton) {
                LanGraphControlButton(
                    text = "Full screen",
                    contentDescription = "Open full screen topology",
                    onClick = onFullScreen,
                )
            }
        }

        if (selectedHostIp != null) {
            LanSelectedHostDetails(
                selectedHost = selectedHost,
                selectedNode = selectedNode,
                selectedIp = selectedHostIp,
            )
        }
    }
}

@Composable
private fun LanGraphControlButton(
    text: String,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) NrSurfaceVariant else NrSurfaceVariant.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
            ),
            color = if (enabled) NrOnSurface else NrOnSurfaceVariant.copy(alpha = 0.45f),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LanSelectedHostDetails(
    selectedHost: LanHostResult?,
    selectedNode: LanTopologyNode?,
    selectedIp: String,
) {
    val role = selectedHost?.role
        ?: selectedNode?.role
        ?: com.swp81x.nrsuite.core.lanscan.LanHostRole.UNKNOWN
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = selectedIp,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                LanRolePill(role = role)
                selectedHost?.latencyMs?.let { latency ->
                    Spacer(Modifier.width(4.dp))
                    LanValuePill(
                        text = "${latency}ms",
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            Text(
                text = when {
                    selectedHost != null -> lanHostPortsSummary(selectedHost)
                    selectedNode?.isGateway == true -> "Gateway"
                    else -> "No open ports"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (selectedHost?.openPorts?.isNotEmpty() == true) StatusGreen else NrOnSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    Card(
        modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun LanRouteDiscoveryContent(
    routeState: LanRouteUiState,
    scanState: LanScanUiState,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onToggleCandidate: (String, Boolean) -> Unit,
    onScanSelected: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "route-header") {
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
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Route Discovery",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Traceroute to Google to discover private subnets",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "Anchor: ${routeState.anchorLabel}" +
                            if (routeState.anchorIp.isNotBlank()) " (${routeState.anchorIp})" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = "Max ${routeState.maxHops} hops · private /24 candidates only · " +
                            "max $LAN_ROUTE_MAX_SCAN_HOSTS scan hosts",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (routeState.running) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = routeState.statusMessage.ifBlank { "Tracing route…" },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(onClick = onCancel) { Text("Cancel") }
                        } else {
                            Button(
                                onClick = onStart,
                                enabled = !scanState.running,
                            ) {
                                Text(if (routeState.status == LanRouteTraceStatus.IDLE) {
                                    "Start route discovery"
                                } else {
                                    "Run again"
                                })
                            }
                            Text(
                                text = routeState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (routeState.error.isNotBlank()) StatusRed else NrOnSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (routeState.error.isNotBlank()) {
                        Text(
                            text = routeState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                        )
                    }
                }
            }
        }

        if (routeState.hops.isNotEmpty()) {
            item(key = "route-hops") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Route hops (${routeState.hops.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        routeState.hops.forEach { hop ->
                            LanRouteHopRow(hop)
                            if (hop != routeState.hops.last()) {
                                HorizontalDivider(color = NrOutline.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }

        if (routeState.candidates.isNotEmpty()) {
            item(key = "route-candidates") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = "Private subnet candidates",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Select bounded /24 subnets to scan. Public hops are excluded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                        routeState.candidates.forEach { candidate ->
                            val checked = candidate.id in routeState.selectedCandidateIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NrSurfaceVariant.copy(alpha = 0.48f))
                                    .clickable { onToggleCandidate(candidate.id, !checked) }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { onToggleCandidate(candidate.id, it) },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.cidr,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "hop ${candidate.hopIp} · ${candidate.routeClass.label} · " +
                                            "${candidate.hostEstimate} hosts max",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                                LanValuePill(
                                    text = candidate.routeClass.label,
                                    color = if (candidate.routeClass == LanRouteClass.ON_LINK) {
                                        StatusGreen
                                    } else {
                                        StatusAmber
                                    },
                                )
                            }
                        }
                        Text(
                            text = "Using current scan profile: ${scanState.profile.label} · " +
                                "selected ${routeState.selectedCandidateIds.size} subnet(s) · " +
                                "~${routeState.selectedHostEstimate} hosts max",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                        if (routeState.selectedHostEstimate > LAN_ROUTE_MAX_SCAN_HOSTS) {
                            Text(
                                text = "Selection exceeds the $LAN_ROUTE_MAX_SCAN_HOSTS host route-scan cap. Select fewer subnets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAmber,
                            )
                        }
                        Button(
                            onClick = onScanSelected,
                            enabled = routeState.selectedCandidateIds.isNotEmpty() &&
                                !scanState.running &&
                                routeState.selectedHostEstimate <= LAN_ROUTE_MAX_SCAN_HOSTS,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Scan selected subnets")
                        }
                    }
                }
            }
        }

        if (!routeState.running &&
            routeState.status != LanRouteTraceStatus.IDLE &&
            routeState.status != LanRouteTraceStatus.RESOLVING &&
            routeState.candidates.isEmpty()
        ) {
            item(key = "route-empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = NrOnSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = when (routeState.status) {
                                LanRouteTraceStatus.NO_RESPONSE ->
                                    "No hop responses. The router or firewall may block ICMP time-exceeded replies."
                                LanRouteTraceStatus.UNSUPPORTED ->
                                    "Route discovery is not supported on this device/network. Target Scan is still available."
                                LanRouteTraceStatus.CANCELLED ->
                                    "Route discovery was cancelled."
                                else ->
                                    "No additional private subnets were discovered. Only the local gateway or public hops responded."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LanRouteHopRow(hop: LanRouteHop) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "#${hop.hopNumber}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurfaceVariant,
            modifier = Modifier.width(24.dp),
        )
        Column(Modifier.weight(1f)) {
            if (!hop.hasResponse) {
                Text(
                    text = "* * *",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = "No response",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                Text(
                    text = hop.ip,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                )
                val rttText = hop.rttSamplesMs.joinToString(" · ") { "${it}ms" }
                val candidate = hop.candidateSubnetCidr
                Text(
                    text = buildString {
                        if (rttText.isNotBlank()) append(rttText)
                        if (candidate != null) {
                            if (isNotEmpty()) append(" · ")
                            append(candidate)
                        }
                    }.ifBlank { "RTT unavailable" },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
        }
        if (hop.hasResponse) {
            val isPrivate = hop.routeClass != LanRouteClass.PUBLIC
            LanValuePill(
                text = if (isPrivate) "Private" else "Public",
                color = if (isPrivate) StatusAmber else NrOnSurfaceVariant,
            )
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
