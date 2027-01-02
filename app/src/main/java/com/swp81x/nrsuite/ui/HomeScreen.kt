package com.swp81x.nrsuite.ui

import android.widget.Toast
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.swp81x.nrsuite.ui.theme.LogColorError
import com.swp81x.nrsuite.ui.theme.LogColorInfo
import com.swp81x.nrsuite.ui.theme.LogColorSuccess
import com.swp81x.nrsuite.ui.theme.LogColorUsb
import com.swp81x.nrsuite.feature.ir.presentation.components.IrModuleConfigRow
import com.swp81x.nrsuite.core.flasher.FirmwareFlashDevicePhase
import com.swp81x.nrsuite.core.flasher.FirmwareFlashDeviceState
import com.swp81x.nrsuite.core.terminal.TerminalShortcut
import com.swp81x.nrsuite.core.terminal.terminalShortcutParameterNames
import com.swp81x.nrsuite.ui.components.NrCompactPrimaryButton
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.Cc1101ModuleConfigRow
import com.swp81x.nrsuite.ui.components.Nrf24ModuleConfigRow
import com.swp81x.nrsuite.ui.components.RfidModuleConfigRow
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.history.HistoryEntry
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.NrSuiteApplication
import com.swp81x.nrsuite.core.oui.OuiDatabaseStatus
import com.swp81x.nrsuite.feature.ir.IrDatabaseMetadata
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.feature.ir.IrDatabasePhase
import com.swp81x.nrsuite.feature.ir.IrDatabaseUiState
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.update.AppUpdateInfo
import com.swp81x.nrsuite.core.update.AppUpdateDownloadState
import com.swp81x.nrsuite.core.update.FirmwareUpdateInfo
import com.swp81x.nrsuite.core.update.FirmwareAssetDownloadState
import com.swp81x.nrsuite.core.update.ReleaseInfo
import com.swp81x.nrsuite.core.usb.UsbSerialDevice
import com.swp81x.nrsuite.ui.components.ConnectionDiagnosticSummary
import com.swp81x.nrsuite.ui.components.FirmwareUpdateInlineNotice
import com.swp81x.nrsuite.ui.components.ModuleCard
import com.swp81x.nrsuite.ui.components.ModuleActivityState
import com.swp81x.nrsuite.ui.components.WebModeStatusCard
import com.swp81x.nrsuite.ui.components.ModuleCardSpec
import com.swp81x.nrsuite.ui.components.moduleActivityColor
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.theme.CategoryDetectionBlue
import com.swp81x.nrsuite.ui.theme.NrAccent
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.RemoteStatusCyan
import com.swp81x.nrsuite.ui.theme.categoryColor
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import com.swp81x.nrsuite.core.log.LogEntry
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.ui.theme.LogBgError

internal val LocalSerialMonitorBusyDeviceId = compositionLocalOf<Int?> { null }

@Composable
internal fun ConnectionStatusIndicator(
    state: ConnectionState,
    hasDevices: Boolean,
    hasPermission: Boolean,
    hasPendingPermissions: Boolean,
    onClick: (() -> Unit)? = null,
) {
    val remoteStatus = LocalRemoteStatus.current
    val showRemote = state is ConnectionState.Disconnected &&
        !hasDevices &&
        remoteStatus.kind == RemoteStatusKind.READY
    val (label, color) = if (showRemote) {
        "Remote" to when (remoteStatus.kind) {
            RemoteStatusKind.READY -> RemoteStatusCyan
            RemoteStatusKind.CHECKING,
            RemoteStatusKind.ATTENTION -> StatusAmber
            RemoteStatusKind.HIDDEN -> StatusNeutral
        }
    } else {
        when (state) {
            ConnectionState.Disconnected -> when {
                hasPendingPermissions -> "Connect" to StatusAmber
                hasDevices && hasPermission -> "Connect" to CategoryDetectionBlue
                hasDevices -> "Unpaired" to CategoryDetectionBlue
                else -> "Offline" to StatusNeutral
            }
            ConnectionState.Connecting -> "Connecting…" to StatusAmber
            ConnectionState.Diagnosing -> "Diagnosing…" to StatusAmber
            is ConnectionState.Connected -> (state.chip ?: "Online") to StatusGreen
            is ConnectionState.Failed -> "Error" to StatusRed
        }
    }
    val effectiveOnClick = if (showRemote) null else onClick

    Row(
        modifier = Modifier
            .padding(end = 8.dp)
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f),
                shape = RoundedCornerShape(50),
            )
            .then(
                if (effectiveOnClick != null) {
                    Modifier.clickable(onClick = effectiveOnClick)
                } else {
                    Modifier
                },
            )
            .padding(start = 10.dp, end = if (effectiveOnClick != null) 6.dp else 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusIndicator(label = label, color = color)
        if (effectiveOnClick != null) {
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Switch active device",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
internal fun HomeTabContent(
    connectionState: ConnectionState,
    activeFingerprint: String?,
    permissionRevision: Int,
    devices: List<UsbSerialDevice>,
    deviceConnectionStates: Map<String, ConnectionState>,
    deviceFingerprint: (UsbDevice) -> String,
    pendingPermissionRequests: Set<Int>,
    disconnectingFingerprints: Set<String>,
    usbManager: UsbManager,
    modules: List<ModuleCardSpec>,
    listState: LazyListState,
    recentModuleIds: List<String>,
    ouiDatabaseStatus: OuiDatabaseStatus,
    ouiDatabaseProgress: Float?,
    appUpdate: AppUpdateInfo?,
    appUpdateDownload: AppUpdateDownloadState,
    firmwareUpdate: FirmwareUpdateInfo?,
    firmwareAssetDownload: FirmwareAssetDownloadState,
    firmwareFlashDeviceState: FirmwareFlashDeviceState?,
    terminalShortcuts: List<TerminalShortcut>,
    showTerminalLauncherCard: Boolean,
    onOpenShortcuts: () -> Unit,
    onManageTerminalShortcuts: () -> Unit,
    onRunTerminalShortcut: (TerminalShortcut) -> Unit,
    onDownloadOuiDatabase: () -> Unit,
    onDownloadAppUpdate: () -> Unit,
    onInstallAppUpdate: () -> Unit,
    onDownloadFirmwareUpdate: () -> Unit,
    onOpenFirmwareFlasher: () -> Unit,
    onOpenFirmwareFlasherForDiagnostic: (String?) -> Unit,
    onOpenModule: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onBrowseAllModules: () -> Unit,
    onRefreshDevices: () -> Unit,
    onConnect: (UsbDevice) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HomeScreen(
        connectionState = connectionState,
        activeFingerprint = activeFingerprint,
        permissionRevision = permissionRevision,
        devices = devices,
        deviceConnectionStates = deviceConnectionStates,
        deviceFingerprint = deviceFingerprint,
        pendingPermissionRequests = pendingPermissionRequests,
        disconnectingFingerprints = disconnectingFingerprints,
        usbManager = usbManager,
        modules = modules,
        listState = listState,
        recentModuleIds = recentModuleIds,
        ouiDatabaseStatus = ouiDatabaseStatus,
        ouiDatabaseProgress = ouiDatabaseProgress,
        appUpdate = appUpdate,
        appUpdateDownload = appUpdateDownload,
        firmwareUpdate = firmwareUpdate,
        firmwareAssetDownload = firmwareAssetDownload,
        firmwareFlashDeviceState = firmwareFlashDeviceState,
        terminalShortcuts = terminalShortcuts,
        showTerminalLauncherCard = showTerminalLauncherCard,
        onOpenShortcuts = onOpenShortcuts,
        onManageTerminalShortcuts = onManageTerminalShortcuts,
        onRunTerminalShortcut = onRunTerminalShortcut,
        onDownloadOuiDatabase = onDownloadOuiDatabase,
        onDownloadAppUpdate = onDownloadAppUpdate,
        onInstallAppUpdate = onInstallAppUpdate,
        onDownloadFirmwareUpdate = onDownloadFirmwareUpdate,
        onOpenFirmwareFlasher = onOpenFirmwareFlasher,
        onOpenFirmwareFlasherForDiagnostic = onOpenFirmwareFlasherForDiagnostic,
        onOpenModule = onOpenModule,
        onOpenCategory = onOpenCategory,
        onBrowseAllModules = onBrowseAllModules,
        onRefreshDevices = onRefreshDevices,
        onConnect = onConnect,
        onDisconnect = onDisconnect,
        modifier = modifier,
    )
}

@Composable
internal fun HomeScreen(
    connectionState: ConnectionState,
    activeFingerprint: String?,
    permissionRevision: Int,
    devices: List<UsbSerialDevice>,
    deviceConnectionStates: Map<String, ConnectionState>,
    deviceFingerprint: (UsbDevice) -> String,
    pendingPermissionRequests: Set<Int>,
    disconnectingFingerprints: Set<String>,
    usbManager: UsbManager,
    modules: List<ModuleCardSpec>,
    listState: LazyListState,
    recentModuleIds: List<String>,
    ouiDatabaseStatus: OuiDatabaseStatus,
    ouiDatabaseProgress: Float?,
    appUpdate: AppUpdateInfo?,
    appUpdateDownload: AppUpdateDownloadState,
    firmwareUpdate: FirmwareUpdateInfo?,
    firmwareAssetDownload: FirmwareAssetDownloadState,
    firmwareFlashDeviceState: FirmwareFlashDeviceState?,
    terminalShortcuts: List<TerminalShortcut> = emptyList(),
    showTerminalLauncherCard: Boolean = false,
    onOpenShortcuts: () -> Unit = {},
    onManageTerminalShortcuts: () -> Unit = {},
    onRunTerminalShortcut: (TerminalShortcut) -> Unit = {},
    onDownloadOuiDatabase: () -> Unit,
    onDownloadAppUpdate: () -> Unit,
    onInstallAppUpdate: () -> Unit,
    onDownloadFirmwareUpdate: () -> Unit,
    onOpenFirmwareFlasher: () -> Unit,
    onOpenFirmwareFlasherForDiagnostic: (String?) -> Unit,
    onOpenModule: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onBrowseAllModules: () -> Unit,
    onRefreshDevices: () -> Unit,
    onConnect: (UsbDevice) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val usbConnectBusy = deviceConnectionStates.values.any {
        it is ConnectionState.Connecting || it is ConnectionState.Diagnosing
    } || pendingPermissionRequests.isNotEmpty() || disconnectingFingerprints.isNotEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        appUpdate?.let { update ->
            item {
                val downloadState = appUpdateDownload
                UpdateAvailableCard(
                    title = "App update available",
                    latest = update.latest,
                    buttonLabel = when (downloadState) {
                        is AppUpdateDownloadState.Downloading -> {
                            downloadState.percent?.let { "Downloading ${it.toInt()}%" }
                                ?: "Downloading…"
                        }
                        AppUpdateDownloadState.ReadyToInstall -> "Update"
                        is AppUpdateDownloadState.Failed -> "Retry"
                        AppUpdateDownloadState.Idle -> "Download"
                    },
                    buttonEnabled = downloadState !is AppUpdateDownloadState.Downloading,
                    onButtonClick = when (downloadState) {
                        AppUpdateDownloadState.ReadyToInstall -> onInstallAppUpdate
                        else -> onDownloadAppUpdate
                    },
                )
            }
        }


        if (ouiDatabaseStatus is OuiDatabaseStatus.NotDownloaded ||
            ouiDatabaseStatus is OuiDatabaseStatus.Downloading ||
            ouiDatabaseStatus is OuiDatabaseStatus.Error
        ) {
            item {
                OuiDatabaseDashboardWarning(
                    status = ouiDatabaseStatus,
                    progress = ouiDatabaseProgress,
                    onDownload = onDownloadOuiDatabase,
                )
            }
        }

        item {
            DashboardDeviceCard(
                state = connectionState,
                activeFingerprint = activeFingerprint,
                devices = devices,
                deviceConnectionStates = deviceConnectionStates,
                deviceFingerprint = deviceFingerprint,
                pendingPermissionRequests = pendingPermissionRequests,
                disconnectingFingerprints = disconnectingFingerprints,
                usbManager = usbManager,
                usbConnectBusy = usbConnectBusy,
                permissionRevision = permissionRevision,
                firmwareFlashDeviceState = firmwareFlashDeviceState,
                onRefreshDevices = onRefreshDevices,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                firmwareUpdate = firmwareUpdate,
                firmwareAssetDownload = firmwareAssetDownload,
                onDownloadFirmwareUpdate = onDownloadFirmwareUpdate,
                onOpenFirmwareFlasher = onOpenFirmwareFlasher,
                onOpenFirmwareFlasherForDiagnostic = onOpenFirmwareFlasherForDiagnostic,
            )
        }

        if (showTerminalLauncherCard) {
            item {
                HomeTerminalLauncherCard(
                    shortcuts = terminalShortcuts.filter { it.pinHome }.take(3),
                    onOpenShortcuts = onOpenShortcuts,
                    onManageShortcuts = onManageTerminalShortcuts,
                    onRunShortcut = onRunTerminalShortcut,
                )
            }
        }

        item {
            Text(
                text = "Recently used",
                style = MaterialTheme.typography.labelMedium,
                color = NrOnSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        item {
            val recentSpecs = recentModuleIds.mapNotNull { id ->
                modules.firstOrNull { it.id == id }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                recentSpecs.take(3).forEach { spec ->
                    AssistChip(
                        onClick = { if (spec.available) onOpenModule(spec.id) },
                        label = {
                            Text(
                                text = spec.title,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = spec.iconTint ?: NrAccent,
                            )
                        },
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Modules",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                NrQuietButton(
                    text = "Browse all",
                    onClick = onBrowseAllModules,
                    leadingIcon = Icons.Default.Search,
                )
            }
        }

        item {
            val categories = listOf(
                CategorySpec(
                    name = "WiFi",
                    icon = Icons.Default.WifiFind,
                    iconTint = categoryColor("WiFi"),
                    moduleIds = WIFI_ALL_MODULE_IDS +
                        WIFI_REMOTE_TAB_MODULE_IDS +
                        REMOTE_ATTACK_MODULE_IDS,
                    available = true,
                ),
                CategorySpec(
                    name = "Network",
                    icon = Icons.Default.Router,
                    iconTint = categoryColor("Network"),
                    moduleIds = NETWORK_MODULE_IDS,
                    available = true,
                ),
                CategorySpec(
                    name = "BLE",
                    icon = Icons.Default.Bluetooth,
                    iconTint = categoryColor("BLE"),
                    moduleIds = listOf("ble_scanner", "ble_profile", "tracker_detector"),
                    available = true,
                ),
                CategorySpec(
                    name = "Sensors",
                    icon = Icons.Default.Radar,
                    iconTint = categoryColor("Sensors"),
                    moduleIds = listOf("ld2450"),
                    available = true,
                ),
                CategorySpec(
                    name = "Mesh",
                    icon = Icons.Default.SettingsInputAntenna,
                    iconTint = categoryColor("Mesh"),
                    moduleIds = listOf("mesh"),
                    available = true,
                ),
                CategorySpec(
                    name = "Utilities",
                    icon = Icons.Default.Build,
                    iconTint = categoryColor("Utilities"),
                    moduleIds = listOf(
                        "ducky",
                        "wpa_cracker",
                        "pcap22000",
                        "wordlist_generator",
                        "mac_lookup",
                        "bssid_geolocation",
                    ),
                    available = true,
                ),
                CategorySpec(
                    name = "HID",
                    icon = Icons.Default.Keyboard,
                    iconTint = categoryColor("HID"),
                    moduleIds = listOf("ble", "badusb", "pin_bruteforce"),
                    available = true,
                ),
                CategorySpec(
                    name = "Data",
                    icon = Icons.Default.Storage,
                    iconTint = categoryColor("Data"),
                    moduleIds = listOf(
                        "credential_manager",
                        "pcap_manager",
                        "wordlist_manager",
                        "storage",
                    ),
                    available = true,
                ),
                CategorySpec(
                    name = "Hardware",
                    icon = Icons.Default.DeveloperBoard,
                    iconTint = categoryColor("Hardware"),
                    moduleIds = listOf("firmware", "serial_monitor", "led_control"),
                    available = true,
                ),
                CategorySpec(
                    name = "IR",
                    icon = Icons.Default.SettingsRemote,
                    iconTint = categoryColor("IR"),
                    moduleIds = IR_CATEGORY_MODULE_IDS,
                    available = true,
                ),
                CategorySpec(
                    name = "NRF24",
                    icon = Icons.Default.BarChart,
                    iconTint = categoryColor("NRF24"),
                    moduleIds = listOf("nrf24", "nrf24_jammer_detection"),
                    available = true,
                ),
                CategorySpec(
                    name = "CC1101",
                    icon = Icons.Default.SettingsInputAntenna,
                    iconTint = categoryColor("Sensors"),
                    moduleIds = listOf("cc1101"),
                    available = true,
                ),
                CategorySpec(
                    name = "RF",
                    icon = Icons.Default.Radio,
                    iconTint = categoryColor("RF"),
                    moduleIds = listOf("rf"),
                    available = false,
                    statusLabel = "Unavailable",
                ),
                CategorySpec(
                    name = "RFID",
                    icon = Icons.Default.Nfc,
                    iconTint = categoryColor("RFID"),
                    moduleIds = listOf("rfid"),
                    available = false,
                    statusLabel = "Unavailable",
                ),
            ).filterNot { category ->
                !EXTERNAL_RADIO_MODULES_ENABLED &&
                    category.name in setOf("NRF24", "CC1101")
            }
            val remoteStatus = LocalRemoteStatus.current
            val categoriesWithActivity = categories.map { category ->
                val (activityState, activityLabel) = categoryActivityFor(
                    categoryName = category.name,
                    moduleIds = category.moduleIds,
                    modules = modules,
                    remoteStatus = remoteStatus,
                )
                category.copy(
                    activityState = activityState,
                    activityLabel = activityLabel,
                )
            }
            CategoryGrid(
                categories = categoriesWithActivity,
                onOpenCategory = onOpenCategory,
            )
        }
    }
}

private fun categoryActivityFor(
    categoryName: String,
    moduleIds: List<String>,
    modules: List<ModuleCardSpec>,
    remoteStatus: RemoteStatusUi,
): Pair<ModuleActivityState, String?> {
    if (categoryName == "Network") {
        if (remoteStatus.clientModeActive) {
            return ModuleActivityState.ACTIVE to "Client"
        }
        if (modules.firstOrNull { it.id == "lan_scanner" }?.isRunning == true) {
            return ModuleActivityState.ACTIVE to "Scanning"
        }
        return ModuleActivityState.IDLE to null
    }
    if (categoryName == "WiFi" && remoteStatus.kind == RemoteStatusKind.READY) {
        return ModuleActivityState.BACKGROUND to "Remote"
    }
    val categoryModules = modules.filter { it.id in moduleIds }
    if (categoryModules.any { it.activityState == ModuleActivityState.ERROR }) {
        return ModuleActivityState.ERROR to "Error"
    }
    if (categoryModules.any { it.activityState == ModuleActivityState.ATTENTION }) {
        return ModuleActivityState.ATTENTION to "Attention"
    }
    if (categoryModules.any { it.isRunning }) {
        return ModuleActivityState.ACTIVE to "Active"
    }
    if (categoryModules.any { it.activityState == ModuleActivityState.BACKGROUND }) {
        return ModuleActivityState.BACKGROUND to "Remote"
    }
    return ModuleActivityState.IDLE to null
}

@Composable
internal fun CategoryGrid(
    categories: List<CategorySpec>,
    onOpenCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categories.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { category ->
                    CategoryCard(
                        category = category,
                        onOpenCategory = onOpenCategory,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun CategoryCard(
    category: CategorySpec,
    onOpenCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = category.moduleIds.size
    val countLabel = when {
        count == 1 -> "1 module"
        count > 1 -> "$count modules"
        else -> "No modules"
    }
    val availabilityLabel = if (!category.available) {
        category.statusLabel
    } else {
        null
    }
    val activityColor = moduleActivityColor(category.activityState)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (category.available) 1f else 0.4f)
            .clickable(enabled = category.available) {
                onOpenCategory(category.name)
            },
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant.copy(alpha = 0.52f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = category.iconTint,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = category.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = NrOnSurface,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (category.activityState != ModuleActivityState.IDLE) {
                    Spacer(
                        modifier = Modifier
                            .size(7.dp)
                            .background(activityColor, CircleShape),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = availabilityLabel
                        ?: category.activityLabel
                        ?: countLabel,
                    fontSize = 11.sp,
                    color = if (category.activityState != ModuleActivityState.IDLE) {
                        activityColor
                    } else {
                        NrOnSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun WifiBandCapabilityPill(
    label: String,
    active: Boolean,
) {
    val tint = if (active) StatusGreen else StatusNeutral
    Row(
        modifier = Modifier
            .background(
                tint.copy(alpha = if (active) 0.16f else 0.08f),
                RoundedCornerShape(50),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (active) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) tint else NrOnSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun RemoteModePill(ready: Boolean) {
    Row(
        modifier = Modifier
            .background(
                color = RemoteStatusCyan.copy(alpha = 0.12f),
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            modifier = Modifier
                .size(6.dp)
                .background(
                    if (ready) RemoteStatusCyan else StatusNeutral,
                    CircleShape,
                ),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "Remote",
            style = MaterialTheme.typography.labelSmall,
            color = if (ready) RemoteStatusCyan else NrOnSurfaceVariant,
        )
    }
}

@Composable
private fun ClientConnectionCard(status: RemoteStatusUi) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            if (status.clientStaConnected) StatusGreen else StatusAmber,
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Client Connection",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (status.clientStaConnected) "Connected" else "Connecting / disconnected",
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.clientStaConnected) StatusGreen else StatusAmber,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "SSID: ${status.clientSsid.ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            Text(
                text = "IP: ${status.clientIp.ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
            Text(
                text = "Control: USB only",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CategoryModulesScreen(
    modules: List<ModuleCardSpec>,
    onOpenModule: (String) -> Unit,
    modifier: Modifier = Modifier,
    showWifiFilters: Boolean = false,
    wifi24Available: Boolean = false,
    wifi5Available: Boolean = false,
    remoteModules: List<ModuleCardSpec> = emptyList(),
    wifiGroupFilter: Int = 0,
    onWifiGroupFilterSelected: (Int) -> Unit = {},
    onOpenWifiConfig: () -> Unit = {},
    showIrInfo: Boolean = false,
    irTxLabel: String = "",
    irRxLabel: String = "",
    irBackend: IrTransmitBackend = IrTransmitBackend.AUTO,
    remoteIrReady: Boolean = false,
    onSelectIrBackend: (IrTransmitBackend) -> Unit = {},
    irDatabaseState: IrDatabaseUiState = IrDatabaseUiState(),
    irDatabaseMetadata: IrDatabaseMetadata? = null,
    irDatabasePresent: Boolean = false,
    irRemoteCount: Int = 0,
    irRootConfigured: Boolean = true,
    onChooseIrRootDirectory: () -> Unit = {},
    onDownloadIrDatabase: () -> Unit = {},
    onCancelIrDatabaseOperation: () -> Unit = {},
    onRescanIrLibrary: () -> Unit = {},
    onOpenIrConfig: () -> Unit = {},
    showRfidInfo: Boolean = false,
    rfidInterfaceLabel: String = "I2C",
    rfidSdaLabel: String = "SDA --",
    rfidSclLabel: String = "SCL --",
    onOpenRfidConfig: () -> Unit = {},
    showNrf24Info: Boolean = false,
    nrf24ProfileLabel: String = "Configurable GPIOs",
    onOpenNrf24Config: () -> Unit = {},
    showCc1101Info: Boolean = false,
    cc1101ProfileLabel: String = "Shared SPI header",
    onOpenCc1101Config: () -> Unit = {},
    showSensorConfigAction: Boolean = false,
    onOpenSensorConfig: () -> Unit = {},
    configAccent: Color? = null,
    usbWebModeActive: Boolean = false,
    remoteWorkspace: (@Composable () -> Unit)? = null,
) {
    val filtered = modules
    val effectiveAccent = configAccent ?: MaterialTheme.colorScheme.primary
    val remoteUi = LocalRemoteStatus.current
    var showIrDatabaseRescanDialog by rememberSaveable { mutableStateOf(false) }
    var irDatabaseRescanPrompted by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(
        showIrInfo,
        irDatabaseMetadata?.indexedAtMs,
        irDatabaseMetadata?.indexedRemotes,
        irDatabasePresent,
        irDatabaseState.running,
        irRemoteCount,
    ) {
        val databaseExists = irDatabasePresent || irDatabaseMetadata != null
        if (showIrInfo && !irDatabaseRescanPrompted && !irDatabaseState.running &&
            databaseExists && irRemoteCount == 0
        ) {
            irDatabaseRescanPrompted = true
            showIrDatabaseRescanDialog = true
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (usbWebModeActive) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = "Web Mode is active on the selected USB device. " +
                            "USB device features are unavailable until Web Mode is stopped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        if (showWifiFilters) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WifiBandCapabilityPill("2.4 GHz", active = wifi24Available)
                    WifiBandCapabilityPill("5 GHz", active = wifi5Available)
                    if (remoteUi.remoteModeActive) {
                        RemoteModePill(ready = remoteUi.kind == RemoteStatusKind.READY)
                    }
                    Spacer(Modifier.weight(1f))
                    NrQuietButton(
                        text = "WiFi Config",
                        onClick = onOpenWifiConfig,
                        leadingIcon = Icons.Default.Tune,
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val groups = listOf(
                        "Recon" to categoryColor("WiFi Recon"),
                        "Attack" to categoryColor("WiFi Attacks"),
                        "Defend" to categoryColor("WiFi Defense"),
                        "Remote" to RemoteStatusCyan,
                    )
                    groups.forEachIndexed { index, (label, accent) ->
                        FilterChip(
                            selected = wifiGroupFilter == index,
                            onClick = { onWifiGroupFilterSelected(index) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (wifiGroupFilter == index) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Medium
                                    },
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.18f),
                                selectedLabelColor = accent,
                            ),
                        )
                    }
                }
            }
        }
        if (showIrInfo) {
            item {
                IrDatabaseCategoryCard(
                    state = irDatabaseState,
                    metadata = irDatabaseMetadata,
                    databasePresent = irDatabasePresent,
                    remoteCount = irRemoteCount,
                    rootConfigured = irRootConfigured,
                    onChooseRoot = onChooseIrRootDirectory,
                    onDownload = onDownloadIrDatabase,
                    onCancel = onCancelIrDatabaseOperation,
                    onRescan = onRescanIrLibrary,
                )
            }
            item {
                IrModuleConfigRow(
                    txLabel = irTxLabel,
                    rxLabel = irRxLabel,
                    backend = irBackend,
                    remoteIrReady = remoteIrReady,
                    onSelectBackend = onSelectIrBackend,
                    onOpenConfig = onOpenIrConfig,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (showRfidInfo) {
            item {
                RfidModuleConfigRow(
                    interfaceLabel = rfidInterfaceLabel,
                    sdaLabel = rfidSdaLabel,
                    sclLabel = rfidSclLabel,
                    onOpenConfig = onOpenRfidConfig,
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = effectiveAccent,
                )
            }
        }
        if (showNrf24Info) {
            item {
                Nrf24ModuleConfigRow(
                    profileLabel = nrf24ProfileLabel,
                    onOpenConfig = onOpenNrf24Config,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (showCc1101Info) {
            item {
                Cc1101ModuleConfigRow(
                    profileLabel = cc1101ProfileLabel,
                    onOpenConfig = onOpenCc1101Config,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (showSensorConfigAction) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sensor configuration",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    NrQuietButton(
                        text = "Sensor Config",
                        onClick = onOpenSensorConfig,
                        leadingIcon = Icons.Default.Tune,
                    )
                }
            }
        }
        if (showWifiFilters && wifiGroupFilter == 3) {
            if (remoteWorkspace != null) {
                item { remoteWorkspace() }
            } else {
                item { WebModeStatusCard(status = remoteUi) }
                item {
                    Text(
                        text = "Remote mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = RemoteStatusCyan,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(filtered, key = { it.id }, contentType = { "module" }) { module ->
                    ModuleCard(
                        module = module,
                        onClick = { if (module.available) onOpenModule(module.id) },
                    )
                }
            }
        } else {
            if (!showWifiFilters && filtered.any { it.id == "client_mode_config" } &&
                remoteUi.clientModeActive
            ) {
                item { ClientConnectionCard(status = remoteUi) }
            }
            if (filtered.isNotEmpty()) {
                item {
                    Text(
                        text = if (showWifiFilters) {
                            "USB modules (${filtered.size})"
                        } else {
                            "${filtered.size} modules"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(filtered, key = { it.id }, contentType = { "module" }) { module ->
                    ModuleCard(
                        module = module,
                        onClick = { if (module.available) onOpenModule(module.id) },
                    )
                }
            }
            if (showWifiFilters && remoteModules.isNotEmpty()) {
                item {
                    Text(
                        text = "Remote modules (${remoteModules.size})",
                        style = MaterialTheme.typography.bodySmall,
                        color = RemoteStatusCyan,
                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                    )
                }
                items(remoteModules, key = { it.id }, contentType = { "remote-module" }) { module ->
                    ModuleCard(
                        module = module.copy(iconTint = RemoteStatusCyan),
                        onClick = { if (module.available) onOpenModule(module.id) },
                    )
                }
            }
        }
    }

    if (showIrDatabaseRescanDialog) {
        AlertDialog(
            onDismissRequest = { showIrDatabaseRescanDialog = false },
            title = { Text("Rescan Flipper-IRDB?") },
            text = {
                Text(
                    "Flipper-IRDB is present on storage, but zero remotes are currently " +
                        "indexed. Rescan the IR library now?",
                )
            },
            confirmButton = {
                NrPrimaryButton(
                    text = "Rescan",
                    onClick = {
                        showIrDatabaseRescanDialog = false
                        onRescanIrLibrary()
                    },
                )
            },
            dismissButton = {
                NrQuietButton(
                    text = "Not now",
                    onClick = { showIrDatabaseRescanDialog = false },
                )
            },
        )
    }
}

@Composable
private fun IrDatabaseCategoryCard(
    state: IrDatabaseUiState,
    metadata: IrDatabaseMetadata?,
    databasePresent: Boolean,
    remoteCount: Int,
    rootConfigured: Boolean,
    onChooseRoot: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRescan: () -> Unit,
) {
    val context = LocalContext.current
    val rootMissing = !rootConfigured
    val databaseExists = databasePresent || metadata != null
    val notDownloaded = !databaseExists
    val emptyIndex = databaseExists && remoteCount == 0
    if (!state.running && !rootMissing && databaseExists && remoteCount > 0) return
    if (!state.running && !rootMissing && notDownloaded && !emptyIndex) {
        // Fall through to the download card only when no database is present.
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
                text = when {
                    rootMissing -> "NRSuite root is not configured"
                    state.running && state.phase == IrDatabasePhase.INDEXING ->
                        "IR library indexing in progress"
                    state.running -> "Flipper-IRDB operation in progress"
                    emptyIndex -> "Flipper-IRDB found, but no remotes are indexed"
                    metadata == null && databasePresent -> "Flipper-IRDB found on storage"
                    else -> "Flipper-IRDB not downloaded"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    rootMissing ->
                        "Choose an NRSuite root directory before downloading Flipper-IRDB."
                    state.running ->
                        state.message.orEmpty().ifBlank { "Preparing Flipper-IRDB..." }
                    emptyIndex ->
                        "The database exists on storage, but the remote index contains zero entries."
                    metadata == null && databasePresent ->
                        "Choose Rescan library to index the existing Flipper database."
                    else ->
                        "Download the Flipper remote library to browse and transmit .ir remotes locally."
                },
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            if (state.running) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when (state.phase) {
                            IrDatabasePhase.INDEXING -> "Scanning IR library..."
                            IrDatabasePhase.EXTRACTING -> "Extracting IR database..."
                            else -> "Preparing IR library..."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (rootMissing) {
                Spacer(Modifier.height(8.dp))
                NrPrimaryButton(
                    text = "Choose NRSuite root",
                    onClick = {
                        Toast.makeText(
                            context,
                            "Choose the NRSuite root directory first.",
                            Toast.LENGTH_SHORT,
                        ).show()
                        onChooseRoot()
                    },
                    leadingIcon = Icons.Default.Folder,
                )
            } else if (state.running) {
                Spacer(Modifier.height(8.dp))
                val progress = when (state.phase) {
                    IrDatabasePhase.DOWNLOADING ->
                        state.downloadPercent?.let { it / 100f }
                    IrDatabasePhase.EXTRACTING,
                    IrDatabasePhase.INDEXING ->
                        state.extractionPercent?.let { it / 100f }
                    else -> null
                }
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                state.currentItem?.takeIf { it.isNotBlank() }?.let { item ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item,
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    NrQuietButton(text = "Cancel", onClick = onCancel)
                }
            } else {
                Spacer(Modifier.height(8.dp))
                if (emptyIndex) {
                    NrPrimaryButton(
                        text = "Rescan library",
                        onClick = onRescan,
                        leadingIcon = Icons.Default.Refresh,
                    )
                } else {
                    NrPrimaryButton(
                        text = if (state.phase == IrDatabasePhase.FAILED) {
                            "Retry download"
                        } else {
                            "Download Flipper-IRDB"
                        },
                        onClick = onDownload,
                        leadingIcon = Icons.Default.Download,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DashboardDeviceCard(
    state: ConnectionState,
    activeFingerprint: String?,
    devices: List<UsbSerialDevice>,
    deviceConnectionStates: Map<String, ConnectionState>,
    deviceFingerprint: (UsbDevice) -> String,
    pendingPermissionRequests: Set<Int>,
    disconnectingFingerprints: Set<String>,
    usbManager: UsbManager,
    usbConnectBusy: Boolean,
    permissionRevision: Int,
    firmwareFlashDeviceState: FirmwareFlashDeviceState?,
    onRefreshDevices: () -> Unit,
    onConnect: (UsbDevice) -> Unit,
    onDisconnect: () -> Unit,
    firmwareUpdate: FirmwareUpdateInfo?,
    firmwareAssetDownload: FirmwareAssetDownloadState,
    onDownloadFirmwareUpdate: () -> Unit,
    onOpenFirmwareFlasher: () -> Unit,
    onOpenFirmwareFlasherForDiagnostic: (String?) -> Unit,
) {
    @Suppress("UNUSED_EXPRESSION")
    permissionRevision
    val serialMonitorBusyDeviceId = LocalSerialMonitorBusyDeviceId.current
    val activeFlashPhase = firmwareFlashDeviceState?.let { flash ->
        devices.firstOrNull { device ->
            deviceFingerprint(device.device) == activeFingerprint &&
                flash.matches(device.device.deviceId, deviceFingerprint(device.device))
        }?.let { flash.phase }
    }
    val accent = when (state) {
        ConnectionState.Disconnected -> StatusAmber
        ConnectionState.Connecting -> StatusAmber
        ConnectionState.Diagnosing -> StatusAmber
        is ConnectionState.Connected -> StatusGreen
        is ConnectionState.Failed -> StatusRed
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "DEVICE LINK",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onRefreshDevices,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh USB devices",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            when (state) {
                ConnectionState.Disconnected -> {
                    StatusIndicator(
                        label = if (devices.isEmpty()) {
                            "No device attached"
                        } else {
                            "Device attached, not connected"
                        },
                        color = StatusAmber,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (devices.isEmpty()) {
                            "Plug in your NRSuite ESP32 with a USB-OTG cable."
                        } else {
                            "Select a device below and tap Connect."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }

                ConnectionState.Connecting -> {
                    StatusIndicator(
                        label = "Connecting to device...",
                        color = StatusAmber,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Waiting for the USB serial handshake and PING response.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }

                ConnectionState.Diagnosing -> {
                    StatusIndicator(
                        label = "Diagnosing connection...",
                        color = StatusAmber,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Checking USB permission, port state, firmware response, and boot activity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }

                is ConnectionState.Connected -> {
                    StatusIndicator(
                        label = "Connected to ${state.chip ?: "NRSuite device"}",
                        color = StatusGreen,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "fw: ${state.firmwareVersion ?: "unknown"}  ·  ${deviceTransportLabel(state.transport)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = buildString {
                            append("id: ${state.deviceId ?: "unknown"}")
                            state.temperatureC
                                ?.takeIf { it.isFinite() }
                                ?.let {
                                    append(" · ")
                                    append(String.format(Locale.US, "%.1f °C", it))
                                }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NrOnSurfaceVariant,
                    )
                    if (devices.size > 1) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${devices.size} USB devices attached",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FirmwareUpdateInlineNotice(
                        currentVersion = state.firmwareVersion,
                        update = firmwareUpdate,
                        downloadState = firmwareAssetDownload,
                        onDownload = onDownloadFirmwareUpdate,
                        onOpenFlasher = onOpenFirmwareFlasher,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    when (activeFlashPhase) {
                        FirmwareFlashDevicePhase.FLASHING -> {
                            NrSecondaryButton(
                                text = "Flashing...",
                                onClick = {},
                                compact = true,
                                enabled = false,
                            )
                        }
                        FirmwareFlashDevicePhase.FLASHED -> {
                            NrSecondaryButton(
                                text = "Flashed",
                                onClick = {},
                                compact = true,
                                enabled = false,
                            )
                        }
                        null -> {
                            NrSecondaryButton(
                                text = "Disconnect",
                                onClick = onDisconnect,
                                compact = true,
                            )
                        }
                    }
                }

                is ConnectionState.Failed -> {
                    StatusIndicator(
                        label = "Connection diagnosis",
                        color = StatusRed,
                    )
                    Spacer(Modifier.height(6.dp))
                    val diagnostic = state.diagnostic
                    if (diagnostic != null) {
                        ConnectionDiagnosticSummary(
                            diagnostic = diagnostic,
                            onOpenFirmwareFlasher = onOpenFirmwareFlasherForDiagnostic,
                        )
                    } else {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            }

            if (state !is ConnectionState.Connected && devices.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ATTACHED USB DEVICES",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                devices.take(3).forEach { device ->
                    val fingerprint = deviceFingerprint(device.device)
                    HomeDeviceRow(
                        entry = device,
                        hasPermission = usbManager.hasPermission(device.device),
                        state = deviceConnectionStates[fingerprint],
                        pendingPermission = device.device.deviceId in pendingPermissionRequests,
                        disconnecting = fingerprint in disconnectingFingerprints,
                        serialMonitorBusy = serialMonitorBusyDeviceId == device.device.deviceId,
                        connectEnabled = !usbConnectBusy,
                        firmwareFlashPhase = firmwareFlashDeviceState
                            ?.takeIf { it.matches(device.device.deviceId, fingerprint) }
                            ?.phase,
                        onConnect = { onConnect(device.device) },
                    )
                }
                if (devices.size > 3) {
                    Text(
                        text = "+${devices.size - 3} more — open Devices to manage all",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeDeviceRow(
    entry: UsbSerialDevice,
    hasPermission: Boolean,
    state: ConnectionState?,
    pendingPermission: Boolean,
    disconnecting: Boolean,
    serialMonitorBusy: Boolean,
    connectEnabled: Boolean,
    firmwareFlashPhase: FirmwareFlashDevicePhase?,
    onConnect: () -> Unit,
) {
    val statusText = when (firmwareFlashPhase) {
        FirmwareFlashDevicePhase.FLASHING -> "Flashing firmware..."
        FirmwareFlashDevicePhase.FLASHED -> "Replug required"
        null -> when {
            disconnecting -> "Disconnecting..."
            serialMonitorBusy -> "Serial Monitor active"
            state is ConnectionState.Connected -> "Connected"
            state is ConnectionState.Connecting -> "Connecting..."
            state is ConnectionState.Diagnosing -> "Diagnosing..."
            pendingPermission -> "Permission requested"
            state is ConnectionState.Failed -> "Connection failed"
            hasPermission -> "Ready to connect"
            else -> "USB permission required"
        }
    }
    val statusColor = when (firmwareFlashPhase) {
        FirmwareFlashDevicePhase.FLASHING,
        FirmwareFlashDevicePhase.FLASHED,
        -> StatusAmber
        null -> when {
            disconnecting -> StatusAmber
            serialMonitorBusy -> StatusNeutral
            state is ConnectionState.Connected -> StatusGreen
            state is ConnectionState.Connecting -> StatusAmber
            state is ConnectionState.Diagnosing -> StatusAmber
            pendingPermission -> StatusAmber
            state is ConnectionState.Failed -> StatusRed
            else -> NrOnSurfaceVariant
        }
    }
    val buttonEnabled = firmwareFlashPhase == null && connectEnabled && !pendingPermission &&
        !disconnecting && !serialMonitorBusy && state !is ConnectionState.Connected &&
        state !is ConnectionState.Connecting && state !is ConnectionState.Diagnosing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Usb,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (state is ConnectionState.Connected) {
                    "NRSuite ${state.chip ?: "ESP32"}"
                } else {
                    entry.displayName
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
            )
        }
        Spacer(Modifier.width(12.dp))
        NrCompactPrimaryButton(
            text = when (firmwareFlashPhase) {
                FirmwareFlashDevicePhase.FLASHING -> "Flashing..."
                FirmwareFlashDevicePhase.FLASHED -> "Flashed"
                null -> when {
                    serialMonitorBusy -> "Busy"
                    pendingPermission -> "Waiting…"
                    state is ConnectionState.Connected -> "Connected"
                    state is ConnectionState.Connecting -> "Connecting…"
                    else -> "Connect"
                }
            },
            onClick = onConnect,
            enabled = buttonEnabled,
            modifier = Modifier.width(100.dp),
        )
    }
}

@Composable
private fun HomeTerminalLauncherCard(
    shortcuts: List<TerminalShortcut>,
    onOpenShortcuts: () -> Unit,
    onManageShortcuts: () -> Unit,
    onRunShortcut: (TerminalShortcut) -> Unit,
) {
    var pendingShortcut by remember { mutableStateOf<TerminalShortcut?>(null) }
    var pendingParameterShortcut by remember { mutableStateOf<TerminalShortcut?>(null) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Terminal Shortcuts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                NrQuietButton(
                    text = "Open shortcuts",
                    onClick = onOpenShortcuts,
                    compact = true,
                )
            }
            if (shortcuts.isEmpty()) {
                Text(
                    text = "Run saved Termux commands from one place.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                NrSecondaryButton(
                    text = "Manage shortcuts",
                    onClick = onManageShortcuts,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true,
                )
            } else {
                shortcuts.forEach { shortcut ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (terminalShortcutParameterNames(shortcut.command).isNotEmpty()) {
                                    pendingParameterShortcut = shortcut
                                } else if (shortcut.confirmation) {
                                    pendingShortcut = shortcut
                                } else {
                                    onRunShortcut(shortcut)
                                }
                            }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = ">_",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = shortcut.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = shortcut.command,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Run ${shortcut.name}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                NrQuietButton(
                    text = "Manage shortcuts",
                    onClick = onManageShortcuts,
                    compact = true,
                )
            }
        }
    }

    pendingShortcut?.let { shortcut ->
        AlertDialog(
            onDismissRequest = { pendingShortcut = null },
            title = { Text("Run shortcut?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(shortcut.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        shortcut.command,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                    if (shortcut.description.isNotBlank()) {
                        Text(
                            shortcut.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                NrPrimaryButton(
                    text = "Run",
                    onClick = {
                        pendingShortcut = null
                        onRunShortcut(shortcut)
                    },
                )
            },
            dismissButton = {
                NrQuietButton(
                    text = "Cancel",
                    onClick = { pendingShortcut = null },
                )
            },
        )
    }

    pendingParameterShortcut?.let { shortcut ->
        TerminalShortcutParameterDialog(
            shortcut = shortcut,
            onDismiss = { pendingParameterShortcut = null },
            onRun = { resolved ->
                pendingParameterShortcut = null
                onRunShortcut(resolved)
            },
        )
    }
}

@Composable
private fun UpdateAvailableCard(
    title: String,
    latest: ReleaseInfo,
    buttonLabel: String = "Download",
    buttonEnabled: Boolean = true,
    onButtonClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                tint = StatusAmber,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = latest.tag,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            NrCompactPrimaryButton(
                text = buttonLabel,
                onClick = {
                    if (onButtonClick != null) {
                        onButtonClick()
                    } else {
                        val url = latest.downloadUrl ?: latest.htmlUrl
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }
                },
                enabled = buttonEnabled,
                modifier = Modifier.widthIn(min = 112.dp),
            )
        }
    }
}

@Composable
internal fun ModulesScreen(
    modules: List<ModuleCardSpec>,
    onOpenModule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var moduleSearchQuery by rememberSaveable { mutableStateOf("") }
    val categories = listOf(null to "All") + modules.map { it.category }.distinct().map { it to it }
    val categoryFiltered = when (selectedCategory) {
        null -> modules
        "WiFi Recon" -> WIFI_RECON_MODULE_IDS.mapNotNull { id -> modules.firstOrNull { it.id == id } }
        "WiFi Attacks" -> WIFI_ATTACK_MODULE_IDS.mapNotNull { id -> modules.firstOrNull { it.id == id } }
        "WiFi Defense" -> WIFI_DEFEND_MODULE_IDS.mapNotNull { id -> modules.firstOrNull { it.id == id } }
        else -> modules.filter { it.category == selectedCategory }
    }
    val filtered = categoryFiltered.filter { module ->
        val query = moduleSearchQuery.trim()
        query.isBlank() ||
            module.title.contains(query, ignoreCase = true) ||
            module.description.contains(query, ignoreCase = true) ||
            module.category.contains(query, ignoreCase = true)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = moduleSearchQuery,
                onValueChange = { moduleSearchQuery = it },
                placeholder = { Text("Search modules...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                categories.forEach { (category, label) ->
                    NrFilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = label,
                        selectedColor = if (category == null) NrAccent else categoryColor(category),
                    )
                }
            }
        }

        items(filtered, key = { it.id }, contentType = { "module" }) { module ->
            ModuleCard(
                module = module,
                onClick = { if (module.available) onOpenModule(module.id) },
            )
        }
    }
}

@Composable
private fun OuiDatabaseDashboardWarning(
    status: OuiDatabaseStatus,
    progress: Float?,
    onDownload: () -> Unit,
) {
    val downloading = status is OuiDatabaseStatus.Downloading
    val error = status is OuiDatabaseStatus.Error
    val borderColor = when {
        error -> StatusRed
        downloading -> categoryColor("Utilities")
        else -> StatusAmber
    }
    val icon = if (downloading) Icons.Default.Download else Icons.Default.WarningAmber
    val iconTint = when {
        error -> StatusRed
        downloading -> categoryColor("Utilities")
        else -> StatusAmber
    }
    val title = when (status) {
        OuiDatabaseStatus.Checking -> ""
        OuiDatabaseStatus.NotDownloaded -> "OUI/vendor database not downloaded"
        OuiDatabaseStatus.Downloading -> "Updating OUI/vendor database…"
        is OuiDatabaseStatus.Error -> "OUI/vendor database download failed"
        is OuiDatabaseStatus.Ready -> ""
    }
    val message = when (status) {
        OuiDatabaseStatus.Checking -> ""
        OuiDatabaseStatus.NotDownloaded ->
            "Vendor names and OUI-based signals will be unavailable until this is downloaded."
        OuiDatabaseStatus.Downloading ->
            "Downloading the IEEE OUI registry. Vendor names and OUI-based signals will be available when it finishes."
        is OuiDatabaseStatus.Error -> status.message
        is OuiDatabaseStatus.Ready -> ""
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            if (downloading) {
                Spacer(Modifier.height(8.dp))
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            } else {
                Spacer(Modifier.height(8.dp))
                NrPrimaryButton(
                    text = if (error) "Retry download" else "Download database",
                    onClick = onDownload,
                )
            }
        }
    }
}

private fun deviceTransportLabel(transport: String?): String = when (transport) {
    "usb_cdc" -> "Native USB CDC/JTAG"
    "uart0" -> "UART"
    null -> "Transport not reported"
    else -> transport
}
