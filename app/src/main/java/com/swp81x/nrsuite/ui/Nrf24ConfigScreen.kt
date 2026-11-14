package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.nrf24.Nrf24UiState
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrQuietButton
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

@Composable
internal fun Nrf24ConfigRoute(
    viewModel: MainViewModel,
    connected: Boolean,
    featureSupported: Boolean,
    modifier: Modifier = Modifier,
    deviceChip: String? = null,
    firmwareVersion: String? = null,
) {
    val state by viewModel.nrf24.collectAsState()

    LaunchedEffect(connected, featureSupported) {
        if (connected && featureSupported) viewModel.refreshNrf24Status()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.stopNrf24(showStatus = false) }
    }

    Nrf24ConfigScreen(
        connected = connected,
        featureSupported = featureSupported,
        state = state,
        onRefresh = viewModel::refreshNrf24Status,
        onInit = viewModel::initNrf24,
        onDiagnostics = viewModel::refreshNrf24Diagnostics,
        onSetPins = viewModel::setNrf24Pins,
        modifier = modifier,
        deviceChip = deviceChip,
        firmwareVersion = firmwareVersion,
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
    onSetPins: (sck: Int, miso: Int, mosi: Int, csn: Int, ce: Int) -> Unit,
    modifier: Modifier = Modifier,
    deviceChip: String? = null,
    firmwareVersion: String? = null,
) {
    var sckMenu by remember { mutableStateOf(false) }
    var misoMenu by remember { mutableStateOf(false) }
    var mosiMenu by remember { mutableStateOf(false) }
    var csnMenu by remember { mutableStateOf(false) }
    var ceMenu by remember { mutableStateOf(false) }

    var selectedSck by rememberSaveable { mutableIntStateOf(state.pins.sck ?: -1) }
    var selectedMiso by rememberSaveable { mutableIntStateOf(state.pins.miso ?: -1) }
    var selectedMosi by rememberSaveable { mutableIntStateOf(state.pins.mosi ?: -1) }
    var selectedCsn by rememberSaveable { mutableIntStateOf(state.pins.csn ?: -1) }
    var selectedCe by rememberSaveable { mutableIntStateOf(state.pins.ce ?: -1) }

    LaunchedEffect(state.pins) {
        selectedSck = state.pins.sck ?: -1
        selectedMiso = state.pins.miso ?: -1
        selectedMosi = state.pins.mosi ?: -1
        selectedCsn = state.pins.csn ?: -1
        selectedCe = state.pins.ce ?: -1
    }

    val pins = listOf(selectedSck, selectedMiso, selectedMosi, selectedCsn, selectedCe)
    val duplicatePins = pins.filter { it >= 0 }.size != pins.filter { it >= 0 }.distinct().size
    val pinsChanged = state.pins.configured &&
        (selectedSck != state.pins.sck ||
            selectedMiso != state.pins.miso ||
            selectedMosi != state.pins.mosi ||
            selectedCsn != state.pins.csn ||
            selectedCe != state.pins.ce)
    val canEditPins = connected &&
        featureSupported &&
        !state.configSaving &&
        !state.running &&
        state.availableGpios.isNotEmpty()
    val canSavePins = canEditPins && pins.all { it >= 0 } && !duplicatePins && pinsChanged
    val radioDetected = state.connected || state.beginOk
    val busy = state.starting || state.stopping || state.configSaving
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
                    text = "NRF24 configuration",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "External radio and GPIO profile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onRefresh,
                enabled = connected && featureSupported && !busy,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Refresh")
            }
        }

        ConfigCard(title = "NRF24 radio") {
            StatusIndicator(
                label = when {
                    !connected -> "ESP32 disconnected"
                    !featureSupported -> "NRF24 unavailable"
                    radioDetected -> if (state.running) "Radio active" else "Radio detected"
                    else -> "Radio not detected"
                },
                color = when {
                    !connected || !featureSupported -> StatusNeutral
                    radioDetected -> if (state.running) StatusGreen else MaterialTheme.colorScheme.primary
                    else -> StatusAmber
                },
                subtitle = when {
                    !connected -> "Connect an NRSuite ESP32 to load the radio."
                    !featureSupported -> "Connected firmware does not advertise nrf24."
                    state.scanning -> "Running a scan."
                    state.listening -> "Listening on channel ${state.channel}."
                    radioDetected -> "Idle; detection does not start listening."
                    else -> "Save the GPIO profile, then detect the radio."
                },
            )
            ConfigValueRow("Connection", if (connected) linkLabel else "Disconnected")
            ConfigValueRow("Mode", nrf24ModeLabel(state))
            ConfigValueRow("External slot", if (state.running) "NRF24" else "None")
            ConfigValueRow("SPI", state.spiHz?.let { "${it / 1_000} kHz" } ?: "—")
            if (state.freeHeap != null || state.largestBlock != null) {
                ConfigValueRow(
                    "Heap",
                    "${state.freeHeap?.let(::formatBytes) ?: "—"} free · " +
                        "${state.largestBlock?.let(::formatBytes) ?: "—"} largest",
                )
            }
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
                Text(
                    text = diagnostics,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = NrOnSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                )
            }
        }

        ConfigCard(title = "GPIO profile") {
            Text(
                text = if (state.pinsCustom) "Custom GPIOs saved on the device." else "Using firmware board defaults.",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            if (!connected || !featureSupported || state.availableGpios.isEmpty()) {
                Text(
                    text = when {
                        !connected -> "Connect an NRSuite ESP32 to load safe GPIO choices."
                        !featureSupported -> "This firmware does not expose NRF24 GPIO settings."
                        else -> "No GPIO choices received. Refresh or update the firmware."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpioSelector(
                    label = "SCK",
                    selected = selectedSck,
                    options = state.availableGpios,
                    enabled = canEditPins,
                    expanded = sckMenu,
                    onExpandedChange = { sckMenu = it },
                    onSelected = { selectedSck = it },
                    contentDescription = "Choose NRF24 SCK GPIO",
                    modifier = Modifier.weight(1f),
                )
                GpioSelector(
                    label = "MISO",
                    selected = selectedMiso,
                    options = state.availableGpios,
                    enabled = canEditPins,
                    expanded = misoMenu,
                    onExpandedChange = { misoMenu = it },
                    onSelected = { selectedMiso = it },
                    contentDescription = "Choose NRF24 MISO GPIO",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpioSelector(
                    label = "MOSI",
                    selected = selectedMosi,
                    options = state.availableGpios,
                    enabled = canEditPins,
                    expanded = mosiMenu,
                    onExpandedChange = { mosiMenu = it },
                    onSelected = { selectedMosi = it },
                    contentDescription = "Choose NRF24 MOSI GPIO",
                    modifier = Modifier.weight(1f),
                )
                GpioSelector(
                    label = "CSN",
                    selected = selectedCsn,
                    options = state.availableGpios,
                    enabled = canEditPins,
                    expanded = csnMenu,
                    onExpandedChange = { csnMenu = it },
                    onSelected = { selectedCsn = it },
                    contentDescription = "Choose NRF24 CSN GPIO",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpioSelector(
                    label = "CE",
                    selected = selectedCe,
                    options = state.availableGpios,
                    enabled = canEditPins,
                    expanded = ceMenu,
                    onExpandedChange = { ceMenu = it },
                    onSelected = { selectedCe = it },
                    contentDescription = "Choose NRF24 CE GPIO",
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.weight(1f))
            }
            if (duplicatePins) {
                Text(
                    text = "GPIOs must be different.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrPrimaryButton(
                    text = "Save GPIOs",
                    onClick = { onSetPins(selectedSck, selectedMiso, selectedMosi, selectedCsn, selectedCe) },
                    enabled = canSavePins,
                    leadingIcon = Icons.Default.CheckCircle,
                    compact = true,
                )
                NrQuietButton(
                    text = "Defaults",
                    onClick = {
                        selectedSck = state.defaultPins.sck ?: -1
                        selectedMiso = state.defaultPins.miso ?: -1
                        selectedMosi = state.defaultPins.mosi ?: -1
                        selectedCsn = state.defaultPins.csn ?: -1
                        selectedCe = state.defaultPins.ce ?: -1
                    },
                    enabled = canEditPins && state.defaultPins.configured,
                    compact = true,
                )
            }
        }

        state.errorMessage?.let { message -> MessageCard(text = message, color = StatusRed) }
        state.statusMessage?.let { message ->
            MessageCard(
                text = message,
                color = when {
                    state.configSaving || state.starting -> StatusAmber
                    state.errorMessage != null -> StatusRed
                    else -> StatusGreen
                },
            )
        }

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun GpioSelector(
    label: String,
    selected: Int,
    options: List<Int>,
    enabled: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelected: (Int) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(
                onClick = { onExpandedChange(true) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
            ) {
                Text(
                    text = if (selected >= 0) "GPIO $selected" else "Select",
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = contentDescription)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
            ) {
                options.forEach { gpio ->
                    DropdownMenuItem(
                        text = { Text("GPIO $gpio") },
                        onClick = {
                            onSelected(gpio)
                            onExpandedChange(false)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigCard(
    title: String,
    content: @Composable () -> Unit,
) {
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
private fun ConfigValueRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = valueColor,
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

private fun nrf24ModeLabel(state: Nrf24UiState): String = when {
    state.stopping -> "Stopping"
    state.starting -> "Starting"
    state.continuousScanning -> "Live scan"
    state.scanning -> "Scanning"
    state.monitoring -> "Monitoring"
    state.listening -> "Listening"
    else -> "Idle"
}
