package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.RemotePortalFeature
import com.swp81x.nrsuite.core.ble.BleScanOwner
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.WIFI_2G_CHANNELS
import com.swp81x.nrsuite.ui.components.ModuleCardSpec
import com.swp81x.nrsuite.ui.theme.NrTheme
import com.swp81x.nrsuite.ui.theme.NrSuiteColors
import com.swp81x.nrsuite.ui.theme.categoryColor

internal data class WifiRouteCapabilities(
    val connected: ConnectionState.Connected?,
    val isDeviceConnected: Boolean,
    val connectedChip: String?,
    val deviceFeatures: Set<String>,
    val showBandSelector: Boolean,
    val wifi5Available: Boolean,
    val wifi5UnavailableMessage: String,
    val allowedChannels: List<Int>,
)

@Composable
internal fun rememberWifiRouteCapabilities(viewModel: MainViewModel): WifiRouteCapabilities {
    val connectionState by viewModel.connectionState.collectAsState()
    return remember(connectionState) {
        val connected = connectionState as? ConnectionState.Connected
        val connectedChip = connected?.chip
        val deviceFeatures = connected?.features.orEmpty()
        val showBandSelector = connectedChip == "ESP32-C5"
        val wifi5Supported = showBandSelector && "wifi_5ghz" in deviceFeatures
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
        val allowed2gChannels = connected?.allowed2gChannels.orEmpty().ifEmpty { WIFI_2G_CHANNELS }
        val allowed5gChannels = if (wifi5Available) reported5gChannels else emptyList()
        WifiRouteCapabilities(
            connected = connected,
            isDeviceConnected = connected != null,
            connectedChip = connectedChip,
            deviceFeatures = deviceFeatures,
            showBandSelector = showBandSelector,
            wifi5Available = wifi5Available,
            wifi5UnavailableMessage = wifi5UnavailableMessage,
            allowedChannels = (allowed2gChannels + allowed5gChannels).distinct(),
        )
    }
}

internal data class IrRouteSupport(
    val connected: ConnectionState.Connected?,
    val deviceFeatures: Set<String>,
    val remoteIrReady: Boolean,
    val remoteIrConfigReady: Boolean,
    val replayBackendAvailable: Boolean,
    val txChipLabel: String,
    val rxChipLabel: String,
)

@Composable
internal fun rememberIrRouteSupport(viewModel: MainViewModel): IrRouteSupport {
    val connectionState by viewModel.connectionState.collectAsState()
    val irCapabilities by viewModel.irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irFeature.irTransmitBackend.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    return remember(connectionState, irCapabilities, irTransmitBackend, networkApiCheck) {
        val connected = connectionState as? ConnectionState.Connected
        val deviceFeatures = connected?.features.orEmpty()
        val remoteIrReady = networkApiCheck.kind == NetworkApiCheckKind.READY &&
            "remote_ir_tx" in networkApiCheck.features
        val remoteIrConfigReady = networkApiCheck.kind == NetworkApiCheckKind.READY &&
            "remote_ir_config" in networkApiCheck.features
        val replayBackendAvailable = when (irTransmitBackend) {
            IrTransmitBackend.PHONE -> irCapabilities.hasEmitter
            IrTransmitBackend.ESP32 -> connected != null &&
                "ir_tx" in deviceFeatures && connected.irTxGpio != null
            IrTransmitBackend.REMOTE -> remoteIrReady
            IrTransmitBackend.AUTO -> irCapabilities.hasEmitter ||
                (connected != null && "ir_tx" in deviceFeatures && connected.irTxGpio != null)
        }
        val txChipLabel = when (irTransmitBackend) {
            IrTransmitBackend.PHONE ->
                if (irCapabilities.hasEmitter) "TX: Phone" else "TX: Unavailable"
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
        val rxChipLabel = when {
            connected == null -> "RX: —"
            "ir_rx" !in deviceFeatures -> "RX: —"
            connected.irRxGpio != null -> "RX: GPIO ${connected.irRxGpio}"
            else -> "RX: Off"
        }
        IrRouteSupport(
            connected = connected,
            deviceFeatures = deviceFeatures,
            remoteIrReady = remoteIrReady,
            remoteIrConfigReady = remoteIrConfigReady,
            replayBackendAvailable = replayBackendAvailable,
            txChipLabel = txChipLabel,
            rxChipLabel = rxChipLabel,
        )
    }
}

internal data class ModuleAvailability(
    val available: Boolean,
    val statusLabel: String?,
    val statusColor: Color?,
)

internal fun resolveModuleAvailability(
    module: ModuleCardSpec,
    connected: ConnectionState.Connected?,
    deviceConnectionStates: Map<String, ConnectionState>,
    palette: NrSuiteColors,
): ModuleAvailability {
    val connectedChip = connected?.chip
    val isDeviceConnected = connected != null
    val deviceFeatures = connected?.features.orEmpty()
    val badUsbCapableConnected = deviceConnectionStates.values.any { state ->
        state is ConnectionState.Connected &&
            state.chip in setOf("ESP32-S2", "ESP32-S3") &&
            (state.features.isEmpty() || "badusb" in state.features)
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
    val runsWithoutDevice = module.id == "ducky" ||
        module.id == "remote_mode_config" ||
        module.id == "client_mode_config" ||
        module.id == "lan_scanner" ||
        module.id == "remote_handshake_capture" ||
        module.id == "remote_pmkid_capture" ||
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
        "remote_handshake_capture", "remote_pmkid_capture", "remote_portal", "remote_evil_twin" -> null
        "wifi" -> "wifi"
        "sniff", "handshake_capture_usb", "pmkid_capture" -> "sniff"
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
            module.id in setOf(
                "ble", "ble_scanner", "tracker_detector", "ble_profile",
                "badusb", "pin_bruteforce", "ble_pin_bruteforce",
            ) -> "Not supported"
            else -> "Firmware required"
        }
        else -> null
    }
    val availabilityColor = when (availabilityLabel) {
        null -> null
        "Device needed" -> palette.statusNeutral
        "Web mode active" -> palette.statusAmber
        "Unavailable" -> palette.statusNeutral.copy(alpha = 0.5f)
        "Not supported" -> palette.statusRed
        else -> palette.statusAmber
    }
    return ModuleAvailability(
        available = module.available && (!isDeviceConnected || supported),
        statusLabel = availabilityLabel,
        statusColor = availabilityColor,
    )
}

internal data class ModuleActivitySnapshot(
    val scanning: Boolean,
    val wifiContinuousScanActive: Boolean,
    val sniffing: Boolean,
    val beaconRunning: Boolean,
    val deauthRunning: Boolean,
    val deauthDetectorRunning: Boolean,
    val rogueApRunning: Boolean,
    val clientPresenceRunning: Boolean,
    val hiddenApRunning: Boolean,
    val autoHandshakeRunning: Boolean,
    val pwnModeQueueActive: Boolean,
    val portalRunning: Boolean,
    val portalMode: String?,
    val remotePortalRunning: Boolean,
    val remotePortalActiveFeature: RemotePortalFeature?,
    val remoteHandshakeCaptureActive: Boolean,
    val remoteHandshakeCaptureBusy: Boolean,
    val remoteHandshakeCapturePmkidMode: Boolean,
    val bleAdvertising: Boolean,
    val bleSessionActive: Boolean,
    val bleScanRunning: Boolean,
    val bleScanStarting: Boolean,
    val bleScanOwner: BleScanOwner?,
    val bleProfileRunning: Boolean,
    val blePinBruteforceRunning: Boolean,
    val crackerRunning: Boolean,
    val rfidRunning: Boolean,
    val wpsLockScanning: Boolean,
    val wpsAttemptStarting: Boolean,
    val wpsAttemptRunning: Boolean,
    val wpsAttemptScanningTargets: Boolean,
    val meshActive: Boolean,
    val ld2450Running: Boolean,
    val serialMonitorConnected: Boolean,
    val serialMonitorConnecting: Boolean,
    val firmwareFlashing: Boolean,
    val lanScanRunning: Boolean = false,
)

@Composable
internal fun rememberModuleActivitySnapshot(viewModel: MainViewModel): ModuleActivitySnapshot {
    val scanning by viewModel.scanning.collectAsState()
    val wifiContinuousScanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val sniffing by viewModel.sniffing.collectAsState()
    val beaconRunning by viewModel.beaconRunning.collectAsState()
    val deauthRunning by viewModel.deauthRunning.collectAsState()
    val deauthDetectorRunning by viewModel.deauthDetectorRunning.collectAsState()
    val rogueApRunning by viewModel.rogueApRunning.collectAsState()
    val clientPresenceRunning by viewModel.clientPresenceRunning.collectAsState()
    val hiddenApRunning by viewModel.hiddenApRunning.collectAsState()
    val autoHandshakeState by viewModel.autoHandshake.uiState.collectAsState()
    val pwnModeQueueState by viewModel.pwnModeQueueState.collectAsState()
    val portalRunning by viewModel.portalRunning.collectAsState()
    val portalMode by viewModel.portalMode.collectAsState()
    val remotePortalStatus by viewModel.remotePortalStatus.collectAsState()
    val remotePortalActiveFeature by viewModel.remotePortalActiveFeature.collectAsState()
    val remoteHandshakeCapture by viewModel.remoteHandshakeCapture.collectAsState()
    val remoteHandshakeCaptureBusy by viewModel.remoteHandshakeCaptureBusy.collectAsState()
    val bleAdvertising by viewModel.bleAdvertising.collectAsState()
    val bleSessionActive by viewModel.bleSessionActive.collectAsState()
    val bleScanRunning by viewModel.bleScanRunning.collectAsState()
    val bleScanStarting by viewModel.bleScanStarting.collectAsState()
    val bleScanOwner by viewModel.bleScanOwner.collectAsState()
    val bleProfileRunning by viewModel.bleProfileRunning.collectAsState()
    val blePinBruteforce by viewModel.blePinBruteforce.collectAsState()
    val crackerRunning by viewModel.crackerRunning.collectAsState()
    val rfid by viewModel.rfid.collectAsState()
    val wpsLockDetectorState by viewModel.wpsLockDetector.collectAsState()
    val wpsAttemptDetectorState by viewModel.wpsAttemptDetector.collectAsState()
    val meshActive by viewModel.meshActive.collectAsState()
    val ld2450 by viewModel.ld2450.collectAsState()
    val serialMonitorConnected by viewModel.serialMonitorConnected.collectAsState()
    val serialMonitorConnecting by viewModel.serialMonitorConnecting.collectAsState()
    val firmwareFlashing by viewModel.firmwareFlashing.collectAsState()
    val lanScanState by viewModel.lanScanState.collectAsState()
    return ModuleActivitySnapshot(
        scanning = scanning,
        wifiContinuousScanActive = wifiContinuousScanActive,
        sniffing = sniffing,
        beaconRunning = beaconRunning,
        deauthRunning = deauthRunning,
        deauthDetectorRunning = deauthDetectorRunning,
        rogueApRunning = rogueApRunning,
        clientPresenceRunning = clientPresenceRunning,
        hiddenApRunning = hiddenApRunning,
        autoHandshakeRunning = autoHandshakeState.running,
        pwnModeQueueActive = pwnModeQueueState.active,
        portalRunning = portalRunning,
        portalMode = portalMode,
        remotePortalRunning = remotePortalStatus.running,
        remotePortalActiveFeature = remotePortalActiveFeature,
        remoteHandshakeCaptureActive = remoteHandshakeCapture.captureActive,
        remoteHandshakeCaptureBusy = remoteHandshakeCaptureBusy,
        remoteHandshakeCapturePmkidMode = remoteHandshakeCapture.pmkidMode,
        bleAdvertising = bleAdvertising,
        bleSessionActive = bleSessionActive,
        bleScanRunning = bleScanRunning,
        bleScanStarting = bleScanStarting,
        bleScanOwner = bleScanOwner,
        bleProfileRunning = bleProfileRunning,
        blePinBruteforceRunning = blePinBruteforce.running,
        crackerRunning = crackerRunning,
        rfidRunning = rfid.running,
        wpsLockScanning = wpsLockDetectorState.scanning,
        wpsAttemptStarting = wpsAttemptDetectorState.starting,
        wpsAttemptRunning = wpsAttemptDetectorState.running,
        wpsAttemptScanningTargets = wpsAttemptDetectorState.scanningTargets,
        meshActive = meshActive,
        ld2450Running = ld2450.running,
        serialMonitorConnected = serialMonitorConnected,
        serialMonitorConnecting = serialMonitorConnecting,
        firmwareFlashing = firmwareFlashing,
        lanScanRunning = lanScanState.running || lanScanState.hostPortScan.isActive ||
            lanScanState.hostPing.running,
    )
}

private fun isModuleRunning(moduleId: String, activity: ModuleActivitySnapshot): Boolean {
    val bleScannerScanRunning = activity.bleScanRunning &&
        activity.bleScanOwner == BleScanOwner.SCANNER
    val bleScannerScanStarting = activity.bleScanStarting &&
        activity.bleScanOwner == BleScanOwner.SCANNER
    val trackerScanRunning = activity.bleScanRunning &&
        activity.bleScanOwner == BleScanOwner.TRACKER_DETECTOR
    val profileScanRunning = activity.bleScanRunning &&
        activity.bleScanOwner == BleScanOwner.PROFILE
    val profileScanStarting = activity.bleScanStarting &&
        activity.bleScanOwner == BleScanOwner.PROFILE
    return when (moduleId) {
        "wifi" -> activity.wifiContinuousScanActive
        "sniff", "handshake_capture_usb", "pmkid_capture" -> activity.sniffing
        "beacon" -> activity.beaconRunning
        "deauth" -> activity.deauthRunning
        "deauth_detector" -> activity.deauthDetectorRunning
        "rogue_ap" -> activity.rogueApRunning
        "client_presence" -> activity.clientPresenceRunning
        "hidden_ap" -> activity.hiddenApRunning
        "portal" -> activity.portalRunning && activity.portalMode == "portal"
        "evil_twin" -> activity.portalRunning && activity.portalMode == "evil_twin"
        "remote_handshake_capture" ->
            (activity.remoteHandshakeCaptureActive || activity.remoteHandshakeCaptureBusy) &&
                !activity.remoteHandshakeCapturePmkidMode
        "remote_pmkid_capture" ->
            (activity.remoteHandshakeCaptureActive || activity.remoteHandshakeCaptureBusy) &&
                activity.remoteHandshakeCapturePmkidMode
        "remote_portal" ->
            activity.remotePortalRunning &&
                activity.remotePortalActiveFeature == RemotePortalFeature.CAPTIVE_PORTAL
        "remote_evil_twin" ->
            activity.remotePortalRunning &&
                activity.remotePortalActiveFeature == RemotePortalFeature.EVIL_TWIN
        "wpa_cracker" -> activity.crackerRunning
        "nrugochi" -> activity.autoHandshakeRunning || activity.pwnModeQueueActive
        "ble" -> activity.bleSessionActive
        "ble_pin_bruteforce" -> activity.blePinBruteforceRunning
        "ble_scanner" -> bleScannerScanRunning || bleScannerScanStarting
        "tracker_detector" -> trackerScanRunning
        "ble_profile" -> activity.bleProfileRunning || profileScanRunning || profileScanStarting
        "wps_lock_detector" -> activity.wpsLockScanning
        "wps_attempt_detector" -> activity.wpsAttemptRunning ||
            activity.wpsAttemptStarting ||
            activity.wpsAttemptScanningTargets
        "mesh" -> activity.meshActive
        "ld2450" -> activity.ld2450Running
        "rfid" -> activity.rfidRunning
        "serial_monitor" -> activity.serialMonitorConnected || activity.serialMonitorConnecting
        "firmware" -> activity.firmwareFlashing
        "lan_scanner" -> activity.lanScanRunning
        else -> false
    }
}

@Composable
internal fun rememberLiveModules(viewModel: MainViewModel): List<ModuleCardSpec> {
    val connectionState by viewModel.connectionState.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val activity = rememberModuleActivitySnapshot(viewModel)
    val themePalette = NrTheme.colors
    val connected = connectionState as? ConnectionState.Connected
    return remember(connectionState, deviceConnectionStates, activity, themePalette) {
        modules.map { module ->
            val availability = resolveModuleAvailability(
                module = module,
                connected = connected,
                deviceConnectionStates = deviceConnectionStates,
                palette = themePalette,
            )
            val isRunning = when (module.id) {
                "remote_mode_config" ->
                    connected?.networkRunning == true && connected.networkMode == "ap"
                "client_mode_config" ->
                    connected?.networkRunning == true && connected.networkMode == "sta"
                else -> isModuleRunning(module.id, activity)
            }
            module.copy(
                // Keep cards tappable while no device is attached so the user can
                // see the connection requirement. Once connected, a firmware that
                // does not advertise the capability disables the card instead of
                // letting the user enter a screen that cannot work.
                available = availability.available,
                iconTint = categoryColor(
                    moduleAccentCategory(module.id, module.category) ?: module.category,
                    themePalette.isLight,
                ),
                statusLabel = availability.statusLabel,
                statusColor = availability.statusColor,
                isRunning = isRunning,
            )
        }.filterNot { module ->
            // NRF24/CC1101 are unfinished external-radio modules and are not
            // advertised by any current firmware build. Keep the implementation
            // available for development, but hide it from release UI.
            !EXTERNAL_RADIO_MODULES_ENABLED && module.id in EXTERNAL_RADIO_MODULE_IDS
        }
    }
}

@Composable
internal fun rememberModuleUnavailableMessage(
    viewModel: MainViewModel,
    activeModuleId: String?,
): String? {
    val connectionState by viewModel.connectionState.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val themePalette = NrTheme.colors
    val activeModule = modules.firstOrNull { it.id == activeModuleId }
    val statusLabel = activeModule?.let {
        resolveModuleAvailability(
            module = it,
            connected = connectionState as? ConnectionState.Connected,
            deviceConnectionStates = deviceConnectionStates,
            palette = themePalette,
        ).statusLabel
    }
    return activeModule?.let { module ->
        when (statusLabel) {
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
}
