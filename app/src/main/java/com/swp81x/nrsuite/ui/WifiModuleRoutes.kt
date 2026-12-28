package com.swp81x.nrsuite.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.ContinuousScanMode
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.defense.DeauthFeedFilter
import com.swp81x.nrsuite.core.session.ConnectionState

@Composable
internal fun WifiConfigRoute(viewModel: MainViewModel) {
    val context = LocalContext.current
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val wifiBand by viewModel.wifiBand.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val wifiCaptureDirectoryName by viewModel.wifiCaptureDirectoryName.collectAsState()
    val ouiRules by viewModel.ouiRules.collectAsState()
    val remoteAutoOpenWifiSettings by viewModel.remoteAutoOpenWifiSettings.collectAsState()
    val autoScanOnModuleOpen by viewModel.wifiAutoScanOnOpen.collectAsState()
    val resumeScanAfterModule by viewModel.wifiResumeScanAfterModule.collectAsState()
    val wifiCaptureFolderPicker = rememberLauncherForActivityResult(
        contract = OpenDocumentTreeWithFlags(),
    ) { selection: TreeUriSelection? ->
        if (selection != null) {
            viewModel.setWifiCaptureDirectory(selection.uri, selection.grantFlags)
        }
    }

    WifiConfigScreen(
        connected = wifi.connected,
        band = wifiBand,
        showBandSelector = wifi.showBandSelector,
        fiveGhzAvailable = wifi.wifi5Available,
        fiveGhzUnavailableMessage = wifi.wifi5UnavailableMessage,
        onBandSelected = viewModel::setWifiBand,
        onCountrySelected = viewModel::setWifiCountry,
        captureOutputLabel = wifiCaptureDirectoryName ?: "Global · $exportDirectoryName",
        hasCustomCaptureOutput = wifiCaptureDirectoryName != null,
        onChooseCaptureOutput = { wifiCaptureFolderPicker.launch(null) },
        onResetCaptureOutput = { viewModel.setWifiCaptureDirectory(null) },
        ouiRules = ouiRules,
        onAddOuiRule = viewModel::addOuiRule,
        onDeleteOuiRule = viewModel::deleteOuiRule,
        remoteAutoOpenWifiSettings = remoteAutoOpenWifiSettings,
        onRemoteAutoOpenWifiSettingsChange = viewModel::setRemoteAutoOpenWifiSettings,
        autoScanOnModuleOpen = autoScanOnModuleOpen,
        onAutoScanOnModuleOpenChange = viewModel::setWifiAutoScanOnOpen,
        resumeScanAfterModule = resumeScanAfterModule,
        onResumeScanAfterModuleChange = viewModel::setWifiResumeScanAfterModule,
        modifier = Modifier,
    )
}

@Composable
internal fun WifiScanRoute(viewModel: MainViewModel) {
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.WIFI_SCAN)
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val scanning by viewModel.scanning.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val networks by viewModel.networks.collectAsState()
    val wifiBand by viewModel.wifiBand.collectAsState()
    WifiScanScreen(
        connected = wifi.isDeviceConnected,
        scanning = scanning,
        scanActive = scanActive,
        networks = networks,
        band = wifiBand,
        showBandSelector = wifi.showBandSelector,
        fiveGhzAvailable = wifi.wifi5Available,
        fiveGhzUnavailableMessage = wifi.wifi5UnavailableMessage,
        onBandSelected = viewModel::setWifiBand,
        onScan = viewModel::startContinuousWifiScan,
        onStopScan = viewModel::stopContinuousScan,
        modifier = Modifier,
    )
}

@Composable
internal fun ProbeMonitorModuleRoute(viewModel: MainViewModel) {
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val probeMonitorRunning by viewModel.probeMonitorRunning.collectAsState()
    val probeMonitorFixed by viewModel.probeMonitorFixed.collectAsState()
    val probeMonitorChannel by viewModel.probeMonitorChannel.collectAsState()
    val probeMonitorEntries by viewModel.probeMonitorEntries.collectAsState()
    val probeMonitorFrameCount by viewModel.probeMonitorFrameCount.collectAsState()
    ProbeMonitorRoute(
        connected = wifi.isDeviceConnected,
        running = probeMonitorRunning,
        fixed = probeMonitorFixed,
        channel = probeMonitorChannel,
        entries = probeMonitorEntries,
        frameCount = probeMonitorFrameCount,
        allowedChannels = wifi.allowedChannels,
        onStart = viewModel::startProbeMonitor,
        onStop = viewModel::stopProbeMonitor,
        modifier = Modifier,
    )
}

@Composable
internal fun ChannelAnalyzerModuleRoute(viewModel: MainViewModel) {
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val scanning by viewModel.channelAnalyzerScanning.collectAsState()
    val channelAnalyzerNetworks by viewModel.channelAnalyzerNetworks.collectAsState()
    ChannelAnalyzerRoute(
        connected = wifi.isDeviceConnected,
        scanning = scanning,
        networks = channelAnalyzerNetworks,
        onScan = viewModel::scanChannelAnalyzer,
        modifier = Modifier,
    )
}

@Composable
internal fun UsbPmkidCaptureRoute(viewModel: MainViewModel) {
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.TARGETS)
    DisposableEffect(Unit) {
        onDispose { viewModel.clearPmkidScanResults() }
    }
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val state by viewModel.pmkidCaptureState.collectAsState()
    val sniffing by viewModel.sniffing.collectAsState()
    val captureMode by viewModel.usbCaptureMode.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
    val networks by viewModel.networks.collectAsState()
    val autoState by viewModel.autoPmkidState.collectAsState()
    PmkidCaptureScreen(
        connected = wifi.isDeviceConnected,
        sniffing = sniffing,
        captureMode = captureMode,
        state = state,
        scanning = scanning,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        networks = networks,
        allowedChannels = wifi.allowedChannels,
        autoState = autoState,
        onScanWifi = viewModel::startContinuousTargetScan,
        onStopScan = viewModel::stopContinuousScan,
        onAutoEnabledChange = viewModel::setAutoPmkidEnabled,
        onStartAutoPmkid = viewModel::startAutoPmkid,
        onStopAutoPmkid = viewModel::stopAutoPmkid,
        onStart = viewModel::startPmkidCapture,
        onStop = viewModel::stopPmkidCapture,
        modifier = Modifier,
    )
}

@Composable
internal fun CaptureModuleRoute(
    viewModel: MainViewModel,
    activeModuleId: String,
) {
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.TARGETS)
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val sniffing by viewModel.sniffing.collectAsState()
    val usbCaptureMode by viewModel.usbCaptureMode.collectAsState()
    val sniffPacketCount by viewModel.sniffPacketCount.collectAsState()
    val sniffCaptureBytes by viewModel.sniffCaptureBytes.collectAsState()
    val sniffHandshake by viewModel.sniffHandshake.collectAsState()
    val capturePath by viewModel.capturePath.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
    val networks by viewModel.networks.collectAsState()
    CaptureModulesRoute(
        activeModuleId = activeModuleId,
        viewModel = viewModel,
        connected = wifi.connected is ConnectionState.Connected,
        sniffing = sniffing,
        captureMode = usbCaptureMode,
        packetCount = sniffPacketCount,
        captureBytes = sniffCaptureBytes,
        capturePath = capturePath,
        handshake = sniffHandshake,
        scanning = scanning,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        networks = networks,
        allowedChannels = wifi.allowedChannels,
        showBandSelector = wifi.showBandSelector,
        wifi5Available = wifi.wifi5Available,
        wifi5UnavailableMessage = wifi.wifi5UnavailableMessage,
        modifier = Modifier,
    )
}

@Composable
internal fun BeaconModuleRoute(viewModel: MainViewModel) {
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val beaconRunning by viewModel.beaconRunning.collectAsState()
    val beaconSent by viewModel.beaconSent.collectAsState()
    val beaconSsidCount by viewModel.beaconSsidCount.collectAsState()
    val beaconChannel by viewModel.beaconChannel.collectAsState()
    val beaconLists by viewModel.beaconListMap.collectAsState()
    BeaconScreen(
        connected = wifi.isDeviceConnected,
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
        allowedChannels = wifi.allowedChannels,
        modifier = Modifier,
    )
}

@Composable
internal fun DeauthModuleRoute(viewModel: MainViewModel) {
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.TARGETS)
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val deauthRunning by viewModel.deauthRunning.collectAsState()
    val deauthSent by viewModel.deauthSent.collectAsState()
    val deauthFailed by viewModel.deauthFailed.collectAsState()
    val deauthElapsedMs by viewModel.deauthElapsedMs.collectAsState()
    val deauthPps by viewModel.deauthPps.collectAsState()
    val deauthTarget by viewModel.deauthTarget.collectAsState()
    val deauthChannel by viewModel.deauthChannel.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
    val networks by viewModel.networks.collectAsState()
    DeauthScreen(
        connected = wifi.isDeviceConnected,
        running = deauthRunning,
        sentFrames = deauthSent,
        failedFrames = deauthFailed,
        elapsedMs = deauthElapsedMs,
        pps = deauthPps,
        targetBssid = deauthTarget,
        activeChannel = deauthChannel,
        scanning = scanning,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        networks = networks,
        allowedChannels = wifi.allowedChannels,
        onScanWifi = viewModel::startContinuousTargetScan,
        onStopScan = viewModel::stopContinuousScan,
        onStart = viewModel::startDeauth,
        onStop = viewModel::stopDeauth,
        modifier = Modifier,
    )
}

@Composable
internal fun WifiAutoAuditModuleRoute(viewModel: MainViewModel) {
    val networks by viewModel.networks.collectAsState()
    WifiAutoAuditRoute(
        viewModel = viewModel,
        networks = networks,
        modifier = Modifier,
    )
}

@Composable
internal fun NrugochiModuleRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val autoHandshakeState by viewModel.autoHandshake.uiState.collectAsState()
    val autoHandshakeSessions by viewModel.autoHandshake.sessions.collectAsState()
    val autoHandshakeFeed by viewModel.autoHandshake.feed.collectAsState()
    val pwnModeState by viewModel.autoHandshake.pwnMode.collectAsState()
    val pwnModeQueueState by viewModel.pwnModeQueueState.collectAsState()
    val capturedHandshakes by viewModel.autoHandshake.captures.collectAsState()
    val wordlistLibrary by viewModel.wordlistLibraryState.collectAsState()
    NrugochiScreen(
        connected = connectionState is ConnectionState.Connected,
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
            viewModel.importPwnWordlist(Uri.parse(wordlist.uri))
        },
        onRefreshPwnWordlists = viewModel::refreshManagedWordlists,
        onClearPwnPasswords = viewModel::clearPwnPasswords,
        onCrackCapture = { entry ->
            viewModel.openCaptureInCracker(entry)
            onOpenCracker()
        },
        onDeleteCapture = viewModel::deleteCapturedHandshake,
        onResetStats = viewModel::resetNrugochiStats,
        modifier = Modifier,
    )
}

@Composable
internal fun ClientPresenceModuleRoute(viewModel: MainViewModel) {
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.TARGETS)
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val clientPresenceRunning by viewModel.clientPresenceRunning.collectAsState()
    val clientPresenceMode by viewModel.clientPresenceMode.collectAsState()
    val clientPresenceFixed by viewModel.clientPresenceFixed.collectAsState()
    val clientPresenceChannel by viewModel.clientPresenceChannel.collectAsState()
    val clientPresenceTargetBssid by viewModel.clientPresenceTargetBssid.collectAsState()
    val clientPresenceClients by viewModel.clientPresenceClients.collectAsState()
    val clientPresenceFrameCount by viewModel.clientPresenceFrameCount.collectAsState()
    val clientPresenceLastTriggerAt by viewModel.clientPresenceLastTriggerAt.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
    val networks by viewModel.networks.collectAsState()
    ClientPresenceScreen(
        connected = wifi.isDeviceConnected,
        running = clientPresenceRunning,
        mode = clientPresenceMode,
        fixed = clientPresenceFixed,
        channel = clientPresenceChannel,
        targetBssid = clientPresenceTargetBssid,
        scanning = scanning,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        networks = networks,
        clients = clientPresenceClients,
        frameCount = clientPresenceFrameCount,
        lastTriggerAt = clientPresenceLastTriggerAt,
        onModeChange = viewModel::setClientPresenceMode,
        onFixedChange = viewModel::setClientPresenceFixed,
        onChannelChange = viewModel::setClientPresenceChannel,
        onScanWifi = viewModel::startContinuousTargetScan,
        onStopScan = viewModel::stopContinuousScan,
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
        showBandSelector = wifi.showBandSelector,
        fiveGhzAvailable = wifi.wifi5Available,
        fiveGhzUnavailableMessage = wifi.wifi5UnavailableMessage,
        allowedChannels = wifi.allowedChannels,
        modifier = Modifier,
    )
}

@Composable
internal fun WpsLockDetectorModuleRoute(viewModel: MainViewModel) {
    ContinuousScanRouteEffect(
        viewModel,
        ContinuousScanMode.WPS_LOCK,
        autoStartAllowed = false,
    )
    val connectionState by viewModel.connectionState.collectAsState()
    val wpsLockDetectorState by viewModel.wpsLockDetector.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    WpsLockDetectorScreen(
        connected = connectionState is ConnectionState.Connected,
        scanning = wpsLockDetectorState.scanning,
        scanActive = scanActive,
        accessPoints = wpsLockDetectorState.accessPoints,
        error = wpsLockDetectorState.error,
        onScan = viewModel::startContinuousWpsLockScan,
        onStopScan = viewModel::stopContinuousScan,
        modifier = Modifier,
    )
}

@Composable
internal fun WpsAttemptDetectorModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val wpsAttemptDetectorState by viewModel.wpsAttemptDetector.collectAsState()
    WpsAttemptDetectorScreen(
        connected = connectionState is ConnectionState.Connected,
        state = wpsAttemptDetectorState,
        onScanWpsTargets = viewModel::scanWpsAttemptTargets,
        onStart = viewModel::startWpsAttemptDetector,
        onStop = viewModel::stopWpsAttemptDetector,
        modifier = Modifier,
    )
}

@Composable
internal fun HiddenApModuleRoute(viewModel: MainViewModel) {
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val hiddenApRunning by viewModel.hiddenApRunning.collectAsState()
    val hiddenApStarting by viewModel.hiddenApStarting.collectAsState()
    val hiddenApFixed by viewModel.hiddenApFixed.collectAsState()
    val hiddenApChannel by viewModel.hiddenApChannel.collectAsState()
    val hiddenApCurrentHopChannel by viewModel.hiddenApCurrentHopChannel.collectAsState()
    val hiddenApObservations by viewModel.hiddenApObservations.collectAsState()
    val hiddenApCandidates by viewModel.hiddenApCandidates.collectAsState()
    val hiddenApDeauthEnabled by viewModel.hiddenApDeauthEnabled.collectAsState()
    HiddenApScreen(
        connected = wifi.isDeviceConnected,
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
        showBandSelector = wifi.showBandSelector,
        fiveGhzAvailable = wifi.wifi5Available,
        fiveGhzUnavailableMessage = wifi.wifi5UnavailableMessage,
        allowedChannels = wifi.allowedChannels,
        modifier = Modifier,
    )
}

@Composable
internal fun DeauthDetectorModuleRoute(viewModel: MainViewModel) {
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.TARGETS)
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val scanning by viewModel.scanning.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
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
    val visibleFeed = remember(deauthDetectorFeed, deauthDetectorFeedFilter) {
        when (deauthDetectorFeedFilter) {
            DeauthFeedFilter.ALL -> deauthDetectorFeed
            DeauthFeedFilter.BROADCAST -> deauthDetectorFeed.filter { it.targetMac == null }
            DeauthFeedFilter.TARGETED -> deauthDetectorFeed.filter { it.targetMac != null }
        }
    }
    DeauthDetectorScreen(
        connected = wifi.isDeviceConnected,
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
        onScanClick = viewModel::startContinuousTargetScan,
        onStopScan = viewModel::stopContinuousScan,
        isScanning = scanning,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        onFeedFilterChange = viewModel::setDeauthDetectorFeedFilter,
        onClearFeed = viewModel::clearDeauthDetectorFeed,
        onStart = { band -> viewModel.startDeauthDetector(band) },
        onStop = viewModel::stopDeauthDetector,
        showBandSelector = wifi.showBandSelector,
        fiveGhzAvailable = wifi.wifi5Available,
        fiveGhzUnavailableMessage = wifi.wifi5UnavailableMessage,
        modifier = Modifier,
    )
}

@Composable
internal fun RogueApModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val rogueApRunning by viewModel.rogueApRunning.collectAsState()
    val rogueApScanning by viewModel.rogueApScanning.collectAsState()
    val rogueApAlerts by viewModel.rogueApAlerts.collectAsState()
    val rogueApNearby by viewModel.rogueApNearby.collectAsState()
    val rogueApLastScanAt by viewModel.rogueApLastScanAt.collectAsState()
    val ouiDatabaseStatus by viewModel.ouiDatabaseStatus.collectAsState()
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

@Composable
internal fun EvilTwinModuleHostRoute(viewModel: MainViewModel) {
    val context = LocalContext.current
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val scanning by viewModel.scanning.collectAsState()
    val networks by viewModel.networks.collectAsState()
    val evilTwinHtmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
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
    EvilTwinModuleRoute(
        viewModel = viewModel,
        connected = wifi.isDeviceConnected,
        scanning = scanning,
        networks = networks,
        allowedChannels = wifi.allowedChannels,
        onChooseHtml = { evilTwinHtmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
        onImportHtmlTemplate = {
            htmlTemplatePicker.launch(arrayOf("text/html", "text/plain", "*/*"))
        },
        modifier = Modifier,
    )
}

@Composable
internal fun PortalModuleHostRoute(viewModel: MainViewModel) {
    val context = LocalContext.current
    val wifi = rememberWifiRouteCapabilities(viewModel)
    val htmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setPortalHtmlFile(uri, null)
        }
    }
    val htmlTemplatePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importHtmlTemplate(uri, null)
        }
    }
    PortalModuleRoute(
        viewModel = viewModel,
        connected = wifi.isDeviceConnected,
        allowedChannels = wifi.allowedChannels,
        onChooseHtml = { htmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
        onImportHtmlTemplate = {
            htmlTemplatePicker.launch(arrayOf("text/html", "text/plain", "*/*"))
        },
        modifier = Modifier,
    )
}
