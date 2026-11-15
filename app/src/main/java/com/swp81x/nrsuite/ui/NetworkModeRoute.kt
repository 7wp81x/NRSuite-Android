package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.checkNetworkApiImpl
import com.swp81x.nrsuite.currentNetworkDeviceIdImpl
import com.swp81x.nrsuite.ensureNetworkProfileForDeviceImpl
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.WIFI_2G_CHANNELS
import com.swp81x.nrsuite.clearNetworkApiKeyImpl
import com.swp81x.nrsuite.networkApiTokenImpl
import com.swp81x.nrsuite.refreshNetworkModeStatusImpl
import com.swp81x.nrsuite.rotateNetworkApiKeyImpl
import com.swp81x.nrsuite.saveNetworkProfileImpl
import com.swp81x.nrsuite.startNetworkModeImpl
import com.swp81x.nrsuite.stopNetworkModeImpl
import com.swp81x.nrsuite.ui.util.copyWithToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun NetworkModeRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connected = connectionState is ConnectionState.Connected
    val allowedChannels = (connectionState as? ConnectionState.Connected)
        ?.allowed2gChannels
        ?.ifEmpty { WIFI_2G_CHANNELS }
        ?: WIFI_2G_CHANNELS
    val status by viewModel.networkModeStatus.collectAsState()
    val profile by viewModel.networkModeProfile.collectAsState()
    val starting by viewModel.networkModeStarting.collectAsState()
    val stopping by viewModel.networkModeStopping.collectAsState()
    val apiKeyId by viewModel.networkApiKeyId.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(connected) {
        while (isActive) {
            if (connected) {
                viewModel.currentNetworkDeviceIdImpl()?.let { deviceId ->
                    viewModel.ensureNetworkProfileForDeviceImpl(deviceId)
                }
                viewModel.refreshNetworkModeStatusImpl()
            }
            delay(3_000)
        }
    }
    LaunchedEffect(profile.expectedDeviceId, profile.apiUrl) {
        if (profile.apiUrl.isNotBlank() && profile.expectedDeviceId.isNotBlank()) {
            kotlinx.coroutines.delay(500)
            viewModel.checkNetworkApiImpl()
        }
    }

    NetworkModeScreen(
        connected = connected,
        allowedChannels = allowedChannels,
        status = status,
        profile = profile,
        starting = starting,
        stopping = stopping,
        apiKeyId = apiKeyId,
        onProfileChange = viewModel::saveNetworkProfileImpl,
        onStart = viewModel::startNetworkModeImpl,
        onStop = viewModel::stopNetworkModeImpl,
        onRotateApiKey = viewModel::rotateNetworkApiKeyImpl,
        onClearApiKey = viewModel::clearNetworkApiKeyImpl,
        onCheckApi = viewModel::checkNetworkApiImpl,
        onCopyApiKey = {
            val token = viewModel.networkApiTokenImpl()
            if (token.isNullOrBlank()) {
                viewModel.appendLog("No stored API key. Rotate the API key over USB first.", tag = "network")
            } else {
                clipboard.copyWithToast(context, token, "API key copied")
            }
        },
        modifier = modifier,
    )
}
