package com.swp81x.nrsuite.ui

import android.content.Intent
import android.hardware.usb.UsbManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.MainViewModel

@Composable
internal fun SettingsModuleRoute(
    viewModel: MainViewModel,
    flasherOnly: Boolean,
    usbManager: UsbManager,
    permissionActions: UsbPermissionActions,
    onChooseExportDirectory: () -> Unit,
    onNavigateModule: (String) -> Unit,
) {
    val context = LocalContext.current
    val connectionState by viewModel.connectionState.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val storageAccessIssue by viewModel.storageAccessIssue.collectAsState()
    val firmwareFileName by viewModel.firmwareFlashName.collectAsState()
    val firmwareFlashSize by viewModel.firmwareFlashSize.collectAsState()
    val firmwareFlashing by viewModel.firmwareFlashing.collectAsState()
    val firmwareFlashProgress by viewModel.firmwareFlashProgress.collectAsState()
    val firmwareFlashStatus by viewModel.firmwareFlashStatus.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val firmwareTargetDevice by viewModel.firmwareTargetDevice.collectAsState()
    val firmwareReleases by viewModel.firmwareReleases.collectAsState()
    val firmwareAssetDownload by viewModel.firmwareAssetDownload.collectAsState()
    val firmwareManualRecovery by viewModel.firmwareManualRecovery.collectAsState()
    val autoUpdateCheck by viewModel.autoUpdateCheck.collectAsState()
    val excludeBetaReleases by viewModel.excludeBetaReleases.collectAsState()
    val updateCheckInProgress by viewModel.updateCheckInProgress.collectAsState()
    val appUpdate by viewModel.appUpdate.collectAsState()
    val appUpdateDownload by viewModel.appUpdateDownload.collectAsState()
    val firmwareUpdate by viewModel.firmwareUpdate.collectAsState()
    val updateError by viewModel.updateError.collectAsState()
    val ouiDatabaseStatus by viewModel.ouiDatabaseStatus.collectAsState()
    val ouiDatabaseProgress by viewModel.ouiDatabaseDownloadProgress.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val accentColor by viewModel.accentColor.collectAsState()
    val selectedFlashTargetChip by viewModel.firmwareTargetChip.collectAsState()
    val selectedFlashTargetFirmwareVersion by
        viewModel.firmwareTargetFirmwareVersion.collectAsState()
    val selectedFlashTargetFlashSize by viewModel.firmwareTargetFlashSize.collectAsState()
    val firmwareExpectedSha256 by viewModel.firmwareExpectedSha256.collectAsState()

    val firmwarePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setFirmwareFlashFile(uri, uri.lastPathSegment?.substringAfterLast('/'))
        }
    }

    SettingsScreen(
        connectionState = connectionState,
        exportDirectoryName = exportDirectoryName,
        storageAccessIssue = storageAccessIssue,
        firmwareFileName = firmwareFileName,
        firmwareFlashSize = firmwareFlashSize,
        firmwareExpectedSha256 = firmwareExpectedSha256,
        firmwareFlashing = firmwareFlashing,
        firmwareFlashProgress = firmwareFlashProgress,
        firmwareFlashStatus = firmwareFlashStatus,
        devices = devices,
        usbManager = usbManager,
        permissionRevision = permissionActions.revision,
        selectedFlashTarget = firmwareTargetDevice,
        selectedFlashTargetChip = selectedFlashTargetChip,
        selectedFlashTargetFirmwareVersion = selectedFlashTargetFirmwareVersion,
        selectedFlashTargetFlashSize = selectedFlashTargetFlashSize,
        onChooseExportDirectory = onChooseExportDirectory,
        onChooseFirmware = {
            firmwarePicker.launch(
                arrayOf("application/octet-stream", "application/x-binary"),
            )
        },
        onClearFirmware = viewModel::clearFirmwareFlashFile,
        onRefreshDevices = viewModel::refreshDevices,
        onRequestPermission = { device ->
            permissionActions.requestFirmwarePermission(device)
        },
        onSelectFlashTarget = viewModel::selectFirmwareTarget,
        onStartFirmwareFlash = viewModel::startFirmwareFlash,
        onSetFirmwareCustomOffsetMode = viewModel::setFirmwareCustomOffsetMode,
        onSetFirmwareCustomOffset = viewModel::setFirmwareCustomOffset,
        firmwareReleases = firmwareReleases,
        firmwareAssetDownload = firmwareAssetDownload,
        onDownloadFirmwareAsset = viewModel::downloadFirmwareAsset,
        onPrepareFirmwareAsset = viewModel::prepareFirmwareAssetSelection,
        firmwareManualRecovery = firmwareManualRecovery,
        onArmManualFirmwareRecovery = viewModel::armManualFirmwareRecovery,
        onFlashManualFirmwareNow = viewModel::flashManualFirmwareNow,
        onFlashManualFirmwareWithReset = viewModel::flashManualFirmwareWithReset,
        onDisarmManualFirmwareRecovery = viewModel::disarmManualFirmwareRecovery,
        ouiDatabaseStatus = ouiDatabaseStatus,
        ouiDatabaseProgress = ouiDatabaseProgress,
        onDownloadOuiDatabase = viewModel::downloadOuiDatabase,
        autoUpdateCheck = autoUpdateCheck,
        excludeBetaReleases = excludeBetaReleases,
        updateCheckInProgress = updateCheckInProgress,
        appUpdate = appUpdate,
        appUpdateDownload = appUpdateDownload,
        firmwareUpdate = firmwareUpdate,
        updateError = updateError,
        onAutoUpdateCheckChange = viewModel::setAutoUpdateCheck,
        onExcludeBetaReleasesChange = viewModel::setExcludeBetaReleases,
        onCheckForUpdates = { viewModel.checkForUpdates(force = true) },
        onAutoCheckForUpdates = { viewModel.checkForUpdates(force = false) },
        onDownloadAppUpdate = viewModel::downloadAppUpdate,
        onInstallAppUpdate = viewModel::installAppUpdate,
        onDownloadFirmwareUpdate = viewModel::downloadFirmwareUpdate,
        onOpenFirmwareFlasher = {
            viewModel.prepareFirmwareFlasherForUpdate()
            viewModel.onModuleOpened("firmware")
            onNavigateModule("firmware")
        },
        onClearUpdateDownloads = viewModel::clearUpdateDownloads,
        themeMode = themeMode,
        onThemeModeChange = viewModel::setThemeMode,
        accentColor = accentColor,
        onAccentColorChange = viewModel::setAccentColor,
        flasherOnly = flasherOnly,
        modifier = Modifier,
    )
}
