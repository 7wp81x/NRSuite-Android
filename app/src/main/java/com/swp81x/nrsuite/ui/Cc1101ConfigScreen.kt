package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.cc1101.Cc1101UiState
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.util.Locale

@Composable
internal fun Cc1101ConfigRoute(
    viewModel: MainViewModel,
    connected: Boolean,
    featureSupported: Boolean,
    modifier: Modifier = Modifier,
    deviceChip: String? = null,
    firmwareVersion: String? = null,
) {
    val state by viewModel.cc1101.collectAsState()
    LaunchedEffect(connected, featureSupported) {
        if (connected && featureSupported) viewModel.refreshCc1101Status()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.stopCc1101(showStatus = false) }
    }
    Cc1101ConfigScreen(
        connected = connected,
        featureSupported = featureSupported,
        state = state,
        deviceChip = deviceChip,
        firmwareVersion = firmwareVersion,
        onRefresh = viewModel::refreshCc1101Status,
        onInit = viewModel::initCc1101,
        onDiagnostics = viewModel::refreshCc1101Diagnostics,
        modifier = modifier,
    )
}

@Composable
fun Cc1101ConfigScreen(
    connected: Boolean,
    featureSupported: Boolean,
    state: Cc1101UiState,
    onRefresh: () -> Unit,
    onInit: () -> Unit,
    onDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
    deviceChip: String? = null,
    firmwareVersion: String? = null,
) {
    val busy = state.starting || state.stopping
    val linkLabel = listOfNotNull(
        deviceChip?.takeIf { it.isNotBlank() },
        firmwareVersion?.takeIf { it.isNotBlank() }?.let { "fw $it" },
    ).joinToString(" · ").ifBlank { "ESP32" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "CC1101 configuration",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "433 MHz Sub-GHz radio on the shared external header.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onRefresh, enabled = connected && featureSupported && !busy) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh")
            }
        }

        ConfigCard(title = "Radio status") {
            StatusIndicator(
                label = when {
                    !connected -> "ESP32 disconnected"
                    !featureSupported -> "CC1101 unavailable"
                    state.connected -> if (state.streaming) "Spectrum streaming" else "CC1101 detected"
                    else -> "CC1101 not detected"
                },
                color = when {
                    !connected || !featureSupported -> StatusNeutral
                    state.connected -> if (state.streaming) StatusGreen else MaterialTheme.colorScheme.primary
                    else -> StatusAmber
                },
                subtitle = when {
                    !connected -> "Connect an NRSuite ESP32 to load the radio."
                    !featureSupported -> "Connected firmware does not advertise cc1101."
                    state.streaming -> "RSSI sweep ${formatRange(state.startMhz, state.endMhz)}."
                    state.connected -> "Idle; detection does not start a spectrum stream."
                    else -> "Check the shared header and 3.3 V supply, then detect."
                },
            )
            ConfigValueRow("Connection", if (connected) linkLabel else "Disconnected")
            ConfigValueRow("Radio version", state.version?.let { "0x${it.toString(16).uppercase()}" } ?: "—")
            ConfigValueRow("Spectrum range", formatRange(state.startMhz, state.endMhz))
            ConfigValueRow("Bins", state.bins.toString())
            ConfigValueRow(
                "Heap",
                "${state.freeHeap?.let(::formatBytes) ?: "—"} free · " +
                    "${state.largestBlock?.let(::formatBytes) ?: "—"} largest",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrPrimaryButton(
                    text = "Detect radio",
                    onClick = onInit,
                    enabled = connected && featureSupported && !busy,
                    leadingIcon = Icons.Default.SettingsInputAntenna,
                    compact = true,
                )
                NrSecondaryButton(
                    text = "Diagnostics",
                    onClick = onDiagnostics,
                    enabled = connected && featureSupported && !busy,
                    leadingIcon = Icons.Default.Tune,
                    compact = true,
                )
            }
            state.diagnosticsText?.let { diagnostics ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
                    border = BorderStroke(0.5.dp, NrOutline),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = diagnostics,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }

        ConfigCard(title = "Shared external header") {
            Text(
                text = "CC1101 uses the same SPI header as NRF24. Change the shared pin map from NRF24 Config; no separate CC1101 pin editor is needed.",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            ConfigValueRow("SCK", state.pins.sck?.let { "GPIO $it" } ?: "—")
            ConfigValueRow("MISO", state.pins.miso?.let { "GPIO $it" } ?: "—")
            ConfigValueRow("MOSI", state.pins.mosi?.let { "GPIO $it" } ?: "—")
            ConfigValueRow("CSN", state.pins.csn?.let { "GPIO $it" } ?: "—")
            ConfigValueRow("GDO0", state.pins.gdo0?.let { "GPIO $it" } ?: "—")
            ConfigValueRow("GDO2", state.pins.gdo2?.let { "GPIO $it" } ?: "Not connected")
        }

        state.errorMessage?.let { MessageCard(text = it, color = StatusRed) }
        state.statusMessage?.let { MessageCard(text = it, color = StatusGreen) }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ConfigCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun ConfigValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NrOnSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MessageCard(text: String, color: androidx.compose.ui.graphics.Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        border = BorderStroke(1.dp, color.copy(alpha = 0.60f)),
        shape = RoundedCornerShape(10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            modifier = Modifier.padding(12.dp),
        )
    }
}

private fun formatBytes(value: Long): String =
    value.toString().reversed().chunked(3).joinToString(",").reversed() + " B"

private fun formatRange(startMhz: Float, endMhz: Float): String =
    String.format(Locale.US, "%.1f–%.1f MHz", startMhz, endMhz)
