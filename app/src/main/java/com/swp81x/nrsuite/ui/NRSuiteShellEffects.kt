package com.swp81x.nrsuite.ui

import android.app.Activity
import android.hardware.usb.UsbManager
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.cancelHostPortScanImpl
import com.swp81x.nrsuite.cancelLanHostPingImpl
import com.swp81x.nrsuite.deviceFingerprintImpl
import com.swp81x.nrsuite.core.log.NrSuiteMemoryLogger
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.terminal.TerminalConnectionState
import com.swp81x.nrsuite.core.terminal.shouldAttemptTerminalAutoconnect
import com.swp81x.nrsuite.core.wifi.WIFI_2G_CHANNELS
import com.swp81x.nrsuite.core.wifi.WifiBand
import com.swp81x.nrsuite.ui.components.UsbAttachPromptCard
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen

@Composable
internal fun NRSuiteToastEffect(viewModel: MainViewModel) {
    val context = LocalContext.current
    val toastMessage by viewModel.toastMessage.collectAsState()
    LaunchedEffect(toastMessage) {
        toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeToastMessage()
        }
    }
}

/**
 * Runs the small lifecycle/cleanup actions that must accompany navigation.
 * No feature state is owned here; the state flows are only collected so that
 * leaving a module performs the same cleanup as before.
 */
@Composable
internal fun NRSuiteModuleExitEffects(
    viewModel: MainViewModel,
    activeModuleId: String?,
    irRemoteReturnTarget: String?,
) {
    var previousActiveModuleId by remember { mutableStateOf<String?>(null) }

    // BSSID lookup state is intentionally temporary: leaving the module clears
    // the selected result and any nearby-AP discovery state. Saved history stays.
    LaunchedEffect(activeModuleId) {
        if (previousActiveModuleId == "lan_scanner" && activeModuleId != "lan_scanner") {
            viewModel.cancelHostPortScanImpl()
            viewModel.cancelLanHostPingImpl()
        }
        if (previousActiveModuleId == "mac_lookup" && activeModuleId != "mac_lookup") {
            viewModel.clearMacLookup()
        }
        if (previousActiveModuleId == "bssid_geolocation" &&
            activeModuleId != "bssid_geolocation"
        ) {
            viewModel.clearBssidGeolocation()
        }
        if (previousActiveModuleId == "ir" && activeModuleId != "ir") {
            viewModel.irFeature.stopIrTransmission()
            viewModel.irFeature.closeIrRemote()
        }
        if (previousActiveModuleId == "ir_search" &&
            activeModuleId != "ir_search" &&
            !(activeModuleId == "ir" && irRemoteReturnTarget == "ir_search")
        ) {
            viewModel.irFeature.stopIrSearch()
        }
        if (previousActiveModuleId == "ir_receiver" && activeModuleId != "ir_receiver") {
            viewModel.irFeature.stopIrEsp32Rx()
        }
        if (previousActiveModuleId == "ir_jammer" && activeModuleId != "ir_jammer") {
            viewModel.irFeature.stopIrJammer()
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
            viewModel.irFeature.clearIrMessages()
        }
        if (previousActiveModuleId in setOf("firmware", "settings") &&
            activeModuleId !in setOf("firmware", "settings")
        ) {
            viewModel.onFirmwareFlasherScreenClosed()
        }
        previousActiveModuleId = activeModuleId
    }
}

@Composable
internal fun NRSuiteModuleMemoryLoggingEffect(
    viewModel: MainViewModel,
    activeModuleId: String?,
) {
    val devices by viewModel.devices.collectAsState()
    val primaryFingerprint by viewModel.primaryFingerprint.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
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
}

@Composable
internal fun NRSuiteWifiNormalizationEffect(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val primaryFingerprint by viewModel.primaryFingerprint.collectAsState()
    val wifiBand by viewModel.wifiBand.collectAsState()
    val connected = connectionState as? ConnectionState.Connected
    val connectedChip = connected?.chip
    val deviceFeatures = connected?.features.orEmpty()
    val showWifiBandSelector = connectedChip == "ESP32-C5"
    val wifi5Supported = showWifiBandSelector && "wifi_5ghz" in deviceFeatures
    val reported5gChannels = connected?.allowed5gChannels.orEmpty()
    val wifi5Available = wifi5Supported && reported5gChannels.isNotEmpty()
    val allowed2gChannels = connected?.allowed2gChannels.orEmpty().ifEmpty { WIFI_2G_CHANNELS }
    val allowedWifiChannels = (
        allowed2gChannels + if (wifi5Available) reported5gChannels else emptyList()
        ).distinct()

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
    LaunchedEffect(showWifiBandSelector, wifiBand) {
        if (!showWifiBandSelector && wifiBand != WifiBand.AUTO) {
            viewModel.setWifiBand(WifiBand.AUTO)
        }
    }
}

@Composable
internal fun NRSuiteTerminalAutoconnectEffect(
    viewModel: MainViewModel,
    selectedTab: AppTab,
) {
    val terminalState by viewModel.terminalState.collectAsState()
    val terminalSettings by viewModel.terminalSettings.collectAsState()
    var terminalAppOpenAutoconnectAttempted by rememberSaveable { mutableStateOf(false) }
    var terminalAutoconnectAttempted by rememberSaveable { mutableStateOf(false) }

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
}

@Composable
private fun rememberAnyModuleRunning(viewModel: MainViewModel): Boolean {
    val sniffing by viewModel.sniffing.collectAsState()
    val beaconRunning by viewModel.beaconRunning.collectAsState()
    val deauthRunning by viewModel.deauthRunning.collectAsState()
    val deauthDetectorRunning by viewModel.deauthDetectorRunning.collectAsState()
    val rogueApRunning by viewModel.rogueApRunning.collectAsState()
    val clientPresenceRunning by viewModel.clientPresenceRunning.collectAsState()
    val hiddenApRunning by viewModel.hiddenApRunning.collectAsState()
    val hiddenApStarting by viewModel.hiddenApStarting.collectAsState()
    val portalRunning by viewModel.portalRunning.collectAsState()
    val bleSessionActive by viewModel.bleSessionActive.collectAsState()
    val bleAdvertising by viewModel.bleAdvertising.collectAsState()
    val bleScanRunning by viewModel.bleScanRunning.collectAsState()
    val bleProfileRunning by viewModel.bleProfileRunning.collectAsState()
    val meshActive by viewModel.meshActive.collectAsState()
    val crackerRunning by viewModel.crackerRunning.collectAsState()
    val wpsAttemptDetectorState by viewModel.wpsAttemptDetector.collectAsState()
    return sniffing || beaconRunning || deauthRunning || deauthDetectorRunning ||
        rogueApRunning || clientPresenceRunning || hiddenApRunning || hiddenApStarting ||
        portalRunning || bleSessionActive || bleAdvertising || bleScanRunning ||
        bleProfileRunning || meshActive || crackerRunning ||
        wpsAttemptDetectorState.running || wpsAttemptDetectorState.starting ||
        wpsAttemptDetectorState.scanningTargets
}

@Composable
internal fun NRSuiteKeepScreenOnEffect(viewModel: MainViewModel) {
    val anyModuleRunning = rememberAnyModuleRunning(viewModel)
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
}

@Composable
internal fun NRSuiteDeviceSwitchDialog(
    viewModel: MainViewModel,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val context = LocalContext.current
    val devices by viewModel.devices.collectAsState()
    val primaryFingerprint by viewModel.primaryFingerprint.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val anyModuleRunning = rememberAnyModuleRunning(viewModel)
    val connectedDeviceOptions = devices.filter { device ->
        deviceConnectionStates[viewModel.deviceFingerprintImpl(device.device)] is ConnectionState.Connected
    }
    if (connectedDeviceOptions.size <= 1) return

    AlertDialog(
        onDismissRequest = onDismiss,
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
                                onDismiss()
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
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
internal fun NRSuiteTopBarHost(
    viewModel: MainViewModel,
    title: String,
    showBack: Boolean,
    backDescription: String,
    onBack: () -> Unit,
    activeModuleId: String?,
    selectedCategory: String?,
    usbManager: UsbManager,
    onOpenCatalog: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowDeviceSwitchDialog: () -> Unit,
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val deviceConnectionStates by viewModel.deviceConnectionStates.collectAsState()
    val pendingPermissionRequests by viewModel.pendingPermissionRequests.collectAsState()
    val serialMonitorSelected by viewModel.serialMonitorSelected.collectAsState()
    val serialMonitorConnected by viewModel.serialMonitorConnected.collectAsState()
    val serialMonitorActiveDeviceId = serialMonitorSelected?.device?.deviceId?.takeIf {
        serialMonitorConnected
    }
    val connectedDeviceOptions = devices.filter { device ->
        deviceConnectionStates[viewModel.deviceFingerprintImpl(device.device)] is ConnectionState.Connected
    }
    val canSwitchActiveDevice = connectedDeviceOptions.size > 1
    val showConnectionStatus = activeModuleId != null || selectedCategory != null

    NRSuiteTopBar(
        title = title,
        showBack = showBack,
        backDescription = backDescription,
        onBack = onBack,
        connectionState = connectionState,
        hasDevices = devices.isNotEmpty(),
        hasPermission = devices.firstOrNull()?.let {
            usbManager.hasPermission(it.device)
        } == true,
        hasPendingPermissions = pendingPermissionRequests.any { deviceId ->
            deviceId != serialMonitorActiveDeviceId
        },
        showConnectionStatus = showConnectionStatus,
        onConnectionClick = if (canSwitchActiveDevice) {
            { onShowDeviceSwitchDialog() }
        } else {
            null
        },
        showCatalogAction = activeModuleId == null && selectedCategory == null,
        onOpenCatalog = onOpenCatalog,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
internal fun NRSuiteUsbAttachPromptSection(
    viewModel: MainViewModel,
    activeModuleId: String?,
    selectedCategory: String?,
    selectedTab: AppTab,
    permissionActions: UsbPermissionActions,
    onOpenDevices: () -> Unit,
) {
    val usbAttachPrompts by viewModel.usbAttachPrompts.collectAsState()
    val pendingPermissionRequests by viewModel.pendingPermissionRequests.collectAsState()
    val serialMonitorSelected by viewModel.serialMonitorSelected.collectAsState()
    val serialMonitorConnected by viewModel.serialMonitorConnected.collectAsState()
    val serialMonitorConnecting by viewModel.serialMonitorConnecting.collectAsState()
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
    if (!suppressUsbAttachPrompt) {
        visibleUsbAttachPrompts.takeLast(3).forEach { prompt ->
            UsbAttachPromptCard(
                prompt = prompt,
                onConnect = {
                    viewModel.dismissUsbAttachPrompt(prompt.deviceId)
                    permissionActions.connectOrRequestPermission(
                        prompt.device.device,
                        pendingPermissionRequests,
                    )
                },
                onOpenDevices = {
                    viewModel.dismissUsbAttachPrompt(prompt.deviceId)
                    onOpenDevices()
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
}
