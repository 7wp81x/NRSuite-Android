package com.swp81x.nrsuite.ui

import android.hardware.usb.UsbManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.deviceFingerprintImpl
import com.swp81x.nrsuite.core.session.ConnectionState

@Composable
internal fun StorageModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val storageFiles by viewModel.storageFiles.collectAsState()
    val storageTotal by viewModel.storageTotal.collectAsState()
    val storageUsed by viewModel.storageUsed.collectAsState()
    val storageFree by viewModel.storageFree.collectAsState()
    val storageLoading by viewModel.storageLoading.collectAsState()
    StorageScreen(
        connected = connectionState is ConnectionState.Connected,
        loading = storageLoading,
        files = storageFiles,
        totalBytes = storageTotal,
        usedBytes = storageUsed,
        freeBytes = storageFree,
        onRefresh = viewModel::refreshStorage,
        onDelete = viewModel::deleteStorageFile,
        onStartMassStorage = viewModel::startMassStorage,
        modifier = Modifier,
    )
}

@Composable
internal fun BadUsbModuleRoute(
    viewModel: MainViewModel,
    usbManager: UsbManager,
    permissionActions: UsbPermissionActions,
) {
    val context = LocalContext.current
    val devices by viewModel.devices.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val pendingPermissionRequests by viewModel.pendingPermissionRequests.collectAsState()
    val badUsbPayloadName by viewModel.badUsbPayloadName.collectAsState()
    val badUsbUploading by viewModel.badUsbUploading.collectAsState()
    val badUsbProgress by viewModel.badUsbProgress.collectAsState()
    val badUsbArmedFingerprints by viewModel.badUsbArmedFingerprints.collectAsState()
    val badUsbTargetDevice by viewModel.badUsbTargetDevice.collectAsState()
    val duckyScripts by viewModel.duckyScriptMap.collectAsState()
    val badUsbFingerprint = badUsbTargetDevice?.let {
        viewModel.deviceFingerprintImpl(it.device)
    }
    val badUsbPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setBadUsbPayload(uri, null)
        }
    }
    BadUsbScreen(
        devices = devices,
        selectedTarget = badUsbTargetDevice,
        selectedTargetState = badUsbFingerprint?.let { deviceConnectionStates[it] },
        targetFingerprint = { viewModel.deviceFingerprintImpl(it) },
        deviceConnectionStates = deviceConnectionStates,
        pendingPermissionRequests = pendingPermissionRequests,
        uploading = badUsbUploading,
        progress = badUsbProgress,
        armedFingerprints = badUsbArmedFingerprints,
        selectedPayloadName = badUsbPayloadName,
        savedScripts = duckyScripts,
        onSelectTarget = { device -> viewModel.selectBadUsbTarget(device) },
        onChooseTarget = { device ->
            viewModel.selectBadUsbTarget(device)
            if (usbManager.hasPermission(device)) {
                viewModel.connect(device)
            } else {
                permissionActions.requestPermission(device)
            }
        },
        onUseSavedScript = viewModel::useBadUsbSavedScript,
        onChoosePayload = { badUsbPicker.launch(arrayOf("text/plain", "*/*")) },
        onClearPayload = viewModel::clearBadUsbPayload,
        onArm = viewModel::armBadUsb,
        modifier = Modifier,
    )
}

@Composable
internal fun DuckyScriptModuleRoute(
    viewModel: MainViewModel,
    onNavigateModule: (String) -> Unit,
) {
    val duckyScriptEntries by viewModel.duckyScriptEntries.collectAsState()
    val duckyScriptsLoading by viewModel.duckyScriptsLoading.collectAsState()
    val duckyCatalogState by viewModel.duckyCatalogState.collectAsState()
    DuckyScriptStudioScreen(
        entries = duckyScriptEntries,
        loading = duckyScriptsLoading,
        catalogState = duckyCatalogState,
        onSaveScript = viewModel::saveDuckyScript,
        onImportScript = viewModel::importDuckyScript,
        onDeleteScript = viewModel::deleteDuckyScript,
        onUseInBadUsb = { name ->
            viewModel.useBadUsbSavedScript(name)
            onNavigateModule("badusb")
        },
        onUseInBleHid = { name ->
            viewModel.useBleSavedScript(name)
            onNavigateModule("ble")
        },
        onLoadCatalog = viewModel::loadDuckyCatalog,
        onRefreshCatalog = viewModel::refreshDuckyCatalog,
        onDownloadCatalogPayload = viewModel::downloadDuckyCatalogPayload,
        modifier = Modifier,
    )
}

@Composable
internal fun PinBruteforceModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val pinBruteforce by viewModel.pinBruteforce.collectAsState()
    val pinAttempts by viewModel.pinAttempts.collectAsState()
    PinBruteforceScreen(
        connected = connectionState is ConnectionState.Connected,
        state = pinBruteforce,
        attempts = pinAttempts,
        onSourceChange = viewModel::setPinBruteforceSource,
        onPinLengthChange = viewModel::setPinBruteforcePinLength,
        onStartChange = viewModel::setPinBruteforceStart,
        onEndChange = viewModel::setPinBruteforceEnd,
        onTimeoutChange = viewModel::setPinBruteforceTimeout,
        onMaxAttemptsChange = viewModel::setPinBruteforceMaxAttempts,
        onPersistEveryChange = viewModel::setPinBruteforcePersistEvery,
        onAttemptsBeforeTimeoutChange = viewModel::setPinBruteforceAttemptsBeforeTimeout,
        onCooldownChange = viewModel::setPinBruteforceCooldown,
        onInterAttemptChange = viewModel::setPinBruteforceInterAttempt,
        onTypingDelayChange = viewModel::setPinBruteforceTypingDelay,
        onStartDelayChange = viewModel::setPinBruteforceStartDelay,
        onAutoResumeChange = viewModel::setPinBruteforceAutoResume,
        onSessionKeyChange = viewModel::setPinBruteforceSessionKey,
        onWordlistSelected = viewModel::setPinBruteforceWordlist,
        onClearWordlist = viewModel::clearPinBruteforceWordlist,
        onStart = viewModel::startPinBruteforce,
        onStop = viewModel::stopPinBruteforce,
        onRefresh = viewModel::refreshPinBruteforce,
        onClearSession = viewModel::clearPinBruteforce,
        modifier = Modifier,
    )
}

@Composable
internal fun BlePinBruteforceModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val blePinBruteforce by viewModel.blePinBruteforce.collectAsState()
    val blePinAttempts by viewModel.blePinAttempts.collectAsState()
    BlePinBruteforceScreen(
        connected = connectionState is ConnectionState.Connected,
        state = blePinBruteforce,
        attempts = blePinAttempts,
        onSourceChange = viewModel::setBlePinBruteforceSource,
        onPinLengthChange = viewModel::setBlePinBruteforcePinLength,
        onStartChange = viewModel::setBlePinBruteforceStart,
        onEndChange = viewModel::setBlePinBruteforceEnd,
        onTimeoutChange = viewModel::setBlePinBruteforceTimeout,
        onMaxAttemptsChange = viewModel::setBlePinBruteforceMaxAttempts,
        onPersistEveryChange = viewModel::setBlePinBruteforcePersistEvery,
        onAttemptsBeforeTimeoutChange = viewModel::setBlePinBruteforceAttemptsBeforeTimeout,
        onCooldownChange = viewModel::setBlePinBruteforceCooldown,
        onInterAttemptChange = viewModel::setBlePinBruteforceInterAttempt,
        onTypingDelayChange = viewModel::setBlePinBruteforceTypingDelay,
        onStartDelayChange = viewModel::setBlePinBruteforceStartDelay,
        onAutoResumeChange = viewModel::setBlePinBruteforceAutoResume,
        onAutoStartOnConnectChange = viewModel::setBlePinBruteforceAutoStartOnConnect,
        onPauseOnDisconnectChange = viewModel::setBlePinBruteforcePauseOnDisconnect,
        onAutoReconnectChange = viewModel::setBlePinBruteforceAutoReconnect,
        onSessionKeyChange = viewModel::setBlePinBruteforceSessionKey,
        onWordlistSelected = viewModel::setBlePinBruteforceWordlist,
        onClearWordlist = viewModel::clearBlePinBruteforceWordlist,
        onStartAdvertising = viewModel::startBlePinAdvertising,
        onStopAdvertising = viewModel::stopBlePinAdvertising,
        onStart = viewModel::startBlePinBruteforce,
        onPause = viewModel::pauseBlePinBruteforce,
        onResume = viewModel::resumeBlePinBruteforce,
        onStop = viewModel::stopBlePinBruteforce,
        onNext = viewModel::nextBlePinBruteforce,
        onPrevious = viewModel::previousBlePinBruteforce,
        onClearSession = viewModel::clearBlePinBruteforceSession,
        onForgetBond = viewModel::forgetBlePinBond,
        onDisconnect = viewModel::disconnectBlePinPeer,
        onRefresh = viewModel::refreshBlePinBruteforce,
        modifier = Modifier,
    )
}

@Composable
internal fun SensorConfigModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val ld2450 by viewModel.ld2450.collectAsState()
    SensorConfigScreen(
        connected = connectionState is ConnectionState.Connected,
        ld2450 = ld2450,
        onRefresh = viewModel::refreshLd2450,
        onSetLd2450Pins = viewModel::setLd2450Pins,
        modifier = Modifier,
    )
}

@Composable
internal fun Ld2450ModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val ld2450 by viewModel.ld2450.collectAsState()
    Ld2450Screen(
        connected = connectionState is ConnectionState.Connected,
        state = ld2450,
        onStart = viewModel::startLd2450,
        onStop = viewModel::stopLd2450,
        onRefresh = viewModel::refreshLd2450,
        onMaxRangeChange = viewModel::setLd2450MaxRange,
        onZoneAlertChange = viewModel::setLd2450ZoneAlert,
        onMeshBroadcastChange = viewModel::setLd2450MeshBroadcast,
        onHeartbeatEnabledChange = viewModel::setLd2450HeartbeatEnabled,
        onScanDurationChange = viewModel::setLd2450ScanDuration,
        onSleepDurationChange = viewModel::setLd2450SleepDuration,
        onLimitDotCountChange = viewModel::setLd2450LimitDotCount,
        onMaxDotsChange = viewModel::setLd2450MaxDots,
        modifier = Modifier,
    )
}

@Composable
internal fun Nrf24ConfigModuleHostRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connected = connectionState as? ConnectionState.Connected
    Nrf24ConfigRoute(
        viewModel = viewModel,
        connected = connected != null,
        featureSupported = "nrf24" in connected?.features.orEmpty(),
        deviceChip = connected?.chip,
        firmwareVersion = connected?.firmwareVersion,
        modifier = Modifier,
    )
}

@Composable
internal fun Nrf24ModuleHostRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connected = connectionState as? ConnectionState.Connected
    Nrf24ModuleRoute(
        viewModel = viewModel,
        connected = connected != null,
        featureSupported = "nrf24" in connected?.features.orEmpty(),
        modifier = Modifier,
    )
}

@Composable
internal fun Cc1101ConfigModuleHostRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connected = connectionState as? ConnectionState.Connected
    Cc1101ConfigRoute(
        viewModel = viewModel,
        connected = connected != null,
        featureSupported = "cc1101" in connected?.features.orEmpty(),
        deviceChip = connected?.chip,
        firmwareVersion = connected?.firmwareVersion,
        modifier = Modifier,
    )
}

@Composable
internal fun Cc1101ModuleHostRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connected = connectionState as? ConnectionState.Connected
    Cc1101ModuleRoute(
        viewModel = viewModel,
        connected = connected != null,
        featureSupported = "cc1101" in connected?.features.orEmpty(),
        modifier = Modifier,
    )
}

@Composable
internal fun RfidModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val rfid by viewModel.rfid.collectAsState()
    RfidScreen(
        connected = connectionState is ConnectionState.Connected,
        state = rfid,
        onStart = viewModel::startRfidScan,
        onStop = { viewModel.stopRfidScan() },
        onRefresh = viewModel::refreshRfidStatus,
        onClearHistory = viewModel::clearRfidHistory,
        onLeave = { viewModel.stopRfidScan() },
        modifier = Modifier,
    )
}

@Composable
internal fun RfidConfigModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val rfid by viewModel.rfid.collectAsState()
    RfidConfigScreen(
        connected = connectionState is ConnectionState.Connected,
        state = rfid,
        onRefresh = viewModel::refreshRfidStatus,
        onSave = viewModel::saveRfidConfig,
        modifier = Modifier,
    )
}

@Composable
internal fun SerialMonitorModuleHostRoute(
    viewModel: MainViewModel,
    usbManager: UsbManager,
    permissionActions: UsbPermissionActions,
) {
    val devices by viewModel.devices.collectAsState()
    SerialMonitorRoute(
        viewModel = viewModel,
        devices = devices,
        permissionRevision = permissionActions.revision,
        usbManager = usbManager,
        onRequestPermission = { device ->
            permissionActions.requestSerialMonitorPermission(device.device)
        },
        modifier = Modifier,
    )
}

@Composable
internal fun TerminalShortcutsModuleRoute(
    viewModel: MainViewModel,
    initialCreateShortcut: Boolean,
    onClose: () -> Unit,
) {
    val terminalShortcuts by viewModel.terminalShortcuts.collectAsState()
    val terminalShortcutCategories by viewModel.terminalShortcutCategories.collectAsState()
    TerminalLauncherScreen(
        shortcuts = terminalShortcuts,
        categories = terminalShortcutCategories,
        onClose = onClose,
        onUpsertShortcut = viewModel::upsertTerminalShortcut,
        onDeleteShortcut = viewModel::deleteTerminalShortcut,
        onAddCategory = viewModel::addTerminalShortcutCategory,
        onDeleteCategory = viewModel::deleteTerminalShortcutCategory,
        onRenameCategory = viewModel::renameTerminalShortcutCategory,
        initialCreateShortcut = initialCreateShortcut,
        modifier = Modifier,
    )
}

@Composable
internal fun TerminalSettingsModuleRoute(
    viewModel: MainViewModel,
    onManageShortcuts: () -> Unit,
) {
    val context = LocalContext.current
    TerminalSettingsRoot(
        viewModel = viewModel,
        onManageShortcuts = onManageShortcuts,
        onClearPinnedHostKey = {
            viewModel.clearTerminalPinnedHostKey()
            Toast.makeText(
                context,
                "Pinned SSH host key cleared.",
                Toast.LENGTH_SHORT,
            ).show()
        },
        modifier = Modifier,
    )
}

@Composable
internal fun DeviceModuleHostRoute(
    viewModel: MainViewModel,
    usbManager: UsbManager,
    permissionActions: UsbPermissionActions,
    onNavigateModule: (String) -> Unit,
) {
    val pendingPermissionRequests by viewModel.pendingPermissionRequests.collectAsState()
    DeviceScreenRoute(
        viewModel = viewModel,
        usbManager = usbManager,
        onConnectRequest = { device ->
            permissionActions.connectOrRequestPermission(device, pendingPermissionRequests)
        },
        onOpenFirmwareFlasher = { device, chip ->
            viewModel.prepareFirmwareFlasherForDiagnostic(chip, device?.deviceId)
            if (device != null) {
                if (permissionActions.hasPermission(device)) {
                    viewModel.selectFirmwareTarget(device)
                } else {
                    permissionActions.requestFirmwarePermission(device)
                }
            }
            viewModel.onModuleOpened("firmware")
            onNavigateModule("firmware")
        },
        onOpenFirmwareFlasherForUpdate = {
            viewModel.prepareFirmwareFlasherForUpdate()
            viewModel.onModuleOpened("firmware")
            onNavigateModule("firmware")
        },
        modifier = Modifier,
    )
}
