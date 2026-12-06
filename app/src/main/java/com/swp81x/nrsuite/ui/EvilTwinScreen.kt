package com.swp81x.nrsuite.ui

import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.core.credentials.CapturedCredential
import com.swp81x.nrsuite.core.eapol.EapolHandshake
import com.swp81x.nrsuite.core.portal.PortalSessionMetrics
import com.swp81x.nrsuite.core.portal.PortalVisitor
import com.swp81x.nrsuite.core.wpa.EvilTwinResult
import com.swp81x.nrsuite.ui.components.ScanButtonContent
import com.swp81x.nrsuite.ui.components.HtmlTemplatesTab
import com.swp81x.nrsuite.ui.components.HtmlUploadSection
import com.swp81x.nrsuite.ui.components.PortalDnsHijackToggle
import com.swp81x.nrsuite.ui.components.PortalFirmwareNoticeToggle
import com.swp81x.nrsuite.ui.components.PortalVisitorsTab
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.ScanTargetList
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.WifiChannelStepper
import com.swp81x.nrsuite.ui.components.WifiChannelSummaryPill
import com.swp81x.nrsuite.ui.util.copyWithToast
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannelForAllowed
import org.json.JSONObject

@Composable
fun EvilTwinScreen(
    connected: Boolean,
    running: Boolean,
    starting: Boolean = false,
    stopping: Boolean = false,
    captureActive: Boolean = true,
    scanning: Boolean,
    networks: List<JSONObject>,
    allowedChannels: List<Int> = emptyList(),
    firmwareNoticeEnabled: Boolean = true,
    onFirmwareNoticeEnabledChange: (Boolean) -> Unit = {},
    dnsHijackEnabled: Boolean = true,
    onDnsHijackEnabledChange: (Boolean) -> Unit = {},
    saveHandshakePcap: Boolean = true,
    onSaveHandshakePcapChange: (Boolean) -> Unit = {},
    handshake: EapolHandshake,
    results: List<EvilTwinResult>,
    credentials: List<CapturedCredential> = emptyList(),
    metrics: PortalSessionMetrics = PortalSessionMetrics(),
    visitors: List<PortalVisitor> = emptyList(),
    eventLog: List<String>,
    selectedHtmlName: String?,
    selectedHtmlSize: Long?,
    htmlUploading: Boolean,
    htmlProgress: Int,
    htmlComplete: Boolean,
    onClearEventLog: () -> Unit,
    onClearVisitors: () -> Unit = {},
    onKickVisitor: (String) -> Unit = {},
    onScanWifi: () -> Unit,
    onChooseHtml: () -> Unit,
    htmlTemplates: List<com.swp81x.nrsuite.core.portal.HtmlTemplate> = emptyList(),
    htmlTemplateMessage: String? = null,
    htmlTemplateMessageIsError: Boolean = false,
    onImportHtmlTemplate: () -> Unit = {},
    onUseHtmlTemplate: (String) -> Unit = {},
    onRenameHtmlTemplate: (String, String) -> Unit = { _, _ -> },
    onDeleteHtmlTemplate: (String) -> Unit = {},
    onStart: (ssid: String, channel: Int, targetBssid: String) -> Unit,
    onStop: () -> Unit,
    onClearPasswords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ssid by rememberSaveable { mutableStateOf("Free WiFi") }
    var channel by rememberSaveable { mutableStateOf(6) }
    var targetBssid by rememberSaveable { mutableStateOf("") }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var targetExpanded by rememberSaveable { mutableStateOf(true) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val effectiveAllowedChannels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    LaunchedEffect(effectiveAllowedChannels) {
        channel = normalizeWifiChannelForAllowed(channel, effectiveAllowedChannels)
    }

    LaunchedEffect(running) {
        if (running) targetExpanded = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        PortalFirmwareNoticeToggle(
            enabled = firmwareNoticeEnabled,
            onEnabledChange = onFirmwareNoticeEnabledChange,
        )
        PortalDnsHijackToggle(
            enabled = dnsHijackEnabled,
            onEnabledChange = onDnsHijackEnabledChange,
        )
        Spacer(Modifier.height(6.dp))
        RoundedTabRow(
            selectedIndex = selectedTab,
            tabs = listOf(
                "Overview",
                "Logs (${eventLog.size})",
                "Visitors (${visitors.size})",
                "HTML Templates",
            ),
            onSelect = { selectedTab = it },
        )

        if (selectedTab == 0) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        if (running || handshake.m1 || handshake.m2 || handshake.m3 || handshake.m4 ||
            results.isNotEmpty()
        ) {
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
                            running && !captureActive -> "Evil Twin running · capture unavailable"
                            running -> "Evil Twin running"
                            results.isNotEmpty() -> "Stopped"
                            else -> "Capturing handshake"
                        },
                        color = when {
                            !connected -> StatusNeutral
                            running && !captureActive -> StatusAmber
                            running -> StatusGreen
                            results.isNotEmpty() -> StatusInfo
                            else -> StatusNeutral
                        },
                    )
                    if (running && !captureActive) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "The AP is running, but packet capture is not active. " +
                                "Stop and retry before relying on handshake results.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EapolBadge("M1", handshake.m1)
                        EapolBadge("M2", handshake.m2)
                        EapolBadge("M3", handshake.m3)
                        EapolBadge("M4", handshake.m4)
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

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
                    IconButton(onClick = { targetExpanded = !targetExpanded }) {
                        Icon(
                            imageVector = if (targetExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (targetExpanded) "Collapse target selection" else "Expand target selection",
                        )
                    }
                }
                NrAnimatedVisibility(visible = targetExpanded && !running) {
                    OutlinedButton(
                        onClick = onScanWifi,
                        enabled = connected && !scanning,
                    ) {
                        ScanButtonContent(
                            scanning = scanning,
                            idleLabel = "Scan WiFi for targets",
                        )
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
                            onToggle = { network ->
                                val bssidValue = network.optString("bssid")
                                targetBssid = bssidValue
                                channel = network.optInt("channel", channel)
                                val apSsid = network.optString("ssid")
                                if (apSsid.isNotBlank()) ssid = apSsid
                            },
                            enabled = !running && !scanning,
                        )
                    }
                }
                NrAnimatedVisibility(visible = targetExpanded) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Channel",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        WifiChannelSummaryPill(channel)
                    }
                    Spacer(Modifier.height(6.dp))
                    WifiChannelStepper(
                        value = channel,
                        enabled = !running,
                        onChannelChange = { channel = it },
                        allowedChannels = allowedChannels.ifEmpty {
                            com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Save 4-way handshake PCAP",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Off by default to avoid filling storage. " +
                                    "Password verification still runs in memory; enable " +
                                    "only when you need a PCAP for later analysis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = saveHandshakePcap,
                            onCheckedChange = onSaveHandshakePcapChange,
                            enabled = !running,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    HtmlUploadSection(
                        selectedName = selectedHtmlName,
                        selectedSizeBytes = selectedHtmlSize,
                        uploading = htmlUploading,
                        progress = htmlProgress,
                        completed = htmlComplete,
                        enabled = !running,
                        templates = htmlTemplates,
                        onSelectTemplate = onUseHtmlTemplate,
                        onChoose = onChooseHtml,
                    )
                }
            }
        }

        if (running || results.isNotEmpty()) {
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
                            clipboard.copyWithToast(context, results.joinToString("\n") { it.password }, "Passwords copied")
                        },
                        enabled = results.isNotEmpty(),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy passwords")
                    }
                    IconButton(onClick = onClearPasswords, enabled = results.isNotEmpty()) {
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
                                onClick = { clipboard.copyWithToast(context, result.password, "Password copied") },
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
        if (credentials.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            CapturedCredentialsZone(credentials)
        }
        Spacer(Modifier.height(80.dp))
        }
        } else if (selectedTab == 1) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Evil Twin logs (${eventLog.size})",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            clipboard.copyWithToast(context, eventLog.joinToString("\n"), "Logs copied")
                        },
                        enabled = eventLog.isNotEmpty(),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy logs")
                    }
                    IconButton(onClick = onClearEventLog, enabled = eventLog.isNotEmpty()) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear logs")
                    }
                }
                if (eventLog.isEmpty()) {
                    Text(
                        text = "Portal page views, client associations, and POST data will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                } else {
                    eventLog.reversed().forEach { line ->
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
        Spacer(Modifier.height(80.dp))
        }
        } else if (selectedTab == 2) {
        PortalVisitorsTab(
            visitors = visitors,
            onClearVisitors = onClearVisitors,
            onKickVisitor = onKickVisitor,
            modifier = Modifier.weight(1f),
            emptyText = "No Evil Twin visitors yet. Page views, form posts, MAC, IP, and User-Agent will appear here.",
        )
        } else {
            HtmlTemplatesTab(
                templates = htmlTemplates,
                message = htmlTemplateMessage,
                messageIsError = htmlTemplateMessageIsError,
                enabled = !running && !htmlUploading,
                selectedName = selectedHtmlName,
                onImport = onImportHtmlTemplate,
                onUse = {
                    onUseHtmlTemplate(it.id)
                    selectedTab = 0
                },
                onRename = { template, name -> onRenameHtmlTemplate(template.id, name) },
                onDelete = { onDeleteHtmlTemplate(it.id) },
                modifier = Modifier.weight(1f),
            )
        }

        if (confirmStart) {
            AlertDialog(
                onDismissRequest = { confirmStart = false },
                title = { Text("Start Evil Twin?") },
                text = {
                    Text(
                        "This starts an AP, optionally deauths the selected target, " +
                            "and captures EAPOL/password attempts.\n\n" +
                            "SSID: $ssid\n" +
                            "Channel: $channel\n" +
                            "Target: ${targetBssid.ifBlank { "none selected" }}\n\n" +
                            "Only use this on networks you own or are authorized to test.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmStart = false
                            onStart(ssid.trim(), channel, targetBssid.trim())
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
                title = { Text("Stop Evil Twin?") },
                text = { Text("This stops the portal, deauth workflow, and EAPOL capture.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmStop = false
                            onStop()
                        },
                    ) { Text("Stop") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmStop = false }) { Text("Cancel") }
                },
            )
        }

        }

        if (connected) {
            ModuleActionFab(
                onClick = {
                    when {
                        running -> confirmStop = true
                        targetBssid.isBlank() -> Toast.makeText(
                            context,
                            "Select a target network first.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        selectedHtmlName == null || htmlUploading -> {
                            targetExpanded = true
                            Toast.makeText(
                                context,
                                "Choose an HTML template or file first.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        else -> confirmStart = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                enabled = !starting && !stopping &&
                    (running || (!scanning && selectedHtmlName != null)),
                statusAction = if (running) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (starting || stopping) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (running) "Stop Evil Twin" else "Start Evil Twin",
                    )
                }
            }
        }
    }

}


@Composable
private fun EapolBadge(label: String, captured: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (captured) StatusGreen.copy(alpha = 0.16f) else NrSurfaceVariant,
        ),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.5.dp, if (captured) StatusGreen else NrOutline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = if (captured) StatusGreen else NrOnSurfaceVariant,
            )
            if (captured) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Captured",
                    tint = StatusGreen,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
