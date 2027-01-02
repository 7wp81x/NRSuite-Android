package com.swp81x.nrsuite

import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import com.swp81x.nrsuite.core.settings.WifiToolPreferences
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorPreferences
import com.swp81x.nrsuite.core.terminal.SshTerminalManager
import com.swp81x.nrsuite.core.terminal.TerminalConfig
import com.swp81x.nrsuite.core.terminal.TerminalKeyInfo
import com.swp81x.nrsuite.core.terminal.TerminalConnectionState
import com.swp81x.nrsuite.core.terminal.TerminalShortcut
import com.swp81x.nrsuite.core.terminal.TerminalShortcutStore
import com.swp81x.nrsuite.core.terminal.TerminalUiSettings
import com.swp81x.nrsuite.core.credentials.CapturedCredential
import com.swp81x.nrsuite.core.ble.BleDeviceObservation
import com.swp81x.nrsuite.core.ble.BleScanOwner
import com.swp81x.nrsuite.core.ble.BleServiceProfile
import com.swp81x.nrsuite.core.geo.BssidGeolocationHistoryEntry
import com.swp81x.nrsuite.core.geo.BssidGeolocationHistoryStore
import com.swp81x.nrsuite.core.geo.BssidGeolocationState
import com.swp81x.nrsuite.core.geo.BssidNearbyAccessPoint
import com.swp81x.nrsuite.core.geo.BssidNearbyState
import com.swp81x.nrsuite.core.ble.TrackerObservation
import com.swp81x.nrsuite.core.defense.DeauthAlert
import com.swp81x.nrsuite.core.defense.OuiRule
import com.swp81x.nrsuite.core.defense.matchOuiRule
import com.swp81x.nrsuite.core.defense.OuiRuleAction
import com.swp81x.nrsuite.core.defense.ClientObservation
import com.swp81x.nrsuite.core.defense.ClientPresenceMode
import com.swp81x.nrsuite.core.defense.HiddenApObservation
import com.swp81x.nrsuite.core.defense.HiddenSsidCandidate
import com.swp81x.nrsuite.core.defense.NearbyAp
import com.swp81x.nrsuite.core.defense.RogueApAlert
import com.swp81x.nrsuite.core.defense.DeauthChannelMode
import com.swp81x.nrsuite.core.defense.DeauthFeedEntry
import com.swp81x.nrsuite.core.defense.DeauthFeedFilter
import com.swp81x.nrsuite.core.credentials.CredentialSession
import com.swp81x.nrsuite.core.credentials.CredentialSource
import com.swp81x.nrsuite.core.credentials.CredentialStatus
import com.swp81x.nrsuite.core.credentials.CredentialStore
import com.swp81x.nrsuite.core.credentials.RemoteEvilTwinSession
import com.swp81x.nrsuite.core.credentials.RemoteEvilTwinSessionStore
import com.swp81x.nrsuite.core.eapol.EapolHandshake
import com.swp81x.nrsuite.core.flasher.Esp32Flasher
import com.swp81x.nrsuite.core.handshake.AutoHandshakeConfig
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.handshake.AutoHandshakePhase
import com.swp81x.nrsuite.core.hid.BlePinAttemptRecord
import com.swp81x.nrsuite.core.hid.BlePinBruteforceUiState
import com.swp81x.nrsuite.core.hid.PinAttemptRecord
import com.swp81x.nrsuite.core.sensors.Ld2450UiState
import com.swp81x.nrsuite.core.cc1101.Cc1101UiState
import com.swp81x.nrsuite.core.nrf24.Nrf24UiState
import com.swp81x.nrsuite.core.serial.SerialLineAccumulator
import com.swp81x.nrsuite.core.serial.SerialLogLine
import com.swp81x.nrsuite.core.rfid.RfidUiState
import com.swp81x.nrsuite.core.hid.PinBruteforceUiState
import com.swp81x.nrsuite.core.flasher.UsbSerialFlasherTransport
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.flasher.FirmwareFlashDeviceState
import com.swp81x.nrsuite.core.history.HistoryEntry
import com.swp81x.nrsuite.core.ir.IrCommonButton
import com.swp81x.nrsuite.core.ir.IrDatabaseDownloader
import com.swp81x.nrsuite.core.ir.IrDatabaseMetadata
import com.swp81x.nrsuite.core.ir.IrDatabaseMetadataStore
import com.swp81x.nrsuite.core.ir.IrDatabaseUiState
import com.swp81x.nrsuite.core.ir.IrGpioConfigTarget
import com.swp81x.nrsuite.core.ir.IrGpioStatusSnapshot
import com.swp81x.nrsuite.core.ir.IrCommonButtonsState
import com.swp81x.nrsuite.core.ir.IrPhoneCapabilities
import com.swp81x.nrsuite.core.ir.IrJammerUiState
import com.swp81x.nrsuite.core.ir.IrLearnedButton
import com.swp81x.nrsuite.core.ir.IrReceivedSignal
import com.swp81x.nrsuite.core.ir.IrPhoneTransmitter
import com.swp81x.nrsuite.core.ir.IrRemote
import com.swp81x.nrsuite.core.ir.IrRemoteIndexStore
import com.swp81x.nrsuite.core.ir.IrRemoteSummary
import com.swp81x.nrsuite.core.ir.IrScanProgress
import com.swp81x.nrsuite.core.ir.IrSearchRunState
import com.swp81x.nrsuite.core.ir.IrSearchUiState
import com.swp81x.nrsuite.core.ir.IrSignal
import com.swp81x.nrsuite.core.ir.IrTransmitBackend
import com.swp81x.nrsuite.core.ir.IrZipExtractor
import com.swp81x.nrsuite.core.led.LedApplyRequest
import com.swp81x.nrsuite.core.led.LedColor
import com.swp81x.nrsuite.core.led.LedColorOrder
import com.swp81x.nrsuite.core.led.LedEffect
import com.swp81x.nrsuite.core.led.LedStatus
import com.swp81x.nrsuite.core.led.LedTargetOption
import com.swp81x.nrsuite.core.led.LedType
import com.swp81x.nrsuite.core.log.LogEntry
import com.swp81x.nrsuite.core.handshake.PwnModeStore
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.mesh.MeshCredentialStore
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.NetworkApiCheckResult
import com.swp81x.nrsuite.core.network.RemotePortalEventEntry
import com.swp81x.nrsuite.core.network.RemotePortalStatus
import com.swp81x.nrsuite.core.lanscan.LanScanHistoryStore
import com.swp81x.nrsuite.core.lanscan.LanScanUiState
import com.swp81x.nrsuite.core.lanscan.NativeLanRouteSession
import com.swp81x.nrsuite.core.lanscan.NativeLanScanSession
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationState
import com.swp81x.nrsuite.core.network.RemoteHandshakeArtifact
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.RemoteManagementApConnectivity
import com.swp81x.nrsuite.core.network.RemotePollingPolicy
import com.swp81x.nrsuite.core.network.RemoteScanPolicy
import com.swp81x.nrsuite.core.network.RemotePortalSubmissionEntry
import com.swp81x.nrsuite.core.network.RemoteWifiScanState
import com.swp81x.nrsuite.core.network.NetworkApiCredential
import com.swp81x.nrsuite.core.network.NetworkApiCredentialStore
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.core.network.NetworkModeStatus
import com.swp81x.nrsuite.core.network.NetworkProfile
import com.swp81x.nrsuite.core.network.NetworkSettingsStore
import com.swp81x.nrsuite.core.notifications.NrSuiteNotifications
import com.swp81x.nrsuite.core.update.AppUpdateInfo
import com.swp81x.nrsuite.core.update.AppUpdateDownloadState
import com.swp81x.nrsuite.core.update.FirmwareUpdateInfo
import com.swp81x.nrsuite.core.update.FirmwareAssetDownloadState
import com.swp81x.nrsuite.core.update.ReleaseInfo
import com.swp81x.nrsuite.core.mesh.MeshNodeStatus
import com.swp81x.nrsuite.core.mesh.StoredMeshCredentials
import com.swp81x.nrsuite.core.oui.MacLookupResult
import com.swp81x.nrsuite.core.oui.OuiDatabaseRepository
import com.swp81x.nrsuite.core.oui.OuiDatabaseStatus
import com.swp81x.nrsuite.core.pcap.PcapReader
import com.swp81x.nrsuite.core.portal.PortalSessionMetrics
import com.swp81x.nrsuite.core.portal.extractCaptivePassword
import com.swp81x.nrsuite.core.portal.PortalVisitor
import com.swp81x.nrsuite.core.portal.mergePortalVisitor
import com.swp81x.nrsuite.core.pcap.PcapWriter
import com.swp81x.nrsuite.core.session.BleHidHeapFailure
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.session.NrSession
import com.swp81x.nrsuite.core.wifi.DetectedSsid
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wifi.WifiBand
import com.swp81x.nrsuite.core.wifi.PcapSsidParser
import com.swp81x.nrsuite.core.wpa.CrackerSessionSnapshot
import com.swp81x.nrsuite.core.wpa.CrackerSessionStatus
import com.swp81x.nrsuite.core.wordlist.NativeWordlistGenerator
import com.swp81x.nrsuite.core.wordlist.WordlistDownloadMetadataStore
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions
import com.swp81x.nrsuite.core.wordlist.WordlistOutputFormat
import com.swp81x.nrsuite.core.wpa.CrackerSessionStore
import com.swp81x.nrsuite.core.wpa.NativeWpaCracker
import com.swp81x.nrsuite.core.wpa.WpaCrackerBackend
import com.swp81x.nrsuite.core.wpa.WpaCrackerBenchmarkResult
import com.swp81x.nrsuite.core.wpa.CrackerSourceType
import com.swp81x.nrsuite.core.wpa.CrackerTargetSnapshot
import com.swp81x.nrsuite.core.wpa.CrackerTargetStatus
import com.swp81x.nrsuite.core.wpa.WpaCracker
import com.swp81x.nrsuite.core.wpa.WpaHandshake
import com.swp81x.nrsuite.core.wpa.WpaHandshakeVerifier
import com.swp81x.nrsuite.core.wpa.WpaHandshakeParser
import com.swp81x.nrsuite.core.wps.WpsAttemptDetectorUiState
import com.swp81x.nrsuite.core.wps.WpsLockDetectorUiState
import com.swp81x.nrsuite.core.wps.WpsLockAccessPoint
import com.swp81x.nrsuite.core.wps.WpsPinRecord
import com.swp81x.nrsuite.core.wps.WpsPinSource
import com.swp81x.nrsuite.core.wps.WpsPinStore
import com.swp81x.nrsuite.core.wpa.EvilTwinResult
import com.swp81x.nrsuite.core.sniff.SniffRequest
import com.swp81x.nrsuite.core.ducky.DuckyCatalogClient
import com.swp81x.nrsuite.core.ducky.DuckyCatalogInstallStore
import com.swp81x.nrsuite.core.ducky.DuckyScriptEntry
import com.swp81x.nrsuite.core.ducky.DuckyScriptStore
import com.swp81x.nrsuite.core.storage.StorageFile
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.swp81x.nrsuite.core.usb.UsbSerialDevice
import com.swp81x.nrsuite.core.usb.UsbSerialDeviceCatalog
import com.swp81x.nrsuite.core.usb.UsbSerialTransport
import com.swp81x.nrsuite.ui.theme.NrAccentColor
import com.swp81x.nrsuite.ui.theme.NrThemeMode
import com.swp81x.nrsuite.service.NrSuiteForegroundService
import com.swp81x.nrsuite.service.WpaCrackerForegroundService
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class CapturedPassword(
    val value: String,
    val capturedAt: String,
)

data class CaptureOverwritePrompt(
    val fileName: String,
)

data class UsbAttachPrompt(
    val device: com.swp81x.nrsuite.core.usb.UsbSerialDevice,
    val hasPermission: Boolean,
) {
    val deviceId: Int get() = device.device.deviceId
}

internal data class DeviceSession(
    val fingerprint: String,
    val device: UsbSerialDevice,
    val session: NrSession,
    var observers: List<Job> = emptyList(),
    var openedOnce: Boolean = false,
    var opening: Boolean = false,
)

/**
 * Application-scoped NRSuite controller.
 *
 * Despite its historical name, this class intentionally does not extend
 * ViewModel. It is owned by [NrSuiteApplication] so the USB bridge, event
 * stream, PCAP collectors, and operation state survive Activity destruction
 * while the foreground service keeps the process alive.
 */
internal enum class WifiScanDestination { WIFI, TARGETS, CHANNEL_ANALYZER, WPS, WPS_ATTEMPT_TARGETS }

/** Which USB view owns the current/last shared sniff session. */
enum class UsbCaptureMode {
    NONE,
    PACKET,
    HANDSHAKE,
    PMKID,
}

internal const val PREF_EVIL_TWIN_SAVE_PCAP = "evil_twin_save_pcap"
internal const val PREF_REMOTE_AUTO_OPEN_WIFI_SETTINGS = "remote_auto_open_wifi_settings"
internal const val PREF_SERIAL_MONITOR_SHOW_TIMESTAMPS = "serial_monitor_show_timestamps"
internal const val PREF_SERIAL_MONITOR_WRAP_LINES = "serial_monitor_wrap_lines"
internal const val PREF_SERIAL_MONITOR_TEXT_SIZE_SP = "serial_monitor_text_size_sp"
internal const val PREF_WPA_CRACKER_BACKEND = "wpa_cracker_backend"
internal const val PREF_WPA_CRACKER_WORKERS = "wpa_cracker_workers"

class MainViewModel(internal val app: Application) {
    internal val scope = CoroutineScope(
        SupervisorJob() +
            Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error ->
                appendLog(
                    "Unhandled bridge error: ${error.message ?: error.javaClass.simpleName}",
                    level = LogLevel.ERROR,
                )
            },
    )

    internal val usbOperationMutex = Mutex()
    internal val remoteHandshakeSyncMutex = Mutex()
    internal val irTransmitMutex = Mutex()

    internal val autoHandshake = AutoHandshakeRuntime()
    val pwnModeQueueState get() = autoHandshake.pwnQueueState
    internal val wifiAutoAuditSessionStore = com.swp81x.nrsuite.core.audit.WifiAutoAuditSessionStore(
        File(app.filesDir, "WifiAutoAudit/sessions.json"),
    )
    internal val wifiToolPreferences = WifiToolPreferences(app)
    internal val wordlistGeneratorPreferences = WordlistGeneratorPreferences(app)
    internal val _wifiAutoScanOnOpen = MutableStateFlow(false)
    val wifiAutoScanOnOpen: StateFlow<Boolean> = _wifiAutoScanOnOpen.asStateFlow()
    internal val _wifiResumeScanAfterModule = MutableStateFlow(false)
    val wifiResumeScanAfterModule: StateFlow<Boolean> = _wifiResumeScanAfterModule.asStateFlow()
    internal val _wifiContinuousScanActive = MutableStateFlow(false)
    val wifiContinuousScanActive: StateFlow<Boolean> = _wifiContinuousScanActive.asStateFlow()
    internal val _moduleStartPending = MutableStateFlow(false)
    val moduleStartPending: StateFlow<Boolean> = _moduleStartPending.asStateFlow()
    internal val _channelAnalyzerScanning = MutableStateFlow(false)
    val channelAnalyzerScanning: StateFlow<Boolean> = _channelAnalyzerScanning.asStateFlow()
    internal val _wifiAutoAuditState = MutableStateFlow(WifiAutoAuditUiState())
    val wifiAutoAuditState: StateFlow<WifiAutoAuditUiState> =
        _wifiAutoAuditState.asStateFlow()
    internal var wifiAutoAuditJob: Job? = null
    internal var wifiAutoAuditStopRequested = false
    internal var wifiAutoAuditSkipRequested = false
    internal var wifiAutoAuditScreenVisible = false
    val pwnCandidateLimit: Int = PwnModeStore.candidateLimitForCores(
        Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
    )
    internal val pwnVerificationWorkers: Int =
        Runtime.getRuntime().availableProcessors().coerceIn(1, 8)

    internal val usbManager =
        app.getSystemService(Context.USB_SERVICE) as UsbManager
    internal val preferences =
        app.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    internal val terminalManager = SshTerminalManager(app, scope)
    internal val terminalShortcutStore = TerminalShortcutStore(app)

    internal val _exportDirectory = MutableStateFlow<Uri?>(null)
    val exportDirectory: StateFlow<Uri?> = _exportDirectory.asStateFlow()

    private val _exportDirectoryName = MutableStateFlow("Not configured")
    val exportDirectoryName: StateFlow<String> = _exportDirectoryName.asStateFlow()

    internal val _storageAccessIssue = MutableStateFlow<String?>(null)
    val storageAccessIssue: StateFlow<String?> = _storageAccessIssue.asStateFlow()

    internal val _wifiCaptureDirectory = MutableStateFlow<Uri?>(null)
    val wifiCaptureDirectory: StateFlow<Uri?> = _wifiCaptureDirectory.asStateFlow()

    private val _wifiCaptureDirectoryName = MutableStateFlow<String?>(null)
    val wifiCaptureDirectoryName: StateFlow<String?> =
        _wifiCaptureDirectoryName.asStateFlow()

    internal val _requiresRootDirectory = MutableStateFlow(false)
    val requiresRootDirectory: StateFlow<Boolean> = _requiresRootDirectory.asStateFlow()

    internal val _captureOverwritePrompt = MutableStateFlow<CaptureOverwritePrompt?>(null)
    val captureOverwritePrompt: StateFlow<CaptureOverwritePrompt?> =
        _captureOverwritePrompt.asStateFlow()
    internal var pendingCaptureOverwriteRequest: SniffRequest? = null

    // Process-local by design: resets to ON when the app process restarts.
    internal val _portalFirmwareNoticeEnabled = MutableStateFlow(true)
    val portalFirmwareNoticeEnabled: StateFlow<Boolean> =
        _portalFirmwareNoticeEnabled.asStateFlow()
    internal val _portalDnsHijackEnabled = MutableStateFlow(true)
    val portalDnsHijackEnabled: StateFlow<Boolean> =
        _portalDnsHijackEnabled.asStateFlow()

    internal val _evilTwinSavePcap =
        MutableStateFlow(preferences.getBoolean(PREF_EVIL_TWIN_SAVE_PCAP, false))
    val evilTwinSavePcap: StateFlow<Boolean> = _evilTwinSavePcap.asStateFlow()

    internal val _remoteAutoOpenWifiSettings = MutableStateFlow(
        preferences.getBoolean(PREF_REMOTE_AUTO_OPEN_WIFI_SETTINGS, false),
    )
    val remoteAutoOpenWifiSettings: StateFlow<Boolean> =
        _remoteAutoOpenWifiSettings.asStateFlow()

    internal val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()
    internal val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val terminalState: StateFlow<TerminalConnectionState> get() = terminalManager.state
    val terminalSessions get() = terminalManager.sessions
    val terminalSettings: StateFlow<TerminalUiSettings> get() = terminalManager.settings
    val terminalHasPrivateKey: StateFlow<Boolean> get() = terminalManager.hasPrivateKey
    val terminalKeyInfo: StateFlow<TerminalKeyInfo?> get() = terminalManager.keyInfo
    fun savedTerminalHost(): String = terminalManager.savedHost()
    fun savedTerminalPort(): Int = terminalManager.savedPort()
    fun savedTerminalUsername(): String = terminalManager.termuxSshUsername()
    fun savedTerminalConfig(): TerminalConfig? = terminalManager.savedConnectionConfig()
    fun updateTerminalSettings(settings: TerminalUiSettings) = terminalManager.updateSettings(settings)
    fun importTerminalPrivateKey(uri: Uri, passphrase: String) =
        terminalManager.importPrivateKey(uri = uri, publicKeyUri = null, passphrase = passphrase)
    fun importTerminalPrivateKeyFromRoot(onResult: (Boolean, String) -> Unit) {
        val rootUri = _exportDirectory.value
        if (rootUri == null) {
            onResult(false, "Select the NRSuite root directory first in Settings.")
            return
        }
        scope.launch(Dispatchers.IO) {
            val file = runCatching {
                val root = DocumentFile.fromTreeUri(app, rootUri)
                root?.findFile("nrsuite_ssh_key")
                    ?: root?.findFile("nrsuite_ssh_key.pem")
                    ?: root?.findFile("nrsuite_ssh_key.txt")
            }.getOrNull()
            if (file == null) {
                withContext(Dispatchers.Main) {
                    onResult(false, "No nrsuite_ssh_key found in the NRSuite root.")
                }
                return@launch
            }
            val root = runCatching { DocumentFile.fromTreeUri(app, rootUri) }.getOrNull()
            val publicFile = root?.findFile("nrsuite_ssh_key.pub")
                ?: root?.findFile("nrsuite_ssh_key.pub.txt")
            withContext(Dispatchers.Main) {
                terminalManager.importPrivateKey(
                    uri = file.uri,
                    publicKeyUri = publicFile?.uri,
                    passphrase = "",
                    deleteAfterImport = true,
                    onResult = onResult,
                )
            }
        }
    }
    fun clearTerminalPrivateKey() = terminalManager.clearPrivateKey()
    fun connectTerminal(config: TerminalConfig) = terminalManager.connect(config)
    fun disconnectTerminal(message: String? = null) = terminalManager.disconnect(message)
    fun forceReconnectTerminal() = terminalManager.forceReconnect()
    fun newTerminalSession() = terminalManager.newSession()
    fun closeTerminalSession(id: Int) = terminalManager.closeSession(id)
    fun setActiveTerminalSession(id: Int) = terminalManager.setActiveSession(id)
    fun isTermuxInstalled(): Boolean = terminalManager.isTermuxInstalled()
    fun clearTerminalPinnedHostKey() = terminalManager.clearPinnedHostKey()
    fun trustChangedTerminalHostKeyAndReconnect() = terminalManager.trustChangedHostKeyAndReconnect()
    fun setTerminalViewUpdateListener(listener: (() -> Unit)?) =
        terminalManager.setTerminalViewUpdateListener(listener)
    fun setTerminalColorScheme(
        palette: IntArray,
        foreground: Int,
        background: Int,
        cursor: Int,
    ) = terminalManager.applyColorScheme(palette, foreground, background, cursor)
    val terminalShortcuts get() = terminalShortcutStore.shortcuts
    val terminalShortcutCategories get() = terminalShortcutStore.categories
    fun upsertTerminalShortcut(shortcut: TerminalShortcut) =
        terminalShortcutStore.upsert(shortcut)
    fun deleteTerminalShortcut(id: Long) = terminalShortcutStore.delete(id)
    fun addTerminalShortcutCategory(name: String) = terminalShortcutStore.addCategory(name)
    fun deleteTerminalShortcutCategory(name: String) = terminalShortcutStore.deleteCategory(name)
    fun renameTerminalShortcutCategory(oldName: String, newName: String) =
        terminalShortcutStore.renameCategory(oldName, newName)
    fun runTerminalShortcutCommand(
        command: String,
        runMode: com.swp81x.nrsuite.core.terminal.TerminalShortcutRunMode,
        execute: Boolean,
    ) = terminalManager.runShortcutCommand(command, runMode, execute)

    internal val _devices = MutableStateFlow<List<UsbSerialDevice>>(emptyList())
    val devices: StateFlow<List<UsbSerialDevice>> = _devices.asStateFlow()

    internal val _usbAttachPrompts = MutableStateFlow<List<UsbAttachPrompt>>(emptyList())
    val usbAttachPrompts: StateFlow<List<UsbAttachPrompt>> = _usbAttachPrompts.asStateFlow()
    internal val usbAttachPromptJobs = mutableMapOf<Int, Job>()
    internal val lastUsbAttachPromptAtByDevice = mutableMapOf<Int, Long>()

    internal val _serialMonitorSelected = MutableStateFlow<UsbSerialDevice?>(null)
    val serialMonitorSelected: StateFlow<UsbSerialDevice?> = _serialMonitorSelected.asStateFlow()

    internal val _serialMonitorConnected = MutableStateFlow(false)
    val serialMonitorConnected: StateFlow<Boolean> = _serialMonitorConnected.asStateFlow()

    internal val _serialMonitorConnecting = MutableStateFlow(false)
    val serialMonitorConnecting: StateFlow<Boolean> = _serialMonitorConnecting.asStateFlow()

    internal val _serialMonitorBaud = MutableStateFlow(115200)
    val serialMonitorBaud: StateFlow<Int> = _serialMonitorBaud.asStateFlow()

    internal val _serialMonitorLogLines = MutableStateFlow<List<SerialLogLine>>(emptyList())
    val serialMonitorLogLines: StateFlow<List<SerialLogLine>> = _serialMonitorLogLines.asStateFlow()

    internal val _serialMonitorPartialLine = MutableStateFlow<SerialLogLine?>(null)
    val serialMonitorPartialLine: StateFlow<SerialLogLine?> = _serialMonitorPartialLine.asStateFlow()

    internal val _serialMonitorHexMode = MutableStateFlow(false)
    val serialMonitorHexMode: StateFlow<Boolean> = _serialMonitorHexMode.asStateFlow()

    internal val _serialMonitorShowTimestamps = MutableStateFlow(
        preferences.getBoolean(PREF_SERIAL_MONITOR_SHOW_TIMESTAMPS, false),
    )
    val serialMonitorShowTimestamps: StateFlow<Boolean> =
        _serialMonitorShowTimestamps.asStateFlow()

    internal val _serialMonitorWrapLines = MutableStateFlow(
        preferences.getBoolean(PREF_SERIAL_MONITOR_WRAP_LINES, true),
    )
    val serialMonitorWrapLines: StateFlow<Boolean> = _serialMonitorWrapLines.asStateFlow()

    internal val _serialMonitorFollowOutput = MutableStateFlow(true)
    val serialMonitorFollowOutput: StateFlow<Boolean> =
        _serialMonitorFollowOutput.asStateFlow()

    internal val _serialMonitorTextSizeSp = MutableStateFlow(
        (preferences.all[PREF_SERIAL_MONITOR_TEXT_SIZE_SP] as? Number)
            ?.toFloat()
            ?.coerceIn(10f, 24f)
            ?: 12f,
    )
    val serialMonitorTextSizeSp: StateFlow<Float> =
        _serialMonitorTextSizeSp.asStateFlow()

    internal val _serialMonitorInput = MutableStateFlow("")
    val serialMonitorInput: StateFlow<String> = _serialMonitorInput.asStateFlow()

    internal val _serialMonitorLineEnding = MutableStateFlow("LF")
    val serialMonitorLineEnding: StateFlow<String> = _serialMonitorLineEnding.asStateFlow()

    internal val _serialMonitorBlockingMessage = MutableStateFlow<String?>(null)
    val serialMonitorBlockingMessage: StateFlow<String?> = _serialMonitorBlockingMessage.asStateFlow()

    internal val _serialMonitorError = MutableStateFlow<String?>(null)
    val serialMonitorError: StateFlow<String?> = _serialMonitorError.asStateFlow()

    internal var serialMonitorTransport: UsbSerialTransport? = null
    internal var serialMonitorReadJob: Job? = null
    internal val serialMonitorOperationMutex = Mutex()
    internal var serialMonitorPermissionDeviceId: Int? = null
    internal val serialMonitorLineAccumulator = SerialLineAccumulator()
    internal val serialMonitorLogLock = Any()
    internal var serialMonitorPartialTimestamp: String? = null
    internal var firmwarePermissionDeviceId: Int? = null

    internal val _connectionState =
        MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    /** Per-device connection states, keyed by [deviceFingerprintImpl]. */
    internal val _deviceConnectionStates = MutableStateFlow<Map<String, ConnectionState>>(emptyMap())
    val deviceConnectionStates: StateFlow<Map<String, ConnectionState>> =
        _deviceConnectionStates.asStateFlow()

    /** Device IDs with a USB permission dialog currently in flight. */
    internal val _pendingPermissionRequests = MutableStateFlow<Set<Int>>(emptySet())
    val pendingPermissionRequests: StateFlow<Set<Int>> = _pendingPermissionRequests.asStateFlow()

    internal val _unacknowledgedDevices = MutableStateFlow<Set<Int>>(emptySet())
    val unacknowledgedDevices: StateFlow<Set<Int>> = _unacknowledgedDevices.asStateFlow()

    /** Device fingerprints currently being gracefully stopped/closed. */
    internal val _disconnectingFingerprints = MutableStateFlow<Set<String>>(emptySet())
    val disconnectingFingerprints: StateFlow<Set<String>> = _disconnectingFingerprints.asStateFlow()

    /** Primary session fingerprint for legacy single-device feature screens. */
    internal val _primaryFingerprint = MutableStateFlow<String?>(null)
    val primaryFingerprint: StateFlow<String?> = _primaryFingerprint.asStateFlow()

    /** Stable identity of the connected Wi-Fi device used for state handoff. */
    internal var lastWifiDeviceIdentity: String? = null

    /** Last channel capability set reported by that device. */
    internal var lastWifiAllowedChannels: List<Int>? = null

    /** Increments when the primary device or its Wi-Fi capabilities change. */
    internal val _wifiDeviceRevision = MutableStateFlow(0)
    val wifiDeviceRevision: StateFlow<Int> = _wifiDeviceRevision.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    internal val _firmwareFlashUri = MutableStateFlow<Uri?>(null)
    val firmwareFlashUri: StateFlow<Uri?> = _firmwareFlashUri.asStateFlow()

    internal val _firmwareFlashName = MutableStateFlow<String?>(null)
    val firmwareFlashName: StateFlow<String?> = _firmwareFlashName.asStateFlow()

    internal val _firmwareFlashSize = MutableStateFlow(0L)
    val firmwareFlashSize: StateFlow<Long> = _firmwareFlashSize.asStateFlow()

    internal val _firmwareExpectedSha256 = MutableStateFlow<String?>(null)
    val firmwareExpectedSha256: StateFlow<String?> =
        _firmwareExpectedSha256.asStateFlow()

    internal val _firmwareFlashing = MutableStateFlow(false)
    val firmwareFlashing: StateFlow<Boolean> = _firmwareFlashing.asStateFlow()

    internal val _firmwareFlashProgress = MutableStateFlow(0)
    val firmwareFlashProgress: StateFlow<Int> = _firmwareFlashProgress.asStateFlow()

    internal val _firmwareFlashStatus = MutableStateFlow<String?>(null)
    val firmwareFlashStatus: StateFlow<String?> = _firmwareFlashStatus.asStateFlow()

    internal val _firmwareFlashDeviceState =
        MutableStateFlow<FirmwareFlashDeviceState?>(null)
    val firmwareFlashDeviceState:
        StateFlow<FirmwareFlashDeviceState?> =
        _firmwareFlashDeviceState.asStateFlow()

    internal var lastFirmwareNotificationUpdateMs = 0L
    internal var lastFirmwareNotificationProgress = -1

    internal val _firmwareTargetDevice = MutableStateFlow<UsbSerialDevice?>(null)
    val firmwareTargetDevice: StateFlow<UsbSerialDevice?> = _firmwareTargetDevice.asStateFlow()

    internal val _firmwareTargetChip = MutableStateFlow<String?>(null)
    val firmwareTargetChip: StateFlow<String?> = _firmwareTargetChip.asStateFlow()

    internal val _firmwareTargetFirmwareVersion = MutableStateFlow<String?>(null)
    val firmwareTargetFirmwareVersion: StateFlow<String?> =
        _firmwareTargetFirmwareVersion.asStateFlow()

    internal val _firmwareTargetFlashSize = MutableStateFlow<Long?>(null)
    val firmwareTargetFlashSize: StateFlow<Long?> = _firmwareTargetFlashSize.asStateFlow()

    internal val _firmwareCustomOffsetMode = MutableStateFlow(false)
    val firmwareCustomOffsetMode: StateFlow<Boolean> =
        _firmwareCustomOffsetMode.asStateFlow()

    internal val _firmwareCustomOffset = MutableStateFlow<Long?>(null)
    val firmwareCustomOffset: StateFlow<Long?> = _firmwareCustomOffset.asStateFlow()

    internal val firmwareTargetChipHints = mutableMapOf<Int, String>()

    internal val _badUsbTargetDevice = MutableStateFlow<UsbSerialDevice?>(null)
    val badUsbTargetDevice: StateFlow<UsbSerialDevice?> = _badUsbTargetDevice.asStateFlow()

    private val _recentModuleIds = MutableStateFlow(
        runCatching {
            preferences.getString(PREF_RECENT_MODULES, "")
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?: emptyList()
        }.getOrDefault(emptyList())
    )
    val recentModuleIds: StateFlow<List<String>> = _recentModuleIds.asStateFlow()

    private val _events = MutableStateFlow<List<JSONObject>>(emptyList())
    val events: StateFlow<List<JSONObject>> = _events.asStateFlow()

    internal val _autoUpdateCheck = MutableStateFlow(
        preferences.getBoolean(PREF_AUTO_UPDATE_CHECK, true),
    )
    val autoUpdateCheck: StateFlow<Boolean> = _autoUpdateCheck.asStateFlow()

    internal val _excludeBetaReleases = MutableStateFlow(
        preferences.getBoolean(PREF_EXCLUDE_BETA_RELEASES, DEFAULT_EXCLUDE_BETA_RELEASES),
    )
    val excludeBetaReleases: StateFlow<Boolean> = _excludeBetaReleases.asStateFlow()

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<NrThemeMode> = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(loadAccentColor())
    val accentColor: StateFlow<NrAccentColor> = _accentColor.asStateFlow()

    private val _firmwareOnboardingDismissed = MutableStateFlow(
        preferences.getBoolean(PREF_FIRMWARE_ONBOARDING_DISMISSED, false),
    )
    val firmwareOnboardingDismissed: StateFlow<Boolean> =
        _firmwareOnboardingDismissed.asStateFlow()

    internal val _appUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val appUpdate: StateFlow<AppUpdateInfo?> = _appUpdate.asStateFlow()

    internal val _appUpdateDownload =
        MutableStateFlow<AppUpdateDownloadState>(AppUpdateDownloadState.Idle)
    val appUpdateDownload: StateFlow<AppUpdateDownloadState> =
        _appUpdateDownload.asStateFlow()

    internal val _firmwareUpdate = MutableStateFlow<FirmwareUpdateInfo?>(null)
    val firmwareUpdate: StateFlow<FirmwareUpdateInfo?> = _firmwareUpdate.asStateFlow()

    internal val _firmwareReleases = MutableStateFlow<List<ReleaseInfo>>(emptyList())
    val firmwareReleases: StateFlow<List<ReleaseInfo>> = _firmwareReleases.asStateFlow()

    internal val _firmwareAssetDownload =
        MutableStateFlow<FirmwareAssetDownloadState>(FirmwareAssetDownloadState.Idle)
    val firmwareAssetDownload: StateFlow<FirmwareAssetDownloadState> =
        _firmwareAssetDownload.asStateFlow()

    internal var downloadedFirmwarePath: String? = null

    internal val _firmwareManualRecovery = MutableStateFlow(false)
    val firmwareManualRecovery: StateFlow<Boolean> = _firmwareManualRecovery.asStateFlow()

    internal var manualRecoveryTargetChip: String? = null

    internal val _updateCheckInProgress = MutableStateFlow(false)
    val updateCheckInProgress: StateFlow<Boolean> = _updateCheckInProgress.asStateFlow()

    internal val _updateError = MutableStateFlow<String?>(null)
    val updateError: StateFlow<String?> = _updateError.asStateFlow()

    internal val _networks = MutableStateFlow<List<JSONObject>>(emptyList())
    val networks: StateFlow<List<JSONObject>> = _networks.asStateFlow()

    internal val _targetNetworks = MutableStateFlow<List<JSONObject>>(emptyList())
    val targetNetworks: StateFlow<List<JSONObject>> = _targetNetworks.asStateFlow()

    internal val _channelAnalyzerNetworks = MutableStateFlow<List<JSONObject>>(emptyList())
    val channelAnalyzerNetworks: StateFlow<List<JSONObject>> = _channelAnalyzerNetworks.asStateFlow()

    @Volatile
    internal var wifiScanDestination: WifiScanDestination? = null

    internal val _wifiBand = MutableStateFlow(WifiBand.AUTO)
    val wifiBand: StateFlow<WifiBand> = _wifiBand.asStateFlow()

    internal val _ouiRules = MutableStateFlow<List<OuiRule>>(emptyList())
    val ouiRules: StateFlow<List<OuiRule>> = _ouiRules.asStateFlow()

    internal val ouiDatabaseRepository = OuiDatabaseRepository(
        com.swp81x.nrsuite.core.download.NrSuiteDownloadManager.destinationFile(
            app,
            "oui/oui.csv",
        ),
    )
    val ouiDatabaseStatus: StateFlow<OuiDatabaseStatus> = ouiDatabaseRepository.status
    val ouiDatabaseDownloadProgress: StateFlow<Float?> = ouiDatabaseRepository.progress

    internal val bssidGeolocationHistoryStore =
        BssidGeolocationHistoryStore(File(app.filesDir, "geo"))
    internal val _macLookupResult = MutableStateFlow<MacLookupResult?>(null)
    val macLookupResult: StateFlow<MacLookupResult?> = _macLookupResult.asStateFlow()
    internal val _bssidGeolocationState =
        MutableStateFlow<BssidGeolocationState>(BssidGeolocationState.Idle)
    val bssidGeolocationState: StateFlow<BssidGeolocationState> =
        _bssidGeolocationState.asStateFlow()
    internal val _bssidGeolocationHistory =
        MutableStateFlow<List<BssidGeolocationHistoryEntry>>(emptyList())
    val bssidGeolocationHistory: StateFlow<List<BssidGeolocationHistoryEntry>> =
        _bssidGeolocationHistory.asStateFlow()
    internal val _bssidNearbyState =
        MutableStateFlow<BssidNearbyState>(BssidNearbyState.Idle)
    val bssidNearbyState: StateFlow<BssidNearbyState> = _bssidNearbyState.asStateFlow()
    internal val bssidNearbyCache =
        mutableMapOf<String, List<BssidNearbyAccessPoint>>()

    internal val irRemoteIndexStore = IrRemoteIndexStore(File(app.filesDir, "ir"))
    internal val irPhoneTransmitter = IrPhoneTransmitter(app)
    internal val _irRemotes = MutableStateFlow<List<IrRemoteSummary>>(emptyList())
    val irRemotes: StateFlow<List<IrRemoteSummary>> = _irRemotes.asStateFlow()
    internal val _irSelectedRemote = MutableStateFlow<IrRemote?>(null)
    val irSelectedRemote: StateFlow<IrRemote?> = _irSelectedRemote.asStateFlow()
    internal val _irLoadingRemote = MutableStateFlow(false)
    val irLoadingRemote: StateFlow<Boolean> = _irLoadingRemote.asStateFlow()
    internal val _irImporting = MutableStateFlow(false)
    val irImporting: StateFlow<Boolean> = _irImporting.asStateFlow()
    internal val _irScanProgress = MutableStateFlow<IrScanProgress?>(null)
    val irScanProgress: StateFlow<IrScanProgress?> = _irScanProgress.asStateFlow()
    internal val _irTransmitting = MutableStateFlow(false)
    val irTransmitting: StateFlow<Boolean> = _irTransmitting.asStateFlow()
    internal val _irCapabilities = MutableStateFlow(IrPhoneCapabilities())
    val irCapabilities: StateFlow<IrPhoneCapabilities> = _irCapabilities.asStateFlow()
    internal val _irStatusMessage = MutableStateFlow<String?>(null)
    val irStatusMessage: StateFlow<String?> = _irStatusMessage.asStateFlow()
    internal val _irErrorMessage = MutableStateFlow<String?>(null)
    val irErrorMessage: StateFlow<String?> = _irErrorMessage.asStateFlow()
    internal val _irTransmitBackend = MutableStateFlow(IrTransmitBackend.AUTO)
    val irTransmitBackend: StateFlow<IrTransmitBackend> = _irTransmitBackend.asStateFlow()
    internal val _irLoopMode = MutableStateFlow(false)
    val irLoopMode: StateFlow<Boolean> = _irLoopMode.asStateFlow()
    internal val _irActiveLoopSignalIds = MutableStateFlow<List<String>>(emptyList())
    val irActiveLoopSignalIds: StateFlow<List<String>> = _irActiveLoopSignalIds.asStateFlow()
    internal val _irLoopIntervalMs = MutableStateFlow(250)
    val irLoopIntervalMs: StateFlow<Int> = _irLoopIntervalMs.asStateFlow()
    internal val _irPendingCapture = MutableStateFlow<IrReceivedSignal?>(null)
    val irPendingCapture: StateFlow<IrReceivedSignal?> = _irPendingCapture.asStateFlow()
    internal val _irLearnedButtons = MutableStateFlow<List<IrLearnedButton>>(emptyList())
    val irLearnedButtons: StateFlow<List<IrLearnedButton>> = _irLearnedButtons.asStateFlow()
    internal val _irNextButtonNumber = MutableStateFlow(1)
    val irNextButtonNumber: StateFlow<Int> = _irNextButtonNumber.asStateFlow()
    internal val _irJammerState = MutableStateFlow(IrJammerUiState())
    val irJammerState: StateFlow<IrJammerUiState> = _irJammerState.asStateFlow()
    internal val _irSavingReceivedRemote = MutableStateFlow(false)
    val irSavingReceivedRemote: StateFlow<Boolean> = _irSavingReceivedRemote.asStateFlow()
    internal val _irSavingEsp32Pins = MutableStateFlow(false)
    val irSavingEsp32Pins: StateFlow<Boolean> = _irSavingEsp32Pins.asStateFlow()
    internal val _irGpioConfigTarget = MutableStateFlow(IrGpioConfigTarget.USB)
    val irGpioConfigTarget: StateFlow<IrGpioConfigTarget> = _irGpioConfigTarget.asStateFlow()
    internal val _irRemoteGpioStatus = MutableStateFlow<IrGpioStatusSnapshot?>(null)
    val irRemoteGpioStatus: StateFlow<IrGpioStatusSnapshot?> = _irRemoteGpioStatus.asStateFlow()
    internal val _irFinderCategory = MutableStateFlow("")
    val irFinderCategory: StateFlow<String> = _irFinderCategory.asStateFlow()
    internal val _irFinderBrand = MutableStateFlow("All brands")
    val irFinderBrand: StateFlow<String> = _irFinderBrand.asStateFlow()
    internal var lastIrCapturePattern: List<Int>? = null
    internal var lastIrCaptureAtMs: Long = 0L
    internal val _irSearchState = MutableStateFlow(IrSearchUiState())
    val irSearchState: StateFlow<IrSearchUiState> = _irSearchState.asStateFlow()
    internal val _irCommonButtonsState = MutableStateFlow(IrCommonButtonsState())
    val irCommonButtonsState: StateFlow<IrCommonButtonsState> =
        _irCommonButtonsState.asStateFlow()
    internal val irCommonButtonCache = mutableMapOf<String, List<IrCommonButton>>()
    internal val irDatabaseMetadataStore = IrDatabaseMetadataStore(File(app.filesDir, "ir"))
    internal val irDatabaseDownloader = IrDatabaseDownloader(File(app.cacheDir, "ir_database"))
    internal val irZipExtractor = IrZipExtractor(app.contentResolver)
    internal val _irDatabaseState = MutableStateFlow(IrDatabaseUiState())
    val irDatabaseState: StateFlow<IrDatabaseUiState> = _irDatabaseState.asStateFlow()
    internal val _irDatabaseMetadata = MutableStateFlow<IrDatabaseMetadata?>(null)
    val irDatabaseMetadata: StateFlow<IrDatabaseMetadata?> =
        _irDatabaseMetadata.asStateFlow()
    internal val _irDatabasePresent = MutableStateFlow(false)
    val irDatabasePresent: StateFlow<Boolean> = _irDatabasePresent.asStateFlow()
    internal var irTransmitJob: Job? = null
    internal var irSearchJob: Job? = null
    internal var irDatabaseJob: Job? = null
    internal var irScanJob: Job? = null
    internal var irJammerJob: Job? = null
    internal var lastIrSearchNotificationState: IrSearchRunState = IrSearchRunState.IDLE

    internal val _ledStatus = MutableStateFlow(LedStatus())
    val ledStatus: StateFlow<LedStatus> = _ledStatus.asStateFlow()
    internal val _ledBusy = MutableStateFlow(false)
    val ledBusy: StateFlow<Boolean> = _ledBusy.asStateFlow()
    internal val _ledMessage = MutableStateFlow<String?>(null)
    val ledMessage: StateFlow<String?> = _ledMessage.asStateFlow()
    internal val _ledMessageError = MutableStateFlow(false)
    val ledMessageError: StateFlow<Boolean> = _ledMessageError.asStateFlow()
    internal val _ledTargets = MutableStateFlow<List<LedTargetOption>>(emptyList())
    val ledTargets: StateFlow<List<LedTargetOption>> = _ledTargets.asStateFlow()
    internal val _ledSelectedTargetId = MutableStateFlow<String?>(null)
    val ledSelectedTargetId: StateFlow<String?> = _ledSelectedTargetId.asStateFlow()
    internal var ledApplyJob: Job? = null
    internal var ledRequestSerial = 0L
    internal val ledCommandMutex = Mutex()
    internal val ledStatusCache = ConcurrentHashMap<String, LedStatus>()

    internal val _requiresOuiDatabase = MutableStateFlow(false)
    val requiresOuiDatabase: StateFlow<Boolean> = _requiresOuiDatabase.asStateFlow()

    internal val _rogueApRunning = MutableStateFlow(false)
    val rogueApRunning: StateFlow<Boolean> = _rogueApRunning.asStateFlow()

    internal val _rogueApScanning = MutableStateFlow(false)
    val rogueApScanning: StateFlow<Boolean> = _rogueApScanning.asStateFlow()

    internal val _rogueApAlerts = MutableStateFlow<List<RogueApAlert>>(emptyList())
    val rogueApAlerts: StateFlow<List<RogueApAlert>> = _rogueApAlerts.asStateFlow()

    internal val _rogueApNearby = MutableStateFlow<List<NearbyAp>>(emptyList())
    val rogueApNearby: StateFlow<List<NearbyAp>> = _rogueApNearby.asStateFlow()

    internal val _clientPresenceRunning = MutableStateFlow(false)
    val clientPresenceRunning: StateFlow<Boolean> = _clientPresenceRunning.asStateFlow()

    internal val _probeMonitorRunning = MutableStateFlow(false)
    val probeMonitorRunning: StateFlow<Boolean> = _probeMonitorRunning.asStateFlow()
    internal val _probeMonitorFixed = MutableStateFlow(false)
    val probeMonitorFixed: StateFlow<Boolean> = _probeMonitorFixed.asStateFlow()
    internal val _probeMonitorChannel = MutableStateFlow(6)
    val probeMonitorChannel: StateFlow<Int> = _probeMonitorChannel.asStateFlow()
    internal val _probeMonitorEntries = MutableStateFlow<List<ProbeObservation>>(emptyList())
    val probeMonitorEntries: StateFlow<List<ProbeObservation>> = _probeMonitorEntries.asStateFlow()
    internal val _probeMonitorFrameCount = MutableStateFlow(0L)
    val probeMonitorFrameCount: StateFlow<Long> = _probeMonitorFrameCount.asStateFlow()

    internal val _clientPresenceMode = MutableStateFlow(ClientPresenceMode.PASSIVE)
    val clientPresenceMode: StateFlow<ClientPresenceMode> = _clientPresenceMode.asStateFlow()

    internal val _clientPresenceFixed = MutableStateFlow(true)
    val clientPresenceFixed: StateFlow<Boolean> = _clientPresenceFixed.asStateFlow()

    internal val _clientPresenceChannel = MutableStateFlow(6)
    val clientPresenceChannel: StateFlow<Int> = _clientPresenceChannel.asStateFlow()

    internal val _clientPresenceTargetBssid = MutableStateFlow("")
    val clientPresenceTargetBssid: StateFlow<String> = _clientPresenceTargetBssid.asStateFlow()

    internal val _clientPresenceClients = MutableStateFlow<List<ClientObservation>>(emptyList())
    val clientPresenceClients: StateFlow<List<ClientObservation>> = _clientPresenceClients.asStateFlow()

    internal val _clientPresenceFrameCount = MutableStateFlow(0L)
    val clientPresenceFrameCount: StateFlow<Long> = _clientPresenceFrameCount.asStateFlow()

    internal val _clientPresenceLastTriggerAt = MutableStateFlow<String?>(null)
    val clientPresenceLastTriggerAt: StateFlow<String?> = _clientPresenceLastTriggerAt.asStateFlow()

    internal var clientPresenceSavedChannel = 6
    internal var clientPresenceSavedTarget = ""

    internal val _hiddenApRunning = MutableStateFlow(false)
    val hiddenApRunning: StateFlow<Boolean> = _hiddenApRunning.asStateFlow()

    internal val _hiddenApStarting = MutableStateFlow(false)
    val hiddenApStarting: StateFlow<Boolean> = _hiddenApStarting.asStateFlow()

    internal val _hiddenApFixed = MutableStateFlow(true)
    val hiddenApFixed: StateFlow<Boolean> = _hiddenApFixed.asStateFlow()

    internal val _hiddenApChannel = MutableStateFlow(6)
    val hiddenApChannel: StateFlow<Int> = _hiddenApChannel.asStateFlow()

    internal val _hiddenApCurrentHopChannel = MutableStateFlow<Int?>(null)
    val hiddenApCurrentHopChannel: StateFlow<Int?> = _hiddenApCurrentHopChannel.asStateFlow()

    internal val _hiddenApObservations = MutableStateFlow<List<HiddenApObservation>>(emptyList())
    val hiddenApObservations: StateFlow<List<HiddenApObservation>> = _hiddenApObservations.asStateFlow()

    internal val _hiddenApCandidates = MutableStateFlow<List<HiddenSsidCandidate>>(emptyList())
    val hiddenApCandidates: StateFlow<List<HiddenSsidCandidate>> = _hiddenApCandidates.asStateFlow()

    internal val _hiddenApEventCount = MutableStateFlow(0L)
    val hiddenApEventCount: StateFlow<Long> = _hiddenApEventCount.asStateFlow()

    internal val _hiddenApDeauthEnabled = MutableStateFlow(false)
    val hiddenApDeauthEnabled: StateFlow<Boolean> = _hiddenApDeauthEnabled.asStateFlow()

    /** BSSID -> SSID learned by the Hidden AP Revealer. */
    internal val resolvedHiddenSsidByBssid = mutableMapOf<String, String>()

    internal var hiddenApSavedChannel = 6

    internal val _rogueApLastScanAt = MutableStateFlow<String?>(null)
    val rogueApLastScanAt: StateFlow<String?> = _rogueApLastScanAt.asStateFlow()

    internal var rogueApScanJob: Job? = null

    internal val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    internal val wifiScanEventsReceived = java.util.concurrent.atomic.AtomicInteger(0)
    internal val wpsLockEventsReceived = java.util.concurrent.atomic.AtomicInteger(0)

    internal val _sniffing = MutableStateFlow(false)
    val sniffing: StateFlow<Boolean> = _sniffing.asStateFlow()

    internal val _usbCaptureMode = MutableStateFlow(UsbCaptureMode.NONE)
    val usbCaptureMode: StateFlow<UsbCaptureMode> = _usbCaptureMode.asStateFlow()

    internal val _sniffPacketCount = MutableStateFlow(0L)
    val sniffPacketCount: StateFlow<Long> = _sniffPacketCount.asStateFlow()

    internal val _sniffCaptureBytes = MutableStateFlow(0L)
    val sniffCaptureBytes: StateFlow<Long> = _sniffCaptureBytes.asStateFlow()

    internal val _sniffHandshake = MutableStateFlow(EapolHandshake())
    val sniffHandshake: StateFlow<EapolHandshake> = _sniffHandshake.asStateFlow()
    internal val _sniffWpaHandshake = MutableStateFlow<WpaHandshake?>(null)
    internal val _pmkidCaptureState = MutableStateFlow(PmkidCaptureUiState())
    val pmkidCaptureState: StateFlow<PmkidCaptureUiState> = _pmkidCaptureState.asStateFlow()
    internal val _autoPmkidState = MutableStateFlow(AutoPmkidUiState())
    val autoPmkidState: StateFlow<AutoPmkidUiState> = _autoPmkidState.asStateFlow()

    /** Auto Audit uses the handshake captured by its own handshake stage for
     * Evil Twin password validation instead of relying on the portal's
     * independent and sometimes incomplete capture. */
    internal var wifiAutoAuditValidationHandshake: WpaHandshake? = null

    internal val _capturePath = MutableStateFlow<String?>(null)
    val capturePath: StateFlow<String?> = _capturePath.asStateFlow()
    internal val _captureDocumentUri = MutableStateFlow<Uri?>(null)

    internal val _beaconRunning = MutableStateFlow(false)
    val beaconRunning: StateFlow<Boolean> = _beaconRunning.asStateFlow()

    internal val _beaconSent = MutableStateFlow(0)
    val beaconSent: StateFlow<Int> = _beaconSent.asStateFlow()

    internal val _beaconSsidCount = MutableStateFlow(0)
    val beaconSsidCount: StateFlow<Int> = _beaconSsidCount.asStateFlow()

    internal val _beaconChannel = MutableStateFlow(0)
    val beaconChannel: StateFlow<Int> = _beaconChannel.asStateFlow()

    internal val _beaconListMap = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val beaconListMap: StateFlow<Map<String, List<String>>> = _beaconListMap.asStateFlow()

    internal var beaconStatusJob: Job? = null
    internal var wpsTargetScanJob: Job? = null
    internal var deauthMultiJob: Job? = null
    internal var deauthNativeMultiActive = false

    internal val _deauthRunning = MutableStateFlow(false)
    val deauthRunning: StateFlow<Boolean> = _deauthRunning.asStateFlow()

    internal val _deauthSent = MutableStateFlow(0)
    val deauthSent: StateFlow<Int> = _deauthSent.asStateFlow()

    internal val _deauthFailed = MutableStateFlow(0)
    val deauthFailed: StateFlow<Int> = _deauthFailed.asStateFlow()

    internal val _deauthElapsedMs = MutableStateFlow(0L)
    val deauthElapsedMs: StateFlow<Long> = _deauthElapsedMs.asStateFlow()

    internal val _deauthPps = MutableStateFlow(0.0)
    val deauthPps: StateFlow<Double> = _deauthPps.asStateFlow()

    internal val _deauthTarget = MutableStateFlow("")
    val deauthTarget: StateFlow<String> = _deauthTarget.asStateFlow()

    internal val _deauthChannel = MutableStateFlow(0)
    val deauthChannel: StateFlow<Int> = _deauthChannel.asStateFlow()

    internal val _deauthDetectorRunning = MutableStateFlow(false)
    val deauthDetectorRunning: StateFlow<Boolean> = _deauthDetectorRunning.asStateFlow()

    internal val _deauthDetectorChannel = MutableStateFlow(6)
    val deauthDetectorChannel: StateFlow<Int> = _deauthDetectorChannel.asStateFlow()

    internal val _deauthDetectorActiveAlert = MutableStateFlow<DeauthAlert?>(null)
    val deauthDetectorActiveAlert: StateFlow<DeauthAlert?> = _deauthDetectorActiveAlert.asStateFlow()

    internal val _deauthDetectorFeed = MutableStateFlow<List<DeauthFeedEntry>>(emptyList())
    val deauthDetectorFeed: StateFlow<List<DeauthFeedEntry>> = _deauthDetectorFeed.asStateFlow()

    internal val _deauthDetectorFeedFilter = MutableStateFlow(DeauthFeedFilter.ALL)
    val deauthDetectorFeedFilter: StateFlow<DeauthFeedFilter> = _deauthDetectorFeedFilter.asStateFlow()

    internal val _deauthDetectorChannelMode = MutableStateFlow(DeauthChannelMode.TARGETED)
    val deauthDetectorChannelMode: StateFlow<DeauthChannelMode> = _deauthDetectorChannelMode.asStateFlow()

    internal val _deauthDetectorHopIntervalMs = MutableStateFlow(300)
    val deauthDetectorHopIntervalMs: StateFlow<Int> = _deauthDetectorHopIntervalMs.asStateFlow()

    internal val _deauthDetectorCurrentHopChannel = MutableStateFlow<Int?>(null)
    val deauthDetectorCurrentHopChannel: StateFlow<Int?> = _deauthDetectorCurrentHopChannel.asStateFlow()

    internal val _deauthDetectorFramesPerSecond = MutableStateFlow(0)
    val deauthDetectorFramesPerSecond: StateFlow<Int> = _deauthDetectorFramesPerSecond.asStateFlow()

    internal val _deauthDetectorTotalFrames = MutableStateFlow(0)
    val deauthDetectorTotalFrames: StateFlow<Int> = _deauthDetectorTotalFrames.asStateFlow()

    internal val _deauthDetectorUniqueSourceCount = MutableStateFlow(0)
    val deauthDetectorUniqueSourceCount: StateFlow<Int> = _deauthDetectorUniqueSourceCount.asStateFlow()

    internal val _deauthDetectorTargets = MutableStateFlow<List<NetworkTarget>>(emptyList())
    val deauthDetectorTargets: StateFlow<List<NetworkTarget>> = _deauthDetectorTargets.asStateFlow()

    internal val _deauthDetectorSelectedTarget = MutableStateFlow<NetworkTarget?>(null)
    val deauthDetectorSelectedTarget: StateFlow<NetworkTarget?> = _deauthDetectorSelectedTarget.asStateFlow()

    internal val deauthDetectorFrameTimestamps = ArrayDeque<Long>()
    internal val deauthDetectorSources = mutableSetOf<String>()
    internal val deauthDetectorWindowTargets = ArrayDeque<String>()
    internal val deauthDetectorWindowReasons = ArrayDeque<Int>()
    internal val deauthDetectorWindowSources = ArrayDeque<String>()
    internal val deauthDetectorSourceLatestRssi = mutableMapOf<String, Int>()
    internal var deauthDetectorAlertStartedAtMs: Long? = null
    internal var deauthDetectorLastEventAtMs: Long = 0L
    internal var deauthAlertClearJob: Job? = null
    internal var deauthFpsResetJob: Job? = null

    internal val _portalRunning = MutableStateFlow(false)
    val portalRunning: StateFlow<Boolean> = _portalRunning.asStateFlow()

    internal val _portalStarting = MutableStateFlow(false)
    val portalStarting: StateFlow<Boolean> = _portalStarting.asStateFlow()

    internal val _portalStopping = MutableStateFlow(false)
    val portalStopping: StateFlow<Boolean> = _portalStopping.asStateFlow()

    internal val _portalCaptureActive = MutableStateFlow(false)
    val portalCaptureActive: StateFlow<Boolean> = _portalCaptureActive.asStateFlow()

    internal val _portalHtmlSize = MutableStateFlow(0)
    val portalHtmlSize: StateFlow<Int> = _portalHtmlSize.asStateFlow()

    internal val _portalHtmlComplete = MutableStateFlow(false)
    val portalHtmlComplete: StateFlow<Boolean> = _portalHtmlComplete.asStateFlow()

    internal val _portalHtmlUploading = MutableStateFlow(false)
    val portalHtmlUploading: StateFlow<Boolean> = _portalHtmlUploading.asStateFlow()

    internal val _portalHtmlUploadProgress = MutableStateFlow(0)
    val portalHtmlUploadProgress: StateFlow<Int> = _portalHtmlUploadProgress.asStateFlow()

    internal val _evilTwinHtmlUploading = MutableStateFlow(false)
    val evilTwinHtmlUploading: StateFlow<Boolean> = _evilTwinHtmlUploading.asStateFlow()

    internal val _evilTwinHtmlUploadProgress = MutableStateFlow(0)
    val evilTwinHtmlUploadProgress: StateFlow<Int> = _evilTwinHtmlUploadProgress.asStateFlow()

    internal val _evilTwinHtmlComplete = MutableStateFlow(false)
    val evilTwinHtmlComplete: StateFlow<Boolean> = _evilTwinHtmlComplete.asStateFlow()

    internal val _portalSsid = MutableStateFlow("")
    val portalSsid: StateFlow<String> = _portalSsid.asStateFlow()

    internal val _portalChannel = MutableStateFlow(0)
    val portalChannel: StateFlow<Int> = _portalChannel.asStateFlow()

    internal val networkSettingsStore = NetworkSettingsStore(app)
    internal val networkApiCredentialStore = NetworkApiCredentialStore(app)

    internal val _networkProfiles = MutableStateFlow(
        networkSettingsStore.loadAllForMode(NetworkModeSelection.ACCESS_POINT),
    )
    val networkProfiles: StateFlow<Map<String, NetworkProfile>> = _networkProfiles.asStateFlow()

    internal val _selectedNetworkMode = MutableStateFlow(NetworkModeSelection.ACCESS_POINT)
    val selectedNetworkMode: StateFlow<NetworkModeSelection> = _selectedNetworkMode.asStateFlow()

    internal val _activeNetworkDeviceId = MutableStateFlow(
        networkSettingsStore.selectedDeviceId()
            ?.uppercase()
            ?.takeIf { it in _networkProfiles.value.keys }
            ?: _networkProfiles.value.keys.firstOrNull(),
    )
    val activeNetworkDeviceId: StateFlow<String?> = _activeNetworkDeviceId.asStateFlow()

    internal val _networkModeProfile = MutableStateFlow(
        _activeNetworkDeviceId.value
            ?.let { _networkProfiles.value[it] }
            ?: NetworkProfile(),
    )
    val networkModeProfile: StateFlow<NetworkProfile> = _networkModeProfile.asStateFlow()

    internal val _networkModeStatus = MutableStateFlow(NetworkModeStatus())
    val networkModeStatus: StateFlow<NetworkModeStatus> = _networkModeStatus.asStateFlow()

    internal val _networkModeStarting = MutableStateFlow(false)
    val networkModeStarting: StateFlow<Boolean> = _networkModeStarting.asStateFlow()

    internal val _networkModeStopping = MutableStateFlow(false)
    val networkModeStopping: StateFlow<Boolean> = _networkModeStopping.asStateFlow()

    internal val _remoteDeviceRebooting = MutableStateFlow(false)
    val remoteDeviceRebooting: StateFlow<Boolean> = _remoteDeviceRebooting.asStateFlow()

    internal val _networkApiCheck = MutableStateFlow(NetworkApiCheckResult())
    val networkApiCheck: StateFlow<NetworkApiCheckResult> = _networkApiCheck.asStateFlow()

    internal val _networkAutoChecking = MutableStateFlow(false)
    val networkAutoChecking: StateFlow<Boolean> = _networkAutoChecking.asStateFlow()

    internal val _networkManualChecking = MutableStateFlow(false)
    val networkManualChecking: StateFlow<Boolean> = _networkManualChecking.asStateFlow()

    internal val _networkLastSuccessAtMs = MutableStateFlow(0L)
    val networkLastSuccessAtMs: StateFlow<Long> = _networkLastSuccessAtMs.asStateFlow()

    internal val _networkApiKeyId = MutableStateFlow("")
    val networkApiKeyId: StateFlow<String> = _networkApiKeyId.asStateFlow()

    internal val _networkApiKeyPresent = MutableStateFlow(false)
    val networkApiKeyPresent: StateFlow<Boolean> = _networkApiKeyPresent.asStateFlow()

    internal val _remoteManagementApConnectivity =
        MutableStateFlow(RemoteManagementApConnectivity())
    val remoteManagementApConnectivity: StateFlow<RemoteManagementApConnectivity> =
        _remoteManagementApConnectivity.asStateFlow()

    internal val _remotePortalStatus = MutableStateFlow(RemotePortalStatus())
    val remotePortalStatus: StateFlow<RemotePortalStatus> = _remotePortalStatus.asStateFlow()
    internal val _remotePortalActiveFeature = MutableStateFlow<RemotePortalFeature?>(null)
    internal val remotePortalActiveFeature: StateFlow<RemotePortalFeature?> =
        _remotePortalActiveFeature.asStateFlow()

    internal val _remotePortalBusy = MutableStateFlow(false)
    val remotePortalBusy: StateFlow<Boolean> = _remotePortalBusy.asStateFlow()

    internal val _remoteWifiScan = MutableStateFlow(RemoteWifiScanState())
    val remoteWifiScan: StateFlow<RemoteWifiScanState> = _remoteWifiScan.asStateFlow()

    internal val lanScanHistoryStore = LanScanHistoryStore(
        File(app.filesDir, "NetworkScanner/history.json"),
    )
    internal val _lanScanState = MutableStateFlow(LanScanUiState())
    val lanScanState: StateFlow<LanScanUiState> = _lanScanState.asStateFlow()
    internal var lanScanJob: Job? = null
    internal var lanScanNativeSession: NativeLanScanSession? = null
    internal var lanHostPortScanJob: Job? = null
    internal var lanHostPortScanNativeSession: NativeLanScanSession? = null
    internal var lanHostPortScanGeneration: Long = 0L
    internal var lanHostPingJob: Job? = null
    internal var lanHostPingNativeSession: NativeLanScanSession? = null
    internal var lanHostPingGeneration: Long = 0L

    internal var lanRouteNativeSession: NativeLanRouteSession? = null

    internal val _remoteWifiScanBusy = MutableStateFlow(false)
    val remoteWifiScanBusy: StateFlow<Boolean> = _remoteWifiScanBusy.asStateFlow()
    internal var remoteWifiScanJob: Job? = null
    internal var remoteWifiScanGeneration: Long = 0L
    internal val remoteScanPolicy = RemoteScanPolicy()
    internal val remoteCapturePollingPolicy = RemotePollingPolicy()

    internal val _remoteCaptureOperation =
        MutableStateFlow(RemoteCaptureOperationState())
    val remoteCaptureOperation: StateFlow<RemoteCaptureOperationState> =
        _remoteCaptureOperation.asStateFlow()

    internal val _remoteHandshakeCapture = MutableStateFlow(RemoteHandshakeCaptureStatus())
    val remoteHandshakeCapture: StateFlow<RemoteHandshakeCaptureStatus> =
        _remoteHandshakeCapture.asStateFlow()
    internal val _remoteHandshakeCaptureBusy = MutableStateFlow(false)
    val remoteHandshakeCaptureBusy: StateFlow<Boolean> =
        _remoteHandshakeCaptureBusy.asStateFlow()
    internal val _remoteHandshakeDownloading = MutableStateFlow(false)
    val remoteHandshakeDownloading: StateFlow<Boolean> =
        _remoteHandshakeDownloading.asStateFlow()
    internal val _remoteHandshakeArtifact = MutableStateFlow<RemoteHandshakeArtifact?>(null)
    val remoteHandshakeArtifact: StateFlow<RemoteHandshakeArtifact?> =
        _remoteHandshakeArtifact.asStateFlow()
    internal var remoteHandshakePollJob: Job? = null
    internal var remoteCaptureStartJob: Job? = null
    internal var remoteCaptureStatusRefreshJob: Job? = null
    internal var remoteHandshakeAutoDownloadArmed = false
    internal var expectedRemoteHandshakeSessionId = 0L
    internal var pendingRemoteHandshakeSsid = ""
    internal var pendingRemoteHandshakeBssid = ""
    internal var pendingRemoteHandshakeChannel = 6
    internal var hasPendingRemoteHandshakeTarget = false

    internal val _remoteHtmlTemplateId = MutableStateFlow<String?>(null)
    val remoteHtmlTemplateId: StateFlow<String?> = _remoteHtmlTemplateId.asStateFlow()
    internal val _remoteHtmlTemplateName = MutableStateFlow<String?>(null)
    val remoteHtmlTemplateName: StateFlow<String?> = _remoteHtmlTemplateName.asStateFlow()
    internal val _remoteHtmlTemplateUploading = MutableStateFlow(false)
    val remoteHtmlTemplateUploading: StateFlow<Boolean> = _remoteHtmlTemplateUploading.asStateFlow()
    internal val _remoteHtmlTemplateProgress = MutableStateFlow(0)
    val remoteHtmlTemplateProgress: StateFlow<Int> = _remoteHtmlTemplateProgress.asStateFlow()
    internal val _remoteHtmlTemplateMessage = MutableStateFlow<String?>(null)
    val remoteHtmlTemplateMessage: StateFlow<String?> = _remoteHtmlTemplateMessage.asStateFlow()
    internal val _remoteHtmlTemplateMessageError = MutableStateFlow(false)
    val remoteHtmlTemplateMessageError: StateFlow<Boolean> = _remoteHtmlTemplateMessageError.asStateFlow()
    internal val _remoteHtmlSelectedUri = MutableStateFlow<android.net.Uri?>(null)
    val remoteHtmlSelectedUri: StateFlow<android.net.Uri?> = _remoteHtmlSelectedUri.asStateFlow()
    internal val _remoteHtmlSelectedSize = MutableStateFlow<Long?>(null)
    val remoteHtmlSelectedSize: StateFlow<Long?> = _remoteHtmlSelectedSize.asStateFlow()

    internal val _remotePortalLogs = MutableStateFlow<List<String>>(emptyList())
    val remotePortalLogs: StateFlow<List<String>> = _remotePortalLogs.asStateFlow()

    internal val _remotePortalEvents = MutableStateFlow<List<RemotePortalEventEntry>>(emptyList())
    val remotePortalEvents: StateFlow<List<RemotePortalEventEntry>> = _remotePortalEvents.asStateFlow()

    internal val _remotePortalSubmissions = MutableStateFlow<List<RemotePortalSubmissionEntry>>(emptyList())
    val remotePortalSubmissions: StateFlow<List<RemotePortalSubmissionEntry>> =
        _remotePortalSubmissions.asStateFlow()
    internal var remotePortalLastProcessedSubmissionId = 0L
    internal var remotePortalLastProcessedEventId = 0L
    internal var remotePortalSessionKey = ""
    internal val recentCaptiveEventFingerprints = linkedMapOf<String, Long>()
    internal val captiveEventDedupeLock = Any()

    internal var remoteCaptureSessionId = 0L
    internal var remoteHandshakeDownloadedToken = ""
    internal var remoteCapturePcapFile: File? = null
    internal var remoteCaptureLastHandshakeSignature = ""
    internal var remotePortalSessionActive = false

    internal val _portalMetrics = MutableStateFlow(PortalSessionMetrics())
    val portalMetrics: StateFlow<PortalSessionMetrics> = _portalMetrics.asStateFlow()

    internal val _evilTwinMetrics = MutableStateFlow(PortalSessionMetrics())
    val evilTwinMetrics: StateFlow<PortalSessionMetrics> = _evilTwinMetrics.asStateFlow()

    internal val _portalVisitors = MutableStateFlow<List<PortalVisitor>>(emptyList())
    val portalVisitors: StateFlow<List<PortalVisitor>> = _portalVisitors.asStateFlow()

    internal val _evilTwinVisitors = MutableStateFlow<List<PortalVisitor>>(emptyList())
    val evilTwinVisitors: StateFlow<List<PortalVisitor>> = _evilTwinVisitors.asStateFlow()

    internal val _portalCredentials = MutableStateFlow<List<CapturedCredential>>(emptyList())
    val portalCredentials: StateFlow<List<CapturedCredential>> = _portalCredentials.asStateFlow()

    internal val _htmlTemplates = MutableStateFlow<List<com.swp81x.nrsuite.core.portal.HtmlTemplate>>(emptyList())
    val htmlTemplates: StateFlow<List<com.swp81x.nrsuite.core.portal.HtmlTemplate>> = _htmlTemplates.asStateFlow()
    internal val _htmlTemplateMessage = MutableStateFlow<String?>(null)
    val htmlTemplateMessage: StateFlow<String?> = _htmlTemplateMessage.asStateFlow()
    internal val _htmlTemplateMessageIsError = MutableStateFlow(false)
    val htmlTemplateMessageIsError: StateFlow<Boolean> = _htmlTemplateMessageIsError.asStateFlow()

    internal val _portalHtmlUri = MutableStateFlow<Uri?>(null)
    val portalHtmlUri: StateFlow<Uri?> = _portalHtmlUri.asStateFlow()

    internal val _portalHtmlName = MutableStateFlow<String?>(null)
    val portalHtmlName: StateFlow<String?> = _portalHtmlName.asStateFlow()
    internal val _portalHtmlSelectedSize = MutableStateFlow<Long?>(null)
    val portalHtmlSelectedSize: StateFlow<Long?> = _portalHtmlSelectedSize.asStateFlow()

    internal val _portalMode = MutableStateFlow<String?>(null)
    val portalMode: StateFlow<String?> = _portalMode.asStateFlow()

    internal val _portalEventLog = MutableStateFlow<List<String>>(emptyList())
    val portalEventLog: StateFlow<List<String>> = _portalEventLog.asStateFlow()

    internal val _evilTwinEventLog = MutableStateFlow<List<String>>(emptyList())
    val evilTwinEventLog: StateFlow<List<String>> = _evilTwinEventLog.asStateFlow()

    internal val _evilTwinHtmlUri = MutableStateFlow<Uri?>(null)
    internal val _evilTwinHtmlName = MutableStateFlow<String?>(null)
    val evilTwinHtmlName: StateFlow<String?> = _evilTwinHtmlName.asStateFlow()
    internal val _evilTwinHtmlSelectedSize = MutableStateFlow<Long?>(null)
    val evilTwinHtmlSelectedSize: StateFlow<Long?> = _evilTwinHtmlSelectedSize.asStateFlow()

    internal val _portalHandshake = MutableStateFlow(EapolHandshake())
    val portalHandshake: StateFlow<EapolHandshake> = _portalHandshake.asStateFlow()

    internal val _evilTwinPasswords = MutableStateFlow<List<CapturedPassword>>(emptyList())
    val evilTwinPasswords: StateFlow<List<CapturedPassword>> = _evilTwinPasswords.asStateFlow()

    internal val _portalWpaHandshake = MutableStateFlow(WpaHandshake())
    val portalWpaHandshake: StateFlow<WpaHandshake> = _portalWpaHandshake.asStateFlow()

    internal val _evilTwinResults = MutableStateFlow<List<EvilTwinResult>>(emptyList())
    val evilTwinResults: StateFlow<List<EvilTwinResult>> = _evilTwinResults.asStateFlow()
    internal var wifiAutoAuditEvilTwinCaptureActive = false

    internal val credentialStore = CredentialStore(File(app.filesDir, "Credentials"))
    internal val wpsPinStore = WpsPinStore(File(app.filesDir, "Credentials"))
    internal val htmlTemplateStore = com.swp81x.nrsuite.core.portal.HtmlTemplateStore(app)
    internal val _credentialSessions = MutableStateFlow<List<CredentialSession>>(emptyList())
    val credentialSessions: StateFlow<List<CredentialSession>> = _credentialSessions.asStateFlow()
    internal val credentialLock = Any()
    internal var activeCredentialSession: CredentialSession? = null
    internal val remoteEvilTwinSessionStore =
        RemoteEvilTwinSessionStore(File(app.filesDir, "RemoteEvilTwinSessions"))
    internal val _remoteEvilTwinSessions =
        MutableStateFlow<List<RemoteEvilTwinSession>>(emptyList())
    val remoteEvilTwinSessions: StateFlow<List<RemoteEvilTwinSession>> =
        _remoteEvilTwinSessions.asStateFlow()
    internal val _remoteEvilTwinSessionUiState =
        MutableStateFlow(RemoteEvilTwinSessionUiState())
    val remoteEvilTwinSessionUiState: StateFlow<RemoteEvilTwinSessionUiState> =
        _remoteEvilTwinSessionUiState.asStateFlow()
    internal var activeRemoteEvilTwinSession: RemoteEvilTwinSession? = null
    internal var evilTwinAutoStopIssued = false
    internal var activePortalTargetBssid: String = ""

    internal val _crackerSourceType = MutableStateFlow(CrackerSourceType.SAVED_CAPTURE)
    val crackerSourceType: StateFlow<CrackerSourceType> = _crackerSourceType.asStateFlow()

    internal val _crackerSelectedSession = MutableStateFlow<CredentialSession?>(null)
    val crackerSelectedSession: StateFlow<CredentialSession?> = _crackerSelectedSession.asStateFlow()
    internal val _crackerSelectedCapturedPath = MutableStateFlow<String?>(null)
    val crackerSelectedCapturedPath: StateFlow<String?> = _crackerSelectedCapturedPath.asStateFlow()

    internal val _crackerCustomPcapUri = MutableStateFlow<Uri?>(null)
    val crackerCustomPcapUri: StateFlow<Uri?> = _crackerCustomPcapUri.asStateFlow()
    internal val _crackerCustomPcapName = MutableStateFlow<String?>(null)
    val crackerCustomPcapName: StateFlow<String?> = _crackerCustomPcapName.asStateFlow()

    internal val _crackerImported22000Uri = MutableStateFlow<Uri?>(null)
    val crackerImported22000Uri: StateFlow<Uri?> = _crackerImported22000Uri.asStateFlow()
    internal val _crackerImported22000Name = MutableStateFlow<String?>(null)
    val crackerImported22000Name: StateFlow<String?> = _crackerImported22000Name.asStateFlow()

    internal val _crackerTargets = MutableStateFlow<List<CrackerTargetSnapshot>>(emptyList())
    val crackerTargets: StateFlow<List<CrackerTargetSnapshot>> = _crackerTargets.asStateFlow()
    internal val _crackerTargetsLoading = MutableStateFlow(false)
    val crackerTargetsLoading: StateFlow<Boolean> = _crackerTargetsLoading.asStateFlow()
    internal val _crackerTargetMessage = MutableStateFlow<String?>(null)
    val crackerTargetMessage: StateFlow<String?> = _crackerTargetMessage.asStateFlow()

    internal val _crackerManualMode = MutableStateFlow(false)
    val crackerManualMode: StateFlow<Boolean> = _crackerManualMode.asStateFlow()
    internal val _crackerManualSsid = MutableStateFlow("")
    val crackerManualSsid: StateFlow<String> = _crackerManualSsid.asStateFlow()

    internal val _crackerWordlist = MutableStateFlow<CrackerWordlistOption?>(null)
    val crackerWordlist: StateFlow<CrackerWordlistOption?> = _crackerWordlist.asStateFlow()

    internal val _crackerRunning = MutableStateFlow(false)
    internal val _crackerPaused = MutableStateFlow(false)
    val crackerPaused: StateFlow<Boolean> = _crackerPaused.asStateFlow()
    val crackerRunning: StateFlow<Boolean> = _crackerRunning.asStateFlow()

    internal val _crackerTested = MutableStateFlow(0L)
    val crackerTested: StateFlow<Long> = _crackerTested.asStateFlow()

    internal val _crackerSpeed = MutableStateFlow(0.0)
    val crackerSpeed: StateFlow<Double> = _crackerSpeed.asStateFlow()
    internal val _crackerRecentSpeed = MutableStateFlow(0.0)
    val crackerRecentSpeed: StateFlow<Double> = _crackerRecentSpeed.asStateFlow()
    internal val _crackerWordlistCandidateCount = MutableStateFlow<Long?>(null)
    val crackerWordlistCandidateCount: StateFlow<Long?> =
        _crackerWordlistCandidateCount.asStateFlow()

    internal val _crackerResult = MutableStateFlow<String?>(null)
    val crackerResult: StateFlow<String?> = _crackerResult.asStateFlow()

    internal val _crackerStatus = MutableStateFlow("Select a source, targets, and one wordlist.")
    val crackerStatus: StateFlow<String> = _crackerStatus.asStateFlow()

    internal val _crackerCurrentTargetIndex = MutableStateFlow(0)
    val crackerCurrentTargetIndex: StateFlow<Int> = _crackerCurrentTargetIndex.asStateFlow()
    internal val _crackerSelectedTargetCount = MutableStateFlow(0)
    val crackerSelectedTargetCount: StateFlow<Int> = _crackerSelectedTargetCount.asStateFlow()
    internal val _crackerCurrentTargetSsid = MutableStateFlow("")
    val crackerCurrentTargetSsid: StateFlow<String> = _crackerCurrentTargetSsid.asStateFlow()
    internal val _crackerProgressFraction = MutableStateFlow(0f)
    val crackerProgressFraction: StateFlow<Float> = _crackerProgressFraction.asStateFlow()
    internal val _crackerProgressKnown = MutableStateFlow(false)
    val crackerProgressKnown: StateFlow<Boolean> = _crackerProgressKnown.asStateFlow()
    internal val _crackerEtaSeconds = MutableStateFlow<Long?>(null)
    val crackerEtaSeconds: StateFlow<Long?> = _crackerEtaSeconds.asStateFlow()

    val crackerNativeAvailable: Boolean = NativeWpaCracker.isAvailable
    internal val _crackerBackend = MutableStateFlow(
        WpaCrackerBackend.fromStored(
            preferences.getString(PREF_WPA_CRACKER_BACKEND, null),
        ).let { stored ->
            if (stored == WpaCrackerBackend.NATIVE && !crackerNativeAvailable) {
                WpaCrackerBackend.KOTLIN
            } else {
                stored
            }
        },
    )
    val crackerBackend: StateFlow<WpaCrackerBackend> = _crackerBackend.asStateFlow()

    val crackerAvailableProcessors: Int = WpaCracker.availableProcessors
    val crackerMaxWorkers: Int = WpaCracker.maxWorkerCount
    internal val _crackerWorkers = MutableStateFlow(
        preferences.getInt(
            PREF_WPA_CRACKER_WORKERS,
            WpaCracker.defaultWorkerCount(),
        ).coerceIn(1, crackerMaxWorkers),
    )
    val crackerWorkers: StateFlow<Int> = _crackerWorkers.asStateFlow()

    internal val _crackerBenchmarkRunning = MutableStateFlow(false)
    val crackerBenchmarkRunning: StateFlow<Boolean> = _crackerBenchmarkRunning.asStateFlow()
    internal val _crackerBenchmarkResult = MutableStateFlow<WpaCrackerBenchmarkResult?>(null)
    val crackerBenchmarkResult: StateFlow<WpaCrackerBenchmarkResult?> =
        _crackerBenchmarkResult.asStateFlow()
    internal val _crackerBenchmarkError = MutableStateFlow<String?>(null)
    val crackerBenchmarkError: StateFlow<String?> = _crackerBenchmarkError.asStateFlow()
    internal var crackerBenchmarkJob: Job? = null

    internal val _crackerHandshakeScanRunning = MutableStateFlow(false)
    val crackerHandshakeScanRunning: StateFlow<Boolean> =
        _crackerHandshakeScanRunning.asStateFlow()
    internal val _crackerHandshakeScanMessage = MutableStateFlow<String?>(null)
    val crackerHandshakeScanMessage: StateFlow<String?> =
        _crackerHandshakeScanMessage.asStateFlow()
    internal var lastCrackerHandshakeScanAtMs: Long = 0L

    internal val _wordlistLibraryState = MutableStateFlow(WordlistLibraryUiState())
    val wordlistLibraryState: StateFlow<WordlistLibraryUiState> =
        _wordlistLibraryState.asStateFlow()

    val wordlistGeneratorNativeAvailable: Boolean = NativeWordlistGenerator.isAvailable
    internal val _wordlistGeneratorRunning = MutableStateFlow(false)
    val wordlistGeneratorRunning: StateFlow<Boolean> = _wordlistGeneratorRunning.asStateFlow()
    internal val _wordlistGeneratorState = MutableStateFlow(WordlistGeneratorUiState())
    val wordlistGeneratorState: StateFlow<WordlistGeneratorUiState> =
        _wordlistGeneratorState.asStateFlow()
    internal var wordlistGeneratorJob: Job? = null
    internal var wordlistCountJob: Job? = null
    internal val _wordlistDownloadState = MutableStateFlow(WordlistDownloadUiState())
    val wordlistDownloadState: StateFlow<WordlistDownloadUiState> =
        _wordlistDownloadState.asStateFlow()
    internal var wordlistDownloadJob: Job? = null
    internal val wordlistDownloadMetadataStore =
        WordlistDownloadMetadataStore(File(app.filesDir, "Wordlists"))
    internal val _pcapManagerState = MutableStateFlow(PcapManagerUiState())
    val pcapManagerState: StateFlow<PcapManagerUiState> = _pcapManagerState.asStateFlow()

    internal val _crackerSessions = MutableStateFlow<List<CrackerSessionSnapshot>>(emptyList())
    val crackerSessions: StateFlow<List<CrackerSessionSnapshot>> = _crackerSessions.asStateFlow()
    internal val _crackerActiveSessionId = MutableStateFlow<String?>(null)
    val crackerActiveSessionId: StateFlow<String?> = _crackerActiveSessionId.asStateFlow()

    internal val crackerSessionStore = CrackerSessionStore(File(app.filesDir, "CrackerSessions"))
    internal var crackerLastPcapAnalysis: com.swp81x.nrsuite.core.wpa.WpaPcapAnalysis? = null
    internal var crackerJob: Job? = null
    @Volatile internal var crackerPauseRequested = false
    @Volatile internal var crackerStopRequested = false
    internal var crackerForegroundStarted = false

    internal val _pcap22000State = MutableStateFlow(Pcap22000UiState())
    val pcap22000State: StateFlow<Pcap22000UiState> = _pcap22000State.asStateFlow()
    internal var pcap22000Job: Job? = null

    internal val _wpsPixie = MutableStateFlow(WpsPixieUiState())
    val wpsPixie: StateFlow<WpsPixieUiState> = _wpsPixie.asStateFlow()
    internal var wpsPixieJob: Job? = null

    internal val _wpsPins = MutableStateFlow<List<WpsPinRecord>>(emptyList())
    val wpsPins: StateFlow<List<WpsPinRecord>> = _wpsPins.asStateFlow()

    internal val _wpsPixieLive = MutableStateFlow(WpsPixieLiveUiState())
    val wpsPixieLive: StateFlow<WpsPixieLiveUiState> = _wpsPixieLive.asStateFlow()
    internal var wpsPixieLiveJob: Job? = null
    internal var wpsPixieAutoAdvanceJob: Job? = null
    internal var wpsPixieAutoTerminalFallbackJob: Job? = null
    internal var wpsPixieAutoTargetWatchdogJob: Job? = null
    internal val _wpsLockDetector = MutableStateFlow(WpsLockDetectorUiState())
    val wpsLockDetector: StateFlow<WpsLockDetectorUiState> = _wpsLockDetector.asStateFlow()
    internal var wpsLockScanJob: Job? = null
    internal val _wpsAttemptDetector = MutableStateFlow(WpsAttemptDetectorUiState())
    val wpsAttemptDetector: StateFlow<WpsAttemptDetectorUiState> = _wpsAttemptDetector.asStateFlow()
    internal var wpsAttemptDetectJob: Job? = null
    internal var wpsAttemptTargetScanJob: Job? = null
    internal var wpsPixiePrepareWatchdogJob: Job? = null
    internal var wpsPixieM1WatchdogJob: Job? = null
    internal val wpsPixieLiveAuthKeyCache = mutableMapOf<String, ByteArray>()

    internal val _evilTwinCapturePath = MutableStateFlow<String?>(null)
    val evilTwinCapturePath: StateFlow<String?> = _evilTwinCapturePath.asStateFlow()

    internal var portalPcapJob: Job? = null
    internal var portalPcapWriter: PcapWriter? = null
    internal var portalPcapFile: File? = null
    internal var portalCaptureRequiresCompleteHandshake: Boolean = false
    @Volatile
    internal var portalCaptureHandshakeComplete: Boolean = false
    private val exportedCapturePaths = mutableSetOf<String>()

    internal var portalStatusJob: Job? = null

    internal val _storageFiles = MutableStateFlow<List<StorageFile>>(emptyList())
    val storageFiles: StateFlow<List<StorageFile>> = _storageFiles.asStateFlow()

    internal val _storageTotal = MutableStateFlow(0L)
    val storageTotal: StateFlow<Long> = _storageTotal.asStateFlow()

    internal val _storageUsed = MutableStateFlow(0L)
    val storageUsed: StateFlow<Long> = _storageUsed.asStateFlow()

    internal val _storageFree = MutableStateFlow(0L)
    val storageFree: StateFlow<Long> = _storageFree.asStateFlow()

    internal val _storageLoading = MutableStateFlow(false)
    val storageLoading: StateFlow<Boolean> = _storageLoading.asStateFlow()

    internal val _badUsbPayloadUri = MutableStateFlow<Uri?>(null)
    val badUsbPayloadUri: StateFlow<Uri?> = _badUsbPayloadUri.asStateFlow()

    internal val _badUsbPayloadName = MutableStateFlow<String?>(null)
    val badUsbPayloadName: StateFlow<String?> = _badUsbPayloadName.asStateFlow()

    internal val _badUsbSavedScriptText = MutableStateFlow<String?>(null)

    internal val _bleSavedScriptText = MutableStateFlow<String?>(null)

    internal val _duckyScriptMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val duckyScriptMap: StateFlow<Map<String, String>> = _duckyScriptMap.asStateFlow()

    internal val duckyScriptStore = DuckyScriptStore(File(app.filesDir, "DuckyLibrary/Downloaded"))
    internal val legacyDuckyScriptStore = DuckyScriptStore(File(app.filesDir, "DuckyScripts"))
    internal val _duckyScriptEntries = MutableStateFlow<List<DuckyScriptEntry>>(emptyList())
    val duckyScriptEntries: StateFlow<List<DuckyScriptEntry>> =
        _duckyScriptEntries.asStateFlow()

    internal val _duckyScriptsLoading = MutableStateFlow(true)
    val duckyScriptsLoading: StateFlow<Boolean> = _duckyScriptsLoading.asStateFlow()

    internal val duckyCatalogClient = DuckyCatalogClient()
    internal val duckyCatalogCacheFile = File(app.filesDir, "DuckyCatalog/metadata.json")
    internal val duckyCatalogInstallStore = DuckyCatalogInstallStore(
        File(app.filesDir, "DuckyCatalog/installed.json"),
    )
    internal val _duckyCatalogState = MutableStateFlow(DuckyCatalogUiState())
    val duckyCatalogState: StateFlow<DuckyCatalogUiState> =
        _duckyCatalogState.asStateFlow()
    internal var duckyCatalogJob: Job? = null

    internal val _badUsbUploading = MutableStateFlow(false)
    val badUsbUploading: StateFlow<Boolean> = _badUsbUploading.asStateFlow()

    internal val _badUsbProgress = MutableStateFlow(0)
    val badUsbProgress: StateFlow<Int> = _badUsbProgress.asStateFlow()

    internal val _badUsbArmedFingerprints = MutableStateFlow<Set<String>>(emptySet())
    val badUsbArmedFingerprints: StateFlow<Set<String>> = _badUsbArmedFingerprints.asStateFlow()

    internal val _pinBruteforce = MutableStateFlow(PinBruteforceUiState())
    val pinBruteforce: StateFlow<PinBruteforceUiState> = _pinBruteforce.asStateFlow()

    internal val _pinAttempts = MutableStateFlow<List<PinAttemptRecord>>(emptyList())
    val pinAttempts: StateFlow<List<PinAttemptRecord>> = _pinAttempts.asStateFlow()

    internal val _blePinBruteforce = MutableStateFlow(BlePinBruteforceUiState())
    val blePinBruteforce: StateFlow<BlePinBruteforceUiState> = _blePinBruteforce.asStateFlow()

    internal val _blePinAttempts = MutableStateFlow<List<BlePinAttemptRecord>>(emptyList())
    val blePinAttempts: StateFlow<List<BlePinAttemptRecord>> = _blePinAttempts.asStateFlow()

    internal val _ld2450 = MutableStateFlow(Ld2450UiState())
    val ld2450: StateFlow<Ld2450UiState> = _ld2450.asStateFlow()

    internal val _rfid = MutableStateFlow(RfidUiState())
    val rfid: StateFlow<RfidUiState> = _rfid.asStateFlow()

    internal val _nrf24 = MutableStateFlow(Nrf24UiState())
    val nrf24: StateFlow<Nrf24UiState> = _nrf24.asStateFlow()
    internal var nrf24OperationToken: Int = 0
    internal val _cc1101 = MutableStateFlow(Cc1101UiState())
    val cc1101: StateFlow<Cc1101UiState> = _cc1101.asStateFlow()
    internal var cc1101OperationToken: Int = 0

    internal val _bleAdvertising = MutableStateFlow(false)
    val bleAdvertising: StateFlow<Boolean> = _bleAdvertising.asStateFlow()

    internal val _bleSessionActive = MutableStateFlow(false)
    val bleSessionActive: StateFlow<Boolean> = _bleSessionActive.asStateFlow()

    internal val _bleLinkConnected = MutableStateFlow(false)
    val bleLinkConnected: StateFlow<Boolean> = _bleLinkConnected.asStateFlow()

    internal val _bleLowHeapWarning = MutableStateFlow<BleHidHeapFailure?>(null)
    val bleLowHeapWarning: StateFlow<BleHidHeapFailure?> = _bleLowHeapWarning.asStateFlow()

    internal val _deviceRestarting = MutableStateFlow(false)
    val deviceRestarting: StateFlow<Boolean> = _deviceRestarting.asStateFlow()

    internal val _bleConnected = MutableStateFlow(false)
    val bleConnected: StateFlow<Boolean> = _bleConnected.asStateFlow()

    internal val _blePeer = MutableStateFlow("")
    val blePeer: StateFlow<String> = _blePeer.asStateFlow()

    internal val _blePayloadUri = MutableStateFlow<Uri?>(null)
    val blePayloadUri: StateFlow<Uri?> = _blePayloadUri.asStateFlow()

    internal val _blePayloadName = MutableStateFlow<String?>(null)
    val blePayloadName: StateFlow<String?> = _blePayloadName.asStateFlow()

    internal val _bleModifiers = MutableStateFlow<Set<String>>(emptySet())
    val bleModifiers: StateFlow<Set<String>> = _bleModifiers.asStateFlow()

    internal val _bleModifierHold = MutableStateFlow(false)
    val bleModifierHold: StateFlow<Boolean> = _bleModifierHold.asStateFlow()

    internal val _bleScriptRunning = MutableStateFlow(false)
    val bleScriptRunning: StateFlow<Boolean> = _bleScriptRunning.asStateFlow()

    internal val _bleScanStarting = MutableStateFlow(false)
    val bleScanStarting: StateFlow<Boolean> = _bleScanStarting.asStateFlow()

    internal val _bleScanRunning = MutableStateFlow(false)
    val bleScanRunning: StateFlow<Boolean> = _bleScanRunning.asStateFlow()

    internal val _bleScanStopping = MutableStateFlow(false)
    val bleScanStopping: StateFlow<Boolean> = _bleScanStopping.asStateFlow()

    internal val _bleScanOwner = MutableStateFlow<BleScanOwner?>(null)
    val bleScanOwner: StateFlow<BleScanOwner?> = _bleScanOwner.asStateFlow()

    internal val _bleScanActive = MutableStateFlow(true)
    val bleScanActive: StateFlow<Boolean> = _bleScanActive.asStateFlow()

    internal val _bleScanDevices = MutableStateFlow<List<BleDeviceObservation>>(emptyList())
    val bleScanDevices: StateFlow<List<BleDeviceObservation>> = _bleScanDevices.asStateFlow()

    internal val _trackerObservations = MutableStateFlow<List<TrackerObservation>>(emptyList())
    val trackerObservations: StateFlow<List<TrackerObservation>> = _trackerObservations.asStateFlow()

    internal val _bleProfileTarget = MutableStateFlow<BleDeviceObservation?>(null)
    val bleProfileTarget: StateFlow<BleDeviceObservation?> = _bleProfileTarget.asStateFlow()

    internal val _bleProfileRunning = MutableStateFlow(false)
    val bleProfileRunning: StateFlow<Boolean> = _bleProfileRunning.asStateFlow()

    internal val _bleProfileStatus = MutableStateFlow("Select a discovered BLE device")
    val bleProfileStatus: StateFlow<String> = _bleProfileStatus.asStateFlow()

    internal val _bleProfileServices = MutableStateFlow<List<BleServiceProfile>>(emptyList())
    val bleProfileServices: StateFlow<List<BleServiceProfile>> = _bleProfileServices.asStateFlow()

    internal val bleTypeChannel = Channel<String>(Channel.BUFFERED)
    internal var bleTypeConsumerJob: Job? = null

    internal var bleStatusJob: Job? = null

    // ── Mesh Foundation Phase 1 ───────────────────────────────────────────
    internal val _meshInitialized = MutableStateFlow(false)
    val meshInitialized: StateFlow<Boolean> = _meshInitialized.asStateFlow()

    internal val _meshRole = MutableStateFlow("disabled")
    val meshRole: StateFlow<String> = _meshRole.asStateFlow()

    internal val _meshSessionId = MutableStateFlow<Long?>(null)
    val meshSessionId: StateFlow<Long?> = _meshSessionId.asStateFlow()

    internal val _meshNodeId = MutableStateFlow("")
    val meshNodeId: StateFlow<String> = _meshNodeId.asStateFlow()

    internal val _meshPeerCount = MutableStateFlow(0)
    val meshPeerCount: StateFlow<Int> = _meshPeerCount.asStateFlow()

    internal val _meshActive = MutableStateFlow(false)
    val meshActive: StateFlow<Boolean> = _meshActive.asStateFlow()

    internal val _meshProvisioning = MutableStateFlow(false)
    val meshProvisioning: StateFlow<Boolean> = _meshProvisioning.asStateFlow()

    internal val _meshActionInProgress = MutableStateFlow(false)
    val meshActionInProgress: StateFlow<Boolean> = _meshActionInProgress.asStateFlow()

    internal val _meshChannel = MutableStateFlow(1)
    val meshChannel: StateFlow<Int> = _meshChannel.asStateFlow()

    internal val _meshPassphrase = MutableStateFlow("")
    val meshPassphrase: StateFlow<String> = _meshPassphrase.asStateFlow()

    internal val _meshKeyId = MutableStateFlow("")
    val meshKeyId: StateFlow<String> = _meshKeyId.asStateFlow()

    internal val _meshCheckingPassphrase = MutableStateFlow(false)
    val meshCheckingPassphrase: StateFlow<Boolean> = _meshCheckingPassphrase.asStateFlow()

    /** null = not checked, true = matches stored keys, false = different passphrase. */
    internal val _meshPassphraseMatch = MutableStateFlow<Boolean?>(null)
    val meshPassphraseMatch: StateFlow<Boolean?> = _meshPassphraseMatch.asStateFlow()

    internal val _meshSetupMessage = MutableStateFlow<String?>(null)
    val meshSetupMessage: StateFlow<String?> = _meshSetupMessage.asStateFlow()

    internal val _meshHasStoredCredentials = MutableStateFlow(false)
    val meshHasStoredCredentials: StateFlow<Boolean> = _meshHasStoredCredentials.asStateFlow()

    internal val _meshStoredKeyId = MutableStateFlow<String?>(null)
    val meshStoredKeyId: StateFlow<String?> = _meshStoredKeyId.asStateFlow()

    internal val _meshHasGlobalCredentials = MutableStateFlow(false)
    val meshHasGlobalCredentials: StateFlow<Boolean> = _meshHasGlobalCredentials.asStateFlow()

    internal val _meshGlobalKeyId = MutableStateFlow<String?>(null)
    val meshGlobalKeyId: StateFlow<String?> = _meshGlobalKeyId.asStateFlow()

    internal val meshCredentialStore = MeshCredentialStore(app)
    internal var meshGlobalCredentials: StoredMeshCredentials? = null
    internal var meshStoredCredentials: StoredMeshCredentials? = null
    internal var pendingMeshCredentials: StoredMeshCredentials? = null

    internal val _meshNodes = MutableStateFlow<List<MeshNodeStatus>>(emptyList())
    val meshNodes: StateFlow<List<MeshNodeStatus>> = _meshNodes.asStateFlow()

    internal val _meshLastError = MutableStateFlow<String?>(null)
    val meshLastError: StateFlow<String?> = _meshLastError.asStateFlow()

    /** All open device sessions, keyed by fingerprint. */
    internal val deviceSessions = linkedMapOf<String, DeviceSession>()

    /**
     * Sessions that were "disconnected" from the UI but intentionally keep
     * their USB transport open. TinyUSB S2 devices can stop answering after a
     * host-side close/reopen, so these are adopted again on reconnect.
     */
    internal val idleDeviceSessions = linkedMapOf<String, DeviceSession>()

    internal val activeDeviceFingerprint: String?
        get() = _primaryFingerprint.value
            ?.takeIf { deviceSessions.containsKey(it) }
            ?: deviceSessions.keys.firstOrNull()

    internal val activeSerialDevice: UsbSerialDevice?
        get() = activeDeviceFingerprint?.let { deviceSessions[it]?.device }

    /**
     * Legacy single-device access used by feature modules. Points at the
     * primary session so existing screens keep working, while secondary
     * sessions remain available through [deviceSessions].
     */
    internal val session: NrSession?
        get() = activeDeviceFingerprint?.let { deviceSessions[it]?.session }

    internal var pcapWriter: PcapWriter? = null
    internal var pcapJob: Job? = null
    internal var sniffDeauthJob: Job? = null
    internal var pmkidCaptureTimeoutJob: Job? = null
    internal var pmkidAssocTriggerJob: Job? = null
    internal var pmkidPendingResult: com.swp81x.nrsuite.core.wpa.CapturedPmkid? = null
    internal var pmkidPendingFrames: List<ByteArray> = emptyList()
    internal var pmkidCombineArtifacts = false
    internal val pmkidAutoCollectedFrames = mutableListOf<ByteArray>()
    internal val pmkidAutoCollectedPmkids =
        mutableListOf<com.swp81x.nrsuite.core.wpa.CapturedPmkid>()
    internal var autoPmkidJob: Job? = null
    internal var autoPmkidStopRequested = false
    internal var continuousScanJob: Job? = null
    internal var continuousScanMode: ContinuousScanMode? = null
    internal var continuousScanScreenMode: ContinuousScanMode? = null
    internal var continuousScanUserStopped = false
    internal var continuousScanPausedForModule = false
    internal var continuousScanResumeAfterModule = false
    internal var continuousScanScreenActive = false
    internal val wpsScanBatchSeen = mutableSetOf<String>()
    internal val wpsLockScanBatchSeen = mutableSetOf<String>()

    private fun initSafely(name: String, block: () -> Unit) {
        runCatching(block).onFailure { error ->
            android.util.Log.w("NRSuite", "Startup init failed: $name", error)
        }
    }

    init {
        initSafely("exportDirectory") { loadExportDirectory() }
        initSafely("wifiCaptureDirectory") { loadWifiCaptureDirectory() }
        initSafely("beaconLists") { this.loadBeaconListsImpl() }
        initSafely("ouiRules") { this.loadOuiRulesImpl() }
        initSafely("ouiDatabase") { this.loadOuiDatabaseImpl() }
        initSafely("duckyScripts") { this.loadDuckyScriptsImpl() }
        initSafely("wifiAutoAuditSessions") { this.loadWifiAutoAuditSessionsImpl() }
        initSafely("wifiToolDefaults") { this.restoreWifiToolDefaultsImpl() }
        initSafely("history") { loadHistory() }
        initSafely("rfidHistory") { this.loadRfidHistoryImpl() }
        initSafely("bssidGeolocationHistory") { this.loadBssidGeolocationHistoryImpl() }
        initSafely("irLibrary") { this.loadIrLibraryImpl() }
        initSafely("irPreferences") { this.loadIrPreferencesImpl() }
        initSafely("irCapabilities") { this.refreshIrCapabilitiesImpl() }
        initSafely("irSearchNotifications") { this.observeIrSearchNotificationsImpl() }
        initSafely("credentialSessions") { this.loadCredentialSessionsImpl() }
        initSafely("crackerSessions") { this.loadCrackerSessionsImpl() }
        initSafely("wpsPins") { this.loadWpsPinsImpl() }
        initSafely("htmlTemplates") { this.loadHtmlTemplatesImpl() }
        initSafely("autoHandshakeSessions") { this.loadAutoHandshakeSessionsImpl() }
        initSafely("meshCredentials") { this.refreshMeshGlobalCredentialsImpl() }
        initSafely("meshHealthSweep") { this.startMeshHealthSweepImpl() }
        initSafely("usbDevices") { this.refreshDevicesImpl() }
        initSafely("updateChecks") { this.initUpdateChecksImpl() }
        initSafely("networkApiKeyPresence") { this.refreshNetworkApiKeyPresenceImpl() }
        initSafely("lanScanHistory") { this.loadLanScanHistoryImpl() }
        initSafely("remoteConnectivity") { this.refreshRemoteManagementApConnectivityImpl() }
    }

    fun onModuleOpened(moduleId: String) {
        val current = _recentModuleIds.value.toMutableList()
        current.remove(moduleId)
        current.add(0, moduleId)
        val trimmed = current.take(3)
        _recentModuleIds.value = trimmed
        preferences.edit().putString(PREF_RECENT_MODULES, trimmed.joinToString(",")).apply()
        clearScanResultsForModule(moduleId)
    }

    private fun clearScanResultsForModule(moduleId: String) {
        when (moduleId) {
            "wifi" -> {
                _networks.value = emptyList()
                _deauthDetectorTargets.value = emptyList()
            }

            "sniff", "deauth", "evil_twin", "client_presence", "deauth_detector", "hidden_ap" -> {
                _networks.value = emptyList()
                _deauthDetectorTargets.value = emptyList()
                if (moduleId == "deauth_detector" && !_deauthDetectorRunning.value) {
                    _deauthDetectorSelectedTarget.value = null
                }
            }

            "pmkid_capture", "wifi_auto_audit" -> {
                _networks.value = emptyList()
            }

            "channel_analyzer" -> {
                _channelAnalyzerNetworks.value = emptyList()
            }

            "wps_lock_detector" -> {
                this.resetWpsLockDetectorImpl()
            }

            "wps_attempt_detector" -> {
                if (!_wpsAttemptDetector.value.running &&
                    !_wpsAttemptDetector.value.starting &&
                    !_wpsAttemptDetector.value.scanningTargets
                ) {
                    _networks.value = emptyList()
                    this.resetWpsAttemptDetectorImpl()
                }
            }

            "probe_monitor" -> {
                _probeMonitorEntries.value = emptyList()
                _probeMonitorFrameCount.value = 0L
            }

            "nrugochi" -> {
                if (!autoHandshake.uiState.value.running) {
                    autoHandshake.currentTarget = null
                }
            }

            "rogue_ap" -> {
                _rogueApNearby.value = emptyList()
            }

            "mesh" -> {
                if (!_meshActive.value) {
                    _meshNodes.value = emptyList()
                    _meshPeerCount.value = 0
                }
            }

            "ld2450" -> {
                if (!_ld2450.value.active) {
                    _ld2450.update {
                        it.copy(
                            targets = emptyList(),
                            targetCount = 0,
                            hasData = false,
                            errorKind = null,
                            errorMessage = null,
                        )
                    }
                }
            }
        }
    }

    fun saveBeaconList(name: String, ssids: List<String>) = this.saveBeaconListImpl(name, ssids)

    fun deleteBeaconList(name: String) = this.deleteBeaconListImpl(name)

    fun renameBeaconList(oldName: String, newName: String) =
        this.renameBeaconListImpl(oldName, newName)

    fun addOuiRule(ouiPrefix: String, label: String, action: OuiRuleAction) =
        this.addOuiRuleImpl(ouiPrefix, label, action)

    fun deleteOuiRule(id: String) = this.deleteOuiRuleImpl(id)

    fun downloadOuiDatabase() = this.downloadOuiDatabaseImpl()

    fun lookupMac(mac: String) = this.lookupMacImpl(mac)
    fun lookupBssidGeolocation(bssid: String) = this.lookupBssidGeolocationImpl(bssid)
    fun selectBssidGeolocationHistory(bssid: String) =
        this.selectBssidGeolocationHistoryImpl(bssid)
    fun deleteBssidGeolocationHistory(bssid: String) =
        this.deleteBssidGeolocationHistoryImpl(bssid)
    fun clearBssidGeolocationHistory() = this.clearBssidGeolocationHistoryImpl()
    fun clearBssidGeolocation() = this.clearBssidGeolocationImpl()
    fun setBssidNearbyApsEnabled(enabled: Boolean) =
        this.setBssidNearbyApsEnabledImpl(enabled)

    fun importIrFile(uri: Uri) = this.importIrFileImpl(uri)
    fun refreshIrLibrary() = this.rescanIrLibraryImpl()
    fun openIrRemote(id: String) = this.openIrRemoteImpl(id)
    fun closeIrRemote() = this.closeIrRemoteImpl()
    fun toggleIrFavorite(id: String) = this.toggleIrFavoriteImpl(id)
    fun deleteIrRemote(id: String) = this.deleteIrRemoteImpl(id)
    fun sendIrSignal(signal: IrSignal) = this.sendIrSignalImpl(signal)
    fun toggleIrSignal(signal: IrSignal) = this.toggleIrSignalImpl(signal)
    fun setIrLoopMode(enabled: Boolean) = this.setIrLoopModeImpl(enabled)
    fun setIrTransmitBackend(backend: IrTransmitBackend) =
        this.setIrTransmitBackendImpl(backend)
    fun setIrLoopIntervalMs(intervalMs: Int) = this.setIrLoopIntervalMsImpl(intervalMs)
    fun stopIrTransmission() = this.stopIrTransmissionImpl()
    fun prepareIrCommonButtons(category: String, brand: String, minRemotes: Int) =
        this.prepareIrCommonButtonsImpl(category, brand, minRemotes)
    fun refreshIrCommonButtons(category: String, brand: String, minRemotes: Int) =
        this.refreshIrCommonButtonsImpl(category, brand, minRemotes)
    fun refreshIrEsp32Status() = this.refreshIrEsp32StatusImpl()
    fun setIrEsp32Pins(txGpio: Int, rxGpio: Int) = this.setIrEsp32PinsImpl(txGpio, rxGpio)
    fun setIrGpioConfigTarget(target: IrGpioConfigTarget) =
        this.setIrGpioConfigTargetImpl(target)
    fun checkNetworkApi() = this.checkNetworkApiImpl()
    fun startIrEsp32Rx() = this.startIrEsp32RxImpl()
    fun stopIrEsp32Rx() = this.stopIrEsp32RxImpl()
    fun savePendingIrButton(name: String) = this.savePendingIrButtonImpl(name)
    fun discardPendingIrButton() = this.discardPendingIrButtonImpl()
    fun replayPendingIrButton() = this.replayPendingIrButtonImpl()
    fun deleteIrLearnedButton(id: String) = this.deleteIrLearnedButtonImpl(id)
    fun renameIrLearnedButton(id: String, name: String) =
        this.renameIrLearnedButtonImpl(id, name)
    fun replayIrLearnedButton(id: String) = this.replayIrLearnedButtonImpl(id)
    fun clearIrLearnedButtons() = this.clearIrLearnedButtonsImpl()
    fun saveIrLearnedRemote(remoteName: String) = this.saveIrLearnedRemoteImpl(remoteName)
    fun removeIrSearchMarkedResult(remoteId: String, buttonName: String) =
        this.removeIrSearchMarkedResultImpl(remoteId, buttonName)
    fun setIrFinderSelection(category: String, brand: String) =
        this.setIrFinderSelectionImpl(category, brand)
    fun startIrJammer(durationMs: Int) = this.startIrJammerImpl(durationMs)
    fun stopIrJammer() = this.stopIrJammerImpl()
    fun refreshLedStatus() = this.refreshLedStatusImpl()
    fun syncLedTargets() = this.syncLedTargetsImpl()
    fun selectLedTarget(targetId: String) = this.selectLedTargetImpl(targetId)
    fun applyLedState(request: LedApplyRequest) = this.applyLedStateImpl(request)
    fun setLedConfig(
        type: LedType,
        pin: Int,
        count: Int,
        colorOrder: LedColorOrder,
        brightnessPct: Int,
        applyOnBoot: Boolean,
    ) = this.setLedConfigImpl(type, pin, count, colorOrder, brightnessPct, applyOnBoot)
    fun setLedSolid(color: LedColor, brightnessPct: Int) =
        this.setLedSolidImpl(color, brightnessPct)
    fun startLedEffect(
        effect: LedEffect,
        color: LedColor,
        brightnessPct: Int,
        speedMs: Int,
        durationMs: Int,
    ) = this.startLedEffectImpl(effect, color, brightnessPct, speedMs, durationMs)
    fun stopLedEffect() = this.stopLedEffectImpl()
    fun clearLedMessage() = this.clearLedMessageImpl()
    fun downloadIrDatabase() = this.downloadIrDatabaseImpl()
    fun retryIrDatabaseOperation() = this.retryIrDatabaseOperationImpl()
    fun cancelIrDatabaseOperation() = this.cancelIrDatabaseOperationImpl()
    fun importIrZip(uri: Uri) = this.importIrZipImpl(uri)
    fun deleteIrDatabase() = this.deleteIrDatabaseImpl()
    fun startIrSearch(
        category: String,
        brand: String,
        selectedButtons: List<String>,
        intervalMs: Int,
    ) = this.startIrSearchImpl(category, brand, selectedButtons, intervalMs)
    fun pauseIrSearch() = this.pauseIrSearchImpl()
    fun resumeIrSearch() = this.resumeIrSearchImpl()
    fun previousIrSearch() = this.previousIrSearchImpl()
    fun nextIrSearch() = this.nextIrSearchImpl()
    fun manualSendIrSearch() = this.manualSendIrSearchImpl()
    fun toggleIrSearchLoop() = this.toggleIrSearchLoopImpl()
    fun stopIrSearch() = this.stopIrSearchImpl()
    fun markIrSearchFound() = this.markIrSearchFoundImpl()
    fun refreshIrCapabilities() = this.refreshIrCapabilitiesImpl()
    fun clearIrMessages() = this.clearIrMessagesImpl()

    fun setPortalFirmwareNoticeEnabled(enabled: Boolean) {
        _portalFirmwareNoticeEnabled.value = enabled
    }

    fun setPortalDnsHijackEnabled(enabled: Boolean) {
        _portalDnsHijackEnabled.value = enabled
    }

    fun setEvilTwinSavePcap(enabled: Boolean) {
        _evilTwinSavePcap.value = enabled
        preferences.edit().putBoolean(PREF_EVIL_TWIN_SAVE_PCAP, enabled).apply()
    }

    fun setRemoteAutoOpenWifiSettings(enabled: Boolean) {
        _remoteAutoOpenWifiSettings.value = enabled
        preferences.edit().putBoolean(PREF_REMOTE_AUTO_OPEN_WIFI_SETTINGS, enabled).apply()
    }

    fun clearMacLookup() {
        _macLookupResult.value = null
    }

    fun normalizeWifiStateForConnectedDevice(
        deviceIdentity: String?,
        allowedChannels: List<Int>,
    ) = this.normalizeWifiStateForConnectedDeviceImpl(deviceIdentity, allowedChannels)

    fun onOuiDatabasePromptShown() = this.onOuiDatabasePromptShownImpl()

    fun startRogueApDetector() = this.startRogueApDetectorImpl()

    fun stopRogueApDetector() = this.stopRogueApDetectorImpl()

    fun clearRogueApAlerts() {
        _rogueApAlerts.value = emptyList()
    }

    fun startProbeMonitor(fixed: Boolean, channel: Int) =
        this.startProbeMonitorImpl(fixed, channel)

    fun stopProbeMonitor() = this.stopProbeMonitorImpl()

    fun resetProbeMonitor() = this.resetProbeMonitorImpl()

    fun resetChannelAnalyzer() {
        _channelAnalyzerNetworks.value = emptyList()
    }

    fun startClientPresence(
        mode: ClientPresenceMode,
        fixed: Boolean,
        channel: Int,
        targetBssid: String,
        intervalMs: Int,
        band: WifiBand = WifiBand.AUTO,
    ) = this.startClientPresenceImpl(mode, fixed, channel, targetBssid, intervalMs, band)

    fun startClientPresence() = this.startClientPresenceImpl(
        _clientPresenceMode.value,
        _clientPresenceFixed.value,
        _clientPresenceChannel.value,
        _clientPresenceTargetBssid.value,
        300,
    )

    fun stopClientPresence() = this.stopClientPresenceImpl()

    fun triggerClientReconnectBurst() = this.triggerClientReconnectBurstImpl()

    fun setClientPresenceMode(mode: ClientPresenceMode) {
        _clientPresenceMode.value = mode
    }

    fun setClientPresenceFixed(fixed: Boolean) {
        _clientPresenceFixed.value = fixed
    }

    fun setClientPresenceChannel(channel: Int) {
        _clientPresenceChannel.value = com.swp81x.nrsuite.core.wifi.normalizeWifiChannel(channel, fallback = 1)
    }

    fun selectClientPresenceTarget(target: NetworkTarget?) {
        _clientPresenceTargetBssid.value = target?.bssid ?: ""
        target?.let {
            _clientPresenceChannel.value = com.swp81x.nrsuite.core.wifi.normalizeWifiChannel(it.channel, fallback = 1)
            _clientPresenceFixed.value = true
        }
    }

    fun clearClientPresence() {
        _clientPresenceClients.value = emptyList()
        _clientPresenceFrameCount.value = 0
    }

    fun startHiddenAp(band: WifiBand = WifiBand.AUTO) = this.startHiddenApImpl(
        _hiddenApFixed.value,
        _hiddenApChannel.value,
        band,
    )

    fun stopHiddenAp() = this.stopHiddenApImpl()

    fun setHiddenApFixed(fixed: Boolean) {
        _hiddenApFixed.value = fixed
    }

    fun setHiddenApChannel(channel: Int) {
        _hiddenApChannel.value = com.swp81x.nrsuite.core.wifi.normalizeWifiChannel(channel, fallback = 1)
    }

    fun clearHiddenAp() {
        _hiddenApObservations.value = emptyList()
        _hiddenApCandidates.value = emptyList()
        _hiddenApEventCount.value = 0
    }

    fun clearHiddenApCandidates() = this.clearHiddenApCandidatesImpl()

    fun clearHiddenApObservations() = this.clearHiddenApObservationsImpl()

    fun setHiddenApDeauthEnabled(enabled: Boolean) {
        _hiddenApDeauthEnabled.value = enabled
    }

    fun forceHiddenApReconnect(observation: HiddenApObservation) =
        this.forceHiddenApReconnectImpl(observation)



    fun onRootDirectoryPromptShown() {
        _requiresRootDirectory.value = false
    }

    fun setExportDirectory(uri: Uri, grantFlags: Int = 0) {
        val resolver = app.contentResolver
        val requestedFlags = grantFlags and (
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        val authority = uri.authority ?: "unknown provider"
        appendLog(
            "Storage picker selected $authority (grants=0x${requestedFlags.toString(16)}).",
        )
        val accessIssue = when {
            requestedFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0 -> {
                "Android did not grant read access to the selected folder. " +
                    "Create or select a writable subfolder such as Documents/NRSuite."
            }
            else -> {
                val grantError = runCatching {
                    resolver.takePersistableUriPermission(uri, requestedFlags)
                }.exceptionOrNull()
                if (grantError != null) {
                    appendLog(
                        "Persistable folder grant failed: " +
                            "${grantError.javaClass.simpleName}: ${grantError.message}",
                        level = LogLevel.ERROR,
                    )
                    "Android did not retain permission for $authority. " +
                        "Try Documents/NRSuite or a different file provider."
                } else {
                    validateTreeAccess(uri, requireWrite = true)
                }
            }
        }
        if (accessIssue != null) {
            clearStoredExportDirectory(accessIssue)
            _requiresRootDirectory.value = true
            _toastMessage.value = accessIssue
            appendLog(accessIssue, level = LogLevel.ERROR)
            return
        }

        _storageAccessIssue.value = null
        _exportDirectory.value = uri
        preferences.edit().putString(PREF_EXPORT_DIRECTORY, uri.toString()).apply()
        _exportDirectoryName.value = displayNameForTreeUri(uri)
        appendLog("Capture export folder: ${_exportDirectoryName.value}")
        ensureRootStructure(uri)
        refreshHtmlTemplatesImpl()
        refreshIrDatabasePresenceImpl()
    }

    private fun loadExportDirectory() {
        val stored = preferences.getString(PREF_EXPORT_DIRECTORY, null) ?: return
        val uri = runCatching { Uri.parse(stored) }.getOrNull()
        val accessIssue = if (uri == null) {
            "The stored NRSuite root folder is invalid. Choose it again."
        } else {
            validateTreeAccess(uri, requireWrite = true)
        }
        if (accessIssue != null) {
            clearStoredExportDirectory(accessIssue)
            _requiresRootDirectory.value = true
            appendLog(accessIssue, level = LogLevel.ERROR)
            return
        }
        _storageAccessIssue.value = null
        _exportDirectory.value = uri
        _exportDirectoryName.value = displayNameForTreeUri(uri!!)
        ensureRootStructure(uri)
        refreshHtmlTemplatesImpl()
    }

    /**
     * Validate the URI grant and folder access before operations that depend on
     * SAF-backed storage. This must be rechecked because persisted grants can be
     * lost after restore, provider changes, or system permission reset.
     */
    internal fun ensureStorageAccessOrPrompt(message: String): Boolean {
        val uri = _exportDirectory.value
        if (uri == null) {
            val issue = "$message Choose the NRSuite root folder from Settings."
            _storageAccessIssue.value = issue
            _requiresRootDirectory.value = true
            _toastMessage.value = issue
            appendLog(issue, level = LogLevel.ERROR)
            return false
        }
        val issue = validateTreeAccess(uri, requireWrite = true)
        if (issue != null) {
            clearStoredExportDirectory(issue)
            _requiresRootDirectory.value = true
            _toastMessage.value = issue
            appendLog(issue, level = LogLevel.ERROR)
            return false
        }
        _storageAccessIssue.value = null
        return true
    }

    private fun validateTreeAccess(uri: Uri, requireWrite: Boolean): String? {
        val persisted = app.contentResolver.persistedUriPermissions.firstOrNull { permission ->
            permission.uri == uri
        }
        if (persisted == null) {
            return "Android did not return a persistent folder grant for " +
                "${uri.authority ?: "the selected provider"}. " +
                "Create or select a subfolder such as Documents/NRSuite " +
                "and choose it again from the picker."
        }
        if (!persisted.isReadPermission) {
            return "The selected folder grant is missing read access. " +
                "Choose the folder again and allow access."
        }
        if (requireWrite && !persisted.isWritePermission) {
            return "The selected folder is read-only for NRSuite. " +
                "Choose a writable folder such as Documents/NRSuite."
        }
        val root = runCatching { DocumentFile.fromTreeUri(app, uri) }.getOrNull()
            ?: return "The selected NRSuite root folder is no longer available. Choose it again."
        if (!root.exists()) {
            return "The selected NRSuite root folder was removed or is unavailable. Choose it again."
        }
        if (!root.canRead()) {
            return "NRSuite cannot read the selected root folder. Grant folder access again."
        }
        if (requireWrite && !root.canWrite()) {
            return "NRSuite cannot write to the selected root folder. Choose a writable folder."
        }
        return null
    }

    private fun clearStoredExportDirectory(issue: String) {
        preferences.edit().remove(PREF_EXPORT_DIRECTORY).apply()
        _exportDirectory.value = null
        _exportDirectoryName.value = "Not configured"
        _storageAccessIssue.value = issue
        _wifiCaptureDirectory.value = null
        _wifiCaptureDirectoryName.value = null
    }

    fun setWifiCaptureDirectory(uri: Uri?, grantFlags: Int = 0) {
        if (uri == null) {
            _wifiCaptureDirectory.value = null
            _wifiCaptureDirectoryName.value = null
            preferences.edit().remove(PREF_WIFI_CAPTURE_DIRECTORY).apply()
            appendLog("WiFi capture output reset to the global NRSuite root.")
            return
        }
        val resolver = app.contentResolver
        val requestedFlags = grantFlags and (
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        val issue = if (requestedFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0) {
            "Android did not grant read access to the WiFi capture folder."
        } else {
            runCatching {
                resolver.takePersistableUriPermission(uri, requestedFlags)
            }.exceptionOrNull()?.let { error ->
                appendLog(
                    "WiFi capture folder grant failed: " +
                        "${error.javaClass.simpleName}: ${error.message}",
                    level = LogLevel.ERROR,
                )
                "Android did not retain permission for the WiFi capture folder."
            } ?: validateTreeAccess(uri, requireWrite = true)
        }
        if (issue != null) {
            _toastMessage.value = issue
            appendLog(issue, level = LogLevel.ERROR)
            return
        }
        _wifiCaptureDirectory.value = uri
        _wifiCaptureDirectoryName.value = displayNameForTreeUri(uri)
        preferences.edit().putString(PREF_WIFI_CAPTURE_DIRECTORY, uri.toString()).apply()
        appendLog("WiFi capture output: ${_wifiCaptureDirectoryName.value}")
    }

    private fun loadWifiCaptureDirectory() {
        val stored = preferences.getString(PREF_WIFI_CAPTURE_DIRECTORY, null) ?: return
        val uri = runCatching { Uri.parse(stored) }.getOrNull() ?: return
        _wifiCaptureDirectory.value = uri
        _wifiCaptureDirectoryName.value = displayNameForTreeUri(uri)
    }

    fun refreshDevices() = this.refreshDevicesImpl()

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun clearHistory() {
        _history.value = emptyList()
        persistHistory()
    }

    fun addHistory(module: String, summary: String, level: HistoryLevel = HistoryLevel.INFO) {
        val entry = HistoryEntry(
            id = System.currentTimeMillis(),
            timestamp = java.time.LocalTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")),
            module = module,
            summary = summary,
            level = level,
        )
        _history.update { (listOf(entry) + it).take(300) }
        persistHistory()
    }

    private fun loadHistory() {
        val raw = preferences.getString(PREF_HISTORY, null) ?: return
        runCatching {
            val array = org.json.JSONArray(raw)
            val entries = mutableListOf<HistoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                entries += HistoryEntry(
                    id = obj.optLong("id"),
                    timestamp = obj.optString("timestamp"),
                    module = obj.optString("module"),
                    summary = obj.optString("summary"),
                    level = runCatching {
                        HistoryLevel.valueOf(obj.optString("level"))
                    }.getOrDefault(HistoryLevel.INFO),
                )
            }
            _history.value = entries
        }
    }

    private fun persistHistory() {
        val array = org.json.JSONArray()
        _history.value.forEach { entry ->
            array.put(org.json.JSONObject().apply {
                put("id", entry.id)
                put("timestamp", entry.timestamp)
                put("module", entry.module)
                put("summary", entry.summary)
                put("level", entry.level.name)
            })
        }
        preferences.edit().putString(PREF_HISTORY, array.toString()).apply()
    }

    fun onUsbDeviceAttached(device: UsbDevice? = null) = this.onUsbDeviceAttachedImpl(device)
    fun dismissUsbAttachPrompt(deviceId: Int? = null) {
        if (deviceId == null) {
            usbAttachPromptJobs.values.forEach { it.cancel() }
            usbAttachPromptJobs.clear()
            _usbAttachPrompts.value = emptyList()
        } else {
            usbAttachPromptJobs.remove(deviceId)?.cancel()
            _usbAttachPrompts.value = _usbAttachPrompts.value.filterNot {
                it.deviceId == deviceId
            }
        }
    }

    fun switchActiveDevice(device: UsbDevice): Boolean =
        this.switchActiveDeviceImpl(device)


    fun onUsbDeviceDetached(device: UsbDevice) = this.onUsbDeviceDetachedImpl(device)

    fun hasPermission(device: UsbDevice): Boolean = this.hasPermissionImpl(device)

    fun onPermissionResult(device: UsbDevice, granted: Boolean) = this.onPermissionResultImpl(device, granted)

    fun connect(device: UsbDevice) = this.connectImpl(device)
    fun refreshDeviceStatus(device: UsbDevice) = this.refreshDeviceStatusImpl(device)
    fun markPermissionRequested(device: UsbDevice) = this.markPermissionRequestedImpl(device)
    fun clearPermissionRequest(deviceId: Int) = this.clearPermissionRequestImpl(deviceId)
    fun disconnectDevice(device: UsbDevice) = this.disconnectDeviceImpl(device)
    fun stopModulesForMemory() = this.stopModulesForMemoryImpl()
    fun restartEsp32() = this.restartEsp32Impl()
    fun dismissBleLowHeapWarning() {
        _bleLowHeapWarning.value = null
    }

    fun scanWifi() = this.scanWifiImpl()
    fun scanWifiForTargets() = this.scanWifiForTargetsImpl()
    fun clearPmkidScanResults() = this.clearPmkidScanResultsImpl()
    fun startContinuousWifiScan() = this.startContinuousWifiScanImpl(ContinuousScanMode.WIFI_SCAN)
    fun startContinuousTargetScan() = this.startContinuousWifiScanImpl(ContinuousScanMode.TARGETS)
    fun startContinuousWpsPixieScan() = this.startContinuousWifiScanImpl(ContinuousScanMode.WPS_PIXIE)
    fun startContinuousWpsLockScan() = this.startContinuousWifiScanImpl(ContinuousScanMode.WPS_LOCK)
    fun stopContinuousScan() = this.stopContinuousWifiScanImpl(userInitiated = true)
    fun setWifiAutoScanOnOpen(enabled: Boolean) = this.setWifiAutoScanOnOpenImpl(enabled)
    fun setWifiResumeScanAfterModule(enabled: Boolean) = this.setWifiResumeScanAfterModuleImpl(enabled)

    fun loadWifiAutoAuditSessions() = this.loadWifiAutoAuditSessionsImpl()

    fun scanWifiAutoAuditNetworks() = this.scanWifiAutoAuditNetworksImpl()

    fun selectWifiAutoAuditTarget(target: NetworkTarget?) =
        this.selectWifiAutoAuditTargetImpl(target)

    fun selectWifiAutoAuditWordlist(wordlist: ManagedWordlist?) =
        this.selectWifiAutoAuditWordlistImpl(wordlist)

    fun setWifiAutoAuditCustomWordlist(uri: Uri, name: String?) =
        this.setWifiAutoAuditCustomWordlistImpl(uri, name)

    fun clearWifiAutoAuditCustomWordlist() = this.clearWifiAutoAuditCustomWordlistImpl()

    fun setWifiAutoAuditCaptureTimeoutSeconds(seconds: Int) =
        this.setWifiAutoAuditCaptureTimeoutSecondsImpl(seconds)

    fun setWifiAutoAuditWpsPixieEnabled(enabled: Boolean) =
        this.setWifiAutoAuditWpsPixieEnabledImpl(enabled)

    fun setWifiAutoAuditWpsTimeoutSeconds(seconds: Int) =
        this.setWifiAutoAuditWpsTimeoutSecondsImpl(seconds)

    fun setWifiAutoAuditCrackerEnabled(enabled: Boolean) =
        this.setWifiAutoAuditCrackerEnabledImpl(enabled)
    fun setWifiAutoAuditPmkidEnabled(enabled: Boolean) =
        this.setWifiAutoAuditPmkidEnabledImpl(enabled)

    fun setWifiAutoAuditEvilTwinEnabled(enabled: Boolean) =
        this.setWifiAutoAuditEvilTwinEnabledImpl(enabled)

    fun setWifiAutoAuditEvilTwinTimeoutSeconds(seconds: Int) =
        this.setWifiAutoAuditEvilTwinTimeoutSecondsImpl(seconds)

    fun setWifiAutoAuditDeauthAssistEnabled(enabled: Boolean) =
        this.setWifiAutoAuditDeauthAssistEnabledImpl(enabled)

    fun setWifiAutoAuditDeauthCount(count: Int) =
        this.setWifiAutoAuditDeauthCountImpl(count)

    fun startWifiAutoAudit() = this.startWifiAutoAuditImpl()

    fun stopWifiAutoAudit() = this.stopWifiAutoAuditImpl()

    fun skipWifiAutoAuditStage() = this.skipWifiAutoAuditStageImpl()

    fun pauseWifiAutoAudit() = this.pauseWifiAutoAuditImpl()

    fun resumeWifiAutoAudit() = this.resumeWifiAutoAuditImpl()

    fun resumeWifiAutoAuditSession(sessionId: String) =
        this.resumeWifiAutoAuditSessionImpl(sessionId)

    fun deleteWifiAutoAuditSession(sessionId: String) =
        this.deleteWifiAutoAuditSessionImpl(sessionId)

    fun clearWifiAutoAuditSessions() = this.clearWifiAutoAuditSessionsImpl()

    fun scanChannelAnalyzer() = this.scanChannelAnalyzerImpl()
    fun setWifiBand(band: WifiBand) = this.setWifiBandImpl(band)
    fun setWifiCountry(country: String) = this.setWifiCountryImpl(country)

    fun setBadUsbPayload(uri: Uri, name: String?) = this.setBadUsbPayloadImpl(uri, name)

    fun setPinBruteforceSource(source: String) = this.setPinBruteforceSourceImpl(source)
    fun setPinBruteforcePinLength(value: Int) = this.setPinBruteforcePinLengthImpl(value)
    fun setPinBruteforceStart(value: String) = this.setPinBruteforceStartImpl(value)
    fun setPinBruteforceEnd(value: String) = this.setPinBruteforceEndImpl(value)
    fun setPinBruteforceTimeout(value: Int) = this.setPinBruteforceTimeoutImpl(value)
    fun setPinBruteforceMaxAttempts(value: Int) = this.setPinBruteforceMaxAttemptsImpl(value)
    fun setPinBruteforcePersistEvery(value: Int) = this.setPinBruteforcePersistEveryImpl(value)
    fun setPinBruteforceAttemptsBeforeTimeout(value: Int) = this.setPinBruteforceAttemptsBeforeTimeoutImpl(value)
    fun setPinBruteforceCooldown(value: Int) = this.setPinBruteforceCooldownImpl(value)
    fun setPinBruteforceInterAttempt(value: Int) = this.setPinBruteforceInterAttemptImpl(value)
    fun setPinBruteforceTypingDelay(value: Int) = this.setPinBruteforceTypingDelayImpl(value)
    fun setPinBruteforceStartDelay(value: Int) = this.setPinBruteforceStartDelayImpl(value)

    fun setBlePinBruteforceSource(source: String) = this.setBlePinBruteforceSourceImpl(source)
    fun setBlePinBruteforcePinLength(value: Int) = this.setBlePinBruteforcePinLengthImpl(value)
    fun setBlePinBruteforceStart(value: String) = this.setBlePinBruteforceStartImpl(value)
    fun setBlePinBruteforceEnd(value: String) = this.setBlePinBruteforceEndImpl(value)
    fun setBlePinBruteforceTimeout(value: Int) = this.setBlePinBruteforceTimeoutImpl(value)
    fun setBlePinBruteforceMaxAttempts(value: Int) = this.setBlePinBruteforceMaxAttemptsImpl(value)
    fun setBlePinBruteforcePersistEvery(value: Int) = this.setBlePinBruteforcePersistEveryImpl(value)
    fun setBlePinBruteforceAttemptsBeforeTimeout(value: Int) = this.setBlePinBruteforceAttemptsBeforeTimeoutImpl(value)
    fun setBlePinBruteforceCooldown(value: Int) = this.setBlePinBruteforceCooldownImpl(value)
    fun setBlePinBruteforceInterAttempt(value: Int) = this.setBlePinBruteforceInterAttemptImpl(value)
    fun setBlePinBruteforceTypingDelay(value: Int) = this.setBlePinBruteforceTypingDelayImpl(value)
    fun setBlePinBruteforceStartDelay(value: Int) = this.setBlePinBruteforceStartDelayImpl(value)
    fun setBlePinBruteforceAutoResume(value: Boolean) = this.setBlePinBruteforceAutoResumeImpl(value)
    fun setBlePinBruteforceAutoStartOnConnect(value: Boolean) = this.setBlePinBruteforceAutoStartOnConnectImpl(value)
    fun setBlePinBruteforcePauseOnDisconnect(value: Boolean) = this.setBlePinBruteforcePauseOnDisconnectImpl(value)
    fun setBlePinBruteforceAutoReconnect(value: Boolean) = this.setBlePinBruteforceAutoReconnectImpl(value)
    fun setBlePinBruteforceSessionKey(value: String) = this.setBlePinBruteforceSessionKeyImpl(value)
    fun setBlePinBruteforceWordlist(uri: Uri, name: String?) = this.setBlePinBruteforceWordlistImpl(uri, name)
    fun clearBlePinBruteforceWordlist() = this.clearBlePinBruteforceWordlistImpl()
    fun startBlePinAdvertising(name: String) = this.startBlePinAdvertisingImpl(name)
    fun stopBlePinAdvertising() = this.stopBlePinAdvertisingImpl()
    fun startBlePinBruteforce() = this.startBlePinBruteforceImpl()
    fun pauseBlePinBruteforce() = this.pauseBlePinBruteforceImpl()
    fun resumeBlePinBruteforce() = this.resumeBlePinBruteforceImpl()
    fun stopBlePinBruteforce() = this.stopBlePinBruteforceImpl()
    fun nextBlePinBruteforce() = this.nextBlePinBruteforceImpl()
    fun previousBlePinBruteforce() = this.previousBlePinBruteforceImpl()
    fun clearBlePinBruteforceSession() = this.clearBlePinBruteforceSessionImpl()
    fun forgetBlePinBond() = this.forgetBlePinBondImpl()
    fun disconnectBlePinPeer() = this.disconnectBlePinPeerImpl()
    fun refreshBlePinBruteforce() = this.refreshBlePinBruteforceImpl()
    fun setPinBruteforceAutoResume(value: Boolean) = this.setPinBruteforceAutoResumeImpl(value)
    fun setPinBruteforceSessionKey(value: String) = this.setPinBruteforceSessionKeyImpl(value)
    fun setPinBruteforceWordlist(uri: Uri, name: String?) = this.setPinBruteforceWordlistImpl(uri, name)
    fun clearPinBruteforceWordlist() = this.clearPinBruteforceWordlistImpl()
    fun startPinBruteforce() = this.startPinBruteforceImpl()
    fun stopPinBruteforce() = this.stopPinBruteforceImpl()
    fun clearPinBruteforce() = this.clearPinBruteforceImpl()
    fun refreshPinBruteforce() = this.refreshPinBruteforceImpl()

    fun startLd2450() = this.startLd2450Impl()
    fun stopLd2450() = this.stopLd2450Impl()
    fun refreshLd2450() = this.refreshLd2450Impl()
    fun setLd2450Pins(rxGpio: Int, txGpio: Int) =
        this.setLd2450PinsImpl(rxGpio, txGpio)
    fun setLd2450MaxRange(valueCm: Int) = this.setLd2450MaxRangeImpl(valueCm)
    fun setLd2450ZoneAlert(enabled: Boolean) = this.setLd2450ZoneAlertImpl(enabled)
    fun setLd2450MeshBroadcast(enabled: Boolean) = this.setLd2450MeshBroadcastImpl(enabled)
    fun setLd2450HeartbeatEnabled(enabled: Boolean) = this.setLd2450HeartbeatEnabledImpl(enabled)
    fun setLd2450ScanDuration(valueMs: Int) = this.setLd2450ScanDurationImpl(valueMs)
    fun setLd2450SleepDuration(valueMs: Int) = this.setLd2450SleepDurationImpl(valueMs)
    fun setLd2450LimitDotCount(enabled: Boolean) = this.setLd2450LimitDotCountImpl(enabled)
    fun setLd2450MaxDots(value: Int) = this.setLd2450MaxDotsImpl(value)

    fun refreshRfidStatus() = this.refreshRfidStatusImpl()
    fun saveRfidConfig(sdaGpio: Int, sclGpio: Int) =
        this.saveRfidConfigImpl(sdaGpio, sclGpio)
    fun startRfidScan() = this.startRfidScanImpl()
    fun stopRfidScan() = this.stopRfidScanImpl()
    fun clearRfidHistory() = this.clearRfidHistoryImpl()
    fun handleRfidDisconnected() = this.handleRfidDisconnectedImpl()

    fun refreshNrf24Status() = this.refreshNrf24StatusImpl()
    fun initNrf24() = this.initNrf24Impl()
    fun startNrf24RealtimeScan() = this.startNrf24RealtimeScanImpl()
    fun refreshCc1101Status() = this.refreshCc1101StatusImpl()
    fun initCc1101() = this.initCc1101Impl()
    fun startCc1101Spectrum() = this.startCc1101SpectrumImpl()
    fun stopCc1101(showStatus: Boolean = true) = this.stopCc1101Impl(showStatus)
    fun refreshCc1101Diagnostics() = this.refreshCc1101DiagnosticsImpl()
    fun setNrf24Pins(
        sck: Int,
        miso: Int,
        mosi: Int,
        csn: Int,
        ce: Int,
    ) = this.setNrf24PinsImpl(sck, miso, mosi, csn, ce)
    fun startNrf24Listening(
        channel: Int,
        rate: String,
        address: String,
        payloadSize: Int,
        dynamicPayload: Boolean,
    ) = this.startNrf24ListeningImpl(channel, rate, address, payloadSize, dynamicPayload)
    fun stopNrf24(showStatus: Boolean = true) = this.stopNrf24Impl(showStatus)
    fun scanNrf24(
        dwellMs: Int = 5,
        sampleIntervalMs: Int = 2,
        passes: Int = 1,
        includeCarrier: Boolean = false,
    ) = this.scanNrf24Impl(dwellMs, sampleIntervalMs, passes, includeCarrier)
    fun monitorNrf24(
        channel: Int,
        durationMs: Int = 10_000,
        bucketMs: Int = 500,
        sampleIntervalMs: Int = 1,
        rxWindowUs: Int = 200,
    ) = this.monitorNrf24Impl(channel, durationMs, bucketMs, sampleIntervalMs, rxWindowUs)
    fun refreshNrf24Diagnostics() = this.refreshNrf24DiagnosticsImpl()
    fun clearNrf24Packets() = this.clearNrf24PacketsImpl()
    fun clearNrf24Scan() = this.clearNrf24ScanImpl()
    fun handleNrf24Disconnected() = this.handleNrf24DisconnectedImpl()

    fun setAutoUpdateCheck(enabled: Boolean) = this.setAutoUpdateCheckImpl(enabled)

    fun setExcludeBetaReleases(enabled: Boolean) = this.setExcludeBetaReleasesImpl(enabled)

    fun setThemeMode(mode: NrThemeMode) {
        _themeMode.value = mode
        preferences.edit().putString(PREF_THEME_MODE, mode.name).apply()
    }

    fun setAccentColor(accentColor: NrAccentColor) {
        _accentColor.value = accentColor
        preferences.edit().putString(PREF_ACCENT_COLOR, accentColor.name).apply()
    }

    fun dismissFirmwareOnboarding() {
        _firmwareOnboardingDismissed.value = true
        preferences.edit().putBoolean(PREF_FIRMWARE_ONBOARDING_DISMISSED, true).apply()
    }

    private fun loadThemeMode(): NrThemeMode {
        val stored = preferences.getString(PREF_THEME_MODE, null) ?: return NrThemeMode.DARK
        return runCatching { NrThemeMode.valueOf(stored) }.getOrDefault(NrThemeMode.DARK)
    }

    private fun loadAccentColor(): NrAccentColor {
        val stored = preferences.getString(PREF_ACCENT_COLOR, null) ?: return NrAccentColor.LIME
        return runCatching { NrAccentColor.valueOf(stored) }.getOrDefault(NrAccentColor.LIME)
    }
    fun checkForUpdates(force: Boolean = false) = this.checkForUpdatesImpl(force)
    fun clearUpdateError() {
        _updateError.value = null
    }
    fun downloadAppUpdate() = this.downloadAppUpdateImpl()
    fun installAppUpdate() = this.installAppUpdateImpl()

    fun downloadFirmwareAsset(releaseTag: String, assetName: String) =
        this.downloadFirmwareAssetImpl(releaseTag, assetName)

    fun prepareFirmwareAssetSelection(releaseTag: String, assetName: String) =
        this.prepareFirmwareAssetSelectionImpl(releaseTag, assetName)
    fun downloadFirmwareUpdate() = this.downloadFirmwareUpdateForCurrentDeviceImpl()
    fun prepareFirmwareFlasherForUpdate() = this.prepareFirmwareFlasherForUpdateImpl()
    fun prepareFirmwareFlasherForDiagnostic(chip: String?, deviceId: Int? = null) =
        this.prepareFirmwareFlasherForDiagnosticImpl(chip, deviceId)
    fun armManualFirmwareRecovery(targetChip: String) =
        this.armManualFirmwareRecoveryImpl(targetChip)
    fun flashManualFirmwareNow() = this.flashManualFirmwareNowImpl()
    fun flashManualFirmwareWithReset() = this.flashManualFirmwareWithResetImpl()
    fun disarmManualFirmwareRecovery() = this.disarmManualFirmwareRecoveryImpl()
    fun onFirmwareFlasherScreenClosed() = this.onFirmwareFlasherScreenClosedImpl()
    fun clearUpdateDownloads() = this.clearUpdateDownloadsImpl()

    fun clearBadUsbPayload() = this.clearBadUsbPayloadImpl()

    fun saveDuckyScript(name: String, script: String) = this.saveDuckyScriptImpl(name, script)

    fun deleteDuckyScript(name: String) = this.deleteDuckyScriptImpl(name)

    fun importDuckyScript(name: String, script: String) =
        this.importDuckyScriptImpl(name, script)

    fun useBadUsbSavedScript(name: String) = this.useBadUsbSavedScriptImpl(name)

    fun useBleSavedScript(name: String) = this.useBleSavedScriptImpl(name)

    fun loadDuckyCatalog() = this.loadDuckyCatalogImpl()

    fun refreshDuckyCatalog() = this.refreshDuckyCatalogImpl()

    fun downloadDuckyCatalogPayload(payloadId: String) =
        this.downloadDuckyCatalogPayloadImpl(payloadId)

    fun armBadUsb(mscMode: Boolean) = this.armBadUsbImpl(mscMode)

    fun refreshStorage() = this.refreshStorageImpl()

    fun deleteStorageFile(name: String) = this.deleteStorageFileImpl(name)

    fun startMassStorage() = this.startMassStorageImpl()

    fun setEvilTwinHtmlFile(uri: Uri, name: String?) = this.setEvilTwinHtmlFileImpl(uri, name)

    fun clearEvilTwinHtmlFile() = this.clearEvilTwinHtmlFileImpl()

    fun setWifiAutoAuditCustomHtmlFile(uri: Uri, name: String?) =
        this.setWifiAutoAuditCustomHtmlFileImpl(uri, name)

    fun setFirmwareFlashFile(uri: Uri, name: String?) = this.setFirmwareFlashFileImpl(uri, name)


    fun clearFirmwareFlashFile() = this.clearFirmwareFlashFileImpl()

    fun selectFirmwareTarget(device: UsbDevice) = this.selectFirmwareTargetImpl(device)

    fun selectBadUsbTarget(device: UsbDevice) = this.selectBadUsbTargetImpl(device)

    fun startFirmwareFlash(
        targetChip: String,
        skipReset: Boolean,
        eraseBeforeFlash: Boolean = false,
        customOffset: Long? = null,
    ) = this.startFirmwareFlashImpl(
        targetChip = targetChip,
        skipReset = skipReset,
        eraseBeforeFlash = eraseBeforeFlash,
        customOffset = customOffset,
    )

    fun setFirmwareCustomOffsetMode(enabled: Boolean) =
        this.setFirmwareCustomOffsetModeImpl(enabled)

    fun setFirmwareCustomOffset(offset: Long?) =
        this.setFirmwareCustomOffsetImpl(offset)

    internal fun stopActiveOperations() {
        portalPcapJob?.cancel()
        portalPcapJob = null
        finalizePortalCaptureImpl(export = true)
        finishActiveCredentialSession()
        beaconStatusJob?.cancel()
        beaconStatusJob = null
        portalStatusJob?.cancel()
        portalStatusJob = null
        pcapJob?.cancel()
        pcapJob = null
        sniffDeauthJob?.cancel()
        sniffDeauthJob = null
        pmkidCaptureTimeoutJob?.cancel()
        pmkidCaptureTimeoutJob = null
        pmkidAssocTriggerJob?.cancel()
        pmkidAssocTriggerJob = null
        pmkidPendingResult = null
        pmkidPendingFrames = emptyList()
        autoPmkidJob?.cancel()
        autoPmkidJob = null
        autoPmkidStopRequested = false
        pmkidCombineArtifacts = false
        autoPmkidCombinedClearImpl()
        _pmkidCaptureState.update {
            it.copy(running = false, stopping = false, status = "PMKID capture stopped.")
        }
        bleStatusJob?.cancel()
        bleStatusJob = null
        wpsLockScanJob?.cancel()
        wpsLockScanJob = null
        _wpsLockDetector.update { it.copy(scanning = false) }
        wpsAttemptDetectJob?.cancel()
        wpsAttemptDetectJob = null
        wpsAttemptTargetScanJob?.cancel()
        wpsAttemptTargetScanJob = null
        _wpsAttemptDetector.update {
            it.copy(running = false, starting = false, scanningTargets = false)
        }

        _scanning.value = false
        _beaconRunning.value = false
        _portalRunning.value = false
        _portalStarting.value = false
        _portalStopping.value = false
        _portalCaptureActive.value = false
        _portalHtmlUploading.value = false
        _evilTwinHtmlUploading.value = false
        _sniffing.value = false
        _usbCaptureMode.value = UsbCaptureMode.NONE
        _deauthRunning.value = false
        _deauthDetectorRunning.value = false
        rogueApScanJob?.cancel()
        rogueApScanJob = null
        _rogueApRunning.value = false
        _rogueApScanning.value = false
        _clientPresenceRunning.value = false
        _probeMonitorRunning.value = false
        _hiddenApRunning.value = false
        _hiddenApStarting.value = false
        _hiddenApCurrentHopChannel.value = null
        deauthAlertClearJob?.cancel()
        deauthAlertClearJob = null
        deauthFpsResetJob?.cancel()
        deauthFpsResetJob = null
        _deauthDetectorActiveAlert.value = null
        _deauthDetectorCurrentHopChannel.value = null
        _deauthDetectorFramesPerSecond.value = 0
        _bleAdvertising.value = false
        _bleSessionActive.value = false
        _bleLinkConnected.value = false
        _bleConnected.value = false
        _bleScriptRunning.value = false
        _pinBruteforce.update { it.copy(state = "paused", starting = false) }
        _blePinBruteforce.update {
            it.copy(state = "paused", starting = false, bleAdvertising = false, bleConnected = false)
        }
        _ld2450.update {
            it.copy(
                active = false,
                starting = false,
                stopping = false,
                targets = emptyList(),
                targetCount = 0,
            )
        }
        _rfid.update {
            it.copy(
                connected = false,
                scanning = false,
                starting = false,
                stopping = false,
                configSaving = false,
            )
        }
        _nrf24.value = Nrf24UiState()
        _cc1101.value = Cc1101UiState()
        _storageLoading.value = false
        _badUsbUploading.value = false
        _bleScanStarting.value = false
        _bleScanRunning.value = false
        _bleScanOwner.value = null
        _bleScanStopping.value = false
        _bleProfileRunning.value = false
        this.clearBleRealtimeStateImpl()
        _portalMode.value = null

        runCatching { pcapWriter?.close() }
        pcapWriter = null
        _evilTwinCapturePath.value = null
        resetMeshRuntimeStateImpl()
        updateForegroundService()
    }

    fun importHtmlTemplate(uri: Uri, name: String?) = this.importHtmlTemplateImpl(uri, name)

    fun loadHtmlTemplates() = this.loadHtmlTemplatesImpl()

    fun refreshHtmlTemplates() = this.refreshHtmlTemplatesImpl()

    fun renameHtmlTemplate(id: String, name: String) = this.renameHtmlTemplateImpl(id, name)

    fun deleteHtmlTemplate(id: String) = this.deleteHtmlTemplateImpl(id)

    fun useHtmlTemplateForPortal(id: String) = this.useHtmlTemplateForPortalImpl(id)

    fun useHtmlTemplateForEvilTwin(id: String) = this.useHtmlTemplateForEvilTwinImpl(id)

    fun clearHtmlTemplateMessage() {
        _htmlTemplateMessage.value = null
    }

    fun setPortalHtmlFile(uri: Uri, name: String?) = this.setPortalHtmlFileImpl(uri, name)

    fun clearPortalHtmlFile() = this.clearPortalHtmlFileImpl()

    fun startPortal(ssid: String, channel: Int, targetBssid: String) = this.startPortalImpl(ssid, channel, targetBssid)

    fun startEvilTwin(ssid: String, channel: Int, targetBssid: String) = this.startEvilTwinImpl(ssid, channel, targetBssid)







    fun clearEvilTwinPasswords() = this.clearEvilTwinPasswordsImpl()



    internal fun timestampNow(): String =
        LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    internal fun timeHmNow(): String =
        java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))



    internal fun upsertCredentialSessionLocked(session: CredentialSession) {
        val updated = (_credentialSessions.value.filterNot { it.id == session.id } + session)
            .sortedByDescending { it.startedAt }
        _credentialSessions.value = updated
        scope.launch(Dispatchers.IO) {
            runCatching { credentialStore.saveSessions(updated) }
        }
    }

    private fun finishActiveCredentialSessionLocked() {
        val session = activeCredentialSession ?: return
        activeCredentialSession = null

        // Do not persist empty sessions. A session is only meaningful once it
        // contains at least one submitted credential or verified result.
        if (session.credentials.isEmpty()) {
            return
        }

        val finished = session.copy(
            endedAt = session.endedAt ?: timestampNow(),
            pcapPath = session.pcapPath ?: portalPcapFile?.absolutePath,
        )
        upsertCredentialSessionLocked(finished)
    }

    internal fun finishActiveCredentialSession() {
        if (activeRemoteEvilTwinSession != null) {
            finishRemoteEvilTwinSessionImpl()
            return
        }
        synchronized(credentialLock) {
            finishActiveCredentialSessionLocked()
        }
    }

    fun deleteCredentialSession(id: String) = this.deleteCredentialSessionImpl(id)

    fun clearCredentialSessions() = this.clearCredentialSessionsImpl()

    fun removeDuplicateCredentialSessions() = this.removeDuplicateCredentialSessionsImpl()

    fun selectCrackerSource(type: CrackerSourceType) = this.selectCrackerSourceImpl(type)

    fun selectCrackerSession(session: CredentialSession?) = this.selectCrackerSessionImpl(session)

    fun selectCrackerCapturedHandshake(entry: CapturedHandshakeEntry) =
        this.selectCrackerCapturedHandshakeImpl(entry)

    fun setCrackerCustomPcap(uri: Uri, name: String?) = this.setCrackerCustomPcapImpl(uri, name)

    fun clearCrackerCustomPcap() = this.clearCrackerCustomPcapImpl()

    fun setCrackerImported22000(uri: Uri, name: String?) =
        this.setCrackerImported22000Impl(uri, name)

    fun setCrackerManualMode(enabled: Boolean) = this.setCrackerManualModeImpl(enabled)

    fun setCrackerManualSsid(value: String) = this.setCrackerManualSsidImpl(value)

    fun toggleCrackerTarget(id: String, selected: Boolean) =
        this.toggleCrackerTargetImpl(id, selected)

    fun selectAllCrackerTargets(selected: Boolean) =
        this.selectAllCrackerTargetsImpl(selected)

    fun setCrackerWordlist(uri: Uri, name: String?) = this.setCrackerWordlistImpl(uri, name)

    fun setCrackerManagedWordlist(uri: Uri, name: String?) =
        this.setCrackerManagedWordlistImpl(uri, name)

    fun clearCrackerWordlist() = this.clearCrackerWordlistImpl()

    fun startCracker() = this.startCrackerImpl()

    fun pauseCracker() = this.pauseCrackerImpl()

    fun resumeCracker() = this.resumeCrackerImpl()

    fun stopCracker() = this.stopCrackerImpl()

    fun resumeCrackerSession(id: String) = this.resumeCrackerSessionImpl(id)

    fun deleteCrackerSession(id: String) = this.deleteCrackerSessionImpl(id)

    fun clearCompletedCrackerSessions() = this.clearCompletedCrackerSessionsImpl()

    fun addPcap22000Inputs(uris: List<Uri>) = this.addPcap22000InputsImpl(uris)

    fun removePcap22000Input(index: Int) = this.removePcap22000InputImpl(index)

    fun clearPcap22000Inputs() = this.clearPcap22000InputsImpl()

    fun setPcap22000SsidOverride(bssid: String, ssid: String) =
        this.setPcap22000SsidOverrideImpl(bssid, ssid)

    fun removePcap22000SsidOverride(bssid: String) =
        this.removePcap22000SsidOverrideImpl(bssid)

    fun exportPcap22000(uri: Uri) = this.exportPcap22000Impl(uri)

    fun importWpsPixiePcap(uri: Uri, name: String?) = this.importWpsPixiePcapImpl(uri, name)

    fun importWpsPixieSerialLog(uri: Uri, name: String?) = this.importWpsPixieSerialLogImpl(uri, name)

    fun setWpsPixieAuthKey(value: String) = this.setWpsPixieAuthKeyImpl(value)

    fun startWpsPixieCrack() = this.startWpsPixieCrackImpl()

    fun stopWpsPixieCrack() = this.stopWpsPixieCrackImpl()

    fun clearWpsPixieMaterial() = this.clearWpsPixieMaterialImpl()

    fun scanWpsTargets() = this.scanWpsTargetsImpl()

    fun startWpsLockScan() = this.startWpsLockScanImpl()

    fun resetWpsLockDetector() = this.resetWpsLockDetectorImpl()

    fun scanWpsAttemptTargets() = this.startWpsAttemptTargetScanImpl()

    fun startWpsAttemptDetector(
        targets: List<NetworkTarget>,
        allChannels: Boolean,
        intervalMs: Int,
    ) = this.startWpsAttemptDetectorImpl(targets, allChannels, intervalMs)

    fun stopWpsAttemptDetector() = this.stopWpsAttemptDetectorImpl()

    fun resetWpsAttemptDetector() = this.resetWpsAttemptDetectorImpl()

    fun selectWpsTarget(target: NetworkTarget) = this.selectWpsTargetImpl(target)

    fun setWpsOnlyFilter(enabled: Boolean) = this.setWpsOnlyFilterImpl(enabled)
    fun setAutoPixieEnabled(enabled: Boolean) = this.setAutoPixieEnabledImpl(enabled)
    fun startAutoPixie(includeWeakTargets: Boolean = false) =
        this.startAutoPixieImpl(includeWeakTargets)
    fun setWpsCandidatePin(value: String) = this.setWpsCandidatePinImpl(value)
    fun useGeneratedWpsPin() = this.useGeneratedWpsPinImpl()

    fun setCrackerBackend(backend: WpaCrackerBackend) =
        this.setCrackerBackendImpl(backend)

    fun setCrackerWorkers(count: Int) = this.setCrackerWorkersImpl(count)

    fun runCrackerBenchmark(durationSeconds: Int, workerCount: Int) =
        this.runCrackerBenchmarkImpl(durationSeconds, workerCount)

    fun cancelCrackerBenchmark() = this.cancelCrackerBenchmarkImpl()

    fun scanCrackerHandshakes() = this.scanCrackerHandshakesImpl()

    fun scanCrackerHandshakesIfStale() = this.scanCrackerHandshakesIfStaleImpl()

    fun startWordlistGeneration(
        options: WordlistGeneratorOptions,
        outputUri: Uri,
        outputName: String,
        outputFormat: WordlistOutputFormat,
        overwriteExisting: Boolean = false,
    ) = this.startWordlistGenerationImpl(
        options,
        outputUri,
        outputName,
        outputFormat,
        overwriteExisting,
    )

    fun startManagedWordlistGeneration(
        options: WordlistGeneratorOptions,
        outputName: String,
        outputFormat: WordlistOutputFormat,
        overwriteExisting: Boolean = false,
    ) = this.startManagedWordlistGenerationImpl(
        options,
        outputName,
        outputFormat,
        overwriteExisting,
    )

    fun cancelWordlistGeneration() = this.cancelWordlistGenerationImpl()

    fun countWordlistCandidates(options: WordlistGeneratorOptions) =
        this.countWordlistCandidatesImpl(options)

    fun cancelWordlistCandidateCount() = this.cancelWordlistCandidateCountImpl()

    fun clearWordlistExactCount() = this.clearWordlistExactCountImpl()

    fun loadWordlistDownloadState() = this.loadWordlistDownloadStateImpl()

    fun downloadWordlistSource(sourceId: String) = this.downloadWordlistSourceImpl(sourceId)

    fun cancelWordlistDownload() = this.cancelWordlistDownloadImpl()

    fun refreshPcapManager() = this.refreshPcapManagerImpl()

    fun togglePcapManagerSelection(id: String, selected: Boolean) =
        this.togglePcapManagerSelectionImpl(id, selected)

    fun clearPcapManagerSelection() = this.clearPcapManagerSelectionImpl()

    fun deletePcapManagerEntries(ids: Set<String>) = this.deletePcapManagerEntriesImpl(ids)

    fun clearPcapManagerDeleteFeedback() = this.clearPcapManagerDeleteFeedbackImpl()

    fun openPcapManagerEntryInCracker(id: String) =
        this.openPcapManagerEntryInCrackerImpl(id)

    fun refreshManagedWordlists() = this.refreshManagedWordlistsImpl()

    fun importManagedWordlist(uri: Uri, name: String?) =
        this.importManagedWordlistImpl(uri, name)

    fun deleteManagedWordlist(uri: String) = this.deleteManagedWordlistImpl(uri)

    fun renameManagedWordlist(uri: String, newName: String) =
        this.renameManagedWordlistImpl(uri, newName)

    fun startWpsPixieLiveAttempt(pin: String? = null, source: WpsPinSource? = null) =
        this.startWpsPixieLiveAttemptImpl(pin, source)

    fun stopWpsPixieLiveAttempt() = this.stopWpsPixieLiveAttemptImpl()

    fun clearWpsPixieLiveLog() = this.clearWpsPixieLiveLogImpl()

    fun resetWpsPixieLiveScreen() = this.resetWpsPixieLiveScreenImpl()

    fun deleteWpsPin(bssid: String) = this.deleteWpsPinImpl(bssid)

    fun clearEvilTwinEventLog() = this.clearEvilTwinEventLogImpl()

    fun clearPortalEventLog() = this.clearPortalEventLogImpl()

    fun clearPortalVisitors() = this.clearPortalVisitorsImpl()

    fun clearEvilTwinVisitors() = this.clearEvilTwinVisitorsImpl()

    fun setRemoteHtmlFile(uri: Uri, name: String?) =
        this.setRemoteHtmlFileImpl(uri, name)

    fun kickPortalVisitor(mac: String) = this.kickPortalVisitorImpl(mac)

    fun stopPortal() = this.stopPortalImpl()


    fun setBlePayload(uri: Uri, name: String?) = this.setBlePayloadImpl(uri, name)

    fun clearBlePayload() = this.clearBlePayloadImpl()

    fun startBle(advertiseName: String) = this.startBleImpl(advertiseName)

    fun stopBle() = this.stopBleImpl()

    fun runBlePayload() = this.runBlePayloadImpl()

    fun selectSerialMonitorDevice(device: UsbSerialDevice?) = this.selectSerialMonitorDeviceImpl(device)

    fun setSerialMonitorBaud(baudRate: Int) = this.setSerialMonitorBaudImpl(baudRate)

    fun setSerialMonitorInput(value: String) = this.setSerialMonitorInputImpl(value)

    fun setSerialMonitorLineEnding(value: String) = this.setSerialMonitorLineEndingImpl(value)

    fun setSerialMonitorHexMode(enabled: Boolean) = this.setSerialMonitorHexModeImpl(enabled)

    fun setSerialMonitorShowTimestamps(enabled: Boolean) =
        this.setSerialMonitorShowTimestampsImpl(enabled)

    fun setSerialMonitorWrapLines(enabled: Boolean) =
        this.setSerialMonitorWrapLinesImpl(enabled)

    fun setSerialMonitorFollowOutput(enabled: Boolean) =
        this.setSerialMonitorFollowOutputImpl(enabled)

    fun setSerialMonitorTextSizeSp(sizeSp: Float) =
        this.setSerialMonitorTextSizeSpImpl(sizeSp)

    fun clearSerialMonitorLog() = this.clearSerialMonitorLogImpl()

    fun startSerialMonitor(device: UsbSerialDevice, baudRate: Int) = this.startSerialMonitorImpl(device, baudRate)

    fun stopSerialMonitor() = this.stopSerialMonitorImpl()

    fun sendSerialMonitorInput() = this.sendSerialMonitorInputImpl()

    fun exportSerialMonitorLog() = this.exportSerialMonitorLogImpl()

    fun markSerialMonitorPermissionRequested(device: UsbDevice) = this.markSerialMonitorPermissionRequestedImpl(device)
    fun markFirmwarePermissionRequested(device: UsbDevice) = this.markFirmwarePermissionRequestedImpl(device)


    /**
     * Realtime keyboard stream. [backspaces] are emitted first, then [inserted]
     * text. Firmware's Print::write handles '\b' as backspace and '\n' as Enter.
     */
    fun sendBleRealtimeInput(inserted: String, backspaces: Int) = this.sendBleRealtimeInputImpl(inserted, backspaces)

    fun sendBleSpecialKey(key: String) = this.sendBleSpecialKeyImpl(key)

    fun setBleModifierHold(enabled: Boolean) = this.setBleModifierHoldImpl(enabled)

    fun sendBleMouseMove(dx: Int, dy: Int) = this.sendBleMouseMoveImpl(dx, dy)

    fun sendBleMouseScroll(wheel: Int) = this.sendBleMouseScrollImpl(wheel)

    fun sendBleMouseButton(button: String, down: Boolean) = this.sendBleMouseButtonImpl(button, down)

    fun releaseBleMouseButtons() = this.releaseBleMouseButtonsImpl()

    fun startBleScan(active: Boolean, owner: BleScanOwner) =
        this.startBleScanImpl(active, owner)

    fun stopBleScan(owner: BleScanOwner) = this.stopBleScanImpl(owner)

    fun clearBleScan() = this.clearBleScanImpl()

    fun clearTrackers() = this.clearTrackersImpl()

    fun selectBleProfileTarget(device: BleDeviceObservation?) =
        this.selectBleProfileTargetImpl(device)

    fun startBleProfile() = this.startBleProfileImpl()

    fun stopBleProfile() = this.stopBleProfileImpl()

    fun clearBleProfile() = this.clearBleProfileImpl()

    fun setBleScanActive(active: Boolean) {
        _bleScanActive.value = active
    }

    fun refreshMeshStatus() = this.refreshMeshStatusImpl()

    fun setMeshPassphrase(value: String) = this.setMeshPassphraseImpl(value)

    fun setMeshKeyId(value: String) = this.setMeshKeyIdImpl(value)

    fun setMeshChannel(value: Int) = this.setMeshChannelImpl(value)

    fun changeMeshChannel(channel: Int) = this.changeMeshChannelImpl(channel)

    fun verifyMeshPassphrase(passphrase: String) = this.verifyMeshPassphraseImpl(passphrase)

    fun provisionMesh(passphrase: String, keyId: String? = null, channel: Int = 1) =
        this.provisionMeshImpl(passphrase, keyId, channel)

    fun provisionMeshWithSavedCredentials() =
        this.provisionMeshWithSavedCredentialsImpl()

    fun authenticateAndActivateMesh(passphrase: String) =
        this.authenticateAndActivateMeshImpl(passphrase)

    fun authenticateAndActivateStoredMesh() =
        this.authenticateAndActivateStoredMeshImpl()

    fun forgetMeshPassphrase() = this.forgetMeshPassphraseImpl()

    fun deactivateMesh() = this.deactivateMeshImpl()

    fun clearMeshKeys() = this.clearMeshKeysImpl()

    fun clearMeshNodes() {
        _meshNodes.value = emptyList()
        _meshPeerCount.value = 0
        // Rebuild from the firmware's authoritative peer snapshot so online
        // nodes return immediately instead of waiting for another join event.
        if (session != null) {
            refreshMeshStatusImpl()
        }
    }

    fun clearMeshError() {
        _meshLastError.value = null
    }

    fun clearMeshSetupMessage() {
        _meshSetupMessage.value = null
    }

    fun setBleModifier(key: String, down: Boolean) = this.setBleModifierImpl(key, down)





    fun startDeauth(
        targets: List<NetworkTarget>,
        client: String,
        count: Int,
        intervalMs: Int,
        loopMode: Boolean = false,
    ) = this.startDeauthImpl(
        targets,
        client,
        count,
        intervalMs,
        loopMode,
    )

    fun stopDeauth() = this.stopDeauthImpl()

    fun startDeauthDetector(band: WifiBand = WifiBand.AUTO) = this.startDeauthDetectorImpl(band)

    fun stopDeauthDetector() = this.stopDeauthDetectorImpl()

    fun clearDeauthDetectorFeed() {
        _deauthDetectorFeed.value = emptyList()
    }

    fun setDeauthDetectorFeedFilter(filter: DeauthFeedFilter) {
        _deauthDetectorFeedFilter.value = filter
    }

    fun setDeauthDetectorChannelMode(mode: DeauthChannelMode) {
        _deauthDetectorChannelMode.value = mode
    }

    fun setDeauthDetectorHopIntervalMs(intervalMs: Int) {
        _deauthDetectorHopIntervalMs.value = intervalMs.coerceIn(100, 2_000)
    }

    fun selectDeauthDetectorTarget(target: NetworkTarget?) {
        _deauthDetectorSelectedTarget.value = target
        target?.let { _deauthDetectorChannel.value = com.swp81x.nrsuite.core.wifi.normalizeWifiChannel(it.channel, fallback = 1) }
    }

    fun startBeacon(ssids: List<String>, channel: Int, intervalMs: Int, hidden: Boolean, randomBssid: Boolean) = this.startBeaconImpl(ssids, channel, intervalMs, hidden, randomBssid)

    fun stopBeacon() = this.stopBeaconImpl()


    fun startSniff(request: SniffRequest) = this.startSniffImpl(request)
    fun startPmkidCapture(request: PmkidCaptureRequest) = this.startPmkidCaptureImpl(request)
    fun stopPmkidCapture() = this.stopPmkidCaptureImpl()
    fun setAutoPmkidEnabled(enabled: Boolean) = this.setAutoPmkidEnabledImpl(enabled)
    fun startAutoPmkid() = this.startAutoPmkidImpl()
    fun stopAutoPmkid() = this.stopAutoPmkidImpl()
    fun clearPmkidCapture() {
        if (!_sniffing.value) {
            pmkidPendingResult = null
            pmkidPendingFrames = emptyList()
            _pmkidCaptureState.value = PmkidCaptureUiState()
        }
    }

    fun stopSniff() = this.stopSniffImpl()

    fun confirmCaptureOverwrite() = this.confirmCaptureOverwriteImpl()

    fun cancelCaptureOverwrite() = this.cancelCaptureOverwriteImpl()

    fun startAutoHandshake(config: AutoHandshakeConfig) = this.startAutoHandshakeImpl(config)

    fun stopAutoHandshake() = this.stopAutoHandshakeImpl()

    fun resumeAutoHandshake(sessionId: String) = this.resumeAutoHandshakeImpl(sessionId)

    fun deleteAutoHandshakeSession(sessionId: String) = this.deleteAutoHandshakeSessionImpl(sessionId)

    fun clearAutoHandshakeSessions() = this.clearAutoHandshakeSessionsImpl()

    fun setPwnModeEnabled(enabled: Boolean) = this.setPwnModeEnabledImpl(enabled)

    fun addPwnPassword(password: String) = this.addPwnPasswordImpl(password)
    fun importPwnWordlist(uri: Uri) = this.importPwnWordlistImpl(uri)

    fun removePwnPassword(password: String) = this.removePwnPasswordImpl(password)
    fun clearPwnPasswords() = this.clearPwnPasswordsImpl()

    fun deleteCapturedHandshake(entry: CapturedHandshakeEntry) = this.deleteCapturedHandshakeImpl(entry)

    fun openCaptureInCracker(entry: CapturedHandshakeEntry) = this.openCaptureInCrackerImpl(entry)

    fun resetNrugochiStats() = this.resetNrugochiStatsImpl()

    internal fun activeRadioLabel(includeBle: Boolean = true): String? {
        // BLE HID PIN Bruteforce is hidden/experimental. Do not let stale
        // persisted state from the hidden module block unrelated Wi-Fi
        // modules. Its SDK/state is retained for future reuse only.
        if (includeBle && (_bleSessionActive.value || _bleAdvertising.value || _bleConnected.value)) {
            return "BLE HID"
        }
        if (includeBle && (_bleScanStarting.value || _bleScanRunning.value || _bleScanStopping.value)) {
            return "BLE Scanner"
        }
        if (includeBle && _bleProfileRunning.value) {
            return "BLE GATT Profile"
        }
        return when {
            autoHandshake.uiState.value.running -> "NRuGochi"
            _portalRunning.value -> {
                if (_portalMode.value == "evil_twin") "Evil Twin" else "Captive Portal"
            }
            _sniffing.value -> "Packet Capture"
            _beaconRunning.value -> "Beacon Broadcast"
            _deauthRunning.value -> "Deauthentication"
            _deauthDetectorRunning.value -> "Deauth Detector"
            _rogueApRunning.value -> "Rogue AP Detector"
            _rogueApScanning.value -> "Rogue AP baseline scan"
            _clientPresenceRunning.value -> "Client Detector"
            _probeMonitorRunning.value -> "Probe Request Monitor"
            _hiddenApStarting.value -> "Hidden AP Revealer starting"
            _hiddenApRunning.value -> "Hidden AP Revealer"
            _wpsAttemptDetector.value.scanningTargets ->
                "WPS Attempt Detector scan"
            _wpsAttemptDetector.value.starting || _wpsAttemptDetector.value.running ->
                "WPS Attempt Detector"
            _wpsLockDetector.value.scanning -> "WPS Lock Detector"
            _scanning.value -> "WiFi Scan"
            else -> null
        }
    }

    internal fun ensureRadioIdle(requested: String): Boolean {
        val active = activeRadioLabel()
        if (active == null) return true
        val message = "Cannot start $requested while $active is active. Stop $active first."
        appendLog(message, level = LogLevel.ERROR)
        _actionError.value = message
        return false
    }

    fun consumeActionError() {
        _actionError.value = null
    }

    fun consumeToastMessage() {
        _toastMessage.value = null
    }

    internal fun updateForegroundService() {
        val context = app
        val activeText = when {
            _firmwareFlashing.value ->
                "Firmware flash active · ${_firmwareFlashProgress.value.coerceIn(0, 100)}%"
            _wifiAutoAuditState.value.running -> {
                val audit = _wifiAutoAuditState.value
                when {
                    audit.stopping -> "WiFi Auto Audit · cleaning up modules"
                    audit.currentStage == com.swp81x.nrsuite.core.audit.WifiAutoAuditStage.WPA_CRACKER -> {
                        val percent = if (audit.crackerProgressKnown) {
                            " · ${(audit.crackerProgressFraction * 100f).toInt().coerceIn(0, 100)}%"
                        } else {
                            ""
                        }
                        "WiFi Auto Audit · cracking${audit.crackerCurrentTargetSsid.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}$percent"
                    }
                    else -> "WiFi Auto Audit · ${audit.currentStage?.label ?: "running"}" +
                        audit.target?.ssid?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                }
            }
            autoHandshake.uiState.value.running &&
                autoHandshake.uiState.value.phase != AutoHandshakePhase.STOPPING -> "NRuGochi active"
            _pinBruteforce.value.running -> "PIN bruteforce active"
            _ld2450.value.active -> "mmWave radar active"
            _rfid.value.running -> "RFID scan active"
            _nrf24.value.running -> "NRF24 external module active"
            _meshActive.value -> "Mesh active"
            _sniffing.value -> "Capture active"
            _beaconRunning.value -> "Beacon broadcast active"
            _portalRunning.value -> when (_portalMode.value) {
                "evil_twin" -> "Evil Twin active · ${_evilTwinMetrics.value.clientsAssociated} client(s)"
                else -> "Captive Portal active · ${_portalMetrics.value.clientsAssociated} client(s)"
            }
            _deauthRunning.value -> "Deauth burst active"
            _deauthDetectorRunning.value -> "Deauth detector active"
            _rogueApRunning.value -> "Rogue AP detector active"
            _clientPresenceRunning.value -> "Client detector active"
            _probeMonitorRunning.value -> "Probe Request Monitor active"
            _hiddenApStarting.value -> "Hidden AP Revealer scanning"
            _hiddenApRunning.value -> "Hidden AP revealer active"
            _wpsAttemptDetector.value.scanningTargets ->
                "WPS Attempt Detector scanning targets"
            _wpsAttemptDetector.value.starting || _wpsAttemptDetector.value.running ->
                "WPS Attempt Detector active · ${_wpsAttemptDetector.value.sessions.size} attempt(s)"
            _wpsLockDetector.value.scanning -> "WPS Lock Detector scanning"
            _bleScanStarting.value || _bleScanRunning.value || _bleScanStopping.value -> "BLE scanner active"
            _bleProfileRunning.value -> "BLE profile active"
            _bleConnected.value -> "BLE HID connected · ${_blePeer.value.ifBlank { "device" }}"
            _bleLinkConnected.value -> "BLE HID pairing"
            _bleSessionActive.value -> "BLE HID active"
            _bleAdvertising.value -> "BLE HID advertising"
            else -> null
        }
        val crackerIntent = Intent(context, WpaCrackerForegroundService::class.java)
        if (_crackerRunning.value && !_wifiAutoAuditState.value.running) {
            val total = _crackerSelectedTargetCount.value.coerceAtLeast(1)
            val current = (_crackerCurrentTargetIndex.value + 1).coerceAtMost(total)
            val testLabel = "target $current/$total"
            val detail = if (_crackerPaused.value) {
                "paused · $testLabel · ${_crackerTested.value} tested"
            } else {
                "$testLabel · ${_crackerTested.value} tested · " +
                    "${"%.0f".format(_crackerRecentSpeed.value)}/s now"
            }
            crackerIntent.action = WpaCrackerForegroundService.ACTION_START
            crackerIntent.putExtra(
                WpaCrackerForegroundService.EXTRA_TEXT,
                "${_crackerCurrentTargetSsid.value.ifBlank { "WPA cracker" }} · $detail",
            )
            if (_crackerProgressKnown.value) {
                crackerIntent.putExtra(
                    WpaCrackerForegroundService.EXTRA_PROGRESS,
                    (_crackerProgressFraction.value * 100f).toInt().coerceIn(0, 100),
                )
            } else if (!_crackerPaused.value) {
                crackerIntent.putExtra(WpaCrackerForegroundService.EXTRA_INDETERMINATE, true)
            }
            runCatching {
                if (crackerForegroundStarted) {
                    context.startService(crackerIntent)
                } else {
                    ContextCompat.startForegroundService(context, crackerIntent)
                    crackerForegroundStarted = true
                }
            }.onFailure { error ->
                crackerForegroundStarted = false
                appendLog("Cracker foreground service start blocked: ${error.message}", level = LogLevel.ERROR)
            }
        } else {
            runCatching { context.stopService(crackerIntent) }
            crackerForegroundStarted = false
        }

        val intent = Intent(context, NrSuiteForegroundService::class.java)
        if (activeText != null) {
            intent.action = NrSuiteForegroundService.ACTION_START
            intent.putExtra(NrSuiteForegroundService.EXTRA_TEXT, activeText)
            val smallIconRes = when {
                _firmwareFlashing.value -> com.swp81x.nrsuite.R.drawable.ic_stat_firmware
                _bleSessionActive.value ||
                    _bleConnected.value ||
                    _bleAdvertising.value ||
                    _bleScanStarting.value ||
                    _bleScanRunning.value ||
                    _bleScanStopping.value ||
                    _bleProfileRunning.value -> com.swp81x.nrsuite.R.drawable.ic_stat_ble
                else -> com.swp81x.nrsuite.R.drawable.ic_stat_nrsuite
            }
            intent.putExtra(
                NrSuiteForegroundService.EXTRA_SMALL_ICON,
                smallIconRes,
            )
            if (_firmwareFlashing.value) {
                intent.putExtra(
                    NrSuiteForegroundService.EXTRA_PROGRESS,
                    _firmwareFlashProgress.value.coerceIn(0, 100),
                )
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { error ->
                appendLog(
                    "Foreground service start blocked: ${error.message}",
                    level = LogLevel.ERROR,
                )
            }
        } else {
            runCatching { context.stopService(intent) }
        }
    }


    fun disconnect() {
        val fingerprint = activeDeviceFingerprint ?: run {
            stopActiveOperations()
            _connectionState.value = ConnectionState.Disconnected
            return
        }
        idleSession(fingerprint, stopOperations = true)
    }



    internal fun observe(fingerprint: String, session: NrSession) {
        val observers = listOf(
            scope.launch {
                var wasConnected = false
                session.state.collect { state ->
                    // A replaced session's observer may still be cancelling.
                    // Never let a stale session overwrite its replacement.
                    val tracked = deviceSessions[fingerprint]
                    if (tracked?.session !== session) return@collect

                    _deviceConnectionStates.update { it + (fingerprint to state) }
                    if (fingerprint == activeDeviceFingerprint) {
                        _connectionState.value = state
                    }

                    when (state) {
                        is ConnectionState.Connecting -> {
                            tracked?.opening = true
                            wasConnected = false
                        }
                        is ConnectionState.Connected -> {
                            tracked?.opening = false
                            tracked?.openedOnce = true
                            if (!wasConnected) {
                                this@MainViewModel.checkForUpdates()
                            }
                            wasConnected = true
                        }
                        is ConnectionState.Diagnosing -> {
                            tracked?.opening = true
                            wasConnected = false
                        }
                        is ConnectionState.Failed -> {
                            tracked?.opening = false
                            wasConnected = false
                        }
                        is ConnectionState.Disconnected -> {
                            tracked?.opening = false
                            wasConnected = false
                            if (fingerprint == activeDeviceFingerprint) {
                                this@MainViewModel.handleRfidDisconnectedImpl()
                                this@MainViewModel.handleNrf24DisconnectedImpl()
                                this@MainViewModel.handleCc1101DisconnectedImpl()
                                this@MainViewModel.handleLedDisconnectedImpl()
                            }
                        }
                    }
                    if (state is ConnectionState.Disconnected &&
                        tracked?.openedOnce == true
                    ) {
                        // A transport read/write failure surfaces as a clean
                        // Disconnected state. Remove the dead session and let
                        // refreshDevices drop it from the UI list.
                        scope.launch {
                            val current = deviceSessions[fingerprint]
                            if (current?.session === session) {
                                disconnectSession(
                                    fingerprint = fingerprint,
                                    stopOperations = fingerprint == activeDeviceFingerprint,
                                )
                            }
                        }
                    }
                }
            },
            scope.launch {
                session.logs.collect { appendLog(it) }
            },
            scope.launch {
                while (isActive) {
                    delay(5_000)
                    val tracked = deviceSessions[fingerprint]
                    if (tracked?.session !== session) break
                    if (session.state.value !is ConnectionState.Connected) continue
                    // Scan result transfer must not compete with periodic
                    // telemetry traffic on the UART bridge. NRF24 scans and
                    // monitors also produce their own event stream and must not
                    // be interrupted by a periodic STATUS request.
                    if (session.isScanOperationActive) continue
                    if (_nrf24.value.running) continue
                    if (_cc1101.value.running) continue
                    runCatching { session.refreshStatus() }
                }
            },
            scope.launch {
                session.events.collect { event ->
                    if (deviceSessions[fingerprint]?.session !== session) return@collect
                    if (fingerprint != activeDeviceFingerprint) return@collect
                    _events.update { (it + event).takeLast(100) }
                    when (event.optString("type")) {
                        "mesh_status",
                        "mesh_heartbeat",
                        "mesh_node_joined",
                        "mesh_node_left",
                        "mesh_sensor_report",
                        "mesh_activation_result",
                        "mesh_error" -> {
                            this@MainViewModel.handleMeshEventImpl(event)
                        }

                        "wps_pixie_progress",
                        "wps_pixie_wrong_pin",
                        "wps_pixie_psk",
                        "wps_pixie_error" -> {
                            this@MainViewModel.handleWpsPixieLiveEventImpl(event)
                        }

                        "wps_lock_ap" -> {
                            wpsLockEventsReceived.incrementAndGet()
                            this@MainViewModel.handleWpsLockApEventImpl(event)
                        }

                        "wps_attempt_session" -> {
                            this@MainViewModel.handleWpsAttemptSessionEventImpl(event)
                        }

                        "wps_ap_lock_state" -> {
                            this@MainViewModel.handleWpsAttemptLockStateEventImpl(event)
                        }

                        "scan_ap" -> {
                            wifiScanEventsReceived.incrementAndGet()
                            this@MainViewModel.handleScanApEventImpl(event)
                        }
                        "portal_viewed" -> {
                            if (_portalMode.value == "evil_twin") {
                                _evilTwinMetrics.update { it.copy(pageViews = it.pageViews + 1) }
                            } else {
                                _portalMetrics.update { it.copy(pageViews = it.pageViews + 1) }
                            }
                            val ip = event.optString("client_ip", "unknown")
                            appendLog("Portal viewed from $ip.")
                            this@MainViewModel.portalLogImpl("GET / from $ip")
                        }
                        "portal_client_seen" -> {
                            val mac = event.optString("mac", "unknown").ifBlank { "unknown" }
                            val ip = event.optString("ip", "unknown").ifBlank { "unknown" }
                            val userAgent = event.optString("user_agent", "").take(512)
                            val requestType = event.optString("request_type", "request").ifBlank { "request" }
                            val seenAt = java.time.LocalTime.now()
                                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
                            val visitor = PortalVisitor(
                                mac = mac,
                                ip = ip,
                                userAgent = userAgent,
                                requestType = requestType,
                                lastSeen = seenAt,
                            )
                            if (_portalMode.value == "evil_twin") {
                                _evilTwinVisitors.update { mergePortalVisitor(it, visitor) }
                            } else {
                                _portalVisitors.update { mergePortalVisitor(it, visitor) }
                            }
                            appendLog("Portal visitor $ip ($mac): $requestType")
                            this@MainViewModel.portalLogImpl(
                                "$requestType from $ip | MAC: $mac | UA: " +
                                    userAgent.ifBlank { "unknown" }
                            )
                        }
                        "portal_sta_count" -> {
                            val clients = event.optInt("clients", 0).coerceAtLeast(0)
                            if (_portalMode.value == "evil_twin") {
                                _evilTwinMetrics.update {
                                    it.copy(clientsAssociated = clients)
                                }
                            } else {
                                _portalMetrics.update {
                                    it.copy(clientsAssociated = clients)
                                }
                            }
                            this@MainViewModel.portalLogImpl(
                                "SoftAP clients connected: $clients"
                            )
                        }
                        "portal_client_kicked" -> {
                            val mac = event.optString("mac", "")
                            val reason = event.optString("reason", "manual")
                            if (mac.isNotBlank()) {
                                val update: (List<PortalVisitor>) -> List<PortalVisitor> = { visitors ->
                                    visitors.map { visitor ->
                                        if (visitor.mac.equals(mac, ignoreCase = true)) {
                                            visitor.copy(active = false, kicked = true)
                                        } else {
                                            visitor
                                        }
                                    }
                                }
                                if (_portalMode.value == "evil_twin") {
                                    _evilTwinVisitors.update(update)
                                } else {
                                    _portalVisitors.update(update)
                                }
                            }
                            this@MainViewModel.portalLogImpl(
                                "Visitor kicked: ${mac.ifBlank { "unknown" }} | reason: $reason"
                            )
                        }
                        "portal_dns_hijack" -> {
                            val clientIp = event.optString("client_ip", "unknown")
                            val destination = event.optString("destination", "unknown")
                            val count = event.optInt("count", 0)
                            val freeHeap = event.optLong("free_heap", -1)
                            val minFree = event.optLong("heap_min_free", -1)
                            val largest = event.optLong("heap_max_alloc", -1)
                            val heapText = if (freeHeap >= 0) {
                                " | heap=$freeHeap, min=$minFree, largest=$largest"
                            } else {
                                ""
                            }
                            appendLog(
                                "Captive DNS hijack response sent to $clientIp " +
                                    "for query to $destination (count=$count)$heapText."
                            )
                            this@MainViewModel.portalLogImpl(
                                "DNS hijack -> $clientIp | resolver: $destination | " +
                                    "count: $count$heapText"
                            )
                        }
                        "captive_data" -> handleCaptiveDataEventImpl(event)
                        "client_associated" -> {
                            // This event is filtered to the real target BSSID. It
                            // is useful context for deauth/reconnect activity but
                            // must not change the SoftAP client count; that count is
                            // reported by portal_sta_count.
                            val client = event.optString("client")
                            val rssi = event.optInt("rssi")
                            appendLog("Target client associated: $client ($rssi dBm).")
                            this@MainViewModel.portalLogImpl(
                                "Target client associated: $client ($rssi dBm)"
                            )
                            updateForegroundService()
                        }
                        "deauth_stats" -> {
                            val sent = event.optInt("sent_frames", _deauthSent.value)
                            val failed = event.optInt("failed_frames", _deauthFailed.value)
                            val elapsedMs = event.optLong("elapsed_ms", _deauthElapsedMs.value)
                            val pps = event.optDouble("pps", _deauthPps.value)
                            val status = event.optString("status", "finished")
                            val mode = event.optString("mode", "")
                            val eventChannel = event.optInt("channel", _deauthChannel.value)
                            _deauthSent.value = sent
                            _deauthFailed.value = failed
                            _deauthElapsedMs.value = elapsedMs
                            _deauthPps.value = pps
                            if (eventChannel > 0) {
                                _deauthChannel.value = eventChannel
                            }
                            if (failed > 0) {
                                appendLog("Deauth stats: $sent sent, $failed failed, ${"%.1f".format(pps)} pps.")
                            } else {
                                appendLog("Deauth stats: $sent frame(s) sent, ${"%.1f".format(pps)} pps.")
                            }
                            this@MainViewModel.portalLogImpl(
                                "Deauth stats: $sent sent, $failed failed"
                            )
                            if (status != "running") {
                                if (mode == "multi") {
                                    deauthNativeMultiActive = false
                                }
                                _deauthRunning.value = false
                                updateForegroundService()
                            }
                        }
                        "deauth_detected" -> this@MainViewModel.recordDeauthDetectorFrame(event)
                        "deauth_detector_hop" -> {
                            if (_deauthDetectorChannelMode.value == DeauthChannelMode.HOPPING) {
                                _deauthDetectorCurrentHopChannel.value = event.optInt(
                                    "channel",
                                    _deauthDetectorCurrentHopChannel.value ?: 1,
                                )
                            }
                        }
                        "client_detected" -> {
                            if (_clientPresenceRunning.value) {
                                this@MainViewModel.recordClientPresenceEvent(event)
                            }
                            this@MainViewModel.recordProbeMonitorEvent(event)
                        }
                        "ble_device" -> this@MainViewModel.recordBleDeviceEvent(event)
                        "ble_profile" -> this@MainViewModel.recordBleProfileEvent(event)
                        "ble_service" -> this@MainViewModel.recordBleServiceEvent(event)
                        "ble_characteristic" -> this@MainViewModel.recordBleCharacteristicEvent(event)
                        "hidden_ap" -> this@MainViewModel.recordHiddenApObservation(event)
                        "hidden_ssid_candidate" -> this@MainViewModel.recordHiddenSsidCandidate(event)
                        "hidden_ssid_resolved" -> this@MainViewModel.recordHiddenSsidResolved(event)
                        "hidden_ap_hop" -> {
                            _hiddenApCurrentHopChannel.value = event.optInt(
                                "channel",
                                _hiddenApCurrentHopChannel.value ?: 1,
                            )
                        }
                        "pin_session_status" -> this@MainViewModel.handlePinSessionStatusEvent(event)
                        "pin_attempt" -> this@MainViewModel.handlePinAttemptEvent(event)
                        "pin_range_done" -> this@MainViewModel.handlePinRangeDoneEvent(event)
                        "pin_range_error" -> this@MainViewModel.handlePinRangeErrorEvent(event)
                        "ble_pin_session_status" -> this@MainViewModel.handleBlePinSessionStatusEvent(event)
                        "ble_pin_attempt" -> this@MainViewModel.handleBlePinAttemptEvent(event)
                        "ble_pin_done" -> this@MainViewModel.handleBlePinDoneEvent(event)
                        "ble_pin_error" -> this@MainViewModel.handleBlePinErrorEvent(event)
                        "ble_pin_connection" -> this@MainViewModel.handleBlePinConnectionEvent(event)
                        "ld2450_targets" -> this@MainViewModel.handleLd2450TargetsEvent(event)
                        "ld2450_presence" -> this@MainViewModel.handleLd2450PresenceEvent(event)
                        "ld2450_error" -> this@MainViewModel.handleLd2450ErrorEvent(event)
                        "rfid_status" -> this@MainViewModel.handleRfidStatusEvent(event)
                        "rfid_tag" -> this@MainViewModel.handleRfidTagEvent(event)
                        "rfid_error" -> this@MainViewModel.handleRfidErrorEvent(event)
                        "nrf24_packet",
                        "nrf24_spectrum_frame",
                        "nrf24_channel",
                        "nrf24_monitor_bucket",
                        "nrf24_monitor_complete",
                        "nrf24_scan_complete" -> this@MainViewModel.handleNrf24EventImpl(event)
                        "cc1101_spectrum_frame" -> this@MainViewModel.handleCc1101SpectrumFrameImpl(event)
                        "ir_rx" -> this@MainViewModel.handleIrRxEvent(event)
                        "ir_error" -> {
                            _irErrorMessage.value = event.optString("msg")
                                .takeIf { it.isNotBlank() }
                                ?: "ESP32 IR error."
                        }
                        "ir_tx_done" -> Unit
                        "led_state" -> this@MainViewModel.handleLedStateEventImpl(event)
                        "led_error" -> this@MainViewModel.handleLedErrorEventImpl(event)
                        "mem" -> {
                            android.util.Log.i(
                                "NRSuiteFirmwareMem",
                                "device=$fingerprint $event",
                            )
                        }
                        "network_diag" -> {
                            android.util.Log.i(
                                "NRSuiteFirmwareDiag",
                                "device=$fingerprint $event",
                            )
                            val stage = event.optString("stage", "unknown")
                            val result = event.optString("result", "")
                            val error = event.optString("error", "")
                            appendLog(
                                "Firmware network diag: $stage $result" +
                                    error.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                                tag = "network-diag",
                            )
                        }
                        "heartbeat" -> Unit
                    }
                }
            },
        )

        deviceSessions[fingerprint]?.observers = observers
        val observedState = session.state.value
        _deviceConnectionStates.update { it + (fingerprint to observedState) }
        if (fingerprint == activeDeviceFingerprint) {
            _connectionState.value = observedState
            if (observedState is ConnectionState.Connected && observedState.networkRunning) {
                val alternative = deviceSessions.entries.firstOrNull { (key, entry) ->
                    key != fingerprint &&
                        (entry.session.state.value as? ConnectionState.Connected)?.networkRunning != true
                }
                if (alternative != null) {
                    _primaryFingerprint.value = alternative.key
                    _connectionState.value = alternative.value.session.state.value
                    appendLog(
                        "Active USB device moved to ${alternative.value.device.displayName}: " +
                            "the previous device is in Web Mode.",
                        tag = "USB",
                    )
                }
            }
        } else if (observedState is ConnectionState.Connected && !observedState.networkRunning) {
            val activeState = activeDeviceFingerprint
                ?.let { _deviceConnectionStates.value[it] as? ConnectionState.Connected }
            if (activeState?.networkRunning == true) {
                _primaryFingerprint.value = fingerprint
                _connectionState.value = observedState
                appendLog(
                    "Active USB device moved to ${deviceSessions[fingerprint]?.device?.displayName}: " +
                        "the previous device is in Web Mode.",
                    tag = "USB",
                )
            }
        }
    }

    /**
     * Soft disconnect: stop firmware modules and mark the UI/session idle, but
     * keep the USB transport open. Reconnecting can adopt this session instead
     * of doing a host-side close/open cycle that TinyUSB S2 devices do not
     * reliably recover from.
     */
    internal fun idleSession(fingerprint: String, stopOperations: Boolean = false) {
        val entry = deviceSessions[fingerprint] ?: return

        // Native TinyUSB CDC devices need idle-session reuse. External UART
        // bridges that use the native libusb bulk path also prefer reuse:
        // closing and reopening the Android UsbDeviceConnection on the same
        // bridge has proven unreliable, while the already-open native session
        // works.
        val canIdle = entry.device.driver is CdcAcmSerialDriver ||
            UsbSerialTransport.supportsNativeRaw(entry.device.driver)
        if (!canIdle) {
            appendLog("Closing UART bridge session instead of idling it.", tag = "USB")
            disconnectSession(fingerprint, stopOperations = stopOperations, sendStopAll = true)
            return
        }

        val wasPrimary = activeDeviceFingerprint == fingerprint

        if (stopOperations && wasPrimary) {
            stopActiveOperations()
        }

        appendLog("Idling ${entry.device.displayName}...", tag = "USB")
        deviceSessions.remove(fingerprint)
        entry.observers.forEach { it.cancel() }
        entry.opening = false
        idleDeviceSessions[fingerprint] = entry
        _deviceConnectionStates.update { it + (fingerprint to ConnectionState.Disconnected) }

        if (wasPrimary) {
            val next = deviceSessions.keys.firstOrNull()
            _primaryFingerprint.value = next
            _connectionState.value = next
                ?.let { _deviceConnectionStates.value[it] }
                ?: ConnectionState.Disconnected
        }
        updateForegroundService()
        _disconnectingFingerprints.update { it + fingerprint }

        scope.launch {
            runCatching { entry.session.sendCommand("STOP_ALL", timeoutMs = 1_500) }
            _disconnectingFingerprints.update { it - fingerprint }
        }
    }

    /**
     * Disconnect a session and wait for the asynchronous port teardown to finish.
     * This is required before opening the same physical USB device through a
     * different transport, such as the ROM-bootloader flasher.
     */
    internal suspend fun disconnectSessionAndAwait(
        fingerprint: String,
        stopOperations: Boolean = false,
        sendStopAll: Boolean = false,
    ) {
        disconnectSession(fingerprint, stopOperations, sendStopAll)

        val deadlineMs = System.currentTimeMillis() + DISCONNECT_TEARDOWN_WAIT_MS
        while (fingerprint in _disconnectingFingerprints.value &&
            System.currentTimeMillis() < deadlineMs
        ) {
            delay(50)
        }

        if (fingerprint in _disconnectingFingerprints.value) {
            appendLog(
                "Timed out waiting for USB teardown of $fingerprint; " +
                    "continuing may race the old connection.",
                level = LogLevel.ERROR,
                tag = "USB",
            )
        }
    }

    internal fun disconnectSession(
        fingerprint: String,
        stopOperations: Boolean = false,
        sendStopAll: Boolean = false,
    ) {
        val activeEntry = deviceSessions[fingerprint]
        val idleEntry = idleDeviceSessions[fingerprint]
        val entry = activeEntry ?: idleEntry ?: return
        val wasPrimary = activeEntry != null && activeDeviceFingerprint == fingerprint
        if (stopOperations && wasPrimary) {
            stopActiveOperations()
        }

        appendLog("Disconnecting ${entry.device.displayName}...", tag = "USB")
        deviceSessions.remove(fingerprint)
        idleDeviceSessions.remove(fingerprint)
        entry.observers.forEach { it.cancel() }
        _deviceConnectionStates.update { it - fingerprint }

        if (wasPrimary) {
            val next = deviceSessions.keys.firstOrNull()
            _primaryFingerprint.value = next
            _connectionState.value = next
                ?.let { _deviceConnectionStates.value[it] }
                ?: ConnectionState.Disconnected
        }

        _disconnectingFingerprints.update { it + fingerprint }
        scope.launch {
            try {
                // Keep the whole stop + close sequence atomic. Otherwise a fast
                // reconnect can open a new session while the old port is still
                // being torn down, which surfaces as controlTransfer/Already open.
                usbOperationMutex.withLock {
                    if (sendStopAll && entry.session.state.value is ConnectionState.Connected) {
                        runCatching { entry.session.sendCommand("STOP_ALL", timeoutMs = 1_500) }
                    }
                    runCatching { entry.session.disconnect() }
                }
                appendLog("Disconnected ${entry.device.displayName}.", tag = "USB")
                // The device list can still contain a just-detached device until
                // its UsbDeviceConnection is actually closed.
                runCatching { refreshDevices() }
            } finally {
                _disconnectingFingerprints.update { it - fingerprint }
            }
        }
        updateForegroundService()
    }

    internal fun disconnectInternal() {
        stopActiveOperations()
        (deviceSessions.keys + idleDeviceSessions.keys).toList().forEach { fingerprint ->
            disconnectSession(fingerprint, stopOperations = false)
        }
        _primaryFingerprint.value = null
        _connectionState.value = ConnectionState.Disconnected
        _deviceConnectionStates.value = emptyMap()
        updateForegroundService()
    }


    private fun ensureRootStructure(rootUri: Uri) {
        scope.launch(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(app, rootUri)
            if (root == null) {
                appendLog("Could not open the selected NRSuite root directory.")
                return@launch
            }

            val expectedDirectories = listOf("Pcap", "DuckyLibrary", "Logs", "Portals", "Wordlists")
            val readyDirectories = mutableListOf<String>()
            for (name in expectedDirectories) {
                val existing = root.findFile(name)
                if (existing != null) {
                    readyDirectories += name
                } else if (root.createDirectory(name) != null) {
                    readyDirectories += name
                } else {
                    appendLog("Could not create NRSuite/$name in the selected root.")
                }
            }
            root.findFile("DuckyLibrary")?.let { duckyLibrary ->
                listOf("Local", "Exports").forEach { name ->
                    if (duckyLibrary.findFile(name) == null) {
                        duckyLibrary.createDirectory(name)
                    }
                }
            }

            if (readyDirectories.isNotEmpty()) {
                appendLog("NRSuite root ready: ${readyDirectories.joinToString(", ")}.")
            }
        }
    }

    internal fun ensureChildDirectory(rootUri: Uri, name: String): DocumentFile? {
        val root = DocumentFile.fromTreeUri(app, rootUri) ?: return null
        return root.findFile(name) ?: root.createDirectory(name)
    }

    internal fun createPcapDocumentInDirectory(directoryUri: Uri, displayName: String): Uri {
        return DocumentsContract.createDocument(
            app.contentResolver,
            directoryUri,
            "application/vnd.tcpdump.pcap",
            displayName,
        ) ?: throw IOException("Storage provider did not create a document")
    }

    private fun createPcapDocument(treeUri: Uri, displayName: String): Uri {
        val resolver = app.contentResolver
        val parentDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocumentId)
        return DocumentsContract.createDocument(
            resolver,
            parentUri,
            "application/vnd.tcpdump.pcap",
            displayName,
        ) ?: throw IOException("Storage provider did not create a document")
    }

    internal fun displayNameForTreeUri(uri: Uri): String {
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        val fromDocumentId = documentId
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.trim()
        if (!fromDocumentId.isNullOrBlank()) {
            return fromDocumentId
        }
        return uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Selected folder"
    }

    internal fun exportPcapToRootIfConfigured(
        sourceFile: File?,
        force: Boolean = false,
        subdirectory: String = "Captures",
    ) {
        val rootUri = _exportDirectory.value ?: return
        if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0L) return

        val key = sourceFile.absolutePath
        synchronized(exportedCapturePaths) {
            if (!force && !exportedCapturePaths.add(key)) return
            exportedCapturePaths.add(key)
        }

        scope.launch(Dispatchers.IO) {
            runCatching {
                val pcapRoot = ensureChildDirectory(rootUri, "Pcap")
                val pcapDir = pcapRoot?.let { parent ->
                    parent.findFile(subdirectory) ?: parent.createDirectory(subdirectory)
                }
                val pcapDirUri = pcapDir?.uri ?: pcapRoot?.uri ?: rootUri
                val displayName = sourceFile.name
                val documentUri = createPcapDocumentInDirectory(pcapDirUri, displayName)
                app.contentResolver.openOutputStream(documentUri, "wt")?.use { output ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: throw IOException("Could not open export file")

                appendLog(
                    "PCAP exported to " +
                        "${displayNameForTreeUri(rootUri)}/Pcap/$subdirectory/$displayName",
                )
            }.onFailure { error ->
                synchronized(exportedCapturePaths) {
                    exportedCapturePaths.remove(key)
                }
                appendLog("Could not export PCAP: ${error.message}", level = LogLevel.ERROR)
            }
        }
    }


    internal fun appendLog(
        message: String,
        level: LogLevel = LogLevel.INFO,
        tag: String = "app",
    ) {
        val entry = LogEntry(
            timestamp = java.time.LocalTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")),
            level = level,
            tag = tag,
            message = message,
        )
        Log.d("NRSuite", "${entry.timestamp} [$level/$tag] $message")
        _logs.update { (it + entry).takeLast(300) }
    }

    companion object {
        private const val PREFERENCES_NAME = "nrsuite"
        private const val PREF_EXPORT_DIRECTORY = "export_directory_uri"
        private const val PREF_WIFI_CAPTURE_DIRECTORY = "wifi_capture_directory_uri"
        private const val PREF_HISTORY = "session_history"
        private const val PREF_RECENT_MODULES = "recent_modules"
        private const val PREF_THEME_MODE = "theme_mode"
        private const val PREF_ACCENT_COLOR = "accent_color"
        private const val PREF_FIRMWARE_ONBOARDING_DISMISSED = "firmware_onboarding_dismissed"
        private const val DISCONNECT_TEARDOWN_WAIT_MS = 8_000L
        internal val MAC_PATTERN = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
    }
}


/**
 * Applies a captive_data event to the same credential/session/notification
 * pipeline for both USB event delivery and remote API polling.
 */
internal fun MainViewModel.handleCaptiveDataEventImpl(event: JSONObject) {
    val data = event.optJSONObject("data")
    val stableData = data?.keys()?.asSequence()?.sorted()?.joinToString("&") { key ->
        "$key=${data.optString(key)}"
    }.orEmpty()
    val fingerprint = listOf(
        event.optString("ip", ""),
        event.optString("request_type", ""),
        event.optString("timestamp", ""),
        stableData,
    ).joinToString("|")
    val now = System.currentTimeMillis()
    val duplicate = synchronized(captiveEventDedupeLock) {
        val staleBefore = now - 10_000L
        recentCaptiveEventFingerprints.entries.removeAll { it.value < staleBefore }
        if (recentCaptiveEventFingerprints.containsKey(fingerprint)) {
            true
        } else {
            recentCaptiveEventFingerprints[fingerprint] = now
            while (recentCaptiveEventFingerprints.size > 64) {
                recentCaptiveEventFingerprints.remove(
                    recentCaptiveEventFingerprints.keys.first(),
                )
            }
            false
        }
    }
    if (duplicate) {
        appendLog("Ignored duplicate captive_data event from both USB and Remote API.")
        return
    }

    if (_portalMode.value == "evil_twin") {
        _evilTwinMetrics.update {
            it.copy(capturedPosts = it.capturedPosts + 1)
        }
    } else {
        _portalMetrics.update {
            it.copy(capturedPosts = it.capturedPosts + 1)
        }
    }
    val ip = event.optString("ip", "unknown")
    val userAgent = event.optString("user_agent", "")
    val fields = data?.keys()?.asSequence()?.joinToString(", ") { key ->
        "$key=${data.optString(key)}"
    } ?: ""
    appendLog("Captive data received from $ip.")
    this.portalLogImpl("POST /login from $ip | UA: $userAgent | data: $fields")
    val details = linkedMapOf<String, String>()
    data?.keys()?.forEach { key ->
        details[key] = data.optString(key)
    }

    val submittedPassword = extractCaptivePassword(data)
    val capturedAt = java.time.LocalTime.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
    val credential = CapturedCredential(
        value = submittedPassword.ifBlank { details.values.firstOrNull().orEmpty() },
        capturedAt = capturedAt,
        status = CredentialStatus.UNVERIFIED,
        source = if (_portalMode.value == "evil_twin") {
            CredentialSource.EVIL_TWIN
        } else {
            CredentialSource.PORTAL
        },
        details = details,
    )

    if (_portalMode.value == "evil_twin" && details.isNotEmpty()) {
        if (submittedPassword.isNotBlank()) {
            appendLog("Captured password candidate (${submittedPassword.length} chars).")
            _evilTwinPasswords.update {
                (it + CapturedPassword(submittedPassword, capturedAt)).takeLast(50)
            }
        }
        if (wifiAutoAuditEvilTwinCaptureActive) {
            // Auto Audit owns this Evil Twin run. Keep candidates only in the
            // audit-local snapshot so the dedicated Evil Twin/Credential
            // Manager surfaces do not gain a duplicate campaign session.
            if (submittedPassword.isNotBlank()) {
                this.verifyEvilTwinPasswordsImpl()
            }
            updateForegroundService()
            return
        }
        synchronized(credentialLock) {
            activeCredentialSession = activeCredentialSession
                ?.takeIf { it.source == CredentialSource.EVIL_TWIN }
                ?.let { it.copy(credentials = it.credentials + credential) }
        }
        recordRemoteEvilTwinCredentialCandidate(credential)
        _portalCredentials.update { (it + credential).takeLast(100) }
        appendLog("Evil Twin credential captured (${details.size} field(s)).")
        NrSuiteNotifications.notifyCredential(
            app,
            "Evil Twin credential received",
            "$ip · ${details.size} field(s)",
        )
        updateForegroundService()
        if (submittedPassword.isNotBlank()) {
            this.verifyEvilTwinPasswordsImpl()
        }
    } else if (_portalMode.value == "portal" && details.isNotEmpty()) {
        synchronized(credentialLock) {
            activeCredentialSession = activeCredentialSession
                ?.takeIf { it.source == CredentialSource.PORTAL }
                ?.let { it.copy(credentials = it.credentials + credential) }
        }
        _portalCredentials.update { (it + credential).takeLast(100) }
        appendLog("Portal credential captured (${details.size} field(s)).")
        NrSuiteNotifications.notifyCredential(
            app,
            "Portal credential received",
            "$ip · ${details.size} field(s)",
        )
        updateForegroundService()
    }
}
