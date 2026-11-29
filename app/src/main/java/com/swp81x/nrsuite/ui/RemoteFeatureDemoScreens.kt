package com.swp81x.nrsuite.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.NrSuiteApplication
import com.swp81x.nrsuite.RemotePortalFeature
import com.swp81x.nrsuite.clearEvilTwinPasswordsImpl
import com.swp81x.nrsuite.clearRemotePortalEventsImpl
import com.swp81x.nrsuite.clearRemoteWifiScanImpl
import com.swp81x.nrsuite.core.eapol.EapolHandshake
import com.swp81x.nrsuite.core.network.RemoteHandshakeArtifact
import com.swp81x.nrsuite.core.network.RemotePortalEventEntry
import com.swp81x.nrsuite.core.network.RemotePortalStatus
import com.swp81x.nrsuite.core.portal.PortalSessionMetrics
import com.swp81x.nrsuite.clearRemotePortalLogsImpl
import com.swp81x.nrsuite.core.wpa.EvilTwinResult
import com.swp81x.nrsuite.core.portal.PortalVisitor
import com.swp81x.nrsuite.kickRemotePortalVisitorImpl
import com.swp81x.nrsuite.refreshRemotePortalStatusImpl
import com.swp81x.nrsuite.refreshRemoteWifiScanImpl
import com.swp81x.nrsuite.remotePortalPollDelayMs
import com.swp81x.nrsuite.selectRemoteHtmlTemplateImpl
import com.swp81x.nrsuite.startRemotePortalImpl
import com.swp81x.nrsuite.startRemoteWifiScanImpl
import com.swp81x.nrsuite.stopRemotePortalImpl
import com.swp81x.nrsuite.ui.components.HtmlTemplatesTab
import com.swp81x.nrsuite.ui.components.HtmlUploadSection
import com.swp81x.nrsuite.ui.components.DeviceHeapTelemetryRow
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.PortalDnsHijackToggle
import com.swp81x.nrsuite.ui.components.PortalFirmwareNoticeToggle
import com.swp81x.nrsuite.ui.components.PortalVisitorsTab
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.WifiChannelStepper
import com.swp81x.nrsuite.ui.components.WifiChannelSummaryPill
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.RemoteStatusCyan
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.copyWithToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun RemotePortalDemoScreen(modifier: Modifier = Modifier) {
    RemotePortalFeatureScreen(
        feature = RemotePortalFeature.CAPTIVE_PORTAL,
        modifier = modifier,
    )
}

@Composable
internal fun RemoteEvilTwinDemoScreen(
    modifier: Modifier = Modifier,
    onOpenHandshakeCapture: () -> Unit = {},
) {
    RemotePortalFeatureScreen(
        feature = RemotePortalFeature.EVIL_TWIN,
        modifier = modifier,
        onOpenHandshakeCapture = onOpenHandshakeCapture,
    )
}

@Composable
private fun RemotePortalFeatureScreen(
    feature: RemotePortalFeature,
    modifier: Modifier = Modifier,
    onOpenHandshakeCapture: () -> Unit = {},
) {
    val appContext = LocalContext.current.applicationContext
    val viewModel = remember(appContext) {
        (appContext as NrSuiteApplication).controller
    }
    val remote = LocalRemoteStatus.current
    val status by viewModel.remotePortalStatus.collectAsState()
    val busy by viewModel.remotePortalBusy.collectAsState()
    val profile by viewModel.networkModeProfile.collectAsState()
    val scanState by viewModel.remoteWifiScan.collectAsState()
    val scanBusy by viewModel.remoteWifiScanBusy.collectAsState()
    val firmwareNoticeEnabled by viewModel.portalFirmwareNoticeEnabled.collectAsState()
    val dnsHijackEnabled by viewModel.portalDnsHijackEnabled.collectAsState()
    val templates by viewModel.htmlTemplates.collectAsState()
    val templateMessage by viewModel.htmlTemplateMessage.collectAsState()
    val templateMessageIsError by viewModel.htmlTemplateMessageIsError.collectAsState()
    val remoteTemplateName by viewModel.remoteHtmlTemplateName.collectAsState()
    val remoteHtmlSelectedSize by viewModel.remoteHtmlSelectedSize.collectAsState()
    val remoteTemplateUploading by viewModel.remoteHtmlTemplateUploading.collectAsState()
    val remoteTemplateProgress by viewModel.remoteHtmlTemplateProgress.collectAsState()
    val remoteEvents by viewModel.remotePortalEvents.collectAsState()
    val portalCredentials by viewModel.portalCredentials.collectAsState()
    val evilTwinResults by viewModel.evilTwinResults.collectAsState()
    val portalMetrics by viewModel.portalMetrics.collectAsState()
    val evilTwinMetrics by viewModel.evilTwinMetrics.collectAsState()
    val portalHandshake by viewModel.portalHandshake.collectAsState()
    val saveHandshakePcap by viewModel.evilTwinSavePcap.collectAsState()
    val remoteHandshakeArtifact by viewModel.remoteHandshakeArtifact.collectAsState()
    val autoOpenWifiSettings by viewModel.remoteAutoOpenWifiSettings.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var ssid by rememberSaveable(feature) {
        mutableStateOf(if (feature == RemotePortalFeature.EVIL_TWIN) "" else "Free WiFi")
    }
    var channel by rememberSaveable(feature) { mutableIntStateOf(6) }
    var targetBssid by rememberSaveable(feature) { mutableStateOf("") }
    var idleKickSeconds by rememberSaveable(feature) { mutableIntStateOf(120) }
    var selectedTab by rememberSaveable(feature) { mutableIntStateOf(0) }
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
    var configExpanded by rememberSaveable(feature) { mutableStateOf(true) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var attachHandshake by rememberSaveable(feature) { mutableStateOf(false) }
    var showNoHandshakeDialog by rememberSaveable { mutableStateOf(false) }
    var hasSeenRemoteReachable by rememberSaveable { mutableStateOf(false) }
    var autoOpenedWifiSettings by rememberSaveable { mutableStateOf(false) }

    val remoteHtmlFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setRemoteHtmlFile(uri, null)
        }
    }

    val templateImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importHtmlTemplate(uri, null)
        }
    }

    LaunchedEffect(feature) {
        while (isActive) {
            viewModel.refreshRemotePortalStatusImpl(feature)
            delay(viewModel.remotePortalPollDelayMs())
        }
    }
    LaunchedEffect(status.running) {
        if (status.running) configExpanded = false
    }
    LaunchedEffect(status.reachable, status.transitionPending, autoOpenWifiSettings) {
        if (status.reachable) {
            hasSeenRemoteReachable = true
            autoOpenedWifiSettings = false
        } else if (hasSeenRemoteReachable && autoOpenWifiSettings && !autoOpenedWifiSettings) {
            autoOpenedWifiSettings = true
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.clearRemoteWifiScanImpl() }
    }

    val selectedTemplate = templates.firstOrNull { it.name == remoteTemplateName }
    val selectedHtmlSize = remoteHtmlSelectedSize ?: selectedTemplate?.sizeBytes
    val scanJson = remember(scanState.networks) {
        scanState.networks.map { network ->
            JSONObject().apply {
                put("ssid", network.ssid)
                put("bssid", network.bssid)
                put("channel", network.channel)
                put("rssi", network.rssi)
                put("security", network.security)
            }
        }
    }
    val remoteEventLogLines = remember(remoteEvents) {
        remoteEvents.map { remoteEventLogLine(it) }
    }
    val tabs = listOf(
        "Overview",
        "Logs (${remoteEventLogLines.size})",
        "Visitors (${status.visitorCount})",
        "HTML Templates",
    )

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PortalFirmwareNoticeToggle(
                enabled = firmwareNoticeEnabled,
                onEnabledChange = viewModel::setPortalFirmwareNoticeEnabled,
            )
            PortalDnsHijackToggle(
                enabled = dnsHijackEnabled,
                onEnabledChange = viewModel::setPortalDnsHijackEnabled,
            )
            Spacer(Modifier.height(6.dp))
            RoundedTabRow(
                selectedIndex = selectedTab,
                tabs = tabs,
                onSelect = { selectedTab = it },
                enabled = { !busy },
            )

            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RemoteApiStatusCard(
                            status = status,
                            apiUrl = profile.apiUrl,
                            remoteReady = remote.kind == RemoteStatusKind.READY,
                            busy = busy,
                            onRefresh = {
                                scope.launch { viewModel.refreshRemotePortalStatusImpl(feature) }
                            },
                            onOpenWifiSettings = {
                                context.startActivity(
                                    Intent(Settings.ACTION_WIFI_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            },
                        )

                        if (feature == RemotePortalFeature.EVIL_TWIN) {
                            RemoteEvilTwinStatusCard(
                                status = status,
                                metrics = evilTwinMetrics,
                                handshake = portalHandshake,
                                connected = remote.kind == RemoteStatusKind.READY,
                            )
                            RemoteEvilTwinOverview(
                                status = status,
                                busy = busy,
                                scanning = scanState.scanning,
                                scanBusy = scanBusy,
                                networks = scanJson,
                                scanError = scanState.error,
                                targetExpanded = targetExpanded,
                                onToggleTarget = { targetExpanded = !targetExpanded },
                                targetBssid = targetBssid,
                                ssid = ssid,
                                channel = channel,
                                allowedChannels = WIFI_AUTO_CHANNELS,
                                onScan = viewModel::startRemoteWifiScanImpl,
                                onRefreshScan = viewModel::refreshRemoteWifiScanImpl,
                                onUseNetwork = { network ->
                                    val bssidValue = network.optString("bssid")
                                    targetBssid = bssidValue
                                    channel = network.optInt("channel", channel).coerceIn(1, 14)
                                    val apSsid = network.optString("ssid")
                                    if (apSsid.isNotBlank()) ssid = apSsid
                                },
                                onChannelChange = { channel = it.coerceIn(1, 14) },
                                saveHandshakePcap = saveHandshakePcap,
                                onSaveHandshakePcapChange = viewModel::setEvilTwinSavePcap,
                                selectedHtmlName = remoteTemplateName,
                                selectedHtmlSize = selectedHtmlSize,
                                htmlUploading = remoteTemplateUploading,
                                htmlProgress = remoteTemplateProgress,
                                htmlComplete = status.templateComplete,
                                templates = templates,
                                onSelectTemplate = viewModel::selectRemoteHtmlTemplateImpl,
                                onChooseHtml = {
                                    remoteHtmlFilePicker.launch(
                                        arrayOf("text/html", "text/plain", "*/*"),
                                    )
                                },
                                idleKickSeconds = idleKickSeconds,
                                onIdleKickSecondsChange = { idleKickSeconds = it },
                                handshakeAvailable = remoteHandshakeArtifact?.bssid
                                    ?.equals(targetBssid, ignoreCase = true) == true,
                                handshakeLabel = remoteHandshakeArtifact?.handshakeId.orEmpty(),
                                handshakeSsid = remoteHandshakeArtifact?.ssid.orEmpty(),
                                handshakeBssid = remoteHandshakeArtifact?.bssid.orEmpty(),
                                attachHandshake = attachHandshake,
                                onAttachHandshakeChange = { attachHandshake = it },
                                onCaptureHandshake = { showNoHandshakeDialog = true },
                            )
                            if (status.running || evilTwinResults.isNotEmpty()) {
                                RemoteEvilTwinCapturedPasswordsCard(
                                    results = evilTwinResults,
                                    onClear = viewModel::clearEvilTwinPasswordsImpl,
                                    clipboard = clipboard,
                                )
                            }
                        } else {
                            RemoteCaptivePortalOverview(
                                status = status,
                                busy = busy,
                                configExpanded = configExpanded,
                                onConfigToggle = { configExpanded = !configExpanded },
                                ssid = ssid,
                                onSsidChange = { ssid = it.take(32) },
                                channel = channel,
                                onChannelChange = { channel = it.coerceIn(1, 14) },
                                allowedChannels = WIFI_AUTO_CHANNELS,
                                selectedHtmlName = remoteTemplateName,
                                selectedHtmlSize = selectedHtmlSize,
                                htmlUploading = remoteTemplateUploading,
                                htmlProgress = remoteTemplateProgress,
                                htmlComplete = status.templateComplete,
                                templates = templates,
                                onSelectTemplate = viewModel::selectRemoteHtmlTemplateImpl,
                                onChooseHtml = {
                                    remoteHtmlFilePicker.launch(
                                        arrayOf("text/html", "text/plain", "*/*"),
                                    )
                                },
                                idleKickSeconds = idleKickSeconds,
                                onIdleKickSecondsChange = { idleKickSeconds = it },
                            )
                            ResultZone(
                                connected = remote.kind == RemoteStatusKind.READY,
                                running = status.running,
                                starting = busy && status.transitionPending,
                                htmlSize = status.templateSize,
                                htmlComplete = status.templateComplete,
                                activeSsid = ssid,
                                activeChannel = channel,
                                portalViews = portalMetrics.pageViews,
                                portalClients = portalMetrics.clientsAssociated,
                                capturedData = portalMetrics.capturedPosts,
                            )
                            if (portalCredentials.isNotEmpty()) {
                                CapturedCredentialsZone(credentials = portalCredentials)
                            }
                        }
                        RemoteAuthorizedUseWarning()
                        Spacer(Modifier.height(80.dp))
                    }
                }
                1 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RemoteLogsCard(
                            logs = remoteEventLogLines,
                            onClear = viewModel::clearRemotePortalEventsImpl,
                        )
                        RemoteAuthorizedUseWarning()
                        Spacer(Modifier.height(80.dp))
                    }
                }
                2 -> {
                    PortalVisitorsTab(
                        visitors = status.visitors,
                        onClearVisitors = {},
                        onKickVisitor = viewModel::kickRemotePortalVisitorImpl,
                        modifier = Modifier.weight(1f),
                        emptyText = "No remote visitors yet.",
                    )
                }
                else -> {
                    HtmlTemplatesTab(
                        templates = templates,
                        message = templateMessage,
                        messageIsError = templateMessageIsError,
                        enabled = !status.running && !remoteTemplateUploading,
                        selectedName = remoteTemplateName,
                        onImport = {
                            templateImportPicker.launch(
                                arrayOf("text/html", "text/plain", "*/*"),
                            )
                        },
                        onUse = { template ->
                            viewModel.selectRemoteHtmlTemplateImpl(template.id)
                            selectedTab = 0
                        },
                        onRename = { template, name ->
                            viewModel.renameHtmlTemplate(template.id, name)
                        },
                        onDelete = { template ->
                            viewModel.deleteHtmlTemplate(template.id)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (profile.expectedDeviceId.isNotBlank() &&
            profile.apiUrl.isNotBlank() &&
            status.reachable
        ) {
            ModuleActionFab(
                onClick = {
                    when {
                        status.running || status.transitionPending -> confirmStop = true
                        remoteTemplateName == null -> Toast.makeText(
                            context,
                            "Choose an HTML template or file first.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        remoteTemplateUploading -> Toast.makeText(
                            context,
                            "Wait for the HTML upload to finish.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        feature == RemotePortalFeature.EVIL_TWIN && targetBssid.isBlank() -> Toast.makeText(
                            context,
                            "Select a target network first.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        else -> confirmStart = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                enabled = !busy && (status.running || !scanState.scanning),
                statusAction = if (status.running) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (status.running) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (status.running) "Stop remote session" else "Start remote session",
                    )
                }
            }
        }
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start Remote ${feature.label}?") },
            text = {
                Text(
                    "The selected HTML will be uploaded and confirmed before the AP starts. " +
                        "If upload fails, the AP will not start.\n\n" +
                        "SSID: $ssid\n" +
                        "Channel: $channel\n" +
                        "Target: ${targetBssid.ifBlank { "none" }}\n\n" +
                        "The phone may disconnect while the device changes AP. Only use this " +
                        "on networks and devices you own or are authorized to test.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        viewModel.startRemotePortalImpl(
                            feature = feature,
                            ssid = ssid,
                            channel = channel,
                            targetBssid = targetBssid,
                            idleKickSeconds = idleKickSeconds,
                            showNotice = firmwareNoticeEnabled,
                            dnsHijack = dnsHijackEnabled,
                            handshakeId = if (
                                feature == RemotePortalFeature.EVIL_TWIN &&
                                attachHandshake &&
                                remoteHandshakeArtifact?.bssid
                                    ?.equals(targetBssid, ignoreCase = true) == true
                            ) {
                                remoteHandshakeArtifact?.handshakeId.orEmpty()
                            } else {
                                ""
                            },
                        )
                    },
                ) { Text("Start") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop Remote ${feature.label}?") },
            text = { Text("This stops the portal AP and restores the management AP.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStop = false
                        viewModel.stopRemotePortalImpl(feature)
                    },
                ) { Text("Stop") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text("Cancel") }
            },
        )
    }

    if (showNoHandshakeDialog) {
        AlertDialog(
            onDismissRequest = { showNoHandshakeDialog = false },
            title = { Text("No handshake for this target") },
            text = {
                Text(
                    "There is no downloaded handshake matching ${targetBssid.ifBlank { "the selected target" }}. " +
                        "You can continue without one; submitted credentials will remain pending " +
                        "until a matching handshake is attached.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNoHandshakeDialog = false
                        onOpenHandshakeCapture()
                    },
                ) { Text("Capture handshake") }
            },
            dismissButton = {
                TextButton(onClick = { showNoHandshakeDialog = false }) {
                    Text("Continue without")
                }
            },
        )
    }
}

@Composable
private fun RemoteApiStatusCard(
    status: com.swp81x.nrsuite.core.network.RemotePortalStatus,
    apiUrl: String,
    remoteReady: Boolean,
    busy: Boolean,
    onRefresh: () -> Unit,
    onOpenWifiSettings: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val needsAttention = status.transitionPending || !status.reachable ||
        status.lastError.isNotBlank() || (!remoteReady && !status.reachable)
    LaunchedEffect(needsAttention) {
        if (needsAttention) expanded = true
    }
    val statusColor = when {
        status.running && status.reachable -> StatusGreen
        status.transitionPending -> StatusAmber
        status.reachable -> RemoteStatusCyan
        else -> StatusNeutral
    }
    val statusText = when {
        status.transitionPending -> "Transition / reconnect required"
        status.running && status.operatorRegistered -> "Running · operator registered"
        status.running -> "Running · operator not registered"
        status.reachable -> "Remote API ready"
        else -> "Remote API offline"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(9.dp).background(statusColor, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                    modifier = Modifier.weight(1f),
                )
                if (busy || status.transitionPending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = RemoteStatusCyan,
                    )
                }
                IconButton(onClick = onRefresh, enabled = !busy) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Remote API", tint = RemoteStatusCyan)
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse remote details" else "Expand remote details",
                    )
                }
            }
            Text(
                text = "API: ${apiUrl.ifBlank { "not configured" }}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
            if (status.heapBytes > 0 || status.heapMaxAllocBytes > 0) {
                Spacer(Modifier.height(8.dp))
                DeviceHeapTelemetryRow(
                    heapBytes = status.heapBytes,
                    largestBlockBytes = status.heapMaxAllocBytes,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                if (status.heapMinFreeBytes > 0 || status.uptimeMs > 0 || status.resetReason.isNotBlank()) {
                    Text(
                        text = "min free ${status.heapMinFreeBytes / 1024} KiB · " +
                            "uptime ${status.uptimeMs / 1000}s" +
                            status.resetReason.takeIf { it.isNotBlank() }
                                ?.let { " · reset $it" }.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (status.message.isNotBlank()) {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.reachable) NrOnSurfaceVariant else StatusAmber,
                    )
                }
                if (status.lastError.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(status.lastError, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenWifiSettings, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Wi-Fi settings")
                }
            }
        }
    }
}

@Composable
private fun RemoteCaptivePortalOverview(
    status: com.swp81x.nrsuite.core.network.RemotePortalStatus,
    busy: Boolean,
    configExpanded: Boolean,
    onConfigToggle: () -> Unit,
    ssid: String,
    onSsidChange: (String) -> Unit,
    channel: Int,
    onChannelChange: (Int) -> Unit,
    allowedChannels: List<Int>,
    selectedHtmlName: String?,
    selectedHtmlSize: Long?,
    htmlUploading: Boolean,
    htmlProgress: Int,
    htmlComplete: Boolean,
    templates: List<com.swp81x.nrsuite.core.portal.HtmlTemplate>,
    onSelectTemplate: (String) -> Unit,
    onChooseHtml: () -> Unit,
    idleKickSeconds: Int,
    onIdleKickSecondsChange: (Int) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Portal configuration", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (status.running) "Portal running" else "Soft AP + DNS + HTTP server",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                IconButton(onClick = onConfigToggle) {
                    Icon(
                        imageVector = if (configExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (configExpanded) "Collapse" else "Expand",
                    )
                }
            }
            NrAnimatedVisibility(visible = configExpanded) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = ssid,
                        onValueChange = onSsidChange,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !status.running && !busy,
                        label = { Text("SSID") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Channel", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        WifiChannelSummaryPill(channel)
                    }
                    Spacer(Modifier.height(6.dp))
                    WifiChannelStepper(
                        value = channel,
                        enabled = !status.running && !busy,
                        onChannelChange = onChannelChange,
                        allowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS },
                    )
                    Spacer(Modifier.height(12.dp))
                    HtmlUploadSection(
                        selectedName = selectedHtmlName,
                        selectedSizeBytes = selectedHtmlSize,
                        uploading = htmlUploading,
                        progress = htmlProgress,
                        completed = htmlComplete,
                        enabled = !status.running && !busy,
                        templates = templates,
                        onSelectTemplate = onSelectTemplate,
                        onChoose = onChooseHtml,
                    )
                    Spacer(Modifier.height(10.dp))
                    RemoteIdleKickChips(
                        idleKickSeconds = idleKickSeconds,
                        enabled = !status.running && !busy,
                        onChange = onIdleKickSecondsChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteEvilTwinOverview(
    status: com.swp81x.nrsuite.core.network.RemotePortalStatus,
    busy: Boolean,
    scanning: Boolean,
    scanBusy: Boolean,
    networks: List<JSONObject>,
    scanError: String,
    targetExpanded: Boolean,
    onToggleTarget: () -> Unit,
    targetBssid: String,
    ssid: String,
    channel: Int,
    allowedChannels: List<Int>,
    onScan: () -> Unit,
    onRefreshScan: () -> Unit,
    onUseNetwork: (JSONObject) -> Unit,
    onChannelChange: (Int) -> Unit,
    saveHandshakePcap: Boolean,
    onSaveHandshakePcapChange: (Boolean) -> Unit,
    selectedHtmlName: String?,
    selectedHtmlSize: Long?,
    htmlUploading: Boolean,
    htmlProgress: Int,
    htmlComplete: Boolean,
    templates: List<com.swp81x.nrsuite.core.portal.HtmlTemplate>,
    onSelectTemplate: (String) -> Unit,
    onChooseHtml: () -> Unit,
    idleKickSeconds: Int,
    onIdleKickSecondsChange: (Int) -> Unit,
    handshakeAvailable: Boolean,
    handshakeLabel: String,
    handshakeSsid: String,
    handshakeBssid: String,
    attachHandshake: Boolean,
    onAttachHandshakeChange: (Boolean) -> Unit,
    onCaptureHandshake: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Target network", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = targetBssid.ifBlank { "Scan and select an access point" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleTarget) {
                    Icon(
                        imageVector = if (targetExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (targetExpanded) "Collapse target selection" else "Expand target selection",
                    )
                }
            }
            if (targetExpanded && !status.running) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onScan,
                    enabled = !scanBusy && !scanning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ScanButtonContent(scanning = scanning, idleLabel = "Scan WiFi for targets")
                }
                if (scanError.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(scanError, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                }
                if (networks.isEmpty() && !scanning) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tap \"Scan WiFi for targets\" to find nearby access points.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                if (networks.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    ScanTargetList(
                        networks = networks,
                        selectedBssids = setOf(targetBssid),
                        onToggle = onUseNetwork,
                        enabled = !status.running && !scanning && !scanBusy,
                    )
                }
            }
            if (targetExpanded) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Channel", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    WifiChannelSummaryPill(channel)
                }
                Spacer(Modifier.height(6.dp))
                WifiChannelStepper(
                    value = channel,
                    enabled = !status.running && !busy,
                    onChannelChange = onChannelChange,
                    allowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS },
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Attach captured handshake", style = MaterialTheme.typography.bodyMedium)
                        if (handshakeAvailable) {
                            Text(
                                text = handshakeLabel.ifBlank { "Captured handshake ready" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = StatusGreen,
                            )
                            if (handshakeSsid.isNotBlank() || handshakeBssid.isNotBlank()) {
                                Text(
                                    text = listOf(
                                        handshakeSsid.takeIf { it.isNotBlank() }?.let { "SSID $it" },
                                        handshakeBssid.takeIf { it.isNotBlank() }?.let { "BSSID $it" },
                                    ).filterNotNull().joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = NrOnSurfaceVariant,
                                )
                            }
                        } else {
                            Text(
                                text = "No captured handshake for this target.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = attachHandshake && handshakeAvailable,
                        onCheckedChange = onAttachHandshakeChange,
                        enabled = !status.running && handshakeAvailable,
                    )
                }
                if (!handshakeAvailable && targetBssid.isNotBlank() && !status.running) {
                    TextButton(onClick = onCaptureHandshake) {
                        Text("Capture a handshake for this target")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Export handshake PCAP", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Captured EAPOL frames are synced over the authenticated Remote API when enabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = saveHandshakePcap,
                        onCheckedChange = onSaveHandshakePcapChange,
                        enabled = !status.running,
                    )
                }
                Spacer(Modifier.height(8.dp))
                HtmlUploadSection(
                    selectedName = selectedHtmlName,
                    selectedSizeBytes = selectedHtmlSize,
                    uploading = htmlUploading,
                    progress = htmlProgress,
                    completed = htmlComplete,
                    enabled = !status.running && !busy,
                    templates = templates,
                    onSelectTemplate = onSelectTemplate,
                    onChoose = onChooseHtml,
                )
            }
            Spacer(Modifier.height(10.dp))
            RemoteIdleKickChips(
                idleKickSeconds = idleKickSeconds,
                enabled = !status.running && !busy,
                onChange = onIdleKickSecondsChange,
            )
        }
    }
}

@Composable
private fun RemoteIdleKickChips(
    idleKickSeconds: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    Text(
        text = "Auto-kick idle visitors",
        style = MaterialTheme.typography.bodySmall,
        color = NrOnSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0 to "Off", 60 to "60 s", 120 to "120 s").forEach { (seconds, label) ->
            NrFilterChip(
                selected = idleKickSeconds == seconds,
                onClick = { onChange(seconds) },
                label = label,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun RemoteLogsCard(
    logs: List<String>,
    onClear: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Portal event log (${logs.size})",
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear, enabled = logs.isNotEmpty()) {
                    Text("Clear")
                }
            }
            Spacer(Modifier.height(6.dp))
            if (logs.isEmpty()) {
                Text(
                    text = "Portal page views, client events, and submissions will appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                logs.asReversed().forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

private fun remoteEventLogLine(event: RemotePortalEventEntry): String {
    val payload = runCatching { JSONObject(event.payloadJson) }.getOrNull()
    val detail = when (event.type) {
        "portal_client_seen" -> {
            val ip = payload?.optString("ip", "unknown").orEmpty()
            val request = payload?.optString("request_type", "").orEmpty()
            "$ip $request".trim()
        }
        "portal_viewed" ->
            "GET / from ${payload?.optString("client_ip", "unknown").orEmpty()}"
        "captive_data" -> {
            val ip = payload?.optString("ip", "unknown").orEmpty()
            val request = payload?.optString("request_type", "").orEmpty()
            "Captive data from $ip · $request".trim()
        }
        "portal_sta_count" ->
            "clients=${payload?.optInt("clients", 0) ?: 0}"
        "portal_client_kicked" -> {
            val mac = payload?.optString("mac", "unknown").orEmpty()
            val reason = payload?.optString("reason", "manual").orEmpty()
            "$mac · $reason"
        }
        else -> payload?.toString().orEmpty()
    }
    return "#${event.id} ${event.type}" + detail.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
}

@Composable
private fun RemoteEvilTwinStatusCard(
    status: RemotePortalStatus,
    metrics: PortalSessionMetrics,
    handshake: EapolHandshake,
    connected: Boolean,
) {
    if (!status.running && !status.handshakeAttached &&
        !handshake.m1 && !handshake.m2 && !handshake.m3 && !handshake.m4) {
        return
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "Evil Twin status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            StatusIndicator(
                label = when {
                    !connected -> "No device connected"
                    status.running -> "Evil Twin running"
                    else -> "Stopped"
                },
                color = when {
                    !connected -> StatusNeutral
                    status.running -> StatusGreen
                    else -> StatusNeutral
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RemoteEapolBadge("M1", handshake.m1)
                RemoteEapolBadge("M2", handshake.m2)
                RemoteEapolBadge("M3", handshake.m3)
                RemoteEapolBadge("M4", handshake.m4)
            }
            Spacer(Modifier.height(8.dp))
            val attachedText = when {
                status.handshakeAttached ->
                    "Attached handshake · ${status.handshakeId.ifBlank { "ready" }}"
                handshake.m1 || handshake.m2 || handshake.m3 || handshake.m4 ->
                    "Handshake material loaded for offline verification"
                status.running -> "No handshake attached"
                else -> "No active Evil Twin session"
            }
            Text(
                text = attachedText,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = if (status.handshakeAttached || handshake.m1) StatusGreen else NrOnSurfaceVariant,
            )
            if (status.handshakeSsid.isNotBlank() || status.handshakeStation.isNotBlank()) {
                Text(
                    text = listOf(
                        status.handshakeSsid.takeIf { it.isNotBlank() }?.let { "SSID $it" },
                        status.handshakeStation.takeIf { it.isNotBlank() }?.let { "client $it" },
                    ).filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Views ${metrics.pageViews} · clients ${metrics.clientsAssociated} · " +
                    "posts ${metrics.capturedPosts}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RemoteEapolBadge(label: String, captured: Boolean) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = if (captured) StatusGreen else NrOnSurfaceVariant,
        modifier = Modifier
            .background(
                if (captured) StatusGreen.copy(alpha = 0.16f) else NrSurfaceVariant,
                RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 7.dp, vertical = 4.dp),
    )
}

@Composable
private fun RemoteEvilTwinCapturedPasswordsCard(
    results: List<EvilTwinResult>,
    onClear: () -> Unit,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Captured passwords (${results.size})",
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        clipboard.copyWithToast(
                            context,
                            results.joinToString("\n") { it.password },
                            "Passwords copied",
                        )
                    },
                    enabled = results.isNotEmpty(),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy passwords")
                }
                IconButton(onClick = onClear, enabled = results.isNotEmpty()) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear passwords")
                }
            }
            if (results.isEmpty()) {
                Text(
                    text = "No password captured yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                results.reversed().forEach { result ->
                    val statusColor = when (result.status) {
                        EvilTwinResult.Status.CORRECT -> StatusGreen
                        EvilTwinResult.Status.INCORRECT -> MaterialTheme.colorScheme.error
                        EvilTwinResult.Status.PENDING -> Color(0xFF3D9BFF)
                        EvilTwinResult.Status.INVALID_LENGTH -> StatusAmber
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "[${result.timestamp}] ${result.password}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = statusColor,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = when (result.status) {
                                    EvilTwinResult.Status.CORRECT -> Icons.Default.CheckCircle
                                    EvilTwinResult.Status.INCORRECT -> Icons.Default.ErrorOutline
                                    EvilTwinResult.Status.PENDING -> Icons.Default.Schedule
                                    EvilTwinResult.Status.INVALID_LENGTH -> Icons.Default.WarningAmber
                                },
                                contentDescription = when (result.status) {
                                    EvilTwinResult.Status.CORRECT -> "Correct password"
                                    EvilTwinResult.Status.INCORRECT -> "Incorrect password"
                                    EvilTwinResult.Status.PENDING -> "Pending verification"
                                    EvilTwinResult.Status.INVALID_LENGTH -> "Invalid password length"
                                },
                                tint = statusColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.copyWithToast(context, result.password, "Password copied")
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy password",
                                tint = NrOnSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            val verificationText = when {
                results.any { it.status == EvilTwinResult.Status.CORRECT } ->
                    "A submitted password matched the captured WPA2 handshake."
                results.any { it.status == EvilTwinResult.Status.INCORRECT } ->
                    "Submitted passwords were checked against the captured WPA2 handshake."
                results.any { it.status == EvilTwinResult.Status.PENDING } ->
                    "Waiting for a complete M1 + M2 handshake with matching BSSID/STA before verification."
                results.any { it.status == EvilTwinResult.Status.INVALID_LENGTH } ->
                    "One or more submitted passwords are outside the WPA2 passphrase length range (8-63 characters)."
                else ->
                    "WPA2 verification runs automatically after a password is submitted and matching M1 + M2 material is captured."
            }
            Text(
                text = verificationText,
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    results.any { it.status == EvilTwinResult.Status.CORRECT } -> StatusGreen
                    results.any { it.status == EvilTwinResult.Status.INCORRECT } -> MaterialTheme.colorScheme.error
                    results.any { it.status == EvilTwinResult.Status.PENDING } -> StatusAmber
                    results.any { it.status == EvilTwinResult.Status.INVALID_LENGTH } -> StatusAmber
                    else -> NrOnSurfaceVariant
                },
            )
        }
    }
}

@Composable
internal fun RemoteAuthorizedUseWarning() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = StatusAmber,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Authorized testing only. The Remote API is reached over the " +
                    "captive portal AP; do not treat this transport as confidential.",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
    }
}
