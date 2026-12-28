package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.autoCheckNetworkTargetsImpl
import com.swp81x.nrsuite.selectNetworkTargetImpl
import com.swp81x.nrsuite.currentNetworkDeviceIdImpl
import com.swp81x.nrsuite.ensureNetworkProfileForDeviceImpl
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.core.network.buildRemoteReadinessInput
import com.swp81x.nrsuite.core.network.resolveRemoteReadiness
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.WIFI_2G_CHANNELS
import com.swp81x.nrsuite.clearNetworkApiKeyImpl
import com.swp81x.nrsuite.networkApiTokenImpl
import com.swp81x.nrsuite.refreshNetworkApiKeyPresenceImpl
import com.swp81x.nrsuite.refreshNetworkModeStatusImpl
import com.swp81x.nrsuite.refreshRemoteManagementApConnectivityImpl
import com.swp81x.nrsuite.rebootRemoteDeviceImpl
import com.swp81x.nrsuite.rotateNetworkApiKeyImpl
import com.swp81x.nrsuite.saveNetworkProfileImpl
import com.swp81x.nrsuite.selectNetworkModeImpl
import com.swp81x.nrsuite.startNetworkModeImpl
import com.swp81x.nrsuite.stopNetworkModeImpl
import com.swp81x.nrsuite.ui.theme.CategoryAccentTheme
import com.swp81x.nrsuite.ui.util.copyWithToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun NetworkModeRoute(
    viewModel: MainViewModel,
    mode: NetworkModeSelection,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connected = connectionState is ConnectionState.Connected
    val allowedChannels = (connectionState as? ConnectionState.Connected)
        ?.allowed2gChannels
        ?.ifEmpty { WIFI_2G_CHANNELS }
        ?: WIFI_2G_CHANNELS
    val status by viewModel.networkModeStatus.collectAsState()
    val profile by viewModel.networkModeProfile.collectAsState()
    val networkProfiles by viewModel.networkProfiles.collectAsState()
    val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val starting by viewModel.networkModeStarting.collectAsState()
    val stopping by viewModel.networkModeStopping.collectAsState()
    val remoteRebooting by viewModel.remoteDeviceRebooting.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val apiKeyId by viewModel.networkApiKeyId.collectAsState()
    val apiKeyPresent by viewModel.networkApiKeyPresent.collectAsState()
    val remoteOperation by viewModel.remoteCaptureOperation.collectAsState()
    val connectivity by viewModel.remoteManagementApConnectivity.collectAsState()
    val activeRemoteFeature by viewModel.remotePortalActiveFeature.collectAsState()
    val remoteCaptureStatus by viewModel.remoteHandshakeCapture.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(connected, mode) {
        while (isActive) {
            if (connected) {
                viewModel.currentNetworkDeviceIdImpl()?.let { deviceId ->
                    viewModel.ensureNetworkProfileForDeviceImpl(deviceId, mode)
                }
                viewModel.refreshNetworkModeStatusImpl()
            }
            viewModel.refreshRemoteManagementApConnectivityImpl()
            viewModel.refreshNetworkApiKeyPresenceImpl()
            delay(3_000)
        }
    }
    LaunchedEffect(mode) {
        viewModel.selectNetworkModeImpl(mode)
    }
    LaunchedEffect(mode, profile.expectedDeviceId, profile.apiUrl) {
        if (mode == NetworkModeSelection.ACCESS_POINT &&
            profile.apiUrl.isNotBlank() &&
            profile.expectedDeviceId.isNotBlank()
        ) {
            kotlinx.coroutines.delay(500)
            viewModel.autoCheckNetworkTargetsImpl()
        }
    }

    val readiness = resolveRemoteReadiness(
        buildRemoteReadinessInput(
            profile = profile,
            activeTargetDeviceId = activeNetworkDeviceId,
            networkStatus = status,
            apiCheck = networkApiCheck,
            apiKeyAvailable = apiKeyPresent,
            connectivity = connectivity,
            activeRemoteFeature = activeRemoteFeature != null,
            operation = remoteOperation,
            captureStatusReachable = remoteCaptureStatus.reachable,
        ),
    )

    NetworkModeScreen(
        connected = connected,
        mode = mode,
        allowedChannels = allowedChannels,
        status = status,
        profile = profile,
        starting = starting,
        stopping = stopping,
        remoteRebooting = remoteRebooting,
        remoteApiReady = readiness == com.swp81x.nrsuite.core.network.RemoteReadiness.READY,
        apiKeyId = apiKeyId,
        apiKeyAvailable = apiKeyPresent,
        remoteReadiness = readiness,
        remoteOperation = remoteOperation,
        managementApConnected = connectivity.wifiConnected,
        remoteApiDetail = networkApiCheck.detail,
        targetDeviceIds = networkProfiles.keys.sorted(),
        activeTargetDeviceId = activeNetworkDeviceId,
        onSelectTarget = viewModel::selectNetworkTargetImpl,
        onProfileChange = viewModel::saveNetworkProfileImpl,
        onStart = viewModel::startNetworkModeImpl,
        onStop = viewModel::stopNetworkModeImpl,
        onRebootRemote = { viewModel.rebootRemoteDeviceImpl() },
        onRotateApiKey = viewModel::rotateNetworkApiKeyImpl,
        onClearApiKey = viewModel::clearNetworkApiKeyImpl,
        onCopyApiKey = {
            val token = viewModel.networkApiTokenImpl()
            if (token.isNullOrBlank()) {
                viewModel.appendLog("No stored API key. Rotate the API key over USB first.", tag = "network")
            } else {
                clipboard.copyWithToast(context, token, "API key copied")
            }
        },
        modifier = modifier,
        embedded = embedded,
    )
}

@Composable
internal fun RemoteModeWorkspaceScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    CategoryAccentTheme("Remote") {
        NetworkModeRoute(
            viewModel = viewModel,
            mode = NetworkModeSelection.ACCESS_POINT,
            modifier = modifier,
            embedded = true,
        )
    }
}
