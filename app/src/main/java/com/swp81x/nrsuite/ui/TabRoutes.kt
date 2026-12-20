package com.swp81x.nrsuite.ui

import android.hardware.usb.UsbManager
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.deviceFingerprintImpl
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.terminal.TerminalConnectionState
import com.swp81x.nrsuite.core.terminal.TerminalShortcutRunMode

@Composable
internal fun HomeTabRoute(
    viewModel: MainViewModel,
    usbManager: UsbManager,
    permissionActions: UsbPermissionActions,
    onNavigateModule: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenShortcutSheet: () -> Unit,
    onOpenTerminalShortcuts: (create: Boolean) -> Unit,
    onSwitchToTerminal: () -> Unit,
    homeListState: LazyListState,
) {
    val context = LocalContext.current
    val connectionState by viewModel.connectionState.collectAsState()
    val primaryFingerprint by viewModel.primaryFingerprint.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val pendingPermissionRequests by viewModel.pendingPermissionRequests.collectAsState()
    val disconnectingFingerprints by viewModel.disconnectingFingerprints.collectAsState()
    val ouiDatabaseStatus by viewModel.ouiDatabaseStatus.collectAsState()
    val ouiDatabaseProgress by viewModel.ouiDatabaseDownloadProgress.collectAsState()
    val appUpdate by viewModel.appUpdate.collectAsState()
    val appUpdateDownload by viewModel.appUpdateDownload.collectAsState()
    val firmwareUpdate by viewModel.firmwareUpdate.collectAsState()
    val firmwareAssetDownload by viewModel.firmwareAssetDownload.collectAsState()
    val firmwareFlashDeviceState by viewModel.firmwareFlashDeviceState.collectAsState()
    val terminalShortcuts by viewModel.terminalShortcuts.collectAsState()
    val terminalState by viewModel.terminalState.collectAsState()
    val terminalSettings by viewModel.terminalSettings.collectAsState()
    val recentModuleIds by viewModel.recentModuleIds.collectAsState()
    val liveModules = rememberLiveModules(viewModel)

    HomeTabContent(
        connectionState = connectionState,
        activeFingerprint = primaryFingerprint,
        permissionRevision = permissionActions.revision,
        devices = devices,
        deviceConnectionStates = deviceConnectionStates,
        deviceFingerprint = { viewModel.deviceFingerprintImpl(it) },
        pendingPermissionRequests = pendingPermissionRequests,
        disconnectingFingerprints = disconnectingFingerprints,
        usbManager = usbManager,
        modules = liveModules,
        listState = homeListState,
        ouiDatabaseStatus = ouiDatabaseStatus,
        ouiDatabaseProgress = ouiDatabaseProgress,
        appUpdate = appUpdate,
        appUpdateDownload = appUpdateDownload,
        firmwareUpdate = firmwareUpdate,
        firmwareAssetDownload = firmwareAssetDownload,
        firmwareFlashDeviceState = firmwareFlashDeviceState,
        terminalShortcuts = terminalShortcuts,
        showTerminalLauncherCard = terminalSettings.showLauncherOnHome,
        onOpenShortcuts = onOpenShortcutSheet,
        onManageTerminalShortcuts = {
            onOpenTerminalShortcuts(false)
        },
        onRunTerminalShortcut = { shortcut ->
            if (terminalState !is TerminalConnectionState.Connected) {
                Toast.makeText(
                    context,
                    "Connect to Termux before running terminal shortcuts.",
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                viewModel.runTerminalShortcutCommand(
                    command = shortcut.command,
                    runMode = shortcut.runMode,
                    execute = true,
                )
                if (shortcut.runMode != TerminalShortcutRunMode.BACKGROUND) {
                    onSwitchToTerminal()
                }
            }
        },
        onDownloadOuiDatabase = viewModel::downloadOuiDatabase,
        onDownloadAppUpdate = viewModel::downloadAppUpdate,
        onInstallAppUpdate = viewModel::installAppUpdate,
        onDownloadFirmwareUpdate = viewModel::downloadFirmwareUpdate,
        onOpenFirmwareFlasher = {
            viewModel.prepareFirmwareFlasherForUpdate()
            viewModel.onModuleOpened("firmware")
            onNavigateModule("firmware")
        },
        onOpenFirmwareFlasherForDiagnostic = { chip ->
            viewModel.prepareFirmwareFlasherForDiagnostic(chip)
            viewModel.onModuleOpened("firmware")
            onNavigateModule("firmware")
        },
        onOpenModule = {
            viewModel.onModuleOpened(it)
            onNavigateModule(it)
        },
        onOpenCategory = onOpenCategory,
        onBrowseAllModules = { onNavigateModule("module_catalog") },
        recentModuleIds = recentModuleIds,
        onRefreshDevices = viewModel::refreshDevices,
        onConnect = { device ->
            if (permissionActions.hasPermission(device)) {
                viewModel.connect(device)
            } else {
                permissionActions.requestPermission(device)
            }
        },
        onDisconnect = viewModel::disconnect,
        modifier = Modifier,
    )

}

@Composable
internal fun TerminalShortcutQuickSheetHost(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onRunShortcutSwitchToTerminal: () -> Unit,
    onAddShortcut: () -> Unit,
    onManageShortcuts: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val terminalShortcuts by viewModel.terminalShortcuts.collectAsState()
    val terminalShortcutCategories by viewModel.terminalShortcutCategories.collectAsState()
    val terminalState by viewModel.terminalState.collectAsState()
    TerminalShortcutQuickSheet(
        shortcuts = terminalShortcuts,
        categories = terminalShortcutCategories,
        onDismiss = onDismiss,
        onRunShortcut = { shortcut ->
            if (terminalState !is TerminalConnectionState.Connected) {
                Toast.makeText(
                    context,
                    "Connect to Termux before running terminal shortcuts.",
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                viewModel.runTerminalShortcutCommand(
                    command = shortcut.command,
                    runMode = shortcut.runMode,
                    execute = true,
                )
                if (shortcut.runMode != TerminalShortcutRunMode.BACKGROUND) {
                    onRunShortcutSwitchToTerminal()
                }
            }
        },
        onAdd = onAddShortcut,
        onManage = onManageShortcuts,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
internal fun LogsTabRoute(viewModel: MainViewModel) {
    val logs by viewModel.logs.collectAsState()
    val history by viewModel.history.collectAsState()
    LogsScreen(
        logs = logs,
        history = history,
        onClearLogs = viewModel::clearLogs,
        onClearHistory = viewModel::clearHistory,
        modifier = Modifier,
    )
}

@Composable
internal fun TerminalTabRoute(
    viewModel: MainViewModel,
    showLauncher: Boolean,
    sessionToOpen: Int?,
    onShowLauncher: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    TerminalRoot(
        viewModel = viewModel,
        showLauncher = showLauncher,
        sessionToOpen = sessionToOpen,
        onShowLauncher = onShowLauncher,
        onOpenSettings = onOpenSettings,
        modifier = Modifier,
    )
}
