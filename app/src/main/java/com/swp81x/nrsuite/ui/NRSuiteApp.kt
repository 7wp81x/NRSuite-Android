package com.swp81x.nrsuite.ui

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
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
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
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SettingsInputComposite
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WifiPassword
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.history.HistoryEntry
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.autoCheckNetworkTargetsImpl
import com.swp81x.nrsuite.refreshRemoteManagementApConnectivityImpl
import com.swp81x.nrsuite.manualCheckNetworkTargetsImpl
import com.swp81x.nrsuite.checkNetworkApiImpl
import com.swp81x.nrsuite.selectNetworkTargetImpl
import com.swp81x.nrsuite.stopNetworkModeImpl
import com.swp81x.nrsuite.stopRemoteWebModeImpl
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.NrSuiteApplication
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.usb.UsbSerialDevice
import com.swp81x.nrsuite.ui.components.ModuleCard
import com.swp81x.nrsuite.ui.components.ModuleCardSpec
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.theme.NRSuiteTheme
import com.swp81x.nrsuite.ui.theme.NrAccent
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.swp81x.nrsuite.core.log.LogEntry
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.ui.theme.LogBgError


internal enum class AppTab(val label: String) {
    HOME("Home"),
    DEVICES("Devices"),
    TERMINAL("Terminal"),
    LOGS("Logs"),
}

internal val WIFI_RECON_MODULE_IDS = listOf(
    "wifi",
    "channel_analyzer",
    "sniff",
    "pmkid_capture",
    "handshake_capture_usb",
    "probe_monitor",
    "hidden_ap",
)
internal val WIFI_ATTACK_MODULE_IDS =
    listOf(
        "wifi_auto_audit",
        "wps_pixie_live",
        "evil_twin",
        "portal",
        "nrugochi",
        "deauth",
        "beacon",
    )
internal val WIFI_DEFEND_MODULE_IDS =
    listOf("deauth_detector", "rogue_ap", "client_presence", "wps_lock_detector", "wps_attempt_detector")
internal val WIFI_ALL_MODULE_IDS =
    WIFI_RECON_MODULE_IDS + WIFI_ATTACK_MODULE_IDS + WIFI_DEFEND_MODULE_IDS

internal val WIFI_REMOTE_TAB_MODULE_IDS = listOf("remote_mode_config")
internal val REMOTE_RECON_MODULE_IDS = listOf("remote_handshake_capture", "remote_pmkid_capture")
internal val REMOTE_ATTACK_MODULE_IDS = listOf("remote_evil_twin", "remote_portal")
internal val REMOTE_DEFEND_MODULE_IDS = listOf<String>()

/** Remote-specific surfaces use the semantic remote accent, not the host category accent. */
internal val REMOTE_ACCENT_MODULE_IDS =
    (WIFI_REMOTE_TAB_MODULE_IDS + REMOTE_RECON_MODULE_IDS + REMOTE_ATTACK_MODULE_IDS).toSet()

internal fun moduleAccentCategory(moduleId: String?, fallback: String?): String? =
    if (moduleId != null && moduleId in REMOTE_ACCENT_MODULE_IDS) "Remote" else fallback

/** Radio-dependent modules that cannot run while the management AP/STA owns the radio. */
internal val RADIO_CONFLICT_MODULE_IDS = setOf(
    "wifi", "sniff", "pmkid_capture", "handshake_capture_usb", "hidden_ap", "probe_monitor", "channel_analyzer",
    "beacon", "deauth", "portal", "evil_twin", "nrugochi", "wifi_auto_audit",
    "deauth_detector", "rogue_ap", "client_presence",
    "wps_lock_detector", "wps_attempt_detector", "wps_pixie_live",
    "ble", "ble_scanner", "ble_profile", "tracker_detector",
    "ble_pin_bruteforce",
)

/** Feature cards shown under Network > Client Mode. Expand as AP+STA tools land. */
internal val CLIENT_MODE_FEATURE_MODULE_IDS = listOf<String>()
internal val NETWORK_MODULE_IDS =
    listOf("lan_scanner", "client_mode_config") + CLIENT_MODE_FEATURE_MODULE_IDS
internal const val EXTERNAL_RADIO_MODULES_ENABLED = false
internal val EXTERNAL_RADIO_MODULE_IDS = setOf(
    "nrf24",
    "nrf24_config",
    "nrf24_jammer_detection",
    "cc1101",
    "cc1101_config",
)
internal val IR_CATEGORY_MODULE_IDS =
    listOf("ir", "ir_receiver", "ir_search", "ir_jammer")

internal data class CategorySpec(
    val name: String,
    val icon: ImageVector,
    val iconTint: Color,
    val moduleIds: List<String>,
    val available: Boolean,
    val statusLabel: String? = null,
    val activityState: com.swp81x.nrsuite.ui.components.ModuleActivityState =
        com.swp81x.nrsuite.ui.components.ModuleActivityState.IDLE,
    val activityLabel: String? = null,
)

internal val modules = listOf(

    ModuleCardSpec(
        id = "remote_mode_config",
        title = "Remote Mode Config",
        description = "Configure the management AP and persistent Remote API.",
        icon = Icons.Default.Cloud,
        category = "WiFi",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "lan_scanner",
        title = "LAN Scanner",
        description = "Discover hosts, open TCP services, and a logical topology map on the local network.",
        icon = Icons.Default.Router,
        category = "Network",
        radio = "Phone LAN",
        available = true,
    ),

    ModuleCardSpec(
        id = "client_mode_config",
        title = "Client Mode Config",
        description = "Connect the ESP32 to an existing Wi-Fi network for USB-controlled AP+STA workflows.",
        icon = Icons.Default.Devices,
        category = "Network",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "remote_handshake_capture",
        title = "Handshake Capture",
        description = "Capture a target AP's EAPOL handshake over the Remote API.",
        icon = Icons.Default.Handshake,
        category = "WiFi",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "remote_pmkid_capture",
        title = "PMKID Capture",
        description = "Capture a target AP's M1 PMKID over the Remote API.",
        icon = Icons.Default.Key,
        category = "WiFi",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "remote_evil_twin",
        title = "Evil Twin",
        description = "Run Evil Twin and capture handshakes over the authenticated Remote API.",
        icon = Icons.Default.WifiTethering,
        category = "WiFi",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "remote_portal",
        title = "Captive Portal",
        description = "Run and monitor a captive portal over the authenticated Remote API.",
        icon = Icons.Default.Language,
        category = "WiFi",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "wifi",
        title = "WiFi Scan",
        description = "Active band-aware scan with SSID, BSSID, channel, RSSI, and security.",
        icon = Icons.Default.Wifi,
        category = "WiFi Recon",
        radio = "2.4 / 5 GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "sniff",
        title = "Packet Capture",
        description = "Capture all 802.11 frames and export PCAP with band-aware configuration.",
        icon = Icons.Default.FilterCenterFocus,
        category = "WiFi Recon",
        radio = "2.4 / 5 GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "pmkid_capture",
        title = "PMKID Capture",
        description = "Capture a target AP's M1 PMKID and export WPA*01 .22000.",
        icon = Icons.Default.Key,
        category = "WiFi Recon",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "handshake_capture_usb",
        title = "Handshake Capture",
        description = "Capture a selected target AP's EAPOL handshake.",
        icon = Icons.Default.Handshake,
        category = "WiFi Recon",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "hidden_ap",
        title = "Hidden AP Revealer",
        description = "Reveal hidden SSIDs from beacon and client traffic.",
        icon = Icons.Default.VisibilityOff,
        category = "WiFi Recon",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "probe_monitor",
        title = "Probe Request Monitor",
        description = "Aggregate nearby client probe requests by MAC, SSID, channel, and RSSI.",
        icon = Icons.Default.Sensors,
        category = "WiFi Recon",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "channel_analyzer",
        title = "WiFi Signal Graph",
        description = "Channel graph and nearby AP overview.",
        icon = Icons.Default.BarChart,
        category = "WiFi Recon",
        radio = "2.4 / 5 GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "beacon",
        title = "Beacon",
        description = "Broadcast custom or hidden SSIDs.",
        icon = Icons.Default.Campaign,
        category = "WiFi Attacks",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "deauth",
        title = "Deauth",
        description = "Send a targeted deauth burst to a BSSID.",
        icon = Icons.Default.Bolt,
        category = "WiFi Attacks",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "portal",
        title = "Captive Portal",
        description = "Start an AP and serve a custom HTML page.",
        icon = Icons.Default.Language,
        category = "WiFi Attacks",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "evil_twin",
        title = "Evil Twin",
        description = "Portal + deauth + EAPOL capture workflow.",
        icon = Icons.Default.WifiTethering,
        category = "WiFi Attacks",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "wifi_auto_audit",
        title = "WiFi Auto Audit",
        description = "Wifite-style capture and crack workflow for one authorized target.",
        icon = Icons.Default.PlayCircle,
        category = "WiFi Attacks",
        radio = "2.4 / 5 GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "nrugochi",
        title = "NRuGochi",
        description = "Pwnagotchi-style channel hunting with PMKID-first capture and handshake fallback.",
        icon = Icons.Default.TravelExplore,
        category = "WiFi Attacks",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "deauth_detector",
        title = "Deauth Detector",
        description = "Passively detect deauth and disassoc frames around you.",
        icon = Icons.Default.Security,
        category = "WiFi Defense",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "rogue_ap",
        title = "Rogue AP Detector",
        description = "Compare visible APs against a trusted baseline and OUI rules.",
        icon = Icons.Default.Router,
        category = "WiFi Defense",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "client_presence",
        title = "Client Detector",
        description = "Passively detect client management frames, with optional active reconnection triggering.",
        icon = Icons.Default.PersonSearch,
        category = "WiFi Defense",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "wps_lock_detector",
        title = "WPS Lock Detector",
        description = "Passively discover WPS access points and report locked, likely unlocked, or unknown lock state.",
        icon = Icons.Default.Lock,
        category = "WiFi Defense",
        radio = "2.4 / 5 GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "wps_attempt_detector",
        title = "WPS Attempt Detector",
        description = "Passively observe WPS Identity/M1–M8 activity with source-MAC vendor and risk context.",
        icon = Icons.Default.NotificationImportant,
        category = "WiFi Defense",
        radio = "2.4 / 5 GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "ble_scanner",
        title = "BLE Scanner",
        description = "Discover nearby BLE devices, services, and manufacturer data.",
        icon = Icons.AutoMirrored.Filled.BluetoothSearching,
        category = "BLE",
        radio = "BLE",
        available = true,
    ),

    ModuleCardSpec(
        id = "ble_profile",
        title = "BLE GATT Profile",
        description = "Read-only service and characteristic enumeration for a BLE device.",
        icon = Icons.Default.AccountTree,
        category = "BLE",
        radio = "BLE",
        available = true,
    ),

    ModuleCardSpec(
        id = "tracker_detector",
        title = "Tracker Detector",
        description = "Detect Find My / AirTag-style BLE tracker advertisements.",
        icon = Icons.Default.LocationSearching,
        category = "BLE",
        radio = "BLE",
        available = true,
    ),

    ModuleCardSpec(
        id = "ld2450",
        title = "mmWave Radar",
        description = "Track up to 3 targets with X/Y, distance, and speed.",
        icon = Icons.Default.Radar,
        category = "Sensors",
        radio = "24GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "mesh",
        title = "Mesh",
        description = "Provision, monitor, and control the ESP-NOW mesh.",
        icon = Icons.Default.SettingsInputAntenna,
        category = "Mesh",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "mac_lookup",
        title = "MAC Lookup",
        description = "Offline OUI/vendor lookup for a MAC or BSSID. No map or network request.",
        icon = Icons.Default.Search,
        category = "Utilities",
        radio = "Offline",
        available = true,
    ),

    ModuleCardSpec(
        id = "bssid_geolocation",
        title = "BSSID Geolocation",
        description = "Offline vendor lookup plus approximate Wi-Fi access-point location.",
        icon = Icons.Default.LocationOn,
        category = "Utilities",
        radio = "Wi-Fi",
        available = true,
    ),

    ModuleCardSpec(
        id = "credential_manager",
        title = "Credential Manager",
        description = "Review Evil Twin captures, offline crack results, and saved credentials.",
        icon = Icons.Default.VpnKey,
        category = "Data",
        available = true,
    ),

    ModuleCardSpec(
        id = "wpa_cracker",
        title = "WPA/WPA2 Cracker",
        description = "Offline handshake verification against a wordlist.",
        icon = Icons.Default.Key,
        category = "Utilities",
        radio = "2.4GHz",
        available = true,
    ),
    ModuleCardSpec(
        id = "pcap22000",
        title = "PCAP to .hs22000",
        description = "Merge captures and export Hashcat mode 22000 handshakes.",
        icon = Icons.Default.FileDownload,
        category = "Utilities",
        available = true,
    ),
    ModuleCardSpec(
        id = "pcap_manager",
        title = "PCAP Manager",
        description = "Inspect, deduplicate, share, and safely manage saved capture files.",
        icon = Icons.Default.FolderOpen,
        category = "Data",
        available = true,
    ),
    ModuleCardSpec(
        id = "wordlist_generator",
        title = "Wordlist Generator",
        description = "Build token-combination wordlists with case, leet, and suffix variants.",
        icon = Icons.Default.Edit,
        category = "Utilities",
        available = true,
    ),
    ModuleCardSpec(
        id = "wordlist_manager",
        title = "Wordlist Manager",
        description = "Import, validate, rename, and manage wordlists under NRSuite/Wordlists.",
        icon = Icons.AutoMirrored.Filled.ListAlt,
        category = "Data",
        available = true,
    ),
    ModuleCardSpec(
        id = "wps_pixie_live",
        title = "WPS Pixie Dust",
        description = "Try a likely PIN, crack if needed, and recover the WPS PSK.",
        icon = Icons.Default.WifiPassword,
        category = "WiFi Attacks",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "ducky",
        title = "DuckyScript Studio",
        description = "Manage, edit, and reuse DuckyScript payloads for BadUSB and BLE HID.",
        icon = Icons.Default.Code,
        category = "Utilities",
        available = true,
    ),

    ModuleCardSpec(
        id = "badusb",
        title = "BadUSB",
        description = "Native USB HID payloads.",
        icon = Icons.Default.Keyboard,
        category = "HID",
        radio = "USB",
        available = true,
    ),

    ModuleCardSpec(
        id = "pin_bruteforce",
        title = "PIN Bruteforce",
        description = "Supervised HID PIN range and wordlist testing.",
        icon = Icons.Default.Pin,
        category = "HID",
        radio = "USB",
        available = true,
    ),

    ModuleCardSpec(
        id = "ble",
        title = "BLE HID",
        description = "BadBLE payloads and realtime keyboard input.",
        icon = Icons.Default.Bluetooth,
        category = "HID",
        radio = "BLE",
        available = true,
    ),

    ModuleCardSpec(
        id = "storage",
        title = "Mass Storage",
        description = "Browse and manage files on the device.",
        icon = Icons.Default.Storage,
        category = "Data",
        radio = "USB",
        available = true,
    ),

    ModuleCardSpec(
        id = "firmware",
        title = "Firmware Flasher",
        description = "Flash a complete merged firmware image over the USB ROM bootloader.",
        icon = Icons.Default.Memory,
        category = "Hardware",
        radio = "USB",
        available = true,
    ),

    ModuleCardSpec(
        id = "serial_monitor",
        title = "Serial Monitor",
        description = "Raw USB serial monitor for any ESP32 or USB-UART firmware.",
        icon = Icons.Default.Terminal,
        category = "Hardware",
        radio = "USB",
        available = true,
    ),

    ModuleCardSpec(
        id = "led_control",
        title = "LED Control",
        description = "Configure GPIO or WS2812 LEDs and run non-blocking lighting effects.",
        icon = Icons.Default.Lightbulb,
        category = "Hardware",
        available = true,
    ),

    ModuleCardSpec(
        id = "ir",
        title = "IR Remotes",
        description = "Browse IR remotes, import Flipper .ir files, and transmit through phone or ESP32 IR.",
        icon = Icons.Default.SettingsRemote,
        category = "IR",
        radio = "IR",
        available = true,
    ),

    ModuleCardSpec(
        id = "ir_receiver",
        title = "IR Receiver",
        description = "Capture raw IR signals from the ESP32 receiver and save them as Flipper .ir files.",
        icon = Icons.AutoMirrored.Filled.Input,
        category = "IR",
        radio = "IR",
        available = true,
    ),

    ModuleCardSpec(
        id = "ir_search",
        title = "IR Finder",
        description = "Find a working IR button by stepping through matching category, brand, and button candidates.",
        icon = Icons.AutoMirrored.Filled.ManageSearch,
        category = "IR",
        radio = "IR",
        available = true,
    ),

    ModuleCardSpec(
        id = "ir_jammer",
        title = "IR Jammer",
        description = "Time-limited IR interference test tool. Explicit confirmation and automatic stop required.",
        icon = Icons.Default.Stop,
        category = "IR",
        radio = "IR",
        available = true,
    ),

    ModuleCardSpec(
        id = "ir_config",
        title = "IR Configuration",
        description = "Choose the IR backend, manage the IR database, and configure ESP32 RX/TX pins.",
        icon = Icons.Default.Tune,
        category = "IR",
        radio = "IR",
        available = true,
    ),

    ModuleCardSpec(
        id = "nrf24_config",
        title = "NRF24 Config",
        description = "Configure the external NRF24 GPIO profile, radio status, heap telemetry, and diagnostics.",
        icon = Icons.Default.SettingsInputComposite,
        category = "NRF24",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "nrf24",
        title = "Spectrum Analyzer",
        description = "Live nRF24 2.4 GHz channel spectrum, RPD/carrier activity, diagnostics, monitoring, and packet observation.",
        icon = Icons.Default.GraphicEq,
        category = "NRF24",
        radio = "2.4GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "nrf24_jammer_detection",
        title = "Jammer Detection",
        description = "Upcoming 2.4 GHz interference and jamming detector using continuous NRF24 spectrum baselines.",
        icon = Icons.Default.WarningAmber,
        category = "NRF24",
        radio = "2.4GHz",
        available = false,
        statusLabel = "Upcoming",
    ),

    ModuleCardSpec(
        id = "cc1101_config",
        title = "CC1101 Config",
        description = "Review the shared external SPI header, 433 MHz CC1101 radio status, heap telemetry, and diagnostics.",
        icon = Icons.Default.CellTower,
        category = "CC1101",
        radio = "Sub-GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "cc1101",
        title = "Sub-GHz Spectrum",
        description = "Live 433 MHz CC1101 RSSI spectrum across the 425–450 MHz band.",
        icon = Icons.Default.Podcasts,
        category = "CC1101",
        radio = "Sub-GHz",
        available = true,
    ),

    ModuleCardSpec(
        id = "rf",
        title = "RF",
        description = "Sub-GHz radio frequency module (planned).",
        icon = Icons.Default.Radio,
        category = "RF",
        radio = "Sub-1GHz",
        available = false,
        statusLabel = "Unavailable",
    ),

    ModuleCardSpec(
        id = "rfid",
        title = "RFID",
        description = "Temporarily unavailable while PN532 hardware support is paused.",
        icon = Icons.Default.Nfc,
        category = "RFID",
        radio = "13.56MHz",
        available = false,
        statusLabel = "Unavailable",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NRSuiteApp() {
    val activityContext = androidx.compose.ui.platform.LocalContext.current
    val appContext = activityContext.applicationContext
    val viewModel = remember(appContext) {
        (appContext as NrSuiteApplication).controller
    }
    val themeMode by viewModel.themeMode.collectAsState()
    val accentColor by viewModel.accentColor.collectAsState()
    val serialMonitorSelected by viewModel.serialMonitorSelected.collectAsState()
    val serialMonitorConnected by viewModel.serialMonitorConnected.collectAsState()
    val serialMonitorConnecting by viewModel.serialMonitorConnecting.collectAsState()
    val serialMonitorBusyDeviceId = serialMonitorSelected?.device?.deviceId?.takeIf {
        serialMonitorConnected || serialMonitorConnecting
    }
    val connectionState by viewModel.connectionState.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val remoteCaptureOperation by viewModel.remoteCaptureOperation.collectAsState()
    val networkAutoChecking by viewModel.networkAutoChecking.collectAsState()
    val networkManualChecking by viewModel.networkManualChecking.collectAsState()
    val networkLastSuccessAtMs by viewModel.networkLastSuccessAtMs.collectAsState()
    val networkProfiles by viewModel.networkProfiles.collectAsState()
    val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val activeNetworkProfile by viewModel.networkModeProfile.collectAsState()
    var remoteClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1_000)
        while (true) {
            viewModel.refreshRemoteManagementApConnectivityImpl()
            viewModel.autoCheckNetworkTargetsImpl()
            kotlinx.coroutines.delay(15_000)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(5_000)
            remoteClockMs = System.currentTimeMillis()
        }
    }
    val connected = connectionState as? ConnectionState.Connected
    val usbWebModeActive = connected?.networkRunning == true && connected.networkMode == "ap"
    val clientModeActive = connected?.networkRunning == true && connected.networkMode == "sta"
    val captureOfflineExpected = remoteCaptureOperation.isExpectedOffline
    val remoteRecentlyReady = networkApiCheck.kind == NetworkApiCheckKind.READY &&
        networkLastSuccessAtMs > 0L &&
        remoteClockMs - networkLastSuccessAtMs <= 30_000L
    val remoteKind = when {
        captureOfflineExpected -> RemoteStatusKind.CHECKING
        remoteRecentlyReady -> RemoteStatusKind.READY
        networkManualChecking || networkApiCheck.kind == NetworkApiCheckKind.CHECKING ->
            RemoteStatusKind.CHECKING
        else -> RemoteStatusKind.HIDDEN
    }
    val remoteStatus = RemoteStatusUi(
        kind = remoteKind,
        detail = when {
            captureOfflineExpected ->
                "Management AP temporarily offline while capture runs. Status syncs after reconnect."
            networkApiCheck.detail.isNotBlank() -> networkApiCheck.detail
            networkProfiles.isEmpty() && !usbWebModeActive ->
                "Pair an NRSuite device over USB to configure the remote API."
            networkApiCheck.kind == NetworkApiCheckKind.IDLE ->
                "Waiting for the next automatic API check."
            else -> ""
        },
        activeDeviceId = activeNetworkDeviceId,
        usbWebModeActive = usbWebModeActive,
        remoteModeActive = usbWebModeActive || remoteRecentlyReady,
        hasTarget = networkProfiles.isNotEmpty() || usbWebModeActive,
        clientModeActive = clientModeActive,
        clientSsid = connected?.networkSsid.orEmpty(),
        clientIp = connected?.networkIp.orEmpty(),
        clientStaConnected = connected?.networkStaConnected == true,
        uptimeMs = networkApiCheck.uptimeMs,
        heapBytes = networkApiCheck.heapBytes,
        heapMinFreeBytes = networkApiCheck.heapMinFreeBytes,
        heapMaxAllocBytes = networkApiCheck.heapMaxAllocBytes,
        lastCheckedAtMs = networkLastSuccessAtMs,
        apiUrl = activeNetworkProfile.apiUrl,
        canCheck = networkProfiles.isNotEmpty() &&
            !networkManualChecking &&
            !captureOfflineExpected,
        canStopUsb = usbWebModeActive && !captureOfflineExpected,
        canStopRemote = remoteRecentlyReady && !captureOfflineExpected,
        onCheck = { viewModel.manualCheckNetworkTargetsImpl() },
        onStopUsb = { viewModel.stopNetworkModeImpl() },
        onStopRemote = { viewModel.stopRemoteWebModeImpl() },
        onOpenWifiSettings = {
            activityContext.startActivity(
                Intent(Settings.ACTION_WIFI_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
    var showStartup by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(900)
        showStartup = false
    }
    NRSuiteTheme(mode = themeMode, accentColor = accentColor) {
        CompositionLocalProvider(
            LocalSerialMonitorBusyDeviceId provides serialMonitorBusyDeviceId,
            LocalRemoteStatus provides remoteStatus,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                NRSuiteContent(viewModel = viewModel)
                if (showStartup) {
                    StartupScreen()
                }
            }
        }
    }
}
