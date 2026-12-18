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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.swp81x.nrsuite.core.ble.BleScanOwner
import com.swp81x.nrsuite.ui.theme.LogColorError
import com.swp81x.nrsuite.ui.theme.LogColorInfo
import com.swp81x.nrsuite.ui.theme.LogColorSuccess
import com.swp81x.nrsuite.ui.theme.LogColorUsb
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Campaign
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
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.history.HistoryEntry
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.RemotePortalFeature
import com.swp81x.nrsuite.deviceFingerprintImpl
import com.swp81x.nrsuite.NrSuiteApplication
import com.swp81x.nrsuite.core.oui.OuiDatabaseStatus
import com.swp81x.nrsuite.core.ir.IrDatabaseMetadata
import com.swp81x.nrsuite.core.ir.IrDatabaseUiState
import com.swp81x.nrsuite.core.ir.IrRemoteSource
import com.swp81x.nrsuite.core.ir.IrTransmitBackend
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.log.NrSuiteMemoryLogger
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.terminal.TerminalConnectionState
import com.swp81x.nrsuite.core.terminal.shouldAttemptTerminalAutoconnect
import com.swp81x.nrsuite.core.update.AppUpdateDownloadState
import com.swp81x.nrsuite.core.update.AppUpdateInfo
import com.swp81x.nrsuite.core.update.FirmwareAssetDownloadState
import com.swp81x.nrsuite.core.update.FirmwareUpdateInfo
import com.swp81x.nrsuite.core.update.ReleaseInfo
import com.swp81x.nrsuite.core.defense.DeauthFeedFilter
import com.swp81x.nrsuite.core.usb.UsbSerialDevice
import com.swp81x.nrsuite.ui.components.ModuleCard
import com.swp81x.nrsuite.ui.components.ModuleCardSpec
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.UsbAttachPromptCard
import com.swp81x.nrsuite.ui.theme.CategoryAccentTheme
import com.swp81x.nrsuite.ui.theme.categoryColor
import com.swp81x.nrsuite.ui.theme.NrAccent
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrTheme
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.swp81x.nrsuite.core.log.LogEntry
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.ui.theme.LogBgError

private const val ACTION_USB_PERMISSION = "com.swp81x.nrsuite.USB_PERMISSION"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NRSuiteContent(viewModel: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiScope = rememberCoroutineScope()
    val homeListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val usbManager = remember {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }

    val devices by viewModel.devices.collectAsState()
    val usbAttachPrompts by viewModel.usbAttachPrompts.collectAsState()
    val firmwareOnboardingDismissed by viewModel.firmwareOnboardingDismissed.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val terminalState by viewModel.terminalState.collectAsState()
    val terminalSessions by viewModel.terminalSessions.collectAsState()
    val terminalSettings by viewModel.terminalSettings.collectAsState()
    val terminalShortcuts by viewModel.terminalShortcuts.collectAsState()
    val terminalShortcutCategories by viewModel.terminalShortcutCategories.collectAsState()
    val primaryFingerprint by viewModel.primaryFingerprint.collectAsState()
    val wifiDeviceRevision by viewModel.wifiDeviceRevision.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val pendingPermissionRequests by viewModel.pendingPermissionRequests.collectAsState()
    val unacknowledgedDevices by viewModel.unacknowledgedDevices.collectAsState()
    val disconnectingFingerprints by viewModel.disconnectingFingerprints.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val history by viewModel.history.collectAsState()
    val firmwareFlashName by viewModel.firmwareFlashName.collectAsState()
    val firmwareFlashSize by viewModel.firmwareFlashSize.collectAsState()
    val firmwareFlashing by viewModel.firmwareFlashing.collectAsState()
    val firmwareFlashDeviceState by viewModel.firmwareFlashDeviceState.collectAsState()
    val firmwareFlashProgress by viewModel.firmwareFlashProgress.collectAsState()
    val firmwareFlashStatus by viewModel.firmwareFlashStatus.collectAsState()
    val firmwareTargetDevice by viewModel.firmwareTargetDevice.collectAsState()
    val recentModuleIds by viewModel.recentModuleIds.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val networks by viewModel.networks.collectAsState()
    val wifiBand by viewModel.wifiBand.collectAsState()
    val sniffing by viewModel.sniffing.collectAsState()
    val usbCaptureMode by viewModel.usbCaptureMode.collectAsState()
    val sniffPacketCount by viewModel.sniffPacketCount.collectAsState()
    val sniffCaptureBytes by viewModel.sniffCaptureBytes.collectAsState()
    val sniffHandshake by viewModel.sniffHandshake.collectAsState()
    val capturePath by viewModel.capturePath.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val storageAccessIssue by viewModel.storageAccessIssue.collectAsState()
    val wifiCaptureDirectoryName by viewModel.wifiCaptureDirectoryName.collectAsState()
    val ouiRules by viewModel.ouiRules.collectAsState()
    val ouiDatabaseStatus by viewModel.ouiDatabaseStatus.collectAsState()
    val ouiDatabaseProgress by viewModel.ouiDatabaseDownloadProgress.collectAsState()
    val macLookupResult by viewModel.macLookupResult.collectAsState()
    val bssidGeolocationState by viewModel.bssidGeolocationState.collectAsState()
    val bssidGeolocationHistory by viewModel.bssidGeolocationHistory.collectAsState()
    val bssidNearbyState by viewModel.bssidNearbyState.collectAsState()
    val irRemotes by viewModel.irRemotes.collectAsState()
    val irSelectedRemote by viewModel.irSelectedRemote.collectAsState()
    val irLoadingRemote by viewModel.irLoadingRemote.collectAsState()
    val irImporting by viewModel.irImporting.collectAsState()
    val irScanProgress by viewModel.irScanProgress.collectAsState()
    val irSearchState by viewModel.irSearchState.collectAsState()
    val irCommonButtonsState by viewModel.irCommonButtonsState.collectAsState()
    val irPendingCapture by viewModel.irPendingCapture.collectAsState()
    val irLearnedButtons by viewModel.irLearnedButtons.collectAsState()
    val irNextButtonNumber by viewModel.irNextButtonNumber.collectAsState()
    val irJammerState by viewModel.irJammerState.collectAsState()
    val irSavingReceivedRemote by viewModel.irSavingReceivedRemote.collectAsState()
    val irSavingEsp32Pins by viewModel.irSavingEsp32Pins.collectAsState()
    val irRemoteGpioStatus by viewModel.irRemoteGpioStatus.collectAsState()
    val irGpioConfigTarget by viewModel.irGpioConfigTarget.collectAsState()
    val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val irFinderCategory by viewModel.irFinderCategory.collectAsState()
    val irFinderBrand by viewModel.irFinderBrand.collectAsState()
    val suggestedReceivedRemoteName = remember(irRemotes) {
        val existing = irRemotes.asSequence()
            .filter { it.source == IrRemoteSource.RECEIVED }
            .map { it.fileName.substringBeforeLast('.').lowercase() }
            .toSet()
        var number = 1
        while ("captured_remote_%02d".format(number) in existing) number++
        "captured_remote_%02d".format(number)
    }
    val irDatabaseState by viewModel.irDatabaseState.collectAsState()
    val irDatabaseMetadata by viewModel.irDatabaseMetadata.collectAsState()
    val irDatabasePresent by viewModel.irDatabasePresent.collectAsState()
    val irTransmitting by viewModel.irTransmitting.collectAsState()
    val irCapabilities by viewModel.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irTransmitBackend.collectAsState()
    val irLoopMode by viewModel.irLoopMode.collectAsState()
    val irActiveLoopSignalIds by viewModel.irActiveLoopSignalIds.collectAsState()
    val irLoopIntervalMs by viewModel.irLoopIntervalMs.collectAsState()
    val irStatusMessage by viewModel.irStatusMessage.collectAsState()
    val irErrorMessage by viewModel.irErrorMessage.collectAsState()
    val requiresOuiDatabase by viewModel.requiresOuiDatabase.collectAsState()
    val requiresRootDirectory by viewModel.requiresRootDirectory.collectAsState()
    val actionError by viewModel.actionError.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val beaconRunning by viewModel.beaconRunning.collectAsState()
    val beaconSent by viewModel.beaconSent.collectAsState()
    val beaconSsidCount by viewModel.beaconSsidCount.collectAsState()
    val beaconChannel by viewModel.beaconChannel.collectAsState()
    val beaconLists by viewModel.beaconListMap.collectAsState()
    val probeMonitorRunning by viewModel.probeMonitorRunning.collectAsState()
    val probeMonitorFixed by viewModel.probeMonitorFixed.collectAsState()
    val probeMonitorChannel by viewModel.probeMonitorChannel.collectAsState()
    val probeMonitorEntries by viewModel.probeMonitorEntries.collectAsState()
    val probeMonitorFrameCount by viewModel.probeMonitorFrameCount.collectAsState()
    val channelAnalyzerNetworks by viewModel.channelAnalyzerNetworks.collectAsState()
    val wpsLockDetectorState by viewModel.wpsLockDetector.collectAsState()
    val wpsAttemptDetectorState by viewModel.wpsAttemptDetector.collectAsState()
    val htmlTemplates by viewModel.htmlTemplates.collectAsState()
    val htmlTemplateMessage by viewModel.htmlTemplateMessage.collectAsState()
    val deauthRunning by viewModel.deauthRunning.collectAsState()
    val deauthSent by viewModel.deauthSent.collectAsState()
    val deauthFailed by viewModel.deauthFailed.collectAsState()
    val deauthElapsedMs by viewModel.deauthElapsedMs.collectAsState()
    val deauthPps by viewModel.deauthPps.collectAsState()
    val deauthTarget by viewModel.deauthTarget.collectAsState()
    val deauthChannel by viewModel.deauthChannel.collectAsState()
    val deauthDetectorRunning by viewModel.deauthDetectorRunning.collectAsState()
    val deauthDetectorChannel by viewModel.deauthDetectorChannel.collectAsState()
    val deauthDetectorChannelMode by viewModel.deauthDetectorChannelMode.collectAsState()
    val deauthDetectorHopIntervalMs by viewModel.deauthDetectorHopIntervalMs.collectAsState()
    val deauthDetectorCurrentHopChannel by viewModel.deauthDetectorCurrentHopChannel.collectAsState()
    val deauthDetectorActiveAlert by viewModel.deauthDetectorActiveAlert.collectAsState()
    val deauthDetectorFeed by viewModel.deauthDetectorFeed.collectAsState()
    val deauthDetectorFeedFilter by viewModel.deauthDetectorFeedFilter.collectAsState()
    val deauthDetectorFramesPerSecond by viewModel.deauthDetectorFramesPerSecond.collectAsState()
    val deauthDetectorTotalFrames by viewModel.deauthDetectorTotalFrames.collectAsState()
    val deauthDetectorUniqueSourceCount by viewModel.deauthDetectorUniqueSourceCount.collectAsState()
    val deauthDetectorTargets by viewModel.deauthDetectorTargets.collectAsState()
    val deauthDetectorSelectedTarget by viewModel.deauthDetectorSelectedTarget.collectAsState()
    val rogueApRunning by viewModel.rogueApRunning.collectAsState()
    val rogueApScanning by viewModel.rogueApScanning.collectAsState()
    val rogueApAlerts by viewModel.rogueApAlerts.collectAsState()
    val rogueApNearby by viewModel.rogueApNearby.collectAsState()
    val rogueApLastScanAt by viewModel.rogueApLastScanAt.collectAsState()
    val clientPresenceRunning by viewModel.clientPresenceRunning.collectAsState()
    val clientPresenceMode by viewModel.clientPresenceMode.collectAsState()
    val clientPresenceFixed by viewModel.clientPresenceFixed.collectAsState()
    val clientPresenceChannel by viewModel.clientPresenceChannel.collectAsState()
    val clientPresenceTargetBssid by viewModel.clientPresenceTargetBssid.collectAsState()
    val clientPresenceClients by viewModel.clientPresenceClients.collectAsState()
    val clientPresenceFrameCount by viewModel.clientPresenceFrameCount.collectAsState()
    val clientPresenceLastTriggerAt by viewModel.clientPresenceLastTriggerAt.collectAsState()
    val hiddenApRunning by viewModel.hiddenApRunning.collectAsState()
    val hiddenApStarting by viewModel.hiddenApStarting.collectAsState()
    val hiddenApFixed by viewModel.hiddenApFixed.collectAsState()
    val hiddenApChannel by viewModel.hiddenApChannel.collectAsState()
    val hiddenApCurrentHopChannel by viewModel.hiddenApCurrentHopChannel.collectAsState()
    val hiddenApObservations by viewModel.hiddenApObservations.collectAsState()
    val hiddenApCandidates by viewModel.hiddenApCandidates.collectAsState()
    val hiddenApDeauthEnabled by viewModel.hiddenApDeauthEnabled.collectAsState()
    val portalRunning by viewModel.portalRunning.collectAsState()
    val portalMode by viewModel.portalMode.collectAsState()
    val remotePortalStatus by viewModel.remotePortalStatus.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val networkModeProfile by viewModel.networkModeProfile.collectAsState()
    val remotePortalActiveFeature by viewModel.remotePortalActiveFeature.collectAsState()
    val remoteHandshakeCapture by viewModel.remoteHandshakeCapture.collectAsState()
    val remoteHandshakeCaptureBusy by viewModel.remoteHandshakeCaptureBusy.collectAsState()
    val remoteAutoOpenWifiSettings by viewModel.remoteAutoOpenWifiSettings.collectAsState()
    val portalHtmlSize by viewModel.portalHtmlSize.collectAsState()
    val portalHtmlComplete by viewModel.portalHtmlComplete.collectAsState()
    val portalHtmlUploading by viewModel.portalHtmlUploading.collectAsState()
    val portalHtmlUploadProgress by viewModel.portalHtmlUploadProgress.collectAsState()
    val evilTwinHtmlUploading by viewModel.evilTwinHtmlUploading.collectAsState()
    val evilTwinHtmlUploadProgress by viewModel.evilTwinHtmlUploadProgress.collectAsState()
    val evilTwinHtmlComplete by viewModel.evilTwinHtmlComplete.collectAsState()
    val portalCredentials by viewModel.portalCredentials.collectAsState()
    val portalHtmlName by viewModel.portalHtmlName.collectAsState()
    val portalEventLog by viewModel.portalEventLog.collectAsState()
    val evilTwinEventLog by viewModel.evilTwinEventLog.collectAsState()
    val evilTwinHtmlName by viewModel.evilTwinHtmlName.collectAsState()
    val portalHandshake by viewModel.portalHandshake.collectAsState()
    val evilTwinPasswords by viewModel.evilTwinPasswords.collectAsState()
    val evilTwinResults by viewModel.evilTwinResults.collectAsState()
    val credentialSessions by viewModel.credentialSessions.collectAsState()
    val crackerRunning by viewModel.crackerRunning.collectAsState()
    val storageFiles by viewModel.storageFiles.collectAsState()
    val storageTotal by viewModel.storageTotal.collectAsState()
    val storageUsed by viewModel.storageUsed.collectAsState()
    val storageFree by viewModel.storageFree.collectAsState()
    val storageLoading by viewModel.storageLoading.collectAsState()
    val badUsbPayloadName by viewModel.badUsbPayloadName.collectAsState()
    val badUsbUploading by viewModel.badUsbUploading.collectAsState()
    val pinBruteforce by viewModel.pinBruteforce.collectAsState()
    val pinAttempts by viewModel.pinAttempts.collectAsState()
    val blePinBruteforce by viewModel.blePinBruteforce.collectAsState()
    val blePinAttempts by viewModel.blePinAttempts.collectAsState()
    val ld2450 by viewModel.ld2450.collectAsState()
    val rfid by viewModel.rfid.collectAsState()
    val autoUpdateCheck by viewModel.autoUpdateCheck.collectAsState()
    val excludeBetaReleases by viewModel.excludeBetaReleases.collectAsState()
    val appUpdate by viewModel.appUpdate.collectAsState()
    val appUpdateDownload by viewModel.appUpdateDownload.collectAsState()
    val firmwareUpdate by viewModel.firmwareUpdate.collectAsState()
    val firmwareReleases by viewModel.firmwareReleases.collectAsState()
    val firmwareAssetDownload by viewModel.firmwareAssetDownload.collectAsState()
    val firmwareManualRecovery by viewModel.firmwareManualRecovery.collectAsState()
    val updateCheckInProgress by viewModel.updateCheckInProgress.collectAsState()
    val updateError by viewModel.updateError.collectAsState()
    val badUsbProgress by viewModel.badUsbProgress.collectAsState()
    val badUsbArmedFingerprints by viewModel.badUsbArmedFingerprints.collectAsState()
    val badUsbTargetDevice by viewModel.badUsbTargetDevice.collectAsState()
    val duckyScripts by viewModel.duckyScriptMap.collectAsState()
    val duckyScriptEntries by viewModel.duckyScriptEntries.collectAsState()
    val duckyScriptsLoading by viewModel.duckyScriptsLoading.collectAsState()
    val duckyCatalogState by viewModel.duckyCatalogState.collectAsState()
    val bleAdvertising by viewModel.bleAdvertising.collectAsState()
    val bleSessionActive by viewModel.bleSessionActive.collectAsState()
    val bleLinkConnected by viewModel.bleLinkConnected.collectAsState()
    val bleConnected by viewModel.bleConnected.collectAsState()
    val blePeer by viewModel.blePeer.collectAsState()
    val blePayloadName by viewModel.blePayloadName.collectAsState()
    val bleModifiers by viewModel.bleModifiers.collectAsState()
    val bleModifierHold by viewModel.bleModifierHold.collectAsState()
    val bleScriptRunning by viewModel.bleScriptRunning.collectAsState()
    val bleLowHeapWarning by viewModel.bleLowHeapWarning.collectAsState()
    val deviceRestarting by viewModel.deviceRestarting.collectAsState()
    val bleScanStarting by viewModel.bleScanStarting.collectAsState()
    val bleScanRunning by viewModel.bleScanRunning.collectAsState()
    val bleScanOwner by viewModel.bleScanOwner.collectAsState()
    val bleScanStopping by viewModel.bleScanStopping.collectAsState()
    val bleScanActive by viewModel.bleScanActive.collectAsState()
    val bleScanDevices by viewModel.bleScanDevices.collectAsState()
    val trackerObservations by viewModel.trackerObservations.collectAsState()
    val bleProfileTarget by viewModel.bleProfileTarget.collectAsState()
    val bleProfileRunning by viewModel.bleProfileRunning.collectAsState()
    val bleProfileStatus by viewModel.bleProfileStatus.collectAsState()
    val bleProfileServices by viewModel.bleProfileServices.collectAsState()
    val meshInitialized by viewModel.meshInitialized.collectAsState()
    val meshRole by viewModel.meshRole.collectAsState()
    val meshSessionId by viewModel.meshSessionId.collectAsState()
    val meshNodeId by viewModel.meshNodeId.collectAsState()
    val meshPeerCount by viewModel.meshPeerCount.collectAsState()
    val meshActive by viewModel.meshActive.collectAsState()
    val meshProvisioning by viewModel.meshProvisioning.collectAsState()
    val meshActionInProgress by viewModel.meshActionInProgress.collectAsState()
    val meshPassphrase by viewModel.meshPassphrase.collectAsState()
    val meshKeyId by viewModel.meshKeyId.collectAsState()
    val meshCheckingPassphrase by viewModel.meshCheckingPassphrase.collectAsState()
    val meshPassphraseMatch by viewModel.meshPassphraseMatch.collectAsState()
    val meshSetupMessage by viewModel.meshSetupMessage.collectAsState()
    val meshHasStoredCredentials by viewModel.meshHasStoredCredentials.collectAsState()
    val meshStoredKeyId by viewModel.meshStoredKeyId.collectAsState()
    val meshHasGlobalCredentials by viewModel.meshHasGlobalCredentials.collectAsState()
    val meshGlobalKeyId by viewModel.meshGlobalKeyId.collectAsState()
    val meshChannel by viewModel.meshChannel.collectAsState()
    val meshNodes by viewModel.meshNodes.collectAsState()
    val meshLastError by viewModel.meshLastError.collectAsState()
    val serialMonitorSelected by viewModel.serialMonitorSelected.collectAsState()
    val serialMonitorConnected by viewModel.serialMonitorConnected.collectAsState()
    val serialMonitorConnecting by viewModel.serialMonitorConnecting.collectAsState()
    val autoHandshakeState by viewModel.autoHandshake.uiState.collectAsState()
    val autoHandshakeSessions by viewModel.autoHandshake.sessions.collectAsState()
    val autoHandshakeFeed by viewModel.autoHandshake.feed.collectAsState()
    val pwnModeState by viewModel.autoHandshake.pwnMode.collectAsState()
    val pwnModeQueueState by viewModel.pwnModeQueueState.collectAsState()
    val capturedHandshakes by viewModel.autoHandshake.captures.collectAsState()
    val wordlistLibrary by viewModel.wordlistLibraryState.collectAsState()

    LaunchedEffect(toastMessage) {
        toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeToastMessage()
        }
    }

    val connected = connectionState as? ConnectionState.Connected
    val connectedChip = connected?.chip
    val isDeviceConnected = connected != null
    val deviceFeatures = connected?.features.orEmpty()
    val badUsbCapableConnected = deviceConnectionStates.values.any { state ->
        state is ConnectionState.Connected &&
            state.chip in setOf("ESP32-S2", "ESP32-S3") &&
            (state.features.isEmpty() || "badusb" in state.features)
    }
    val showWifiBandSelector = connectedChip == "ESP32-C5"
    val wifi5Supported = showWifiBandSelector && "wifi_5ghz" in deviceFeatures
    val reported5gChannels = connected?.allowed5gChannels.orEmpty()
    val wifi5Available = wifi5Supported && reported5gChannels.isNotEmpty()
    val wifi5UnavailableMessage = when {
        connectedChip == null -> "Connect an ESP32-C5 to use 5 GHz."
        connectedChip != "ESP32-C5" -> "5 GHz requires ESP32-C5."
        "wifi_5ghz" !in deviceFeatures -> "5 GHz is not enabled in this firmware build."
        reported5gChannels.isEmpty() ->
            "No 5 GHz channels are allowed by the current Wi-Fi regulatory country. " +
                "Update the country in WiFi Config."
        else -> ""
    }
    val allowed2gChannels = connected?.allowed2gChannels.orEmpty().ifEmpty {
        com.swp81x.nrsuite.core.wifi.WIFI_2G_CHANNELS
    }
    val allowed5gChannels = if (wifi5Available) {
        reported5gChannels
    } else {
        emptyList()
    }
    val allowedWifiChannels = (allowed2gChannels + allowed5gChannels).distinct()

    // Device handoff safety: preserve valid per-module channel selections, but
    // never leave a 5 GHz selection active after replacing a C5 with a 2.4 GHz
    // only board (or after the regulatory channel mask changes).
    val connectedWifiDeviceIdentity = connected?.deviceId?.takeIf { it.isNotBlank() }
        ?: connectedChip
    LaunchedEffect(
        primaryFingerprint,
        connectedWifiDeviceIdentity,
        allowedWifiChannels,
    ) {
        if (connected != null && allowedWifiChannels.isNotEmpty()) {
            viewModel.normalizeWifiStateForConnectedDevice(
                deviceIdentity = connectedWifiDeviceIdentity,
                allowedChannels = allowedWifiChannels,
            )
        }
    }

    val bleScannerScanRunning = bleScanRunning && bleScanOwner == BleScanOwner.SCANNER
    val bleScannerScanStarting = bleScanStarting && bleScanOwner == BleScanOwner.SCANNER
    val bleScannerScanStopping = bleScanStopping && bleScanOwner == BleScanOwner.SCANNER
    val trackerScanRunning = bleScanRunning && bleScanOwner == BleScanOwner.TRACKER_DETECTOR
    val profileScanRunning = bleScanRunning && bleScanOwner == BleScanOwner.PROFILE
    val profileScanStarting = bleScanStarting && bleScanOwner == BleScanOwner.PROFILE
    val profileScanStopping = bleScanStopping && bleScanOwner == BleScanOwner.PROFILE
    LaunchedEffect(showWifiBandSelector, wifiBand) {
        if (!showWifiBandSelector && wifiBand != com.swp81x.nrsuite.core.wifi.WifiBand.AUTO) {
            viewModel.setWifiBand(com.swp81x.nrsuite.core.wifi.WifiBand.AUTO)
        }
    }
    val pinBruteforceCapableConnected = deviceConnectionStates.values.any { state ->
        state is ConnectionState.Connected &&
            state.chip in setOf("ESP32-S2", "ESP32-S3") &&
            (state.features.isEmpty() || "pin_bruteforce" in state.features)
    }
    val blePinBruteforceCapableConnected = deviceConnectionStates.values.any { state ->
        state is ConnectionState.Connected &&
            state.chip in setOf("ESP32-C3", "ESP32-S3", "ESP32") &&
            (state.features.isEmpty() || "ble_pin_bruteforce" in state.features)
    }
    val themePalette = NrTheme.colors
    val liveModules = remember(
        themePalette,
        connectionState,
        deviceConnectionStates,
        scanning,
        sniffing,
        beaconRunning,
        deauthRunning,
        deauthDetectorRunning,
        rogueApRunning,
        clientPresenceRunning,
        hiddenApRunning,
        autoHandshakeState.running,
        portalRunning,
        portalMode,
        remotePortalStatus.running,
        remotePortalActiveFeature,
        remoteHandshakeCapture.captureActive,
        remoteHandshakeCaptureBusy,
        bleAdvertising,
        bleSessionActive,
        bleScanRunning,
        ouiDatabaseStatus,
        meshActive,
        blePinBruteforce.running,
        crackerRunning,
        rfid.running,
        wpsLockDetectorState.scanning,
        wpsAttemptDetectorState.starting,
        wpsAttemptDetectorState.running,
        wpsAttemptDetectorState.sessions.size,
        serialMonitorConnected,
        serialMonitorConnecting,
        firmwareFlashing,
    ) {
        modules.map { module ->
        val runsWithoutDevice = module.id == "ducky" ||
            module.id == "remote_mode_config" ||
            module.id == "client_mode_config" ||
            module.id == "remote_handshake_capture" ||
            module.id == "remote_portal" ||
            module.id == "remote_evil_twin" ||
            module.id == "credential_manager" ||
            module.id == "wpa_cracker" ||
            module.id == "pcap22000" ||
            module.id == "pcap_manager" ||
            module.id == "wordlist_generator" ||
            module.id == "wordlist_manager" ||
            module.id == "mac_lookup" ||
            module.id == "bssid_geolocation" ||
            module.id == "serial_monitor" ||
            module.id == "firmware" ||
            module.id == "ir" ||
            module.id == "ir_search" ||
            module.id == "ir_config" ||
            module.id == "ir_jammer"
        val requiresDevice = !runsWithoutDevice
        val featureKey = when (module.id) {
            "remote_mode_config", "client_mode_config" -> "network_mode"
            "remote_handshake_capture", "remote_portal", "remote_evil_twin" -> null
            "wifi" -> "wifi"
            "sniff", "handshake_capture_usb" -> "sniff"
            "beacon" -> "beacon"
            "deauth" -> "deauth"
            "deauth_detector" -> "deauth_detect"
            "nrugochi" -> "nrugochi"
            "client_presence" -> "client_detect"
            "hidden_ap" -> "hidden_ap"
            "wps_lock_detector" -> "wps_lock_detect"
            "wps_attempt_detector" -> "wps_attempt_detect"
            "ble_scanner" -> "ble_scan"
            "led_control" -> "led"
            "tracker_detector" -> "ble_scan"
            "ble_profile" -> "ble_profile"
            "mesh" -> "mesh_provision"
            "portal" -> "portal"
            "evil_twin" -> "portal"
            "storage" -> "storage"
            "ble" -> "ble_hid"
            "badusb" -> "badusb"
            "pin_bruteforce" -> "pin_bruteforce"
            "ble_pin_bruteforce" -> "ble_pin_bruteforce"
            "ld2450" -> "ld2450"
            "rfid" -> "rfid"
            "nrf24", "nrf24_config" -> "nrf24"
            "cc1101", "cc1101_config" -> "cc1101"
            "ir_receiver" -> "ir_rx"
            else -> null
        }
        val chipSupported = when (module.id) {
            "ble" -> connectedChip in setOf("ESP32-C3", "ESP32-S3", "ESP32")
            "ble_scanner" -> connectedChip in setOf("ESP32-C3", "ESP32-S3", "ESP32")
            "tracker_detector" -> connectedChip in setOf("ESP32-C3", "ESP32-S3", "ESP32")
            "ble_profile" -> connectedChip in setOf("ESP32-C3", "ESP32-S3", "ESP32")
            "badusb" -> connectedChip in setOf("ESP32-S2", "ESP32-S3")
            "pin_bruteforce" -> connectedChip in setOf("ESP32-S2", "ESP32-S3")
            "ble_pin_bruteforce" -> connectedChip in setOf("ESP32-C3", "ESP32-S3", "ESP32")
            else -> true
        }
        val blockedByWebMode = connected?.networkRunning == true &&
            (requiresDevice || module.id in RADIO_CONFLICT_MODULE_IDS)
        val featureSupported = when {
            // Connectivity configuration remains reachable when a separate
            // paired remote target exists, even if the attached USB firmware
            // predates the network_mode feature.
            module.id == "remote_mode_config" || module.id == "client_mode_config" -> true
            module.id == "badusb" -> badUsbCapableConnected
            module.id == "pin_bruteforce" -> pinBruteforceCapableConnected
            module.id == "ble_pin_bruteforce" -> blePinBruteforceCapableConnected
            deviceFeatures.isEmpty() || featureKey == null -> chipSupported
            else -> featureKey in deviceFeatures
        }
        val supported = featureSupported && !blockedByWebMode
        val availabilityLabel = when {
            !module.available -> module.statusLabel ?: "Unavailable"
            !isDeviceConnected && requiresDevice -> "Device needed"
            isDeviceConnected && blockedByWebMode -> "Web mode active"
            isDeviceConnected && !supported -> when {
                connectedChip == "ESP32-S2" &&
                    module.id in setOf("portal", "evil_twin", "nrugochi") ->
                    "Not supported on ESP32-S2"
                module.id in setOf("ble", "ble_scanner", "tracker_detector", "ble_profile", "badusb", "pin_bruteforce", "ble_pin_bruteforce") -> "Not supported"
                else -> "Firmware required"
            }
            else -> null
        }
        val availabilityColor = when (availabilityLabel) {
            null -> null
            "Device needed" -> themePalette.statusNeutral
            "Web mode active" -> themePalette.statusAmber
            "Unavailable" -> themePalette.statusNeutral.copy(alpha = 0.5f)
            "Not supported" -> themePalette.statusRed
            else -> themePalette.statusAmber
        }
        module.copy(
            // Keep cards tappable while no device is attached so the user can
            // see the connection requirement. Once connected, a firmware that
            // does not advertise the capability disables the card instead of
            // letting the user enter a screen that cannot work.
            available = module.available && (!isDeviceConnected || supported),
            iconTint = categoryColor(
                moduleAccentCategory(module.id, module.category) ?: module.category,
                themePalette.isLight,
            ),
            statusLabel = availabilityLabel,
            statusColor = availabilityColor,
            isRunning = when (module.id) {
                "wifi" -> scanning
                "sniff", "handshake_capture_usb" -> sniffing
                "beacon" -> beaconRunning
                "deauth" -> deauthRunning
                "deauth_detector" -> deauthDetectorRunning
                "rogue_ap" -> rogueApRunning
                "client_presence" -> clientPresenceRunning
                "hidden_ap" -> hiddenApRunning
                "remote_mode_config" ->
                    connected?.networkRunning == true && connected.networkMode == "ap"
                "client_mode_config" ->
                    connected?.networkRunning == true && connected.networkMode == "sta"
                "portal" -> portalRunning && portalMode == "portal"
                "evil_twin" -> portalRunning && portalMode == "evil_twin"
                "remote_handshake_capture" ->
                    remoteHandshakeCapture.captureActive || remoteHandshakeCaptureBusy
                "remote_portal" ->
                    remotePortalStatus.running &&
                        remotePortalActiveFeature == RemotePortalFeature.CAPTIVE_PORTAL
                "remote_evil_twin" ->
                    remotePortalStatus.running &&
                        remotePortalActiveFeature == RemotePortalFeature.EVIL_TWIN
                "wpa_cracker" -> crackerRunning
                "nrugochi" -> autoHandshakeState.running || pwnModeQueueState.active
                "ble" -> bleSessionActive
                "ble_pin_bruteforce" -> blePinBruteforce.running
                "ble_scanner" -> bleScannerScanRunning || bleScannerScanStarting
                "tracker_detector" -> trackerScanRunning
                "ble_profile" -> bleProfileRunning || profileScanRunning || profileScanStarting
                "wps_lock_detector" -> wpsLockDetectorState.scanning
                "wps_attempt_detector" -> wpsAttemptDetectorState.running ||
                    wpsAttemptDetectorState.starting ||
                    wpsAttemptDetectorState.scanningTargets
                "mesh" -> meshActive
                "ld2450" -> ld2450.running
                "rfid" -> rfid.running
                "serial_monitor" -> serialMonitorConnected || serialMonitorConnecting
                "firmware" -> firmwareFlashing
                else -> false
            },
        )
    }
    }.filterNot { module ->
        // NRF24/CC1101 are unfinished external-radio modules and are not
        // advertised by any current firmware build. Keep the implementation
        // available for development, but hide it from release UI.
        !EXTERNAL_RADIO_MODULES_ENABLED && module.id in EXTERNAL_RADIO_MODULE_IDS
    }

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var showTerminalLauncher by rememberSaveable { mutableStateOf(false) }
    var terminalSessionToOpen by rememberSaveable { mutableStateOf<Int?>(null) }
    var permissionRevision by remember { mutableIntStateOf(0) }
    var activeModuleId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showRootDirectoryDialog by rememberSaveable { mutableStateOf(false) }
    var showOuiDatabaseDialog by rememberSaveable { mutableStateOf(false) }
    var showFirmwareOnboardingDialog by rememberSaveable { mutableStateOf(false) }
    var firmwareOnboardingDontShowAgain by rememberSaveable { mutableStateOf(false) }
    var showDeviceSwitchDialog by rememberSaveable { mutableStateOf(false) }
    var rootDirectoryPickerActive by rememberSaveable { mutableStateOf(false) }
    var previousActiveModuleId by remember { mutableStateOf<String?>(null) }
    var irRemoteReturnTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var wifiGroupFilter by rememberSaveable { mutableIntStateOf(0) }

    // BSSID lookup state is intentionally temporary: leaving the module clears
    // the selected result and any nearby-AP discovery state. Saved history stays.
    LaunchedEffect(activeModuleId) {
        if (previousActiveModuleId == "mac_lookup" && activeModuleId != "mac_lookup") {
            viewModel.clearMacLookup()
        }
        if (previousActiveModuleId == "bssid_geolocation" &&
            activeModuleId != "bssid_geolocation"
        ) {
            viewModel.clearBssidGeolocation()
        }
        if (previousActiveModuleId == "ir" && activeModuleId != "ir") {
            viewModel.stopIrTransmission()
            viewModel.closeIrRemote()
        }
        if (previousActiveModuleId == "ir_search" &&
            activeModuleId != "ir_search" &&
            !(activeModuleId == "ir" && irRemoteReturnTarget == "ir_search")
        ) {
            viewModel.stopIrSearch()
        }
        if (previousActiveModuleId == "ir_receiver" && activeModuleId != "ir_receiver") {
            viewModel.stopIrEsp32Rx()
        }
        if (previousActiveModuleId == "ir_jammer" && activeModuleId != "ir_jammer") {
            viewModel.stopIrJammer()
        }
        if (previousActiveModuleId == "probe_monitor" &&
            activeModuleId != "probe_monitor"
        ) {
            viewModel.resetProbeMonitor()
        }
        if (previousActiveModuleId == "channel_analyzer" &&
            activeModuleId != "channel_analyzer"
        ) {
            viewModel.resetChannelAnalyzer()
        }
        if (previousActiveModuleId == "wps_pixie_live" &&
            activeModuleId != "wps_pixie_live"
        ) {
            viewModel.resetWpsPixieLiveScreen()
        }
        if (previousActiveModuleId == "nrf24" && activeModuleId != "nrf24") {
            viewModel.stopNrf24(showStatus = false)
        }
        if (previousActiveModuleId != activeModuleId &&
            (previousActiveModuleId?.startsWith("ir") == true ||
                activeModuleId?.startsWith("ir") == true)
        ) {
            viewModel.clearIrMessages()
        }
        if (previousActiveModuleId in setOf("firmware", "settings") &&
            activeModuleId !in setOf("firmware", "settings")
        ) {
            viewModel.onFirmwareFlasherScreenClosed()
        }
        previousActiveModuleId = activeModuleId
    }

    val irRemoteDetailVisible = activeModuleId == "ir" &&
        (irSelectedRemote != null || irLoadingRemote)
    val navigateBack: () -> Unit = {
        when {
            irRemoteDetailVisible -> {
                viewModel.closeIrRemote()
                val target = irRemoteReturnTarget
                irRemoteReturnTarget = null
                if (target != null) activeModuleId = target
            }
            activeModuleId != null -> {
                irRemoteReturnTarget = null
                activeModuleId = null
            }
            selectedCategory != null -> selectedCategory = null
        }
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1_300)
        if (!firmwareOnboardingDismissed) showFirmwareOnboardingDialog = true
    }

    BackHandler(enabled = activeModuleId != null || selectedCategory != null) {
        // Firmware flashing is allowed to continue in the background.
        navigateBack()
    }

    val permissionReceiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                @Suppress("DEPRECATION")
                val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                if (device != null) {
                    viewModel.clearPermissionRequest(device.deviceId)
                    val reallyGranted = granted || usbManager.hasPermission(device)
                    viewModel.onPermissionResult(device, reallyGranted)
                    permissionRevision++
                }
            }
        }
    }

    DisposableEffect(context, permissionReceiver) {
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(
            context,
            permissionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(permissionReceiver) }
        }
    }

    val anyModuleRunning = sniffing || beaconRunning || deauthRunning || deauthDetectorRunning ||
        rogueApRunning || clientPresenceRunning || hiddenApRunning || hiddenApStarting ||
        portalRunning || bleSessionActive || bleAdvertising || bleScanRunning || bleProfileRunning || meshActive ||
        crackerRunning || wpsAttemptDetectorState.running || wpsAttemptDetectorState.starting ||
        wpsAttemptDetectorState.scanningTargets
    val view = LocalView.current
    DisposableEffect(anyModuleRunning) {
        val window = (view.context as? Activity)?.window
        if (anyModuleRunning) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = OpenDocumentTreeWithFlags(),
    ) { selection: TreeUriSelection? ->
        rootDirectoryPickerActive = false
        if (selection != null) {
            viewModel.setExportDirectory(selection.uri, selection.grantFlags)
        }
    }

    val wifiCaptureFolderPicker = rememberLauncherForActivityResult(
        contract = OpenDocumentTreeWithFlags(),
    ) { selection: TreeUriSelection? ->
        if (selection != null) {
            viewModel.setWifiCaptureDirectory(selection.uri, selection.grantFlags)
        }
    }

    LaunchedEffect(requiresRootDirectory) {
        if (requiresRootDirectory) {
            showRootDirectoryDialog = true
            viewModel.onRootDirectoryPromptShown()
        }
    }

    // On a fresh install the NRSuite root directory prompt takes priority.
    // Queue the OUI database prompt until that dialog is no longer visible.
    LaunchedEffect(requiresOuiDatabase, showRootDirectoryDialog, rootDirectoryPickerActive) {
        if (requiresOuiDatabase &&
            !showRootDirectoryDialog &&
            !rootDirectoryPickerActive
        ) {
            showOuiDatabaseDialog = true
            viewModel.onOuiDatabasePromptShown()
        }
    }

    LaunchedEffect(exportDirectoryName) {
        if (exportDirectoryName == "Not configured") {
            showRootDirectoryDialog = true
        }
    }

    val htmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setPortalHtmlFile(uri, null)
        }
    }

    val evilTwinHtmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setEvilTwinHtmlFile(uri, null)
        }
    }

    val htmlTemplatePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importHtmlTemplate(uri, null)
        }
    }


    val badUsbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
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

    val blePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setBlePayload(uri, null)
        }
    }

    val firmwarePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setFirmwareFlashFile(uri, uri.lastPathSegment?.substringAfterLast('/'))
        }
    }

    fun requestPermission(device: UsbDevice) {
        // FLAG_MUTABLE is required so the system can attach
        // EXTRA_DEVICE and EXTRA_PERMISSION_GRANTED to the broadcast.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        viewModel.markPermissionRequested(device)
        usbManager.requestPermission(device, pendingIntent)

        // Fallback for devices/OEMs that do not deliver the permission
        // broadcast reliably: poll hasPermission() and force a recompose.
        uiScope.launch {
            repeat(40) {
                kotlinx.coroutines.delay(250)
                if (usbManager.hasPermission(device)) {
                    permissionRevision++
                    return@launch
                }
            }
        }
    }

    fun requestSerialMonitorPermission(device: UsbDevice) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        viewModel.markSerialMonitorPermissionRequested(device)
        usbManager.requestPermission(device, pendingIntent)

        uiScope.launch {
            repeat(40) {
                kotlinx.coroutines.delay(250)
                if (usbManager.hasPermission(device)) {
                    permissionRevision++
                    return@launch
                }
            }
        }
    }

    fun requestFirmwarePermission(device: UsbDevice) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        viewModel.markFirmwarePermissionRequested(device)
        usbManager.requestPermission(device, pendingIntent)

        uiScope.launch {
            repeat(40) {
                kotlinx.coroutines.delay(250)
                if (usbManager.hasPermission(device)) {
                    permissionRevision++
                    return@launch
                }
            }
        }
    }

    fun connectOrRequestPermission(device: UsbDevice) {
        if (device.deviceId in pendingPermissionRequests) return
        if (usbManager.hasPermission(device)) {
            viewModel.connect(device)
        } else {
            requestPermission(device)
        }
    }

    fun openFirmwareFlasherForUpdate() {
        viewModel.prepareFirmwareFlasherForUpdate()
        viewModel.onModuleOpened("firmware")
        activeModuleId = "firmware"
    }

    fun openFirmwareFlasherForDevice(device: UsbDevice?, chip: String?) {
        viewModel.prepareFirmwareFlasherForDiagnostic(chip, device?.deviceId)
        if (device != null) {
            if (usbManager.hasPermission(device)) {
                viewModel.selectFirmwareTarget(device)
            } else {
                requestFirmwarePermission(device)
            }
        }
        viewModel.onModuleOpened("firmware")
        activeModuleId = "firmware"
    }

    fun switchActiveDeviceWithToast(device: UsbDevice) {
        if (viewModel.switchActiveDevice(device)) {
            Toast.makeText(
                context,
                "Active device: ${device.productName ?: "USB device"}",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun isSerialMonitorActiveDevice(deviceId: Int): Boolean =
        serialMonitorConnected && serialMonitorSelected?.device?.deviceId == deviceId

    val activeModule = liveModules.firstOrNull { it.id == activeModuleId }
        ?: modules.firstOrNull { it.id == activeModuleId }
    val remoteIrReady = networkApiCheck.kind == NetworkApiCheckKind.READY &&
        "remote_ir_tx" in networkApiCheck.features
    val remoteIrConfigReady = networkApiCheck.kind == NetworkApiCheckKind.READY &&
        "remote_ir_config" in networkApiCheck.features
    val irTxChipLabel = when (irTransmitBackend) {
        IrTransmitBackend.PHONE -> if (irCapabilities.hasEmitter) "TX: Phone" else "TX: Unavailable"
        IrTransmitBackend.ESP32 -> if (connected != null &&
            "ir_tx" in deviceFeatures && connected.irTxGpio != null
        ) {
            "TX: GPIO ${connected.irTxGpio}"
        } else {
            "TX: Unavailable"
        }
        IrTransmitBackend.REMOTE -> if (remoteIrReady) "TX: Remote API" else "TX: Unavailable"
        IrTransmitBackend.AUTO -> when {
            connected != null && "ir_tx" in deviceFeatures && connected.irTxGpio != null ->
                "TX: GPIO ${connected.irTxGpio}"
            irCapabilities.hasEmitter -> "TX: Phone"
            else -> "TX: Unavailable"
        }
    }
    val irRxChipLabel = when {
        connected == null -> "RX: —"
        "ir_rx" !in deviceFeatures -> "RX: —"
        connected.irRxGpio != null -> "RX: GPIO ${connected.irRxGpio}"
        else -> "RX: Off"
    }
    val irReplayBackendLabel = when (irTransmitBackend) {
        IrTransmitBackend.PHONE -> if (irCapabilities.hasEmitter) "Phone IR" else "Phone IR unavailable"
        IrTransmitBackend.ESP32 -> when {
            connected == null -> "ESP32 unavailable"
            "ir_tx" !in deviceFeatures -> "ESP32 firmware lacks IR TX"
            connected.irTxGpio == null -> "ESP32 TX GPIO not configured"
            else -> "ESP32 IR · GPIO ${connected.irTxGpio}"
        }
        IrTransmitBackend.REMOTE -> if (remoteIrReady) "Remote API · ESP32" else "Remote API unavailable"
        IrTransmitBackend.AUTO -> when {
            connected != null && "ir_tx" in deviceFeatures && connected.irTxGpio != null ->
                "Auto → ESP32 IR · GPIO ${connected.irTxGpio}"
            irCapabilities.hasEmitter -> "Auto → Phone IR"
            else -> "No IR TX available"
        }
    }
    val irReplayBackendAvailable = when (irTransmitBackend) {
        IrTransmitBackend.PHONE -> irCapabilities.hasEmitter
        IrTransmitBackend.ESP32 -> connected != null &&
            "ir_tx" in deviceFeatures && connected.irTxGpio != null
        IrTransmitBackend.REMOTE -> remoteIrReady
        IrTransmitBackend.AUTO -> irCapabilities.hasEmitter ||
            (connected != null && "ir_tx" in deviceFeatures && connected.irTxGpio != null)
    }
    val moduleUnavailableMessage = if (activeModuleId == "ir") {
        val hasEsp32 = connected != null
        val hasEsp32IrTx = "ir_tx" in deviceFeatures
        val esp32IrTxReady = hasEsp32 && hasEsp32IrTx && connected?.irTxGpio != null
        when (irTransmitBackend) {
            IrTransmitBackend.PHONE -> if (!irCapabilities.hasEmitter) {
                "This phone does not expose an IR emitter. Switch the IR backend to ESP32 IR or use a supported phone."
            } else {
                null
            }
            IrTransmitBackend.ESP32 -> when {
                !hasEsp32 -> "ESP32 IR is selected, but no ESP32 is connected."
                !hasEsp32IrTx -> "The connected firmware does not advertise IR TX support yet."
                connected?.irTxGpio == null ->
                    "Configure the ESP32 IR TX GPIO in IR Configuration."
                !esp32IrTxReady -> "ESP32 IR TX is not ready."
                else -> null
            }
            IrTransmitBackend.REMOTE -> if (!remoteIrReady) {
                "Remote IR is unavailable. Pair a Remote Mode target and make sure its firmware advertises remote_ir_tx."
            } else {
                null
            }
            IrTransmitBackend.AUTO -> when {
                esp32IrTxReady -> null
                irCapabilities.hasEmitter -> null
                !hasEsp32 -> "No phone IR emitter detected. Connect an ESP32 with IR TX support or use a phone with an IR emitter."
                !hasEsp32IrTx -> "The connected firmware does not advertise IR TX support yet."
                connected?.irTxGpio == null ->
                    "No phone IR emitter detected. Configure the ESP32 IR TX GPIO in IR Configuration."
                else -> null
            }
        }
    } else activeModule?.let { module ->
        when (module.statusLabel) {
            "Device needed" ->
                "Connect your NRSuite ESP32 over USB-OTG to use ${module.title}."
            "Web mode active" ->
                "Web Mode is active on this USB device. Stop Web Mode to use ${module.title}."
            "Not supported" ->
                "This board doesn't support ${module.title}."
            "Firmware required" ->
                "Update the firmware to use ${module.title} on this board."
            "OUI DB required" ->
                "Download the OUI/vendor database to use ${module.title}."
            "Unavailable" ->
                "${module.title} is not available in this build."
            else -> null
        }
    }
    val showBack = activeModuleId != null || selectedCategory != null
    val activeTitle = when {
        irRemoteDetailVisible -> "IR Remote Details"
        activeModuleId == "wifi_config" -> "WiFi config"
        activeModuleId == "firmware" -> "Flasher"
        activeModuleId == "wpa_cracker" -> "WPA Cracker"
        activeModuleId == "pcap22000" -> "PCAP to .hs22000"
        activeModuleId == "rfid_config" -> "RFID config"
        activeModuleId == "sensor_config" -> "Sensor config"
        activeModuleId == "devices" -> "Devices"
        activeModuleId == "module_catalog" -> "All Modules"
        activeModule != null -> activeModule.title
        activeModuleId == "settings" -> "Settings"
        activeModuleId == "terminal_settings" -> "Terminal Settings"
        activeModuleId == "terminal_shortcuts" -> "Terminal Shortcuts"
        selectedCategory != null -> selectedCategory!!
        selectedTab == AppTab.DEVICES -> "Devices"
        selectedTab == AppTab.TERMINAL -> "Terminal"
        selectedTab == AppTab.LOGS -> "Logs"
        else -> "NRSuite"
    }

    val connectedDeviceOptions = devices.filter { device ->
        deviceConnectionStates[viewModel.deviceFingerprintImpl(device.device)] is ConnectionState.Connected
    }
    val canSwitchActiveDevice = connectedDeviceOptions.size > 1
    val suppressUsbAttachPrompt =
        (activeModuleId != null && activeModuleId in setOf(
            "devices",
            "firmware",
            "settings",
            "serial_monitor",
            "badusb",
        )) ||
        (activeModuleId == null && selectedCategory == null &&
            selectedTab in setOf(AppTab.HOME, AppTab.DEVICES, AppTab.TERMINAL))
    val serialMonitorOwnedDeviceId = serialMonitorSelected?.device?.deviceId?.takeIf {
        serialMonitorConnected || serialMonitorConnecting
    }
    val visibleUsbAttachPrompts = usbAttachPrompts.filterNot {
        it.deviceId == serialMonitorOwnedDeviceId
    }
    LaunchedEffect(suppressUsbAttachPrompt) {
        if (suppressUsbAttachPrompt) viewModel.dismissUsbAttachPrompt()
    }
    LaunchedEffect(serialMonitorOwnedDeviceId) {
        if (serialMonitorOwnedDeviceId != null) {
            viewModel.dismissUsbAttachPrompt(serialMonitorOwnedDeviceId)
        }
    }

    var terminalAppOpenAutoconnectAttempted by rememberSaveable { mutableStateOf(false) }
    var terminalAutoconnectAttempted by rememberSaveable { mutableStateOf(false) }
    var showHomeShortcutSheet by rememberSaveable { mutableStateOf(false) }
    var terminalShortcutCreateRequested by rememberSaveable { mutableStateOf(false) }
    var previousMemoryModuleId by remember { mutableStateOf<String?>(null) }
    val memoryDeviceLabel = remember(devices, primaryFingerprint) {
        devices.firstOrNull {
            viewModel.deviceFingerprintImpl(it.device) == primaryFingerprint
        }?.displayName ?: "no-device"
    }
    LaunchedEffect(activeModuleId, memoryDeviceLabel) {
        val moduleId = activeModuleId
        if (previousMemoryModuleId != null) {
            NrSuiteMemoryLogger.endModule(connectionState, memoryDeviceLabel)
        }
        if (moduleId != null) {
            NrSuiteMemoryLogger.startModule(moduleId, connectionState, memoryDeviceLabel)
        }
        previousMemoryModuleId = moduleId
    }
    LaunchedEffect(Unit) {
        // Try once per app open, independently of navigation. This keeps the
        // saved SSH transport available for Home shortcuts without taking the
        // user to Terminal or showing setup/permission prompts. rememberSaveable
        // prevents an Activity recreation from consuming a second attempt.
        if (terminalAppOpenAutoconnectAttempted) return@LaunchedEffect
        terminalAppOpenAutoconnectAttempted = true
        val savedConfig = viewModel.savedTerminalConfig()
        if (shouldAttemptTerminalAutoconnect(
                autoconnectEnabled = terminalSettings.autoconnect,
                savedConfigurationAvailable = savedConfig != null,
                state = terminalState,
            )
        ) {
            viewModel.connectTerminal(savedConfig!!)
        }
    }
    LaunchedEffect(selectedTab, terminalSettings.autoconnect, terminalState) {
        if (selectedTab != AppTab.TERMINAL) {
            // Autoconnect is a one-attempt-per-visit action. Leaving the
            // Terminal tab arms it again for the next visit, while a manual
            // disconnect stays disconnected until the user returns.
            terminalAutoconnectAttempted = false
            return@LaunchedEffect
        }
        if (!terminalSettings.autoconnect) {
            terminalAutoconnectAttempted = false
            return@LaunchedEffect
        }
        if (terminalState is TerminalConnectionState.Disconnected) {
            if (!terminalAutoconnectAttempted) {
                val savedConfig = viewModel.savedTerminalConfig()
                if (shouldAttemptTerminalAutoconnect(
                        autoconnectEnabled = terminalSettings.autoconnect,
                        savedConfigurationAvailable = savedConfig != null,
                        state = terminalState,
                    )
                ) {
                    terminalAutoconnectAttempted = true
                    viewModel.connectTerminal(savedConfig!!)
                }
            }
        } else {
            // An app-open autoconnect may already have produced a live or
            // failed session before Terminal was visited. Mark this visit as
            // attempted so a later manual Disconnect stays disconnected.
            terminalAutoconnectAttempted = true
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val terminalReady = selectedTab == AppTab.TERMINAL &&
        activeModuleId == null &&
        selectedCategory == null &&
        terminalState is TerminalConnectionState.Connected &&
        terminalSessions.isNotEmpty()
    val terminalImmersive = terminalReady && imeVisible
    val serialMonitorImeManaged = activeModuleId == "serial_monitor" && imeVisible
    val shortcutManagerFullScreen = activeModuleId == "terminal_shortcuts"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (terminalImmersive || serialMonitorImeManaged) {
            // Keep the status-bar and side insets while the keyboard is open,
            // but drop bottom system-bar padding. The terminal and serial
            // monitor roots apply the IME inset exactly once, so content sits
            // directly above the keyboard without duplicating navigation-bar
            // space.
            WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
            )
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        topBar = {
            if (!terminalReady && !shortcutManagerFullScreen) NRSuiteTopBar(
                title = activeTitle,
                showBack = showBack,
                backDescription = when {
                    irRemoteDetailVisible && irRemoteReturnTarget == "ir_search" ->
                        "Back to IR Finder"
                    irRemoteDetailVisible -> "Back to IR Remotes"
                    else -> "Back"
                },
                onBack = navigateBack,
                connectionState = connectionState,
                hasDevices = devices.isNotEmpty(),
                hasPermission = devices.firstOrNull()?.let {
                    usbManager.hasPermission(it.device)
                } == true,
                hasPendingPermissions = pendingPermissionRequests.any { deviceId ->
                    !isSerialMonitorActiveDevice(deviceId)
                },
                showConnectionStatus = showBack,
                onConnectionClick = if (canSwitchActiveDevice) {
                    { showDeviceSwitchDialog = true }
                } else {
                    null
                },
                showCatalogAction = activeModuleId == null && selectedCategory == null,
                onOpenCatalog = { activeModuleId = "module_catalog" },
                onOpenSettings = { activeModuleId = "settings" },
            )
        },
        bottomBar = {
            if (!terminalImmersive && activeModuleId == null && selectedCategory == null) {
                NRSuiteBottomBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        selectedTab = tab
                        activeModuleId = null
                        selectedCategory = null
                    },
                )
            }
        },
        snackbarHost = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!suppressUsbAttachPrompt) {
                    visibleUsbAttachPrompts.takeLast(3).forEach { prompt ->
                        UsbAttachPromptCard(
                            prompt = prompt,
                            onConnect = {
                                viewModel.dismissUsbAttachPrompt(prompt.deviceId)
                                connectOrRequestPermission(prompt.device.device)
                            },
                            onOpenDevices = {
                                viewModel.dismissUsbAttachPrompt(prompt.deviceId)
                                activeModuleId = null
                                selectedCategory = null
                                selectedTab = AppTab.DEVICES
                            },
                            onDismiss = {
                                viewModel.dismissUsbAttachPrompt(prompt.deviceId)
                            },
                        )
                    }
                    if (visibleUsbAttachPrompts.size > 3) {
                        Text(
                            text = "+${visibleUsbAttachPrompts.size - 3} more USB device(s) detected",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                    }
                }
                SnackbarHost(hostState = snackbarHostState)
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)

        CaptureOverwriteDialogHost(viewModel)

        if (showRootDirectoryDialog) {
            AlertDialog(
                onDismissRequest = { showRootDirectoryDialog = false },
                title = { Text("NRSuite root directory") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "NRSuite needs a writable root folder for PCAP captures, logs, " +
                                "DuckyScripts, portal exports, and IR files. Android grants access " +
                                "through the system folder picker; there is no broad storage permission " +
                                "to enable in Android Settings.",
                            color = NrOnSurfaceVariant,
                        )
                        Text(
                            text = "Create or select a dedicated subfolder such as " +
                                "Documents/NRSuite. Android may block internal-storage root, " +
                                "Download, Android/data, and Android/obb.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                        storageAccessIssue?.let { issue ->
                            Text(
                                text = issue,
                                color = StatusAmber,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        showRootDirectoryDialog = false
                        rootDirectoryPickerActive = true
                        folderPicker.launch(null)
                    }) {
                        Text("Choose folder")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showRootDirectoryDialog = false }) {
                        Text("Later")
                    }
                },
            )
        }

        if (showOuiDatabaseDialog && !showRootDirectoryDialog && !rootDirectoryPickerActive) {
            AlertDialog(
                onDismissRequest = { showOuiDatabaseDialog = false },
                title = { Text("MAC vendor database") },
                text = {
                    Text(
                        text = "Download the IEEE OUI registry now for offline MAC/vendor lookup? " +
                            "You can also do this later in Settings.",
                        color = NrOnSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showOuiDatabaseDialog = false
                        viewModel.downloadOuiDatabase()
                    }) {
                        Text("Download")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showOuiDatabaseDialog = false }) {
                        Text("Later")
                    }
                },
            )
        }

        if (showDeviceSwitchDialog && canSwitchActiveDevice) {
            AlertDialog(
                onDismissRequest = { showDeviceSwitchDialog = false },
                title = { Text("Switch active device") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (anyModuleRunning) {
                            Text(
                                text = "Switching active devices will stop the current module operation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAmber,
                            )
                        }
                        connectedDeviceOptions.forEach { entry ->
                            val fingerprint = viewModel.deviceFingerprintImpl(entry.device)
                            val active = fingerprint == primaryFingerprint
                            OutlinedButton(
                                onClick = {
                                    if (viewModel.switchActiveDevice(entry.device)) {
                                        showDeviceSwitchDialog = false
                                        val chip =
                                            (deviceConnectionStates[fingerprint] as? ConnectionState.Connected)?.chip
                                        Toast.makeText(
                                            context,
                                            "Active device: ${
                                                chip?.let { "NRSuite $it" } ?: entry.displayName
                                            }",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                enabled = !active,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalAlignment = Alignment.Start,
                                ) {
                                    Text(
                                        text = (deviceConnectionStates[fingerprint] as? ConnectionState.Connected)
                                            ?.chip
                                            ?.let { "NRSuite $it" }
                                            ?: entry.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = if (active) "Active" else "Tap to switch",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) StatusGreen else NrOnSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDeviceSwitchDialog = false }) { Text("Close") }
                },
            )
        }

        if (showFirmwareOnboardingDialog &&
            !showRootDirectoryDialog &&
            !rootDirectoryPickerActive &&
            !showOuiDatabaseDialog
        ) {
            AlertDialog(
                onDismissRequest = { showFirmwareOnboardingDialog = false },
                title = { Text("Flash NRSuite firmware?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "To use the ESP32 modules, the board needs NRSuite firmware. " +
                                "You can flash it now or find the flasher later in Settings → Hardware.",
                            color = NrOnSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = firmwareOnboardingDontShowAgain,
                                onCheckedChange = { firmwareOnboardingDontShowAgain = it },
                            )
                            Text(
                                text = "Don't show again",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showFirmwareOnboardingDialog = false
                            viewModel.dismissFirmwareOnboarding()
                            viewModel.onModuleOpened("firmware")
                            activeModuleId = "firmware"
                        },
                    ) {
                        Text("Open Flasher")
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            showFirmwareOnboardingDialog = false
                            if (firmwareOnboardingDontShowAgain) {
                                viewModel.dismissFirmwareOnboarding()
                            }
                        },
                    ) {
                        Text("Not now")
                    }
                },
            )
        }

        actionError?.let { message ->
            AlertDialog(
                onDismissRequest = viewModel::consumeActionError,
                title = { Text("Action blocked") },
                text = {
                    Text(
                        text = message,
                        color = NrOnSurfaceVariant,
                    )
                },
                confirmButton = {
                    TextButton(onClick = viewModel::consumeActionError) {
                        Text("OK")
                    }
                },
            )
        }

        val screenAccentCategory = when (activeModuleId) {
            "wifi_config" -> "WiFi"
            "rfid_config" -> "RFID"
            "sensor_config" -> "Sensors"
            else -> moduleAccentCategory(activeModuleId, activeModule?.category)
        }
        CategoryAccentTheme(screenAccentCategory) {
            ModuleScreenScaffold(
                modifier = contentModifier,
                unavailableMessage = moduleUnavailableMessage,
            ) {
            key(wifiDeviceRevision) {
            when {
            activeModuleId == "remote_mode_config" -> {
                NetworkModeRoute(
                    viewModel = viewModel,
                    mode = com.swp81x.nrsuite.core.network.NetworkModeSelection.ACCESS_POINT,
                    modifier = Modifier,
                )
            }

            activeModuleId == "client_mode_config" -> {
                NetworkModeRoute(
                    viewModel = viewModel,
                    mode = com.swp81x.nrsuite.core.network.NetworkModeSelection.STATION,
                    modifier = Modifier,
                )
            }

            activeModuleId == "remote_handshake_capture" -> {
                RemoteHandshakeCaptureScreen(
                    modifier = Modifier,
                    onOpenCracker = { activeModuleId = "wpa_cracker" },
                    onOpenEvilTwin = { activeModuleId = "remote_evil_twin" },
                )
            }

            activeModuleId == "remote_portal" -> {
                RemotePortalDemoScreen(modifier = Modifier)
            }

            activeModuleId == "remote_evil_twin" -> {
                RemoteEvilTwinDemoScreen(
                    modifier = Modifier,
                    onOpenHandshakeCapture = {
                        activeModuleId = "remote_handshake_capture"
                    },
                )
            }

            activeModuleId == "led_control" -> {
                LedControlRoute(viewModel = viewModel, modifier = Modifier)
            }

            activeModuleId == "wifi_config" -> {
                WifiConfigScreen(
                    connected = connected,
                    band = wifiBand,
                    showBandSelector = showWifiBandSelector,
                    fiveGhzAvailable = wifi5Available,
                    fiveGhzUnavailableMessage = wifi5UnavailableMessage,
                    onBandSelected = viewModel::setWifiBand,
                    onCountrySelected = viewModel::setWifiCountry,
                    captureOutputLabel = wifiCaptureDirectoryName
                        ?: "Global · $exportDirectoryName",
                    hasCustomCaptureOutput = wifiCaptureDirectoryName != null,
                    onChooseCaptureOutput = { wifiCaptureFolderPicker.launch(null) },
                    onResetCaptureOutput = { viewModel.setWifiCaptureDirectory(null) },
                    ouiRules = ouiRules,
                    onAddOuiRule = viewModel::addOuiRule,
                    onDeleteOuiRule = viewModel::deleteOuiRule,
                    remoteAutoOpenWifiSettings = remoteAutoOpenWifiSettings,
                    onRemoteAutoOpenWifiSettingsChange = viewModel::setRemoteAutoOpenWifiSettings,
                    modifier = Modifier,
                )
            }

            activeModuleId == "wifi" -> {
                WifiScanScreen(
                    connected = isDeviceConnected,
                    scanning = scanning,
                    networks = networks,
                    band = wifiBand,
                    showBandSelector = showWifiBandSelector,
                    fiveGhzAvailable = wifi5Available,
                    fiveGhzUnavailableMessage = wifi5UnavailableMessage,
                    onBandSelected = viewModel::setWifiBand,
                    onScan = viewModel::scanWifi,
                    modifier = Modifier,
                )
            }

            activeModuleId == "probe_monitor" -> {
                ProbeMonitorRoute(
                    connected = isDeviceConnected,
                    running = probeMonitorRunning,
                    fixed = probeMonitorFixed,
                    channel = probeMonitorChannel,
                    entries = probeMonitorEntries,
                    frameCount = probeMonitorFrameCount,
                    allowedChannels = allowedWifiChannels,
                    onStart = viewModel::startProbeMonitor,
                    onStop = viewModel::stopProbeMonitor,
                    modifier = Modifier,
                )
            }

            activeModuleId == "channel_analyzer" -> {
                ChannelAnalyzerRoute(
                    connected = isDeviceConnected,
                    scanning = scanning,
                    networks = channelAnalyzerNetworks,
                    onScan = viewModel::scanChannelAnalyzer,
                    modifier = Modifier,
                )
            }

            activeModuleId == "sniff" ||
                activeModuleId == "handshake_capture_usb" -> {
                CaptureModulesRoute(
                    activeModuleId = activeModuleId.orEmpty(),
                    viewModel = viewModel,
                    connected = connectionState is ConnectionState.Connected,
                    sniffing = sniffing,
                    captureMode = usbCaptureMode,
                    packetCount = sniffPacketCount,
                    captureBytes = sniffCaptureBytes,
                    capturePath = capturePath,
                    handshake = sniffHandshake,
                    scanning = scanning,
                    networks = networks,
                    allowedChannels = allowedWifiChannels,
                    showBandSelector = showWifiBandSelector,
                    wifi5Available = wifi5Available,
                    wifi5UnavailableMessage = wifi5UnavailableMessage,
                    modifier = Modifier,
                )
            }

            activeModuleId == "beacon" -> {
                BeaconScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = beaconRunning,
                    sentFrames = beaconSent,
                    ssidCount = beaconSsidCount,
                    activeChannel = beaconChannel,
                    savedLists = beaconLists,
                    onSaveListAction = viewModel::saveBeaconList,
                    onRenameListAction = viewModel::renameBeaconList,
                    onDeleteList = viewModel::deleteBeaconList,
                    onStart = viewModel::startBeacon,
                    onStop = viewModel::stopBeacon,
                    allowedChannels = allowedWifiChannels,
                    modifier = Modifier,
                )
            }

            activeModuleId == "deauth" -> {
                DeauthScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = deauthRunning,
                    sentFrames = deauthSent,
                    failedFrames = deauthFailed,
                    elapsedMs = deauthElapsedMs,
                    pps = deauthPps,
                    targetBssid = deauthTarget,
                    activeChannel = deauthChannel,
                    scanning = scanning,
                    networks = networks,
                    allowedChannels = allowedWifiChannels,
                    onScanWifi = viewModel::scanWifiForTargets,
                    onStart = viewModel::startDeauth,
                    onStop = viewModel::stopDeauth,
                    modifier = Modifier,
                )
            }

            activeModuleId == "wifi_auto_audit" -> {
                WifiAutoAuditRoute(
                    viewModel = viewModel,
                    networks = networks,
                    modifier = Modifier,
                )
            }

            activeModuleId == "nrugochi" -> {
                NrugochiScreen(
                    connected = isDeviceConnected,
                    state = autoHandshakeState,
                    sessions = autoHandshakeSessions,
                    feed = autoHandshakeFeed,
                    pwnMode = pwnModeState,
                    pwnModeQueueState = pwnModeQueueState,
                    pwnCandidateLimit = viewModel.pwnCandidateLimit,
                    managedWordlists = wordlistLibrary.wordlists,
                    captures = capturedHandshakes,
                    onStart = viewModel::startAutoHandshake,
                    onStop = viewModel::stopAutoHandshake,
                    onResumeSession = viewModel::resumeAutoHandshake,
                    onDeleteSession = viewModel::deleteAutoHandshakeSession,
                    onClearSessions = viewModel::clearAutoHandshakeSessions,
                    onPwnModeEnabledChange = viewModel::setPwnModeEnabled,
                    onAddPwnPassword = viewModel::addPwnPassword,
                    onRemovePwnPassword = viewModel::removePwnPassword,
                    onImportPwnWordlist = viewModel::importPwnWordlist,
                    onSelectManagedPwnWordlist = { wordlist ->
                        viewModel.importPwnWordlist(android.net.Uri.parse(wordlist.uri))
                    },
                    onRefreshPwnWordlists = viewModel::refreshManagedWordlists,
                    onClearPwnPasswords = viewModel::clearPwnPasswords,
                    onCrackCapture = { entry ->
                        viewModel.openCaptureInCracker(entry)
                        activeModuleId = "wpa_cracker"
                    },
                    onDeleteCapture = viewModel::deleteCapturedHandshake,
                    onResetStats = viewModel::resetNrugochiStats,
                    modifier = Modifier,
                )
            }

            activeModuleId == "client_presence" -> {
                ClientPresenceScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = clientPresenceRunning,
                    mode = clientPresenceMode,
                    fixed = clientPresenceFixed,
                    channel = clientPresenceChannel,
                    targetBssid = clientPresenceTargetBssid,
                    scanning = scanning,
                    networks = networks,
                    clients = clientPresenceClients,
                    frameCount = clientPresenceFrameCount,
                    lastTriggerAt = clientPresenceLastTriggerAt,
                    onModeChange = viewModel::setClientPresenceMode,
                    onFixedChange = viewModel::setClientPresenceFixed,
                    onChannelChange = viewModel::setClientPresenceChannel,
                    onScanWifi = viewModel::scanWifiForTargets,
                    onSelectTarget = viewModel::selectClientPresenceTarget,
                    onStart = { band ->
                        viewModel.startClientPresence(
                            mode = clientPresenceMode,
                            fixed = clientPresenceFixed,
                            channel = clientPresenceChannel,
                            targetBssid = clientPresenceTargetBssid,
                            intervalMs = 300,
                            band = band,
                        )
                    },
                    onStop = viewModel::stopClientPresence,
                    onTriggerReconnect = viewModel::triggerClientReconnectBurst,
                    onClear = viewModel::clearClientPresence,
                    showBandSelector = showWifiBandSelector,
                    fiveGhzAvailable = wifi5Available,
                    fiveGhzUnavailableMessage = wifi5UnavailableMessage,
                    allowedChannels = allowedWifiChannels,
                    modifier = Modifier,
                )
            }

            activeModuleId == "wps_lock_detector" -> {
                WpsLockDetectorScreen(
                    connected = connectionState is ConnectionState.Connected,
                    scanning = wpsLockDetectorState.scanning,
                    accessPoints = wpsLockDetectorState.accessPoints,
                    error = wpsLockDetectorState.error,
                    onScan = viewModel::startWpsLockScan,
                    modifier = Modifier,
                )
            }

            activeModuleId == "wps_attempt_detector" -> {
                WpsAttemptDetectorScreen(
                    connected = connectionState is ConnectionState.Connected,
                    state = wpsAttemptDetectorState,
                    onScanWpsTargets = viewModel::scanWpsAttemptTargets,
                    onStart = viewModel::startWpsAttemptDetector,
                    onStop = viewModel::stopWpsAttemptDetector,
                    modifier = Modifier,
                )
            }

            activeModuleId == "hidden_ap" -> {
                HiddenApScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = hiddenApRunning,
                    starting = hiddenApStarting,
                    fixed = hiddenApFixed,
                    channel = hiddenApChannel,
                    currentHopChannel = hiddenApCurrentHopChannel,
                    observations = hiddenApObservations,
                    candidates = hiddenApCandidates,
                    deauthEnabled = hiddenApDeauthEnabled,
                    onFixedChange = viewModel::setHiddenApFixed,
                    onChannelChange = viewModel::setHiddenApChannel,
                    onDeauthToggle = viewModel::setHiddenApDeauthEnabled,
                    onStart = { band -> viewModel.startHiddenAp(band) },
                    onStop = viewModel::stopHiddenAp,
                    onForceReconnect = viewModel::forceHiddenApReconnect,
                    onClearCandidates = viewModel::clearHiddenApCandidates,
                    onClearObservations = viewModel::clearHiddenApObservations,
                    showBandSelector = showWifiBandSelector,
                    fiveGhzAvailable = wifi5Available,
                    fiveGhzUnavailableMessage = wifi5UnavailableMessage,
                    allowedChannels = allowedWifiChannels,
                    modifier = Modifier,
                )
            }

            activeModuleId == "deauth_detector" -> {
                val visibleFeed = remember(deauthDetectorFeed, deauthDetectorFeedFilter) {
                    when (deauthDetectorFeedFilter) {
                        DeauthFeedFilter.ALL -> deauthDetectorFeed
                        DeauthFeedFilter.BROADCAST -> deauthDetectorFeed.filter { it.targetMac == null }
                        DeauthFeedFilter.TARGETED -> deauthDetectorFeed.filter { it.targetMac != null }
                    }
                }
                DeauthDetectorScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = deauthDetectorRunning,
                    channelMode = deauthDetectorChannelMode,
                    onChannelModeChange = viewModel::setDeauthDetectorChannelMode,
                    hopIntervalMs = deauthDetectorHopIntervalMs,
                    onHopIntervalChange = viewModel::setDeauthDetectorHopIntervalMs,
                    currentHopChannel = deauthDetectorCurrentHopChannel,
                    framesPerSecond = deauthDetectorFramesPerSecond,
                    totalFrames = deauthDetectorTotalFrames,
                    uniqueSourceCount = deauthDetectorUniqueSourceCount,
                    thresholdFramesPerSecond = 10,
                    activeAlert = deauthDetectorActiveAlert,
                    feed = visibleFeed,
                    feedFilter = deauthDetectorFeedFilter,
                    scanResults = deauthDetectorTargets,
                    selectedTarget = deauthDetectorSelectedTarget,
                    channel = deauthDetectorChannel,
                    onSelectTarget = viewModel::selectDeauthDetectorTarget,
                    onScanClick = viewModel::scanWifiForTargets,
                    isScanning = scanning,
                    onFeedFilterChange = viewModel::setDeauthDetectorFeedFilter,
                    onClearFeed = viewModel::clearDeauthDetectorFeed,
                    onStart = { band -> viewModel.startDeauthDetector(band) },
                    onStop = viewModel::stopDeauthDetector,
                    showBandSelector = showWifiBandSelector,
                    fiveGhzAvailable = wifi5Available,
                    fiveGhzUnavailableMessage = wifi5UnavailableMessage,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ir" -> {
                IrScreen(
                    remotes = irRemotes,
                    selectedRemote = irSelectedRemote,
                    loadingRemote = irLoadingRemote,
                    importing = irImporting,
                    transmitting = irTransmitting,
                    capabilities = irCapabilities,
                    esp32IrReady = connected != null &&
                        "ir_tx" in deviceFeatures && connected.irTxGpio != null,
                    txAvailable = irReplayBackendAvailable,
                    backend = irTransmitBackend,
                    loopMode = irLoopMode,
                    activeLoopSignalIds = irActiveLoopSignalIds,
                    loopIntervalMs = irLoopIntervalMs,
                    scanProgress = irScanProgress,
                    errorMessage = irErrorMessage,
                    onImport = viewModel::importIrFile,
                    onRefreshLibrary = viewModel::refreshIrLibrary,
                    onOpenRemote = { remoteId ->
                        irRemoteReturnTarget = null
                        viewModel.openIrRemote(remoteId)
                    },
                    openedFromFinder = irRemoteReturnTarget == "ir_search",
                    onToggleFavorite = viewModel::toggleIrFavorite,
                    onDeleteRemote = viewModel::deleteIrRemote,
                    onSendSignal = viewModel::sendIrSignal,
                    onToggleSignal = viewModel::toggleIrSignal,
                    onSetLoopMode = viewModel::setIrLoopMode,
                    onStopTransmission = viewModel::stopIrTransmission,
                    onClearMessages = viewModel::clearIrMessages,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ir_search" -> {
                IrSearchScreen(
                    remotes = irRemotes,
                    state = irSearchState,
                    commonButtonsState = irCommonButtonsState,
                    initialCategory = irFinderCategory,
                    initialBrand = irFinderBrand,
                    onSelectionChanged = viewModel::setIrFinderSelection,
                    onPrepareCommonButtons = viewModel::prepareIrCommonButtons,
                    onRefreshCommonButtons = viewModel::refreshIrCommonButtons,
                    onStart = viewModel::startIrSearch,
                    onPause = viewModel::pauseIrSearch,
                    onResume = viewModel::resumeIrSearch,
                    onPrevious = viewModel::previousIrSearch,
                    onNext = viewModel::nextIrSearch,
                    onManualSend = viewModel::manualSendIrSearch,
                    onToggleLoop = viewModel::toggleIrSearchLoop,
                    onStop = viewModel::stopIrSearch,
                    onFound = viewModel::markIrSearchFound,
                    onOpenMarkedRemote = { candidate ->
                        if (irSearchState.runState == com.swp81x.nrsuite.core.ir.IrSearchRunState.RUNNING) {
                            viewModel.pauseIrSearch()
                        }
                        irRemoteReturnTarget = "ir_search"
                        viewModel.openIrRemote(candidate.remoteId)
                        activeModuleId = "ir"
                    },
                    onRemoveMarkedResult = { candidate ->
                        viewModel.removeIrSearchMarkedResult(
                            candidate.remoteId,
                            candidate.buttonName,
                        )
                    },
                    modifier = Modifier,
                )
            }

            activeModuleId == "ir_receiver" -> {
                IrReceiverScreen(
                    esp32 = connected,
                    pendingCapture = irPendingCapture,
                    learnedButtons = irLearnedButtons,
                    nextButtonNumber = irNextButtonNumber,
                    suggestedRemoteFileName = suggestedReceivedRemoteName,
                    savingRemote = irSavingReceivedRemote,
                    txAvailable = irReplayBackendAvailable,
                    errorMessage = irErrorMessage,
                    onRefresh = viewModel::refreshIrEsp32Status,
                    onStartReceiver = viewModel::startIrEsp32Rx,
                    onStopReceiver = viewModel::stopIrEsp32Rx,
                    onSavePending = viewModel::savePendingIrButton,
                    onDiscardPending = viewModel::discardPendingIrButton,
                    onReplayPending = viewModel::replayPendingIrButton,
                    onDeleteLearned = viewModel::deleteIrLearnedButton,
                    onRenameLearned = viewModel::renameIrLearnedButton,
                    onReplayLearned = viewModel::replayIrLearnedButton,
                    onClearLearned = viewModel::clearIrLearnedButtons,
                    onSaveRemote = viewModel::saveIrLearnedRemote,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ir_jammer" -> {
                IrJammerScreen(
                    state = irJammerState,
                    txAvailable = irReplayBackendAvailable,
                    onStart = viewModel::startIrJammer,
                    onStop = viewModel::stopIrJammer,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ir_config" -> {
                IrConfigScreen(
                    capabilities = irCapabilities,
                    backend = irTransmitBackend,
                    loopIntervalMs = irLoopIntervalMs,
                    exportDirectoryName = exportDirectoryName,
                    storageAccessIssue = storageAccessIssue,
                    remoteCount = irRemotes.size,
                    importing = irImporting,
                    scanProgress = irScanProgress,
                    irDatabaseState = irDatabaseState,
                    irDatabaseMetadata = irDatabaseMetadata,
                    esp32 = connected,
                    remoteIrGpioStatus = irRemoteGpioStatus,
                    irGpioConfigTarget = irGpioConfigTarget,
                    remoteIrConfigReady = remoteIrConfigReady,
                    pairedRemoteTargetId = networkModeProfile.expectedDeviceId
                        .ifBlank { activeNetworkDeviceId.orEmpty() },
                    errorMessage = irErrorMessage,
                    statusMessage = irStatusMessage,
                    savingPins = irSavingEsp32Pins,
                    remoteIrReady = remoteIrReady,
                    remoteTargetLabel = networkModeProfile.expectedDeviceId,
                    rootConfigured = exportDirectoryName != "Not configured",
                    onChooseRootDirectory = {
                        showRootDirectoryDialog = false
                        rootDirectoryPickerActive = true
                        folderPicker.launch(null)
                    },
                    onSetBackend = viewModel::setIrTransmitBackend,
                    onSetLoopInterval = viewModel::setIrLoopIntervalMs,
                    onRefreshCapabilities = viewModel::refreshIrCapabilities,
                    onRescanLibrary = viewModel::refreshIrLibrary,
                    onDownloadIrDatabase = viewModel::downloadIrDatabase,
                    onRetryIrDatabaseOperation = viewModel::retryIrDatabaseOperation,
                    onCancelIrDatabaseOperation = viewModel::cancelIrDatabaseOperation,
                    onImportIrZip = viewModel::importIrZip,
                    onDeleteIrDatabase = viewModel::deleteIrDatabase,
                    onRefreshEsp32Ir = viewModel::refreshIrEsp32Status,
                    onSetIrEsp32Pins = viewModel::setIrEsp32Pins,
                    onSelectIrGpioTarget = viewModel::setIrGpioConfigTarget,
                    onCheckRemoteApi = viewModel::checkNetworkApi,
                    modifier = Modifier,
                )
            }

            activeModuleId == "mac_lookup" -> {
                OfflineMacLookupScreen(
                    result = macLookupResult,
                    ouiDatabaseStatus = ouiDatabaseStatus,
                    onLookup = viewModel::lookupMac,
                    onClear = viewModel::clearMacLookup,
                    onDownloadOuiDatabase = viewModel::downloadOuiDatabase,
                    modifier = Modifier,
                )
            }

            activeModuleId == "bssid_geolocation" -> {
                MacLookupScreen(
                    result = macLookupResult,
                    geolocationState = bssidGeolocationState,
                    nearbyState = bssidNearbyState,
                    history = bssidGeolocationHistory,
                    onLookup = viewModel::lookupBssidGeolocation,
                    onSelectHistory = viewModel::selectBssidGeolocationHistory,
                    onDeleteHistory = viewModel::deleteBssidGeolocationHistory,
                    onClearHistory = viewModel::clearBssidGeolocationHistory,
                    onClear = viewModel::clearBssidGeolocation,
                    onNearbyToggle = viewModel::setBssidNearbyApsEnabled,
                    modifier = Modifier,
                )
            }

            activeModuleId == "rogue_ap" -> {
                RogueApScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = rogueApRunning,
                    scanning = rogueApScanning,
                    nearbyNetworks = rogueApNearby,
                    alerts = rogueApAlerts,
                    lastScanAt = rogueApLastScanAt,
                    ouiDatabaseStatus = ouiDatabaseStatus,
                    onDownloadOuiDatabase = viewModel::downloadOuiDatabase,
                    onStart = viewModel::startRogueApDetector,
                    onStop = viewModel::stopRogueApDetector,
                    onClearAlerts = viewModel::clearRogueApAlerts,
                    modifier = Modifier,
                )
            }

            activeModuleId == "evil_twin" -> {
                EvilTwinModuleRoute(
                    viewModel = viewModel,
                    connected = connectionState is ConnectionState.Connected,
                    scanning = scanning,
                    networks = networks,
                    allowedChannels = allowedWifiChannels,
                    onChooseHtml = { evilTwinHtmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
                    onImportHtmlTemplate = {
                        htmlTemplatePicker.launch(arrayOf("text/html", "text/plain", "*/*"))
                    },
                    modifier = Modifier,
                )
            }

            activeModuleId == "credential_manager" -> {
                CredentialManagerRoute(
                    viewModel = viewModel,
                    modifier = Modifier,
                )
            }

            activeModuleId == "wpa_cracker" -> {
                WpaCrackerRoute(
                    viewModel = viewModel,
                    onOpenCredentialManager = { activeModuleId = "credential_manager" },
                    onOpenWordlistManager = { activeModuleId = "wordlist_manager" },
                    onOpenWordlistGenerator = { activeModuleId = "wordlist_generator" },
                    modifier = Modifier,
                )
            }

            activeModuleId == "wordlist_generator" -> {
                WordlistGeneratorRoute(
                    viewModel = viewModel,
                    onOpenCracker = { activeModuleId = "wpa_cracker" },
                    onOpenWordlistManager = { activeModuleId = "wordlist_manager" },
                    modifier = Modifier,
                )
            }

            activeModuleId == "wordlist_manager" -> {
                WordlistManagerRoute(
                    viewModel = viewModel,
                    onOpenCracker = { activeModuleId = "wpa_cracker" },
                    modifier = Modifier,
                )
            }

            activeModuleId == "pcap22000" -> {
                Pcap22000Route(
                    viewModel = viewModel,
                    modifier = Modifier,
                )
            }

            activeModuleId == "pcap_manager" -> {
                PcapManagerRoute(
                    viewModel = viewModel,
                    onOpenCracker = { activeModuleId = "wpa_cracker" },
                    onOpenCredentials = { activeModuleId = "credential_manager" },
                    modifier = Modifier,
                )
            }

            activeModuleId == "wps_pixie_live" -> {
                WpsPixieLiveRoute(
                    viewModel = viewModel,
                    modifier = Modifier,
                )
            }

            activeModuleId == "portal" -> {
                PortalModuleRoute(
                    viewModel = viewModel,
                    connected = connectionState is ConnectionState.Connected,
                    allowedChannels = allowedWifiChannels,
                    onChooseHtml = { htmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
                    onImportHtmlTemplate = {
                        htmlTemplatePicker.launch(arrayOf("text/html", "text/plain", "*/*"))
                    },
                    modifier = Modifier,
                )
            }

            activeModuleId == "storage" -> {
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

            activeModuleId == "pin_bruteforce" -> {
                PinBruteforceScreen(
                    connected = isDeviceConnected,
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

            activeModuleId == "ble_pin_bruteforce" -> {
                BlePinBruteforceScreen(
                    connected = isDeviceConnected,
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

            activeModuleId == "sensor_config" -> {
                SensorConfigScreen(
                    connected = isDeviceConnected,
                    ld2450 = ld2450,
                    onRefresh = viewModel::refreshLd2450,
                    onSetLd2450Pins = viewModel::setLd2450Pins,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ld2450" -> {
                Ld2450Screen(
                    connected = isDeviceConnected,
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

            activeModuleId == "nrf24_config" -> {
                val nrf24Connected = connectionState as? ConnectionState.Connected
                Nrf24ConfigRoute(
                    viewModel = viewModel,
                    connected = isDeviceConnected,
                    featureSupported = "nrf24" in deviceFeatures,
                    deviceChip = nrf24Connected?.chip,
                    firmwareVersion = nrf24Connected?.firmwareVersion,
                    modifier = Modifier,
                )
            }

            activeModuleId == "nrf24" -> Nrf24ModuleRoute(
                viewModel = viewModel,
                connected = isDeviceConnected,
                featureSupported = "nrf24" in deviceFeatures,
                modifier = Modifier,
            )

            activeModuleId == "cc1101_config" -> {
                val cc1101Connected = connectionState as? ConnectionState.Connected
                Cc1101ConfigRoute(
                    viewModel = viewModel,
                    connected = isDeviceConnected,
                    featureSupported = "cc1101" in deviceFeatures,
                    deviceChip = cc1101Connected?.chip,
                    firmwareVersion = cc1101Connected?.firmwareVersion,
                    modifier = Modifier,
                )
            }

            activeModuleId == "cc1101" -> Cc1101ModuleRoute(
                viewModel = viewModel,
                connected = isDeviceConnected,
                featureSupported = "cc1101" in deviceFeatures,
                modifier = Modifier,
            )

            activeModuleId == "rfid" -> {
                RfidScreen(
                    connected = isDeviceConnected,
                    state = rfid,
                    onStart = viewModel::startRfidScan,
                    onStop = { viewModel.stopRfidScan() },
                    onRefresh = viewModel::refreshRfidStatus,
                    onClearHistory = viewModel::clearRfidHistory,
                    onLeave = { viewModel.stopRfidScan() },
                    modifier = Modifier,
                )
            }

            activeModuleId == "rfid_config" -> {
                RfidConfigScreen(
                    connected = isDeviceConnected,
                    state = rfid,
                    onRefresh = viewModel::refreshRfidStatus,
                    onSave = viewModel::saveRfidConfig,
                    modifier = Modifier,
                )
            }

            activeModuleId == "badusb" -> {
                val badUsbFingerprint = badUsbTargetDevice?.let {
                    viewModel.deviceFingerprintImpl(it.device)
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
                            requestPermission(device)
                        }
                    },
                    onUseSavedScript = viewModel::useBadUsbSavedScript,
                    onChoosePayload = { badUsbPicker.launch(arrayOf("text/plain", "*/*")) },
                    onClearPayload = viewModel::clearBadUsbPayload,
                    onArm = viewModel::armBadUsb,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ducky" -> {
                DuckyScriptStudioScreen(
                    entries = duckyScriptEntries,
                    loading = duckyScriptsLoading,
                    catalogState = duckyCatalogState,
                    onSaveScript = viewModel::saveDuckyScript,
                    onImportScript = viewModel::importDuckyScript,
                    onDeleteScript = viewModel::deleteDuckyScript,
                    onUseInBadUsb = { name ->
                        viewModel.useBadUsbSavedScript(name)
                        activeModuleId = "badusb"
                    },
                    onUseInBleHid = { name ->
                        viewModel.useBleSavedScript(name)
                        activeModuleId = "ble"
                    },
                    onLoadCatalog = viewModel::loadDuckyCatalog,
                    onRefreshCatalog = viewModel::refreshDuckyCatalog,
                    onDownloadCatalogPayload = viewModel::downloadDuckyCatalogPayload,
                    modifier = Modifier,
                )
            }

            activeModuleId == "tracker_detector" -> {
                TrackerDetectorScreen(
                    connected = connectionState is ConnectionState.Connected,
                    scanning = trackerScanRunning,
                    trackers = trackerObservations,
                    onStart = { viewModel.startBleScan(true, BleScanOwner.TRACKER_DETECTOR) },
                    onStop = { viewModel.stopBleScan(BleScanOwner.TRACKER_DETECTOR) },
                    onClear = viewModel::clearTrackers,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ble_profile" -> {
                BleProfileScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = bleProfileRunning,
                    scanStarting = profileScanStarting,
                    scanRunning = profileScanRunning,
                    scanStopping = profileScanStopping,
                    target = bleProfileTarget,
                    devices = bleScanDevices,
                    services = bleProfileServices,
                    status = bleProfileStatus,
                    onSelectTarget = viewModel::selectBleProfileTarget,
                    onStartScan = { viewModel.startBleScan(bleScanActive, BleScanOwner.PROFILE) },
                    onStopScan = { viewModel.stopBleScan(BleScanOwner.PROFILE) },
                    onStart = viewModel::startBleProfile,
                    onStop = viewModel::stopBleProfile,
                    onClear = viewModel::clearBleProfile,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ble_scanner" -> {
                BleScannerScreen(
                    connected = connectionState is ConnectionState.Connected,
                    running = bleScannerScanRunning,
                    starting = bleScannerScanStarting,
                    stopping = bleScannerScanStopping,
                    active = bleScanActive,
                    devices = bleScanDevices,
                    onActiveChange = viewModel::setBleScanActive,
                    onStart = { viewModel.startBleScan(bleScanActive, BleScanOwner.SCANNER) },
                    onStop = { viewModel.stopBleScan(BleScanOwner.SCANNER) },
                    onClear = viewModel::clearBleScan,
                    modifier = Modifier,
                )
            }

            activeModuleId == "ble" -> {
                BleScreen(
                    connected = connectionState is ConnectionState.Connected,
                    advertising = bleAdvertising,
                    sessionActive = bleSessionActive,
                    linkConnected = bleLinkConnected,
                    bleConnected = bleConnected,
                    peer = blePeer,
                    selectedPayloadName = blePayloadName,
                    savedScripts = duckyScripts,
                    modifiers = bleModifiers,
                    modifierHold = bleModifierHold,
                    bleScriptRunning = bleScriptRunning,
                    lowHeapWarning = bleLowHeapWarning,
                    canRestartEsp32 = "reboot" in deviceFeatures,
                    restartInProgress = deviceRestarting,
                    onDismissLowHeapWarning = viewModel::dismissBleLowHeapWarning,
                    onRestartEsp32 = viewModel::restartEsp32,
                    onUseSavedScript = viewModel::useBleSavedScript,
                    onChoosePayload = { blePicker.launch(arrayOf("text/plain", "*/*")) },
                    onClearPayload = viewModel::clearBlePayload,
                    onStartAdvertising = viewModel::startBle,
                    onStop = viewModel::stopBle,
                    onRunPayload = viewModel::runBlePayload,
                    onRealtimeInput = viewModel::sendBleRealtimeInput,
                    onSpecialKey = viewModel::sendBleSpecialKey,
                    onModifierChange = viewModel::setBleModifier,
                    onModifierHoldChange = viewModel::setBleModifierHold,
                    onMouseMove = viewModel::sendBleMouseMove,
                    onMouseScroll = viewModel::sendBleMouseScroll,
                    onMouseButton = viewModel::sendBleMouseButton,
                    modifier = Modifier,
                )
            }

            activeModuleId == "devices" -> {
                DeviceScreenRoute(
                    viewModel = viewModel,
                    usbManager = usbManager,
                    onConnectRequest = ::connectOrRequestPermission,
                    onOpenFirmwareFlasher = ::openFirmwareFlasherForDevice,
                    onOpenFirmwareFlasherForUpdate = ::openFirmwareFlasherForUpdate,
                    modifier = Modifier,
                )
            }

            activeModuleId == "module_catalog" -> {
                ModulesScreen(
                    modules = liveModules.filterNot {
                        it.id in setOf("ir_config", "nrf24_config", "cc1101_config")
                    },
                    onOpenModule = {
                        viewModel.onModuleOpened(it)
                        activeModuleId = it
                    },
                    modifier = Modifier,
                )
            }

            activeModuleId == "mesh" -> {
                MeshScreen(
                    connected = isDeviceConnected,
                    initialized = meshInitialized,
                    role = meshRole,
                    active = meshActive,
                    sessionId = meshSessionId,
                    nodeId = meshNodeId,
                    channel = meshChannel,
                    passphrase = meshPassphrase,
                    keyId = meshKeyId,
                    passphraseMatch = meshPassphraseMatch,
                    checkingPassphrase = meshCheckingPassphrase,
                    provisioning = meshProvisioning,
                    actionInProgress = meshActionInProgress,
                    setupMessage = meshSetupMessage,
                    lastError = meshLastError,
                    hasStoredCredentials = meshHasStoredCredentials,
                    storedKeyId = meshStoredKeyId,
                    hasGlobalCredentials = meshHasGlobalCredentials,
                    globalKeyId = meshGlobalKeyId,
                    nodes = meshNodes,
                    onRefresh = viewModel::refreshMeshStatus,
                    onPassphraseChange = viewModel::setMeshPassphrase,
                    onKeyIdChange = viewModel::setMeshKeyId,
                    onChannelChange = viewModel::setMeshChannel,
                    onCheckPassphrase = viewModel::verifyMeshPassphrase,
                    onProvision = viewModel::provisionMesh,
                    onProvisionWithSavedCredentials = viewModel::provisionMeshWithSavedCredentials,
                    onAuthenticateAndActivate = viewModel::authenticateAndActivateMesh,
                    onAuthenticateStored = viewModel::authenticateAndActivateStoredMesh,
                    onDeactivate = viewModel::deactivateMesh,
                    onApplyChannel = viewModel::changeMeshChannel,
                    onForgetPassphrase = viewModel::forgetMeshPassphrase,
                    onClearKeys = viewModel::clearMeshKeys,
                    onClearNodes = viewModel::clearMeshNodes,
                    onClearSetupMessage = viewModel::clearMeshSetupMessage,
                    onClearError = viewModel::clearMeshError,
                    modifier = Modifier,
                )
            }

            activeModuleId == "serial_monitor" -> {
                SerialMonitorRoute(
                    viewModel = viewModel,
                    devices = devices,
                    permissionRevision = permissionRevision,
                    usbManager = usbManager,
                    onRequestPermission = { device -> requestSerialMonitorPermission(device.device) },
                    modifier = Modifier,
                )
            }

            activeModuleId == "terminal_shortcuts" -> TerminalLauncherScreen(
                shortcuts = terminalShortcuts,
                categories = terminalShortcutCategories,
                onClose = {
                    activeModuleId = null
                    terminalShortcutCreateRequested = false
                },
                onUpsertShortcut = viewModel::upsertTerminalShortcut,
                onDeleteShortcut = viewModel::deleteTerminalShortcut,
                onAddCategory = viewModel::addTerminalShortcutCategory,
                onDeleteCategory = viewModel::deleteTerminalShortcutCategory,
                onRenameCategory = viewModel::renameTerminalShortcutCategory,
                initialCreateShortcut = terminalShortcutCreateRequested,
                modifier = Modifier,
            )

            activeModuleId == "terminal_settings" -> TerminalSettingsRoot(
                viewModel = viewModel,
                onManageShortcuts = {
                    terminalShortcutCreateRequested = false
                    selectedTab = AppTab.TERMINAL
                    showTerminalLauncher = false
                    activeModuleId = "terminal_shortcuts"
                },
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

            activeModuleId == "firmware" || activeModuleId == "settings" -> {
                NRSuiteSettingsRoute(
                    connectionState = connectionState,
                    exportDirectoryName = exportDirectoryName,
                    storageAccessIssue = storageAccessIssue,
                    firmwareFileName = firmwareFlashName,
                    firmwareFlashSize = firmwareFlashSize,
                    firmwareFlashing = firmwareFlashing,
                    firmwareFlashProgress = firmwareFlashProgress,
                    firmwareFlashStatus = firmwareFlashStatus,
                    devices = devices,
                    usbManager = usbManager,
                    permissionRevision = permissionRevision,
                    selectedFlashTarget = firmwareTargetDevice,
                    firmwareReleases = firmwareReleases,
                    firmwareAssetDownload = firmwareAssetDownload,
                    firmwareManualRecovery = firmwareManualRecovery,
                    autoUpdateCheck = autoUpdateCheck,
                    excludeBetaReleases = excludeBetaReleases,
                    updateCheckInProgress = updateCheckInProgress,
                    appUpdate = appUpdate,
                    appUpdateDownload = appUpdateDownload,
                    firmwareUpdate = firmwareUpdate,
                    updateError = updateError,
                    ouiDatabaseStatus = ouiDatabaseStatus,
                    ouiDatabaseProgress = ouiDatabaseProgress,
                    flasherOnly = activeModuleId == "firmware",
                    onChooseExportDirectory = { folderPicker.launch(null) },
                    onChooseFirmware = {
                        firmwarePicker.launch(
                            arrayOf("application/octet-stream", "application/x-binary"),
                        )
                    },
                    onRequestPermission = { device -> requestFirmwarePermission(device) },
                    onOpenFirmwareFlasher = {
                        viewModel.prepareFirmwareFlasherForUpdate()
                        viewModel.onModuleOpened("firmware")
                        activeModuleId = "firmware"
                    },
                    viewModel = viewModel,
                )
            }

            selectedCategory != null && selectedTab == AppTab.HOME -> {
                CategoryModulesHost(
                    viewModel = viewModel,
                    selectedCategory = selectedCategory ?: "",
                    liveModules = liveModules,
                    wifiGroupFilter = wifiGroupFilter,
                    onWifiGroupFilterSelected = { wifiGroupFilter = it },
                    onOpenModule = { moduleId ->
                        viewModel.onModuleOpened(moduleId)
                        activeModuleId = moduleId
                    },
                    onOpenWifiConfig = { activeModuleId = "wifi_config" },
                    onChooseIrRootDirectory = {
                        showRootDirectoryDialog = false
                        rootDirectoryPickerActive = true
                        folderPicker.launch(null)
                    },
                    onOpenIrConfig = { activeModuleId = "ir_config" },
                    irTxLabel = irTxChipLabel,
                    irRxLabel = irRxChipLabel,
                    irBackend = irTransmitBackend,
                    remoteIrReady = remoteIrReady,
                    irDatabaseState = irDatabaseState,
                    irDatabaseMetadata = irDatabaseMetadata,
                    irDatabasePresent = irDatabasePresent,
                    irRemoteCount = irRemotes.size,
                    irRootConfigured = exportDirectoryName != "Not configured",
                    rfidSdaLabel = rfid.sdaGpio?.let { "SDA GPIO $it" } ?: "SDA --",
                    rfidSclLabel = rfid.sclGpio?.let { "SCL GPIO $it" } ?: "SCL --",
                    onOpenRfidConfig = { activeModuleId = "rfid_config" },
                    onOpenNrf24Config = { activeModuleId = "nrf24_config" },
                    onOpenCc1101Config = { activeModuleId = "cc1101_config" },
                    onOpenSensorConfig = { activeModuleId = "sensor_config" },
                    usbWebModeActive = connected?.networkRunning == true,
                )
            }

            selectedTab == AppTab.HOME -> HomeTabContent(
                connectionState = connectionState,
                activeFingerprint = primaryFingerprint,
                permissionRevision = permissionRevision,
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
                onOpenShortcuts = {
                    showHomeShortcutSheet = true
                },
                onManageTerminalShortcuts = {
                    terminalShortcutCreateRequested = false
                    activeModuleId = "terminal_shortcuts"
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
                        if (shortcut.runMode !=
                            com.swp81x.nrsuite.core.terminal.TerminalShortcutRunMode.BACKGROUND
                        ) {
                            selectedTab = AppTab.TERMINAL
                            showTerminalLauncher = false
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
                    activeModuleId = "firmware"
                },
                onOpenFirmwareFlasherForDiagnostic = { chip ->
                    viewModel.prepareFirmwareFlasherForDiagnostic(chip)
                    viewModel.onModuleOpened("firmware")
                    activeModuleId = "firmware"
                },
                onOpenModule = {
                    viewModel.onModuleOpened(it)
                    activeModuleId = it
                },
                onOpenCategory = { selectedCategory = it },
                onBrowseAllModules = { activeModuleId = "module_catalog" },
                recentModuleIds = recentModuleIds,
                onRefreshDevices = viewModel::refreshDevices,
                onConnect = { device ->
                    if (usbManager.hasPermission(device)) {
                        viewModel.connect(device)
                    } else {
                        requestPermission(device)
                    }
                },
                onDisconnect = viewModel::disconnect,
                modifier = Modifier,
            )

            selectedTab == AppTab.DEVICES -> DeviceScreenRoute(
                viewModel = viewModel,
                usbManager = usbManager,
                onConnectRequest = ::connectOrRequestPermission,
                onOpenFirmwareFlasher = ::openFirmwareFlasherForDevice,
                onOpenFirmwareFlasherForUpdate = ::openFirmwareFlasherForUpdate,
                modifier = Modifier,
            )

            selectedTab == AppTab.TERMINAL -> TerminalRoot(
                viewModel = viewModel,
                showLauncher = showTerminalLauncher,
                sessionToOpen = terminalSessionToOpen,
                onShowLauncher = { showTerminalLauncher = it },
                onOpenSettings = { activeModuleId = "terminal_settings" },
                modifier = Modifier,
            )

            selectedTab == AppTab.LOGS -> LogsScreen(
                logs = logs,
                history = history,
                onClearLogs = viewModel::clearLogs,
                onClearHistory = viewModel::clearHistory,
                modifier = Modifier,
            )
            }
            }
            }
        }
    }

    if (showHomeShortcutSheet) {
        TerminalShortcutQuickSheet(
            shortcuts = terminalShortcuts,
            categories = terminalShortcutCategories,
            onDismiss = { showHomeShortcutSheet = false },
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
                    if (shortcut.runMode !=
                        com.swp81x.nrsuite.core.terminal.TerminalShortcutRunMode.BACKGROUND
                    ) {
                        showHomeShortcutSheet = false
                        selectedTab = AppTab.TERMINAL
                        showTerminalLauncher = false
                    }
                }
            },
            onAdd = {
                showHomeShortcutSheet = false
                terminalShortcutCreateRequested = true
                activeModuleId = "terminal_shortcuts"
            },
            onManage = {
                showHomeShortcutSheet = false
                terminalShortcutCreateRequested = false
                activeModuleId = "terminal_shortcuts"
            },
            onOpenSettings = {
                showHomeShortcutSheet = false
                activeModuleId = "terminal_settings"
            },
        )
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NRSuiteTopBar(
    title: String,
    showBack: Boolean,
    backDescription: String,
    onBack: () -> Unit,
    connectionState: ConnectionState,
    hasDevices: Boolean,
    hasPermission: Boolean,
    hasPendingPermissions: Boolean,
    showConnectionStatus: Boolean,
    onConnectionClick: (() -> Unit)?,
    showCatalogAction: Boolean,
    onOpenCatalog: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column {
        TopAppBar(
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                if (showBack) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = backDescription,
                        )
                    }
                }
            },
            actions = {
                if (showConnectionStatus) {
                    ConnectionStatusIndicator(
                        state = connectionState,
                        hasDevices = hasDevices,
                        hasPermission = hasPermission,
                        hasPendingPermissions = hasPendingPermissions,
                        onClick = onConnectionClick,
                    )
                }
                if (showCatalogAction) {
                    IconButton(onClick = onOpenCatalog) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "All modules",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background,
            ),
        )
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun NRSuiteBottomBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
        ) {
            AppTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    icon = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                Icon(
                                    imageVector = when (tab) {
                                        AppTab.HOME -> Icons.Default.Home
                                        AppTab.DEVICES -> Icons.Default.Usb
                                        AppTab.TERMINAL -> Icons.Default.Terminal
                                        AppTab.LOGS -> Icons.Default.Article
                                    },
                                    contentDescription = tab.label,
                                )
                            }
                            Spacer(Modifier.size(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(3.dp)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                        CircleShape,
                                    ),
                            )
                        }
                    },
                    label = { Text(tab.label) },
                )
            }
        }
    }
}


@Composable
private fun NRSuiteSettingsRoute(
    connectionState: ConnectionState,
    exportDirectoryName: String,
    storageAccessIssue: String?,
    firmwareFileName: String?,
    firmwareFlashSize: Long,
    firmwareFlashing: Boolean,
    firmwareFlashProgress: Int,
    firmwareFlashStatus: String?,
    devices: List<UsbSerialDevice>,
    usbManager: UsbManager,
    permissionRevision: Int,
    selectedFlashTarget: UsbSerialDevice?,
    firmwareReleases: List<ReleaseInfo>,
    firmwareAssetDownload: FirmwareAssetDownloadState,
    firmwareManualRecovery: Boolean,
    autoUpdateCheck: Boolean,
    excludeBetaReleases: Boolean,
    updateCheckInProgress: Boolean,
    appUpdate: AppUpdateInfo?,
    appUpdateDownload: AppUpdateDownloadState,
    firmwareUpdate: FirmwareUpdateInfo?,
    updateError: String?,
    ouiDatabaseStatus: OuiDatabaseStatus,
    ouiDatabaseProgress: Float?,
    flasherOnly: Boolean,
    onChooseExportDirectory: () -> Unit,
    onChooseFirmware: () -> Unit,
    onRequestPermission: (UsbDevice) -> Unit,
    onOpenFirmwareFlasher: () -> Unit,
    viewModel: MainViewModel,
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val accentColor by viewModel.accentColor.collectAsState()
    val selectedFlashTargetChip by viewModel.firmwareTargetChip.collectAsState()
    val selectedFlashTargetFirmwareVersion by
        viewModel.firmwareTargetFirmwareVersion.collectAsState()
    val selectedFlashTargetFlashSize by viewModel.firmwareTargetFlashSize.collectAsState()
    val firmwareExpectedSha256 by viewModel.firmwareExpectedSha256.collectAsState()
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
        permissionRevision = permissionRevision,
        selectedFlashTarget = selectedFlashTarget,
        selectedFlashTargetChip = selectedFlashTargetChip,
        selectedFlashTargetFirmwareVersion = selectedFlashTargetFirmwareVersion,
        selectedFlashTargetFlashSize = selectedFlashTargetFlashSize,
        onChooseExportDirectory = onChooseExportDirectory,
        onChooseFirmware = onChooseFirmware,
        onClearFirmware = viewModel::clearFirmwareFlashFile,
        onRefreshDevices = viewModel::refreshDevices,
        onRequestPermission = onRequestPermission,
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
        onOpenFirmwareFlasher = onOpenFirmwareFlasher,
        onClearUpdateDownloads = viewModel::clearUpdateDownloads,
        themeMode = themeMode,
        onThemeModeChange = viewModel::setThemeMode,
        accentColor = accentColor,
        onAccentColorChange = viewModel::setAccentColor,
        flasherOnly = flasherOnly,
        modifier = Modifier,
    )
}

@Composable
private fun CategoryModulesHost(
    viewModel: MainViewModel,
    selectedCategory: String,
    liveModules: List<ModuleCardSpec>,
    wifiGroupFilter: Int,
    onWifiGroupFilterSelected: (Int) -> Unit,
    onOpenModule: (String) -> Unit,
    onOpenWifiConfig: () -> Unit,
    onChooseIrRootDirectory: () -> Unit,
    onOpenIrConfig: () -> Unit,
    irTxLabel: String,
    irRxLabel: String,
    irBackend: IrTransmitBackend,
    remoteIrReady: Boolean,
    irDatabaseState: IrDatabaseUiState,
    irDatabaseMetadata: IrDatabaseMetadata?,
    irDatabasePresent: Boolean,
    irRemoteCount: Int,
    irRootConfigured: Boolean,
    rfidSdaLabel: String,
    rfidSclLabel: String,
    onOpenRfidConfig: () -> Unit,
    onOpenNrf24Config: () -> Unit,
    onOpenCc1101Config: () -> Unit,
    onOpenSensorConfig: () -> Unit,
    usbWebModeActive: Boolean,
) {
    val categoryModules = when (selectedCategory) {
        "WiFi" -> {
            val ids = when (wifiGroupFilter) {
                1 -> WIFI_ATTACK_MODULE_IDS
                2 -> WIFI_DEFEND_MODULE_IDS
                3 -> WIFI_REMOTE_TAB_MODULE_IDS
                else -> WIFI_RECON_MODULE_IDS
            }
            ids.mapNotNull { id -> liveModules.firstOrNull { it.id == id } }
        }
        "IR" -> liveModules.filter { it.id in IR_CATEGORY_MODULE_IDS }
        "NRF24" -> liveModules.filter {
            it.category == selectedCategory && it.id != "nrf24_config"
        }
        "CC1101" -> liveModules.filter {
            it.category == selectedCategory && it.id != "cc1101_config"
        }
        else -> liveModules.filter { it.category == selectedCategory }
    }
    CategoryModulesScreen(
        modules = categoryModules,
        onOpenModule = onOpenModule,
        showWifiFilters = selectedCategory == "WiFi",
        remoteModules = if (selectedCategory == "WiFi") {
            val ids = when (wifiGroupFilter) {
                1 -> REMOTE_ATTACK_MODULE_IDS
                2 -> REMOTE_DEFEND_MODULE_IDS
                3 -> emptyList()
                else -> REMOTE_RECON_MODULE_IDS
            }
            ids.mapNotNull { id -> liveModules.firstOrNull { it.id == id } }
        } else {
            emptyList()
        },
        wifiGroupFilter = wifiGroupFilter,
        onWifiGroupFilterSelected = onWifiGroupFilterSelected,
        onOpenWifiConfig = onOpenWifiConfig,
        remoteWorkspace = if (selectedCategory == "WiFi" && wifiGroupFilter == 3) {
            { RemoteModeWorkspaceScreen(viewModel = viewModel) }
        } else {
            null
        },
        showIrInfo = selectedCategory == "IR",
        configAccent = when (selectedCategory) {
            "WiFi" -> categoryColor("WiFi")
            "IR" -> categoryColor("IR")
            "RFID" -> categoryColor("RFID")
            "Sensors" -> categoryColor("Sensors")
            "NRF24" -> categoryColor("NRF24")
            "CC1101" -> categoryColor("Sensors")
            else -> null
        },
        irTxLabel = irTxLabel,
        irRxLabel = irRxLabel,
        irBackend = irBackend,
        remoteIrReady = remoteIrReady,
        onSelectIrBackend = viewModel::setIrTransmitBackend,
        irDatabaseState = irDatabaseState,
        irDatabaseMetadata = irDatabaseMetadata,
        irDatabasePresent = irDatabasePresent,
        irRemoteCount = irRemoteCount,
        irRootConfigured = irRootConfigured,
        onChooseIrRootDirectory = onChooseIrRootDirectory,
        onDownloadIrDatabase = viewModel::downloadIrDatabase,
        onCancelIrDatabaseOperation = viewModel::cancelIrDatabaseOperation,
        onRescanIrLibrary = viewModel::refreshIrLibrary,
        onOpenIrConfig = onOpenIrConfig,
        showRfidInfo = selectedCategory == "RFID",
        rfidInterfaceLabel = "I2C",
        rfidSdaLabel = rfidSdaLabel,
        rfidSclLabel = rfidSclLabel,
        onOpenRfidConfig = onOpenRfidConfig,
        showNrf24Info = selectedCategory == "NRF24",
        nrf24ProfileLabel = "SPI · configurable GPIOs",
        onOpenNrf24Config = onOpenNrf24Config,
        showCc1101Info = selectedCategory == "CC1101",
        cc1101ProfileLabel = "433 MHz · shared SPI",
        onOpenCc1101Config = onOpenCc1101Config,
        showSensorConfigAction = selectedCategory == "Sensors",
        onOpenSensorConfig = onOpenSensorConfig,
        usbWebModeActive = usbWebModeActive,
        modifier = Modifier,
    )
}
