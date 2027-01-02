package com.swp81x.nrsuite.ui

import android.hardware.usb.UsbManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.feature.ir.IrSearchCandidate
import com.swp81x.nrsuite.feature.ir.presentation.rememberIrUnavailableMessage
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.ui.theme.CategoryAccentTheme

@Composable
internal fun ModuleRouteHost(
    viewModel: MainViewModel,
    activeModuleId: String,
    usbManager: UsbManager,
    permissionActions: UsbPermissionActions,
    irOpenedFromFinder: Boolean,
    onNavigateModule: (String) -> Unit,
    onOpenIrRemote: (String) -> Unit,
    onOpenIrFromFinder: (IrSearchCandidate) -> Unit,
    onChooseRootDirectory: () -> Unit,
    terminalShortcutCreateRequested: Boolean,
    onTerminalShortcutsClosed: () -> Unit,
    onManageTerminalShortcutsFromSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeModule = modules.firstOrNull { it.id == activeModuleId }
    val screenAccentCategory = when (activeModuleId) {
        // WiFi Config is a global settings surface; keep the NRSuite accent
        // instead of the WiFi category violet.
        "wifi_config" -> null
        "rfid_config" -> "RFID"
        "sensor_config" -> "Sensors"
        else -> moduleAccentCategory(activeModuleId, activeModule?.category)
    }
    val unavailableMessage = if (activeModuleId == "ir") {
        rememberIrUnavailableMessage(
            irFeature = viewModel.irFeature,
            support = rememberIrRouteSupport(viewModel),
        )
    } else {
        rememberModuleUnavailableMessage(viewModel, activeModuleId)
    }

    CategoryAccentTheme(screenAccentCategory) {
        ModuleScreenScaffold(
            modifier = modifier,
            unavailableMessage = unavailableMessage,
        ) {
                when {
                    activeModuleId == "remote_mode_config" -> {
                        NetworkModeRoute(
                            viewModel = viewModel,
                            mode = NetworkModeSelection.ACCESS_POINT,
                            modifier = Modifier,
                        )
                    }
                    activeModuleId == "client_mode_config" -> {
                        NetworkModeRoute(
                            viewModel = viewModel,
                            mode = NetworkModeSelection.STATION,
                            modifier = Modifier,
                        )
                    }
                    activeModuleId == "lan_scanner" -> {
                        LanScannerRoute(viewModel = viewModel)
                    }
                    activeModuleId == "remote_handshake_capture" -> {
                        RemoteHandshakeCaptureModuleRoute(onNavigateModule = onNavigateModule)
                    }
                    activeModuleId == "remote_pmkid_capture" -> {
                        RemotePmkidCaptureRoute(
                            viewModel = viewModel,
                            onOpenCracker = { onNavigateModule("wpa_cracker") },
                        )
                    }
                    activeModuleId == "remote_portal" -> {
                        RemotePortalDemoModuleRoute()
                    }
                    activeModuleId == "remote_evil_twin" -> {
                        RemoteEvilTwinDemoModuleRoute(onNavigateModule = onNavigateModule)
                    }
                    activeModuleId == "led_control" -> {
                        LedControlRoute(viewModel = viewModel, modifier = Modifier)
                    }
                    activeModuleId == "wifi_config" -> WifiConfigRoute(viewModel)
                    activeModuleId == "wifi" -> WifiScanRoute(viewModel)
                    activeModuleId == "pmkid_capture" -> UsbPmkidCaptureRoute(viewModel)
                    activeModuleId == "probe_monitor" -> ProbeMonitorModuleRoute(viewModel)
                    activeModuleId == "channel_analyzer" -> ChannelAnalyzerModuleRoute(viewModel)
                    activeModuleId == "sniff" ||
                        activeModuleId == "handshake_capture_usb" -> {
                        CaptureModuleRoute(viewModel = viewModel, activeModuleId = activeModuleId)
                    }
                    activeModuleId == "beacon" -> BeaconModuleRoute(viewModel)
                    activeModuleId == "deauth" -> DeauthModuleRoute(viewModel)
                    activeModuleId == "wifi_auto_audit" -> WifiAutoAuditModuleRoute(viewModel)
                    activeModuleId == "nrugochi" -> NrugochiModuleRoute(
                        viewModel = viewModel,
                        onOpenCracker = { onNavigateModule("wpa_cracker") },
                    )
                    activeModuleId == "client_presence" -> ClientPresenceModuleRoute(viewModel)
                    activeModuleId == "wps_lock_detector" -> WpsLockDetectorModuleRoute(viewModel)
                    activeModuleId == "wps_attempt_detector" -> WpsAttemptDetectorModuleRoute(viewModel)
                    activeModuleId == "hidden_ap" -> HiddenApModuleRoute(viewModel)
                    activeModuleId == "deauth_detector" -> DeauthDetectorModuleRoute(viewModel)
                    activeModuleId in setOf(
                        "ir",
                        "ir_search",
                        "ir_receiver",
                        "ir_jammer",
                        "ir_config",
                    ) -> IrModuleRouteHost(
                        viewModel = viewModel,
                        activeModuleId = activeModuleId,
                        openedFromFinder = irOpenedFromFinder,
                        onOpenRemote = onOpenIrRemote,
                        onOpenMarkedRemote = onOpenIrFromFinder,
                        onChooseRootDirectory = onChooseRootDirectory,
                    )
                    activeModuleId == "mac_lookup" -> OfflineMacLookupModuleRoute(viewModel)
                    activeModuleId == "bssid_geolocation" -> BssidGeolocationModuleRoute(viewModel)
                    activeModuleId == "rogue_ap" -> RogueApModuleRoute(viewModel)
                    activeModuleId == "evil_twin" -> EvilTwinModuleHostRoute(viewModel)
                    activeModuleId == "credential_manager" -> CredentialManagerModuleRoute(viewModel)
                    activeModuleId == "wpa_cracker" -> WpaCrackerModuleRoute(
                        viewModel = viewModel,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "wordlist_generator" -> WordlistGeneratorModuleRoute(
                        viewModel = viewModel,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "wordlist_manager" -> WordlistManagerModuleRoute(
                        viewModel = viewModel,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "pcap22000" -> Pcap22000ModuleRoute(viewModel)
                    activeModuleId == "pcap_manager" -> PcapManagerModuleRoute(
                        viewModel = viewModel,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "wps_pixie_live" -> WpsPixieLiveModuleRoute(viewModel)
                    activeModuleId == "portal" -> PortalModuleHostRoute(viewModel)
                    activeModuleId == "storage" -> StorageModuleRoute(viewModel)
                    activeModuleId == "pin_bruteforce" -> PinBruteforceModuleRoute(viewModel)
                    activeModuleId == "ble_pin_bruteforce" -> BlePinBruteforceModuleRoute(viewModel)
                    activeModuleId == "sensor_config" -> SensorConfigModuleRoute(viewModel)
                    activeModuleId == "ld2450" -> Ld2450ModuleRoute(viewModel)
                    activeModuleId == "nrf24_config" -> Nrf24ConfigModuleHostRoute(viewModel)
                    activeModuleId == "nrf24" -> Nrf24ModuleHostRoute(viewModel)
                    activeModuleId == "cc1101_config" -> Cc1101ConfigModuleHostRoute(viewModel)
                    activeModuleId == "cc1101" -> Cc1101ModuleHostRoute(viewModel)
                    activeModuleId == "rfid" -> RfidModuleRoute(viewModel)
                    activeModuleId == "rfid_config" -> RfidConfigModuleRoute(viewModel)
                    activeModuleId == "badusb" -> BadUsbModuleRoute(
                        viewModel = viewModel,
                        usbManager = usbManager,
                        permissionActions = permissionActions,
                    )
                    activeModuleId == "ducky" -> DuckyScriptModuleRoute(
                        viewModel = viewModel,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "tracker_detector" -> TrackerDetectorModuleRoute(viewModel)
                    activeModuleId == "ble_profile" -> BleProfileModuleRoute(viewModel)
                    activeModuleId == "ble_scanner" -> BleScannerModuleRoute(viewModel)
                    activeModuleId == "ble" -> BleHidModuleRoute(viewModel)
                    activeModuleId == "devices" -> DeviceModuleHostRoute(
                        viewModel = viewModel,
                        usbManager = usbManager,
                        permissionActions = permissionActions,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "module_catalog" -> ModuleCatalogRoute(
                        viewModel = viewModel,
                        onNavigateModule = onNavigateModule,
                    )
                    activeModuleId == "mesh" -> MeshModuleRoute(viewModel)
                    activeModuleId == "serial_monitor" -> SerialMonitorModuleHostRoute(
                        viewModel = viewModel,
                        usbManager = usbManager,
                        permissionActions = permissionActions,
                    )
                    activeModuleId == "terminal_shortcuts" -> TerminalShortcutsModuleRoute(
                        viewModel = viewModel,
                        initialCreateShortcut = terminalShortcutCreateRequested,
                        onClose = onTerminalShortcutsClosed,
                    )
                    activeModuleId == "terminal_settings" -> TerminalSettingsModuleRoute(
                        viewModel = viewModel,
                        onManageShortcuts = onManageTerminalShortcutsFromSettings,
                    )
                    activeModuleId == "firmware" || activeModuleId == "settings" -> {
                        SettingsModuleRoute(
                            viewModel = viewModel,
                            flasherOnly = activeModuleId == "firmware",
                            usbManager = usbManager,
                            permissionActions = permissionActions,
                            onChooseExportDirectory = onChooseRootDirectory,
                            onNavigateModule = onNavigateModule,
                        )
                    }
                }
        }
    }
}
