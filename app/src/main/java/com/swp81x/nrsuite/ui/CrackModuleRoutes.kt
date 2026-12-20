package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel

@Composable
internal fun CredentialManagerModuleRoute(viewModel: MainViewModel) {
    CredentialManagerRoute(viewModel = viewModel, modifier = Modifier)
}

@Composable
internal fun WpaCrackerModuleRoute(
    viewModel: MainViewModel,
    onNavigateModule: (String) -> Unit,
) {
    WpaCrackerRoute(
        viewModel = viewModel,
        onOpenCredentialManager = { onNavigateModule("credential_manager") },
        onOpenWordlistManager = { onNavigateModule("wordlist_manager") },
        onOpenWordlistGenerator = { onNavigateModule("wordlist_generator") },
        modifier = Modifier,
    )
}

@Composable
internal fun WordlistGeneratorModuleRoute(
    viewModel: MainViewModel,
    onNavigateModule: (String) -> Unit,
) {
    WordlistGeneratorRoute(
        viewModel = viewModel,
        onOpenCracker = { onNavigateModule("wpa_cracker") },
        onOpenWordlistManager = { onNavigateModule("wordlist_manager") },
        modifier = Modifier,
    )
}

@Composable
internal fun WordlistManagerModuleRoute(
    viewModel: MainViewModel,
    onNavigateModule: (String) -> Unit,
) {
    WordlistManagerRoute(
        viewModel = viewModel,
        onOpenCracker = { onNavigateModule("wpa_cracker") },
        modifier = Modifier,
    )
}

@Composable
internal fun Pcap22000ModuleRoute(viewModel: MainViewModel) {
    Pcap22000Route(viewModel = viewModel, modifier = Modifier)
}

@Composable
internal fun PcapManagerModuleRoute(
    viewModel: MainViewModel,
    onNavigateModule: (String) -> Unit,
) {
    PcapManagerRoute(
        viewModel = viewModel,
        onOpenCracker = { onNavigateModule("wpa_cracker") },
        onOpenCredentials = { onNavigateModule("credential_manager") },
        modifier = Modifier,
    )
}

@Composable
internal fun WpsPixieLiveModuleRoute(viewModel: MainViewModel) {
    WpsPixieLiveRoute(viewModel = viewModel, modifier = Modifier)
}

@Composable
internal fun OfflineMacLookupModuleRoute(viewModel: MainViewModel) {
    val macLookupResult by viewModel.macLookupResult.collectAsState()
    val ouiDatabaseStatus by viewModel.ouiDatabaseStatus.collectAsState()
    OfflineMacLookupScreen(
        result = macLookupResult,
        ouiDatabaseStatus = ouiDatabaseStatus,
        onLookup = viewModel::lookupMac,
        onClear = viewModel::clearMacLookup,
        onDownloadOuiDatabase = viewModel::downloadOuiDatabase,
        modifier = Modifier,
    )
}

@Composable
internal fun BssidGeolocationModuleRoute(viewModel: MainViewModel) {
    val macLookupResult by viewModel.macLookupResult.collectAsState()
    val bssidGeolocationState by viewModel.bssidGeolocationState.collectAsState()
    val bssidNearbyState by viewModel.bssidNearbyState.collectAsState()
    val bssidGeolocationHistory by viewModel.bssidGeolocationHistory.collectAsState()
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
