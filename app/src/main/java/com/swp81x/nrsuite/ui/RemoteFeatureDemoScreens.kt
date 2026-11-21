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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.NrSuiteApplication
import com.swp81x.nrsuite.RemotePortalFeature
import com.swp81x.nrsuite.clearRemotePortalLogsImpl
import com.swp81x.nrsuite.core.network.RemotePortalEventEntry
import com.swp81x.nrsuite.core.network.RemotePortalSubmissionEntry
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
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.PortalDnsHijackToggle
import com.swp81x.nrsuite.ui.components.PortalFirmwareNoticeToggle
import com.swp81x.nrsuite.ui.components.PortalVisitorsTab
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.ScanTargetList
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
internal fun RemoteEvilTwinDemoScreen(modifier: Modifier = Modifier) {
    RemotePortalFeatureScreen(
        feature = RemotePortalFeature.EVIL_TWIN,
        modifier = modifier,
    )
}

@Composable
private fun RemotePortalFeatureScreen(
    feature: RemotePortalFeature,
    modifier: Modifier = Modifier,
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
    val remoteLogs by viewModel.remotePortalLogs.collectAsState()
    val remoteEvents by viewModel.remotePortalEvents.collectAsState()
    val remoteSubmissions by viewModel.remotePortalSubmissions.collectAsState()
    val saveHandshakePcap by viewModel.evilTwinSavePcap.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var ssid by rememberSaveable(feature) {
        mutableStateOf(if (feature == RemotePortalFeature.EVIL_TWIN) "" else "Free WiFi")
    }
    var channel by rememberSaveable(feature) { mutableIntStateOf(6) }
    var targetBssid by rememberSaveable(feature) { mutableStateOf("") }
    var idleKickSeconds by rememberSaveable(feature) { mutableIntStateOf(120) }
    var selectedTab by rememberSaveable(feature) { mutableIntStateOf(0) }
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }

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
    val tabs = listOf(
        "Overview",
        "Logs (${remoteLogs.size})",
        "Visitors (${status.visitorCount})",
        "Events (${remoteEvents.size})",
        "Submissions (${remoteSubmissions.size})",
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
                            )
                        } else {
                            RemoteCaptivePortalOverview(
                                status = status,
                                busy = busy,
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
                        }
                        RemoteAuthorizedUseWarning()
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
                            logs = remoteLogs,
                            onClear = viewModel::clearRemotePortalLogsImpl,
                        )
                        RemoteAuthorizedUseWarning()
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
                3 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RemoteEventsCard(events = remoteEvents)
                        RemoteAuthorizedUseWarning()
                    }
                }
                4 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RemoteSubmissionsCard(submissions = remoteSubmissions)
                        RemoteAuthorizedUseWarning()
                    }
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

        if (profile.expectedDeviceId.isNotBlank() && profile.apiUrl.isNotBlank()) {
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
            if (expanded) {
                Spacer(Modifier.height(8.dp))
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
                    Text("Open Wi-Fi Connections")
                }
            }
        }
    }
}

@Composable
private fun RemoteCaptivePortalOverview(
    status: com.swp81x.nrsuite.core.network.RemotePortalStatus,
    busy: Boolean,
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
            }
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
                        Text("Save 4-way handshake PCAP", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Visible for UI parity. Remote capture/PCAP sync is not wired yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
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
                    text = "Remote session log (${logs.size})",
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
                    text = "Remote actions and errors will appear here.",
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

@Composable
private fun RemoteEventsCard(events: List<RemotePortalEventEntry>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "Remote portal events (${events.size})",
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            if (events.isEmpty()) {
                Text(
                    text = "No remote events captured yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                events.asReversed().forEach { event ->
                    Text(
                        text = "#${event.id} · ${event.type.ifBlank { "event" }} · " +
                            "uptime ${event.timestamp} ms" +
                            if (event.truncated) " · payload truncated" else "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = event.payloadJson,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteSubmissionsCard(submissions: List<RemotePortalSubmissionEntry>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = "Captured submissions (${submissions.size})",
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Raw form submissions may contain credentials. This view is for " +
                    "authorized testing only.",
                style = MaterialTheme.typography.bodySmall,
                color = StatusAmber,
            )
            Spacer(Modifier.height(6.dp))
            if (submissions.isEmpty()) {
                Text(
                    text = "No captive submissions captured yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                submissions.asReversed().forEach { submission ->
                    Text(
                        text = "#${submission.id} · uptime ${submission.timestamp} ms" +
                            if (submission.truncated) " · payload truncated" else "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = submission.payloadJson,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteAuthorizedUseWarning() {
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
