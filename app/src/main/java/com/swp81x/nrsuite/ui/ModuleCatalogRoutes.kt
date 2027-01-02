package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.ui.components.ModuleCardSpec
import com.swp81x.nrsuite.ui.theme.categoryColor

@Composable
internal fun ModuleCatalogRoute(
    viewModel: MainViewModel,
    onNavigateModule: (String) -> Unit,
) {
    val liveModules = rememberLiveModules(viewModel)
    ModulesScreen(
        modules = liveModules.filterNot {
            it.id in setOf("ir_config", "nrf24_config", "cc1101_config")
        },
        onOpenModule = {
            viewModel.onModuleOpened(it)
            onNavigateModule(it)
        },
        modifier = Modifier,
    )
}

@Composable
internal fun CategoryModulesRoute(
    viewModel: MainViewModel,
    selectedCategory: String,
    wifiGroupFilter: Int,
    onWifiGroupFilterSelected: (Int) -> Unit,
    onNavigateModule: (String) -> Unit,
    onOpenRootDirectory: () -> Unit,
) {
    val liveModules = rememberLiveModules(viewModel)
    val irSupport = rememberIrRouteSupport(viewModel)
    val irBackend by viewModel.irFeature.irTransmitBackend.collectAsState()
    val irDatabaseState by viewModel.irFeature.irDatabaseState.collectAsState()
    val irDatabaseMetadata by viewModel.irFeature.irDatabaseMetadata.collectAsState()
    val irDatabasePresent by viewModel.irFeature.irDatabasePresent.collectAsState()
    val irRemotes by viewModel.irFeature.irRemotes.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val rfid by viewModel.rfid.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val wifiCapabilities = rememberWifiRouteCapabilities(viewModel)

    CategoryModulesHost(
        viewModel = viewModel,
        selectedCategory = selectedCategory,
        liveModules = liveModules,
        wifiGroupFilter = wifiGroupFilter,
        onWifiGroupFilterSelected = onWifiGroupFilterSelected,
        onOpenModule = { moduleId ->
            viewModel.onModuleOpened(moduleId)
            onNavigateModule(moduleId)
        },
        onOpenWifiConfig = { onNavigateModule("wifi_config") },
        onChooseIrRootDirectory = onOpenRootDirectory,
        onOpenIrConfig = { onNavigateModule("ir_config") },
        irTxLabel = irSupport.txChipLabel,
        irRxLabel = irSupport.rxChipLabel,
        irBackend = irBackend,
        remoteIrReady = irSupport.remoteIrReady,
        irDatabaseState = irDatabaseState,
        irDatabaseMetadata = irDatabaseMetadata,
        irDatabasePresent = irDatabasePresent,
        irRemoteCount = irRemotes.size,
        irRootConfigured = exportDirectoryName != "Not configured",
        rfidSdaLabel = rfid.sdaGpio?.let { "SDA GPIO $it" } ?: "SDA --",
        rfidSclLabel = rfid.sclGpio?.let { "SCL GPIO $it" } ?: "SCL --",
        onOpenRfidConfig = { onNavigateModule("rfid_config") },
        onOpenNrf24Config = { onNavigateModule("nrf24_config") },
        onOpenCc1101Config = { onNavigateModule("cc1101_config") },
        onOpenSensorConfig = { onNavigateModule("sensor_config") },
        usbWebModeActive = (connectionState as? com.swp81x.nrsuite.core.session.ConnectionState.Connected)
            ?.networkRunning == true,
        wifi24Available = wifiCapabilities.isDeviceConnected,
        wifi5Available = wifiCapabilities.wifi5Available,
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
    irDatabaseState: com.swp81x.nrsuite.feature.ir.IrDatabaseUiState,
    irDatabaseMetadata: com.swp81x.nrsuite.feature.ir.IrDatabaseMetadata?,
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
    wifi24Available: Boolean,
    wifi5Available: Boolean,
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
        wifi24Available = wifi24Available,
        wifi5Available = wifi5Available,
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
            "Network" -> categoryColor("Network")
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
        onSelectIrBackend = viewModel.irFeature::setIrTransmitBackend,
        irDatabaseState = irDatabaseState,
        irDatabaseMetadata = irDatabaseMetadata,
        irDatabasePresent = irDatabasePresent,
        irRemoteCount = irRemoteCount,
        irRootConfigured = irRootConfigured,
        onChooseIrRootDirectory = onChooseIrRootDirectory,
        onDownloadIrDatabase = viewModel.irFeature::downloadIrDatabase,
        onCancelIrDatabaseOperation = viewModel.irFeature::cancelIrDatabaseOperation,
        onRescanIrLibrary = viewModel.irFeature::refreshIrLibrary,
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
