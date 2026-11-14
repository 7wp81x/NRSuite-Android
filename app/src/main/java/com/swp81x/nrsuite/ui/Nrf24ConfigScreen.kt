package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.nrf24.Nrf24UiState
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusRed

@Composable
internal fun Nrf24ConfigRoute(
    viewModel: MainViewModel,
    connected: Boolean,
    featureSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.nrf24.collectAsState()
    Nrf24ConfigScreen(
        connected = connected,
        featureSupported = featureSupported,
        state = state,
        onRefresh = viewModel::refreshNrf24Status,
        onInit = viewModel::initNrf24,
        onDiagnostics = viewModel::refreshNrf24Diagnostics,
        modifier = modifier,
    )
}

@Composable
fun Nrf24ConfigScreen(
    connected: Boolean,
    featureSupported: Boolean,
    state: Nrf24UiState,
    onRefresh: () -> Unit,
    onInit: () -> Unit,
    onDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusState = when {
        !connected || !featureSupported -> ModuleStatusState.DISCONNECTED
        state.errorMessage != null -> ModuleStatusState.ALERT
        state.connected -> ModuleStatusState.READY
        else -> ModuleStatusState.READY
    }
    val subtitle = when {
        !connected -> "Connect an NRSuite ESP32 with the C3 NRF24 profile."
        !featureSupported -> "This firmware does not advertise NRF24 support."
        state.connected -> "Radio detected on the C3 external header."
        else -> "NRF24 has not been initialized yet."
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ModuleStatusCard(
            icon = Icons.Default.Settings,
            title = "NRF24 Config",
            subtitle = subtitle,
            state = statusState,
        ) {
            Text(
                text = "Active module: ${if (state.connected) "NRF24" else "none"}",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            border = BorderStroke(1.dp, NrOutline.copy(alpha = 0.30f)),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ESP32-C3 default header profile",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Shared NRF24 / CC1101 2x4 header. SPI speed is deliberately conservative at 1 MHz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                PinRow("CSN", state.pins.csn)
                PinRow("CE (NRF24)", state.pins.ce)
                PinRow("SCK", state.pins.sck)
                PinRow("MISO", state.pins.miso)
                PinRow("MOSI", state.pins.mosi)
                PinRow("SPI speed", state.spiHz?.let { "${it / 1_000} kHz" } ?: "1 MHz")
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Configuration status",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "The C3 pin profile is currently firmware-managed so a bad pin map cannot " +
                        "take down the USB/radio path. Dynamic pin remapping will be added with the " +
                        "shared NRF24/CC1101 board-profile editor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                if (state.freeHeap != null) {
                    Text(
                        text = "heap=${state.freeHeap} · largest=${state.largestBlock ?: "—"}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (state.heapGuardOk == false) StatusRed else NrOnSurfaceVariant,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NrPrimaryButton(
                text = "Detect / init",
                onClick = onInit,
                enabled = connected && featureSupported && !state.starting,
                leadingIcon = Icons.Default.PlayArrow,
                compact = true,
            )
            NrQuietButton(
                text = "Refresh",
                onClick = onRefresh,
                enabled = connected && featureSupported,
                compact = true,
            )
            NrQuietButton(
                text = "Diagnostics",
                onClick = onDiagnostics,
                enabled = connected && featureSupported && !state.starting,
                compact = true,
            )
        }

        state.errorMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = StatusRed,
            )
        }
        state.statusMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PinRow(label: String, value: Any?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value?.toString() ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
