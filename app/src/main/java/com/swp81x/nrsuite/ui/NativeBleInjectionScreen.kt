package com.swp81x.nrsuite.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.hardware.NativeBleInjectionRequest
import com.swp81x.nrsuite.core.session.ConnectionState

@Composable
fun NativeBleInjectionScreen(viewModel: MainViewModel) {
    val state by viewModel.bleInjection.collectAsState()
    val connection by viewModel.connectionState.collectAsState()
    val connected = connection as? ConnectionState.Connected
    val available = connected != null && connected.nativeBluetoothSource == "usb" && "ble_inject" in connected.features
    val connectionAvailable = available && "ble_inject_connection" in connected!!.features
    var mode by rememberSaveable { mutableStateOf("advertising") }
    var pdu by rememberSaveable { mutableStateOf("420F0100000000C008094E52532D4C4142") }
    var count by rememberSaveable { mutableStateOf("1") }
    var interval by rememberSaveable { mutableStateOf("1000") }
    var channel by rememberSaveable { mutableStateOf("37") }
    var address by rememberSaveable { mutableStateOf("") }
    var crc by rememberSaveable { mutableStateOf("") }
    var map by rememberSaveable { mutableStateOf("") }
    var hopInterval by rememberSaveable { mutableStateOf("24") }
    var hopIncrement by rememberSaveable { mutableStateOf("5") }
    var validation by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<NativeBleInjectionRequest?>(null) }
    DisposableEffect(viewModel) { onDispose { viewModel.stopBleInjection() } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("BLE packet injection", style = MaterialTheme.typography.headlineSmall)
        Text(connected?.nativeBluetoothAdapter ?: "Select USB Bluetooth in Use phone.", style = MaterialTheme.typography.bodyMedium)
        if (!available) {
            Card(Modifier.fillMaxWidth()) {
                Text(connected?.nativeUnavailable?.get("ble_inject")
                    ?: "Injection requires USB WHAD/ButteRFly firmware with BLE injection capabilities. No firmware is changed by this app.",
                    Modifier.padding(16.dp))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in listOf("advertising" to "Advertising", "peripheral" to "To peripheral", "central" to "To central")) {
                FilterChip(selected = mode == value, enabled = !state.busy && (value == "advertising" || connectionAvailable),
                    onClick = { mode = value; pdu = if (value == "advertising") "420F0100000000C008094E52532D4C4142" else "0100" },
                    label = { Text(label) })
            }
        }
        Text("Submit 1-20 legacy PDUs, spaced 100-1000 ms apart. Each job stops after 30 seconds. Stop the scanner before injection.")
        OutlinedTextField(value = pdu, onValueChange = { pdu = it }, label = { Text("PDU hex, including its two-byte header") },
            supportingText = { Text("Exclude access address and CRC. The default is a non-connectable NRS-LAB advertisement.") },
            enabled = !state.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii), modifier = Modifier.fillMaxWidth())
        InjectionField("Packet count", count, !state.busy, true) { count = it }
        InjectionField("Interval in milliseconds", interval, !state.busy, true) { interval = it }
        if (mode == "advertising") {
            InjectionField("Advertising channel, 37-39", channel, !state.busy, true) { channel = it }
        } else {
            Text("Use the actual parameters from your selected test connection. Transmission waits for synchronization. This route does not pair, hijack or negotiate encryption.")
            InjectionField("Access address, 8 hex digits", address, !state.busy) { address = it }
            InjectionField("CRC initialization, 6 hex digits", crc, !state.busy) { crc = it }
            InjectionField("Channel map, 10 hex digits", map, !state.busy) { map = it }
            InjectionField("Hop interval, units of 1.25 ms", hopInterval, !state.busy, true) { hopInterval = it }
            InjectionField("Hop increment, 5-16", hopIncrement, !state.busy, true) { hopIncrement = it }
        }
        validation?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(enabled = available && !state.busy, onClick = {
                runCatching { NativeBleInjectionRequest(mode, pdu, count.toIntOrNull() ?: 0,
                    interval.toIntOrNull() ?: 0, channel.toIntOrNull() ?: 0, address.trim(), crc.trim(), map.trim(),
                    hopInterval.toIntOrNull() ?: 0, hopIncrement.toIntOrNull() ?: 0).validated() }
                    .onSuccess { pending = it; validation = null }.onFailure { validation = it.message }
            }) { Text("Start injection") }
            OutlinedButton(enabled = state.busy && !state.stopping, onClick = viewModel::stopBleInjection) { Text("Stop") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(state.message)
                Text("Firmware accepted: ${state.accepted} / ${state.requested}")
                if (mode != "advertising") Text("Dongle-reported connection injections: ${state.confirmed}")
                Text("A firmware acknowledgement does not verify reception or application behavior on another device.", style = MaterialTheme.typography.bodySmall)
                if (!state.cleanupConfirmed) Text("Cleanup is not confirmed. Keep the adapter attached and retry Stop.", color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    pending?.let { request ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Transmit BLE packets?") },
            text = { Text("Send ${request.count} PDU(s) using the displayed USB adapter${if (request.mode == "advertising") " on channel ${request.channel}" else " after synchronizing with the selected test connection"}. Stop cancels the owned job and requests radio cleanup.") },
            confirmButton = { TextButton(onClick = { pending = null; viewModel.startBleInjection(request) }) { Text("Transmit") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } })
    }
}

@Composable
private fun InjectionField(label: String, value: String, enabled: Boolean, numeric: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = change, label = { Text(label) }, singleLine = true, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Ascii), modifier = Modifier.fillMaxWidth())
}
