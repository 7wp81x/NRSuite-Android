package com.swp81x.nrsuite.ui

import android.hardware.usb.UsbManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.feature.ir.IrSearchCandidate
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.terminal.TerminalConnectionState
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NRSuiteContent(viewModel: MainViewModel) {
    val context = LocalContext.current
    val usbManager = remember {
        context.getSystemService(android.content.Context.USB_SERVICE) as UsbManager
    }
    val permissionActions = rememberUsbPermissionActions(context, usbManager, viewModel)
    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var showTerminalLauncher by rememberSaveable { mutableStateOf(false) }
    var terminalSessionToOpen by rememberSaveable { mutableStateOf<Int?>(null) }
    var terminalShortcutCreateRequested by rememberSaveable { mutableStateOf(false) }
    var activeModuleId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showRootDirectoryDialog by rememberSaveable { mutableStateOf(false) }
    var showOuiDatabaseDialog by rememberSaveable { mutableStateOf(false) }
    var showFirmwareOnboardingDialog by rememberSaveable { mutableStateOf(false) }
    var firmwareOnboardingDontShowAgain by rememberSaveable { mutableStateOf(false) }
    var showDeviceSwitchDialog by rememberSaveable { mutableStateOf(false) }
    var rootDirectoryPickerActive by rememberSaveable { mutableStateOf(false) }
    var irRemoteReturnTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var showHomeShortcutSheet by rememberSaveable { mutableStateOf(false) }
    var wifiGroupFilter by rememberSaveable { mutableIntStateOf(0) }

    val firmwareOnboardingDismissed by viewModel.firmwareOnboardingDismissed.collectAsState()
    val requiresOuiDatabase by viewModel.requiresOuiDatabase.collectAsState()
    val requiresRootDirectory by viewModel.requiresRootDirectory.collectAsState()
    val storageAccessIssue by viewModel.storageAccessIssue.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val actionError by viewModel.actionError.collectAsState()
    val irSelectedRemote by viewModel.irFeature.irSelectedRemote.collectAsState()
    val irLoadingRemote by viewModel.irFeature.irLoadingRemote.collectAsState()
    val terminalState by viewModel.terminalState.collectAsState()
    val terminalSessions by viewModel.terminalSessions.collectAsState()
    val wifiDeviceRevision by viewModel.wifiDeviceRevision.collectAsState()

    NRSuiteToastEffect(viewModel)
    NRSuiteModuleExitEffects(viewModel, activeModuleId, irRemoteReturnTarget)
    NRSuiteModuleMemoryLoggingEffect(viewModel, activeModuleId)
    NRSuiteWifiNormalizationEffect(viewModel)
    NRSuiteTerminalAutoconnectEffect(viewModel, selectedTab)
    NRSuiteKeepScreenOnEffect(viewModel)

    val irRemoteDetailVisible = activeModuleId == "ir" &&
        (irSelectedRemote != null || irLoadingRemote)
    val navigateBack: () -> Unit = {
        when {
            irRemoteDetailVisible -> {
                viewModel.irFeature.closeIrRemote()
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

    val folderPicker = rememberLauncherForActivityResult(
        contract = OpenDocumentTreeWithFlags(),
    ) { selection: TreeUriSelection? ->
        rootDirectoryPickerActive = false
        if (selection != null) {
            viewModel.setExportDirectory(selection.uri, selection.grantFlags)
        }
    }
    val onChooseRootDirectory: () -> Unit = {
        showRootDirectoryDialog = false
        rootDirectoryPickerActive = true
        folderPicker.launch(null)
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

    val activeModuleBase = modules.firstOrNull { it.id == activeModuleId }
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
        activeModuleBase != null -> activeModuleBase.title
        activeModuleId == "settings" -> "Settings"
        activeModuleId == "terminal_settings" -> "Terminal Settings"
        activeModuleId == "terminal_shortcuts" -> "Terminal Shortcuts"
        selectedCategory != null -> selectedCategory!!
        selectedTab == AppTab.DEVICES -> "Devices"
        selectedTab == AppTab.TERMINAL -> "Terminal"
        selectedTab == AppTab.LOGS -> "Logs"
        else -> "NRSuite"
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

    val openIrRemote: (String) -> Unit = { remoteId ->
        irRemoteReturnTarget = null
        viewModel.irFeature.openIrRemote(remoteId)
    }
    val openIrFromFinder: (IrSearchCandidate) -> Unit = { candidate ->
        irRemoteReturnTarget = "ir_search"
        viewModel.irFeature.openIrRemote(candidate.remoteId)
        activeModuleId = "ir"
    }
    val onOpenTerminalShortcuts: (Boolean) -> Unit = { create ->
        terminalShortcutCreateRequested = create
        activeModuleId = "terminal_shortcuts"
    }
    val onSwitchToTerminal: () -> Unit = {
        selectedTab = AppTab.TERMINAL
        showTerminalLauncher = false
    }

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
            if (!terminalReady && !shortcutManagerFullScreen) NRSuiteTopBarHost(
                viewModel = viewModel,
                title = activeTitle,
                showBack = showBack,
                backDescription = when {
                    irRemoteDetailVisible && irRemoteReturnTarget == "ir_search" ->
                        "Back to IR Finder"
                    irRemoteDetailVisible -> "Back to IR Remotes"
                    else -> "Back"
                },
                onBack = navigateBack,
                activeModuleId = activeModuleId,
                selectedCategory = selectedCategory,
                usbManager = usbManager,
                onOpenCatalog = { activeModuleId = "module_catalog" },
                onOpenSettings = { activeModuleId = "settings" },
                onShowDeviceSwitchDialog = { showDeviceSwitchDialog = true },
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
                NRSuiteUsbAttachPromptSection(
                    viewModel = viewModel,
                    activeModuleId = activeModuleId,
                    selectedCategory = selectedCategory,
                    selectedTab = selectedTab,
                    permissionActions = permissionActions,
                    onOpenDevices = {
                        activeModuleId = null
                        selectedCategory = null
                        selectedTab = AppTab.DEVICES
                    },
                )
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
                    Button(onClick = onChooseRootDirectory) {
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

        NRSuiteDeviceSwitchDialog(
            viewModel = viewModel,
            visible = showDeviceSwitchDialog,
            onDismiss = { showDeviceSwitchDialog = false },
        )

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
                        androidx.compose.foundation.layout.Row(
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

        Box(modifier = contentModifier) {
            key(wifiDeviceRevision) {
            when {
                activeModuleId != null -> ModuleRouteHost(
                    viewModel = viewModel,
                    activeModuleId = activeModuleId!!,
                    usbManager = usbManager,
                    permissionActions = permissionActions,
                    irOpenedFromFinder = irRemoteReturnTarget == "ir_search",
                    onNavigateModule = { activeModuleId = it },
                    onOpenIrRemote = openIrRemote,
                    onOpenIrFromFinder = openIrFromFinder,
                    onChooseRootDirectory = onChooseRootDirectory,
                    terminalShortcutCreateRequested = terminalShortcutCreateRequested,
                    onTerminalShortcutsClosed = {
                        activeModuleId = null
                        terminalShortcutCreateRequested = false
                    },
                    onManageTerminalShortcutsFromSettings = {
                        terminalShortcutCreateRequested = false
                        selectedTab = AppTab.TERMINAL
                        showTerminalLauncher = false
                        activeModuleId = "terminal_shortcuts"
                    },
                    modifier = Modifier,
                )

                selectedCategory != null && selectedTab == AppTab.HOME -> CategoryModulesRoute(
                    viewModel = viewModel,
                    selectedCategory = selectedCategory ?: "",
                    wifiGroupFilter = wifiGroupFilter,
                    onWifiGroupFilterSelected = { wifiGroupFilter = it },
                    onNavigateModule = { activeModuleId = it },
                    onOpenRootDirectory = onChooseRootDirectory,
                )

                selectedTab == AppTab.HOME -> HomeTabRoute(
                    viewModel = viewModel,
                    usbManager = usbManager,
                    permissionActions = permissionActions,
                    onNavigateModule = { activeModuleId = it },
                    onOpenCategory = { selectedCategory = it },
                    onOpenShortcutSheet = { showHomeShortcutSheet = true },
                    onOpenTerminalShortcuts = onOpenTerminalShortcuts,
                    onSwitchToTerminal = onSwitchToTerminal,
                    homeListState = homeListState,
                )

                selectedTab == AppTab.DEVICES -> DeviceModuleHostRoute(
                    viewModel = viewModel,
                    usbManager = usbManager,
                    permissionActions = permissionActions,
                    onNavigateModule = { activeModuleId = it },
                )

                selectedTab == AppTab.TERMINAL -> TerminalTabRoute(
                    viewModel = viewModel,
                    showLauncher = showTerminalLauncher,
                    sessionToOpen = terminalSessionToOpen,
                    onShowLauncher = { showTerminalLauncher = it },
                    onOpenSettings = { activeModuleId = "terminal_settings" },
                )

                selectedTab == AppTab.LOGS -> LogsTabRoute(viewModel)
            }
            }
        }
    }

    if (showHomeShortcutSheet) {
        TerminalShortcutQuickSheetHost(
            viewModel = viewModel,
            onDismiss = { showHomeShortcutSheet = false },
            onRunShortcutSwitchToTerminal = {
                showHomeShortcutSheet = false
                onSwitchToTerminal()
            },
            onAddShortcut = {
                showHomeShortcutSheet = false
                onOpenTerminalShortcuts(true)
            },
            onManageShortcuts = {
                showHomeShortcutSheet = false
                onOpenTerminalShortcuts(false)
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
internal fun NRSuiteTopBar(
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
