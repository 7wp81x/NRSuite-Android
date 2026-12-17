package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.checkNetworkApiImpl
import com.swp81x.nrsuite.core.led.LedTargetKind
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.session.ConnectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun LedControlRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val status by viewModel.ledStatus.collectAsState()
    val busy by viewModel.ledBusy.collectAsState()
    val message by viewModel.ledMessage.collectAsState()
    val messageError by viewModel.ledMessageError.collectAsState()
    val targets by viewModel.ledTargets.collectAsState()
    val selectedTargetId by viewModel.ledSelectedTargetId.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val networkApiCheck by viewModel.networkApiCheck.collectAsState()
    val networkModeProfile by viewModel.networkModeProfile.collectAsState()
    val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val pairedRemoteTarget = networkModeProfile.expectedDeviceId
        .ifBlank { activeNetworkDeviceId.orEmpty() }

    LaunchedEffect(pairedRemoteTarget) {
        // Refresh the remote capability on screen entry. This also recovers
        // from a stale READY result cached before the remote firmware was
        // updated to advertise remote_led.
        val remoteLedKnown = networkApiCheck.kind == NetworkApiCheckKind.READY &&
            "remote_led" in networkApiCheck.features
        if (pairedRemoteTarget.isNotBlank() &&
            networkApiCheck.kind != NetworkApiCheckKind.CHECKING &&
            !remoteLedKnown
        ) {
            viewModel.checkNetworkApiImpl()
        }
    }

    val connectedUsb = connectionState as? ConnectionState.Connected
    val usbTargetKey = connectedUsb?.let {
        "${it.deviceId.orEmpty()}|${it.features.isEmpty()}|${"led" in it.features}"
    }
    val remoteTargetKey = if (
        networkApiCheck.kind == NetworkApiCheckKind.READY &&
        "remote_led" in networkApiCheck.features
    ) {
        networkApiCheck.deviceId
    } else {
        null
    }

    LaunchedEffect(usbTargetKey, remoteTargetKey) {
        viewModel.syncLedTargets()
    }

    val selectedTarget = targets.firstOrNull { it.id == selectedTargetId }

    LaunchedEffect(selectedTarget?.id, selectedTarget?.kind) {
        if (selectedTarget?.kind == LedTargetKind.REMOTE) {
            while (isActive) {
                delay(3_000)
                viewModel.refreshLedStatus()
            }
        }
    }

    key(selectedTarget?.id ?: "none") {
        LedControlScreen(
            status = status,
            targets = targets,
            selectedTarget = selectedTarget,
            busy = busy,
            message = message,
            messageError = messageError,
            onSelectTarget = viewModel::selectLedTarget,
            onApply = viewModel::applyLedState,
            onClearMessage = viewModel::clearLedMessage,
            modifier = modifier,
        )
    }
}
