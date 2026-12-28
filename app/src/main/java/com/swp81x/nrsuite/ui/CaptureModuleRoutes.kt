package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.swp81x.nrsuite.CaptureOverwritePrompt
import com.swp81x.nrsuite.ContinuousScanMode
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.UsbCaptureMode
import com.swp81x.nrsuite.core.eapol.EapolHandshake
import org.json.JSONObject

@Composable
internal fun CaptureModulesRoute(
    activeModuleId: String,
    viewModel: MainViewModel,
    connected: Boolean,
    sniffing: Boolean,
    captureMode: UsbCaptureMode = UsbCaptureMode.NONE,
    packetCount: Long,
    captureBytes: Long,
    capturePath: String?,
    handshake: EapolHandshake,
    scanning: Boolean,
    scanActive: Boolean,
    moduleStartPending: Boolean = false,
    networks: List<JSONObject>,
    allowedChannels: List<Int>,
    showBandSelector: Boolean,
    wifi5Available: Boolean,
    wifi5UnavailableMessage: String,
    modifier: Modifier = Modifier,
) {
    if (activeModuleId == "sniff") {
        SniffScreen(
            connected = connected,
            sniffing = sniffing,
            captureMode = captureMode,
            packetCount = packetCount,
            captureBytes = captureBytes,
            capturePath = capturePath,
            scanning = scanning,
            scanActive = scanActive,
            moduleStartPending = moduleStartPending,
            networks = networks,
            onScanWifi = viewModel::startContinuousTargetScan,
            onStopScan = viewModel::stopContinuousScan,
            onStart = viewModel::startSniff,
            onStop = viewModel::stopSniff,
            showBandSelector = showBandSelector,
            fiveGhzAvailable = wifi5Available,
            fiveGhzUnavailableMessage = wifi5UnavailableMessage,
            allowedChannels = allowedChannels,
            modifier = modifier,
        )
    } else {
        HandshakeCaptureScreen(
            connected = connected,
            sniffing = sniffing,
            captureMode = captureMode,
            packetCount = packetCount,
            captureBytes = captureBytes,
            capturePath = capturePath,
            handshake = handshake,
            scanning = scanning,
            scanActive = scanActive,
            moduleStartPending = moduleStartPending,
            networks = networks,
            onScanWifi = viewModel::startContinuousTargetScan,
            onStopScan = viewModel::stopContinuousScan,
            onStart = viewModel::startSniff,
            onStop = viewModel::stopSniff,
            allowedChannels = allowedChannels,
            modifier = modifier,
        )
    }
}

@Composable
internal fun CaptureOverwriteDialogHost(viewModel: MainViewModel) {
    val prompt by viewModel.captureOverwritePrompt.collectAsState()
    prompt?.let {
        CaptureOverwriteDialog(
            prompt = it,
            onConfirm = viewModel::confirmCaptureOverwrite,
            onCancel = viewModel::cancelCaptureOverwrite,
        )
    }
}

@Composable
private fun CaptureOverwriteDialog(
    prompt: CaptureOverwritePrompt,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Overwrite capture?") },
        text = {
            Text(
                "A capture file named ${prompt.fileName} already exists. " +
                    "Starting a new capture will replace it.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Overwrite") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        },
    )
}
