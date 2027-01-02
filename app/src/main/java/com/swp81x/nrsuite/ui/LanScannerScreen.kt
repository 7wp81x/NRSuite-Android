@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.cancelHostPortScanImpl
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
import com.swp81x.nrsuite.core.lanscan.buildLanHostPortScanPlan
import com.swp81x.nrsuite.core.lanscan.estimateLanScanDurationMs
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.exportLanScanCsv
import com.swp81x.nrsuite.core.lanscan.exportLanScanJson
import com.swp81x.nrsuite.core.lanscan.formatLanScanDuration
import com.swp81x.nrsuite.core.lanscan.resolveLanPorts
import com.swp81x.nrsuite.detectLanNetworkImpl
import com.swp81x.nrsuite.loadLanScanHistoryImpl
import com.swp81x.nrsuite.startHostPortScanImpl
import com.swp81x.nrsuite.startLanHostPingImpl
import com.swp81x.nrsuite.startLanScanImpl
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.components.NrSectionLabel
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.RoundedTabRow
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
import kotlinx.coroutines.launch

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
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) {
        viewModel.loadLanScanHistoryImpl()
        viewModel.detectLanNetworkImpl()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.detectLanNetworkImpl()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LanScannerScreen(
        state = state,
        onModeChange = { viewModel.updateLanScanConfigImpl(scanMode = it) },
        onTargetsChange = { viewModel.updateLanScanConfigImpl(subnetCidr = it) },
        onProfileChange = { viewModel.updateLanScanConfigImpl(profile = it) },
        onCustomPortsChange = { viewModel.updateLanScanConfigImpl(customPortsInput = it) },
        onTimeoutChange = { viewModel.updateLanScanConfigImpl(timeoutMs = it) },
        onDiscoveryFirstChange = { viewModel.updateLanScanConfigImpl(discoveryFirst = it) },
        onOnlyHostsWithOpenPortsChange = {
            viewModel.updateLanScanConfigImpl(onlyHostsWithOpenPorts = it)
        },
        onRequireOpenPortsEnabledChange = {
            viewModel.updateLanScanConfigImpl(requireOpenPortsEnabled = it)
        },
        onRequiredPortsChange = { viewModel.updateLanScanConfigImpl(requiredPortsInput = it) },
        onStart = viewModel::startLanScanImpl,
        onCancel = viewModel::cancelLanScanImpl,
        onStartHostPortScan = viewModel::startHostPortScanImpl,
        onCancelHostPortScan = viewModel::cancelHostPortScanImpl,
        onPingHost = viewModel::startLanHostPingImpl,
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
    onRequireOpenPortsEnabledChange: (Boolean) -> Unit,
    onRequiredPortsChange: (String) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onStartHostPortScan: (String, LanScanProfile, String, Int) -> Unit,
    onCancelHostPortScan: () -> Unit,
    onPingHost: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearResult: () -> Unit,
    onShareJson: () -> Unit,
    onShareCsv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showAuthorizedConfirm by rememberSaveable { mutableStateOf(false) }
    var settingsExpanded by rememberSaveable { mutableStateOf(true) }
    var shareSheetVisible by rememberSaveable { mutableStateOf(false) }
    var selectedPage by rememberSaveable { mutableStateOf(0) }
    var fullScreenTopology by rememberSaveable { mutableStateOf(false) }
    var topologyExpanded by rememberSaveable { mutableStateOf(true) }
    var selectedHostIp by rememberSaveable { mutableStateOf<String?>(null) }
    var topologyFilter by rememberSaveable { mutableStateOf(LanTopologyFilter.ALL) }
    var focusedTopologyNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingHostScrollIp by remember { mutableStateOf<String?>(null) }
    var topologyFocusToken by remember { mutableStateOf(0) }
    var portScanModalHostIp by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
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
        state.requireOpenPortsEnabled,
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
            requireOpenPortsEnabled = state.requireOpenPortsEnabled,
            requiredPortsInput = if (state.requireOpenPortsEnabled) state.requiredPortsInput else "",
        )
    }
    val routeConfigResult = remember(
        state.profile,
        state.customPortsInput,
        state.timeoutMs,
        state.discoveryFirst,
        state.onlyHostsWithOpenPorts,
        state.requireOpenPortsEnabled,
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
            requireOpenPortsEnabled = state.requireOpenPortsEnabled,
            requiredPortsInput = if (state.requireOpenPortsEnabled) state.requiredPortsInput else "",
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
    LaunchedEffect(state.activeResult?.id) {
        selectedHostIp = null
        focusedTopologyNodeId = null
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
            if (focusedTopologyNodeId == "host-$selected") {
                focusedTopologyNodeId = null
            }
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
    val hasTopologyData = state.hosts.isNotEmpty() || state.routeHops.isNotEmpty() ||
        state.activeResult != null
    val routePhase = state.running && routeMode && state.totalProbes == 0
    val activeHostPortScan = state.hostPortScan.takeIf { it.isActive }
    val showPortScanBlockedMessage: (String) -> Unit = { hostIp ->
        val message = "Port scan in progress for $hostIp. Stop it to change selection."
        if (fullScreenTopology) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } else {
            snackbarScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = "Stop",
                    withDismissAction = true,
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    onCancelHostPortScan()
                }
            }
        }
    }
    val selectTopologyHost: (String) -> Unit = { ip ->
        val scan = state.hostPortScan
        if (scan.isActive) {
            if (scan.hostIp != ip) showPortScanBlockedMessage(scan.hostIp)
        } else {
            val next = if (selectedHostIp == ip) null else ip
            selectedHostIp = next
            if (next != null) {
                pendingHostScrollIp = next
            }
        }
    }
    val selectHostFromList: (String) -> Unit = { ip ->
        val scan = state.hostPortScan
        if (scan.isActive) {
            if (scan.hostIp != ip) showPortScanBlockedMessage(scan.hostIp)
        } else {
            val next = if (selectedHostIp == ip) null else ip
            selectedHostIp = next
            if (next != null) {
                topologyExpanded = true
                focusedTopologyNodeId = null
                topologyFocusToken += 1
            }
        }
    }
    val toggleTopologyFocus: (String) -> Unit = { nodeId ->
        val scan = state.hostPortScan
        if (scan.isActive) {
            showPortScanBlockedMessage(scan.hostIp)
        } else {
            focusedTopologyNodeId = if (focusedTopologyNodeId == nodeId) null else nodeId
        }
    }
    val clearTopologyFocus: () -> Unit = {
        val scan = state.hostPortScan
        if (scan.isActive) {
            showPortScanBlockedMessage(scan.hostIp)
        } else {
            focusedTopologyNodeId = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            RoundedTabRow(
                selectedIndex = selectedPage,
                tabs = listOf(
                    "Scanner",
                    "History (${state.history.size})",
                ),
                onSelect = { selectedPage = it },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
            )

            if (selectedPage == 0) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(Modifier.height(2.dp))
                    LanScanSetupCard(
                        state = state,
                        plan = activePlan,
                        planError = planError,
                        routeMode = routeMode,
                        expanded = settingsExpanded,
                        customPortsFocusRequester = customPortsFocusRequester,
                        customPortsBringIntoView = customPortsBringIntoView,
                        onToggleExpanded = { settingsExpanded = !settingsExpanded },
                        onModeChange = onModeChange,
                        onTargetsChange = onTargetsChange,
                        onProfileChange = onProfileChange,
                        onCustomPortsChange = onCustomPortsChange,
                        onTimeoutChange = onTimeoutChange,
                        onDiscoveryFirstChange = onDiscoveryFirstChange,
                        onOnlyHostsWithOpenPortsChange = onOnlyHostsWithOpenPortsChange,
                        onRequireOpenPortsEnabledChange = onRequireOpenPortsEnabledChange,
                        onRequiredPortsChange = onRequiredPortsChange,
                    )

                    if (showStatus) {
                        LanCompactStatusRow(state = state)
                    }

                    LanTopologyCard(
                        result = filteredResult,
                        totalHostCount = state.hosts.size,
                        hasTopologyData = hasTopologyData,
                        selectedHostIp = selectedHostIp,
                        focusedNodeId = focusedTopologyNodeId,
                        expanded = topologyExpanded,
                        onToggleExpanded = { topologyExpanded = !topologyExpanded },
                        focusToken = topologyFocusToken,
                        onSelectHost = selectTopologyHost,
                        onToggleFocus = toggleTopologyFocus,
                        onClearFocus = clearTopologyFocus,
                        hostPortScan = state.hostPortScan,
                        hostPortScanEnabled = !state.running && !state.hostPortScan.isActive &&
                            !state.hostPing.running,
                        onRequestPortScan = { ip -> portScanModalHostIp = ip },
                        onCancelPortScan = onCancelHostPortScan,
                        hostPing = state.hostPing,
                        hostPingEnabled = !state.running && !state.hostPortScan.isActive &&
                            !state.hostPing.running,
                        onPingHost = onPingHost,
                        onFullScreen = { fullScreenTopology = true },
                    )

                    LanHostsHeader(
                        totalCount = state.hosts.size,
                        visibleCount = filteredHosts.size,
                        openPortCount = state.openPortCount,
                        hiddenHostCount = state.hiddenHostCount,
                        activeFilter = topologyFilter,
                        filter = topologyFilter,
                        shareEnabled = state.activeResult != null,
                        onFilterChange = { filter ->
                            if (state.hostPortScan.isActive) {
                                showPortScanBlockedMessage(state.hostPortScan.hostIp)
                            } else {
                                topologyFilter = filter
                            }
                        },
                        onShareClick = { shareSheetVisible = true },
                    )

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
                                        indented = showGroupHeaders,
                                        scanning = activeHostPortScan?.hostIp == item.host.ip,
                                        pinging = state.hostPing.running &&
                                            state.hostPing.hostIp == item.host.ip,
                                        onClick = { selectHostFromList(item.host.ip) },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(86.dp))
                }
            } else {
                LanHistoryTab(
                    history = state.history,
                    onClear = onClearHistory,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (selectedPage == 0 || state.running) {
            ModuleActionFab(
                onClick = {
                    when {
                        state.stopping -> Unit
                        state.running -> onCancel()
                        state.hostPortScan.isActive -> Unit
                        configReady -> showAuthorizedConfirm = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                enabled = !state.stopping && !state.hostPortScan.isActive &&
                    !state.hostPing.running && (state.running || configReady),
                statusAction = if (state.running) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (state.stopping) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    Icon(
                        imageVector = if (state.running) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (state.running) "Stop LAN scan" else "Start LAN scan",
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp)
                .padding(bottom = 96.dp),
        )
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
                        settingsExpanded = false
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
                    lanTopologyFocusSummary(filteredResult, focusedTopologyNodeId)?.let { summary ->
                        LanTopologyFocusIndicator(
                            summary = summary,
                            onClearFocus = clearTopologyFocus,
                        )
                    }
                    LanTopologyGraph(
                        result = filteredResult,
                        selectedHostIp = selectedHostIp,
                        focusToken = topologyFocusToken,
                        onSelectHost = selectTopologyHost,
                        focusedNodeId = focusedTopologyNodeId,
                        onToggleFocus = toggleTopologyFocus,
                        onClearFocus = clearTopologyFocus,
                        hostPortScan = state.hostPortScan,
                        hostPortScanEnabled = !state.running && !state.hostPortScan.isActive &&
                            !state.hostPing.running,
                        onRequestPortScan = { ip -> portScanModalHostIp = ip },
                        onCancelPortScan = onCancelHostPortScan,
                        hostPing = state.hostPing,
                        hostPingEnabled = !state.running && !state.hostPortScan.isActive &&
                            !state.hostPing.running,
                        onPingHost = onPingHost,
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
                        onFilterChange = { filter ->
                            if (state.hostPortScan.isActive) {
                                showPortScanBlockedMessage(state.hostPortScan.hostIp)
                            } else {
                                topologyFilter = filter
                            }
                        },
                    )
                }
            }
        }
    }

    portScanModalHostIp?.let { hostIp ->
        LanHostPortScanDialog(
            hostIp = hostIp,
            initialProfile = state.profile,
            initialCustomPorts = state.customPortsInput,
            timeoutMs = state.timeoutMs,
            stateError = state.hostPortScan.error.takeIf {
                state.hostPortScan.hostIp == hostIp
            }.orEmpty(),
            onDismiss = { portScanModalHostIp = null },
            onStart = { profile, customPorts ->
                focusedTopologyNodeId = if (focusedTopologyNodeId == "host-$hostIp") {
                    focusedTopologyNodeId
                } else {
                    null
                }
                portScanModalHostIp = null
                onStartHostPortScan(hostIp, profile, customPorts, state.timeoutMs)
            },
        )
    }
}

@Composable
private fun LanHostPortScanDialog(
    hostIp: String,
    initialProfile: LanScanProfile,
    initialCustomPorts: String,
    timeoutMs: Int,
    stateError: String,
    onDismiss: () -> Unit,
    onStart: (LanScanProfile, String) -> Unit,
) {
    var profile by remember(hostIp) { mutableStateOf(initialProfile) }
    var customPorts by remember(hostIp) { mutableStateOf(initialCustomPorts) }
    val planResult = remember(hostIp, profile, customPorts, timeoutMs) {
        buildLanHostPortScanPlan(
            hostIp = hostIp,
            profile = profile,
            customPortsInput = customPorts,
            timeoutMs = timeoutMs,
        )
    }
    val plan = planResult.plan
    val error = planResult.error.ifBlank { stateError }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Scan ports")
                Text(
                    text = hostIp,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "TCP connect scan on this host only. Full 1–65,535 port ranges are supported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LanScanProfile.entries.forEach { option ->
                        NrFilterChip(
                            selected = profile == option,
                            onClick = { profile = option },
                            label = option.label,
                        )
                    }
                }
                if (profile == LanScanProfile.CUSTOM) {
                    OutlinedTextField(
                        value = customPorts,
                        onValueChange = { customPorts = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Ports or ranges") },
                        placeholder = { Text("22, 80, 443, 8000-8100") },
                        singleLine = true,
                        isError = plan == null,
                    )
                }
                if (plan != null) {
                    val estimate = estimateLanScanDurationMs(
                        totalProbes = plan.totalProbes,
                        rateLimitPerSecond = plan.rateLimitPerSecond,
                    )
                    Text(
                        text = "${plan.ports.size} port${if (plan.ports.size == 1) "" else "s"} · " +
                            "~${formatLanScanDuration(estimate)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = if (plan.ports.size > 1_024) StatusAmber else StatusGreen,
                    )
                    if (plan.ports.size > 1_024) {
                        Text(
                            text = "Large range: the scan may take several minutes and stops automatically if you leave LAN Scanner.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                        )
                    }
                } else {
                    Text(
                        text = error.ifBlank { "Select valid ports." },
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusRed,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = plan != null,
                onClick = { onStart(profile, customPorts) },
            ) { Text("Start") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun LanNetworkIdentityRow(
    phoneIp: String,
    gatewayIp: String,
) {
    if (phoneIp.isBlank() && gatewayIp.isBlank()) {
        Text(
            text = "No active Wi-Fi/Ethernet LAN detected",
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (phoneIp.isNotBlank()) {
            LanNetworkIdentityPill(
                label = "This phone",
                value = phoneIp,
                modifier = Modifier.weight(1f),
            )
        }
        if (gatewayIp.isNotBlank()) {
            LanNetworkIdentityPill(
                label = "Local gateway",
                value = gatewayIp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LanNetworkIdentityPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(NrSurfaceVariant.copy(alpha = 0.62f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
            ),
            fontWeight = FontWeight.SemiBold,
            color = NrOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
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
        listOf(LanScanMode.ROUTE_DISCOVERY, LanScanMode.MANUAL_TARGETS).forEach { mode ->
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
    onModeChange: (LanScanMode) -> Unit,
    onTargetsChange: (String) -> Unit,
    onProfileChange: (LanScanProfile) -> Unit,
    onCustomPortsChange: (String) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onDiscoveryFirstChange: (Boolean) -> Unit,
    onOnlyHostsWithOpenPortsChange: (Boolean) -> Unit,
    onRequireOpenPortsEnabledChange: (Boolean) -> Unit,
    onRequiredPortsChange: (String) -> Unit,
) {
    val resolvedPorts = remember(state.profile, state.customPortsInput) {
        resolveLanPorts(state.profile, state.customPortsInput)
    }
    val headerSummary = when {
        routeMode && planError.isNotBlank() -> planError
        routeMode -> "Route Discovery · ${state.profile.label}"
        plan != null -> "Manual Target · ${plan.targetSummary}"
        planError.isNotBlank() -> planError
        else -> "Manual Target"
    }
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

            NrAnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.height(2.dp))
                    NrSectionLabel("Scan mode")
                    LanModeSelector(
                        selected = state.scanMode,
                        enabled = !state.running,
                        onSelect = onModeChange,
                    )
                    LanNetworkIdentityRow(
                        phoneIp = state.phoneIp,
                        gatewayIp = state.gatewayIp,
                    )
                    if (
                        !routeMode &&
                        state.detectedSubnetCidr.isNotBlank() &&
                        state.subnetCidr != state.detectedSubnetCidr
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            NrQuietButton(
                                text = "Use detected",
                                onClick = { onTargetsChange(state.detectedSubnetCidr) },
                                enabled = !state.running,
                                compact = true,
                            )
                        }
                    }
                    if (state.networkNotice.isNotBlank()) {
                        Text(
                            text = state.networkNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }

                    if (routeMode) {
                        Text(
                            text = "Automatically discovers private subnets and scans them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    } else {
                        OutlinedTextField(
                            value = state.subnetCidr,
                            onValueChange = onTargetsChange,
                            label = { Text("Targets") },
                            placeholder = { Text("192.168.1.0/24, 192.168.1.10-50") },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !state.running,
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = {
                                Text(
                                    when {
                                        plan != null -> {
                                            val groups = if (plan.targetGroups.size > 1) {
                                                " · ${plan.targetGroups.size} subnets"
                                            } else {
                                                ""
                                            }
                                            "${plan.targetSummary}$groups"
                                        }
                                        planError.isNotBlank() -> planError
                                        else -> "Enter an IP, CIDR, or range."
                                    },
                                )
                            },
                            isError = plan == null && state.subnetCidr.isNotBlank(),
                        )
                    }

                    NrSectionLabel("Scan behavior")
                    LanSettingSwitchRow(
                        label = "Discovery-first",
                        checked = state.discoveryFirst,
                        enabled = !state.running,
                        onCheckedChange = onDiscoveryFirstChange,
                    )

                    if (!routeMode && plan != null && plan.isLargeTarget) {
                        Text(
                            text = if (plan.discoveryFirst) {
                                "Large target: discovery probes run first, then selected ports on responders."
                            } else {
                                "Large target. Enable Discovery-first to scan responders first."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }

                    NrSectionLabel("Port profile")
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
                            label = { Text("Custom ports") },
                            placeholder = { Text("22,80,443,8000-8010") },
                            singleLine = true,
                            enabled = !state.running,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(customPortsBringIntoView)
                                .focusRequester(customPortsFocusRequester),
                            isError = resolvedPorts == null && state.customPortsInput.isNotBlank(),
                            supportingText = {
                                Text(
                                    if (resolvedPorts != null) {
                                        "${resolvedPorts.size} port${if (resolvedPorts.size == 1) "" else "s"}"
                                    } else if (state.customPortsInput.isBlank()) {
                                        "Enter ports or ranges."
                                    } else {
                                        "Enter valid ports or ranges (1-65535)."
                                    },
                                )
                            },
                        )
                    }

                    NrSectionLabel("Host inclusion")
                    LanSettingSwitchRow(
                        label = "Only hosts with open ports",
                        checked = state.onlyHostsWithOpenPorts,
                        enabled = !state.running,
                        onCheckedChange = onOnlyHostsWithOpenPortsChange,
                    )
                    LanSettingSwitchRow(
                        label = "Require specific open port(s)",
                        checked = state.requireOpenPortsEnabled,
                        enabled = !state.running,
                        onCheckedChange = onRequireOpenPortsEnabledChange,
                    )
                    if (state.requireOpenPortsEnabled) {
                        val requiredError = state.requireOpenPortsEnabled &&
                            planError.contains("required", ignoreCase = true)
                        OutlinedTextField(
                            value = state.requiredPortsInput,
                            onValueChange = onRequiredPortsChange,
                            label = { Text("Ports to require") },
                            placeholder = { Text("80,22,21") },
                            singleLine = true,
                            enabled = !state.running,
                            modifier = Modifier.fillMaxWidth(),
                            isError = requiredError,
                            supportingText = {
                                Text(
                                    if (requiredError) {
                                        planError
                                    } else {
                                        "Added to the scan if missing from the profile."
                                    },
                                )
                            },
                        )
                    }

                    NrSectionLabel("Timeout")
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
private fun LanSettingSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) NrOnSurface else NrOnSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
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
            if (state.running && state.totalProbes > 0) {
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
        colors = CardDefaults.cardColors(
            containerColor = androidx.compose.ui.graphics.lerp(
                NrSurfaceVariant,
                MaterialTheme.colorScheme.primary,
                0.10f,
            ),
        ),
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
    indented: Boolean = false,
    scanning: Boolean = false,
    pinging: Boolean = false,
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
            .then(if (indented) Modifier.padding(start = 14.dp) else Modifier)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = host.ip,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            when {
                pinging -> {
                    Spacer(Modifier.width(4.dp))
                    LanValuePill(text = "-ms", color = StatusAmber)
                }
                host.latencyMs != null -> {
                    Spacer(Modifier.width(4.dp))
                    LanValuePill(
                        text = "${host.latencyMs}ms",
                        color = lanLatencyPillColor(host.latencyMs),
                    )
                }
            }
            if (scanning) {
                Spacer(Modifier.width(4.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = StatusAmber,
                )
            }
            Spacer(Modifier.width(4.dp))
            LanRolePill(role = host.role)
            if (host.openPorts.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                LanValuePill(
                    text = lanHostPortCountLabel(host.openPorts.size),
                    color = StatusGreen,
                )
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
private fun LanHistoryTab(
    history: List<LanScanResult>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (history.isEmpty()) {
            item(key = "empty-history") {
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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = NrOnSurfaceVariant,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "No scan history yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            item(key = "history-header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saved scans (${history.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClear) { Text("Clear history") }
                }
            }
            items(history, key = { it.id }) { scan ->
                LanHistoryScanCard(scan = scan, formatter = formatter)
            }
            item(key = "history-bottom") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun LanHistoryScanCard(
    scan: LanScanResult,
    formatter: SimpleDateFormat,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = scan.subnetCidr.ifBlank { "Unknown target" },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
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
