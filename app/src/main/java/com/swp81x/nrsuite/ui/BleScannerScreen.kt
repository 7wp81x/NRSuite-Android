package com.swp81x.nrsuite.ui

import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.ble.BleDeviceObservation
import com.swp81x.nrsuite.core.ble.MAX_BLE_SCAN_DEVICES
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.copyWithToast
import com.swp81x.nrsuite.ui.util.rssiToProximity
import com.swp81x.nrsuite.ui.util.signalQualityColor

@Composable
fun BleScannerScreen(
    phoneBackend: Boolean = false,
    usbBluetooth:Boolean = false,
    connected: Boolean,
    running: Boolean,
    starting: Boolean,
    stopping: Boolean,
    active: Boolean,
    devices: List<BleDeviceObservation>,
    onActiveChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onInjection: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var configExpanded by remember { mutableStateOf(true) }
    var confirmStart by remember { mutableStateOf(false) }
    var connectableOnly by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        if (running) configExpanded = false
    }

    val shownDevices = remember(devices, connectableOnly) {
        if (connectableOnly) devices.filter { it.connectable } else devices
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            BleScannerStatusCard(
                connected = connected,
                running = running,
                phoneBackend = phoneBackend,
                usbBluetooth = usbBluetooth,
                active = active,
                deviceCount = devices.size,
            )

            Spacer(Modifier.height(10.dp))

            if (usbBluetooth) {
                OutlinedButton(onClick = onInjection, enabled = !running && !starting && !stopping) {
                    Text("BLE packet injection")
                }
                Spacer(Modifier.height(10.dp))
            }

            BleScannerConfigCard(
                expanded = configExpanded,
                running = running,
                phoneBackend = phoneBackend,
                usbBluetooth = usbBluetooth,
                active = active,
                onToggle = { configExpanded = !configExpanded },
                onActiveChange = onActiveChange,
            )

            Spacer(Modifier.height(10.dp))

            BleScannerResultsCard(
                devices = shownDevices,
                totalCount = devices.size,
                running = running,
                connectableOnly = connectableOnly,
                onConnectableOnlyChange = { connectableOnly = it },
                onClear = onClear,
            )

            Spacer(Modifier.height(80.dp))
        }

        if (connected) {
            ModuleActionFab(
                onClick = {
                    when {
                        starting || stopping -> Unit
                        running -> onStop()
                        else -> confirmStart = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                statusAction = when {
                    starting || stopping -> NrStatusAction.PAUSE
                    running -> NrStatusAction.STOP
                    else -> NrStatusAction.START
                },
            ) {
                if (starting || stopping) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        imageVector = if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (running) "Stop BLE scan" else "Start BLE scan",
                    )
                }
            }
        }
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text("Start BLE scan?") },
            text = {
                Text(
                    if(usbBluetooth) {
                        "The selected USB adapter listens for BLE advertisements. No connections or input are sent. Scanning stops after five minutes."
                    } else if (phoneBackend) {
                        "Android manages BLE scanning policy. Firmware Active/Passive controls do not apply in phone mode."
                    } else if (active) {
                        "Active mode sends BLE scan requests. Use only while testing " +
                            "devices and environments you are authorized to assess."
                    } else {
                        "Passive mode listens for BLE advertisements without sending scan requests."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        onStart()
                    },
                ) { Text("Start") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun BleScannerStatusCard(
    phoneBackend: Boolean,
    usbBluetooth:Boolean,
    connected: Boolean,
    running: Boolean,
    active: Boolean,
    deviceCount: Int,
) {
    val color = when {
        !connected -> StatusNeutral
        running -> StatusGreen
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Bluetooth,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = when {
                            !connected -> "Disconnected"
                            running -> "Scanning"
                            else -> "Idle"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            !connected -> ""
                            running && usbBluetooth -> "USB passive scan · $deviceCount device(s)"
                            running -> "${if (active) "Active" else "Passive"} scan · $deviceCount device(s)"
                            else -> "BLE device discovery"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BleScannerConfigCard(
    phoneBackend: Boolean,
    usbBluetooth:Boolean,
    expanded: Boolean,
    running: Boolean,
    active: Boolean,
    onToggle: () -> Unit,
    onActiveChange: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "BLE Scanner configuration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if(usbBluetooth) "Selected USB adapter · passive discovery · five-minute limit" else "Scanner and BLE HID cannot run at the same time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                    )
                }
            }

            NrAnimatedVisibility(visible = expanded && !phoneBackend) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NrFilterChip(
                        selected = active,
                        onClick = { onActiveChange(true) },
                        label = "Active",
                        enabled = !running,
                    )
                    NrFilterChip(
                        selected = !active,
                        onClick = { onActiveChange(false) },
                        label = "Passive",
                        enabled = !running,
                    )
                }
            }
        }
    }
}

@Composable
private fun BleScannerResultsCard(
    devices: List<BleDeviceObservation>,
    totalCount: Int,
    running: Boolean,
    connectableOnly: Boolean,
    onConnectableOnlyChange: (Boolean) -> Unit,
    onClear: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Discovered BLE devices",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (devices.isEmpty()) {
                            "No BLE devices discovered yet"
                        } else {
                            "${devices.size} of $totalCount device(s) shown"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                if (totalCount > 0) {
                    OutlinedButton(
                        onClick = onClear,
                        enabled = !running,
                    ) {
                        Text("Clear")
                    }
                }
            }

            if (totalCount >= MAX_BLE_SCAN_DEVICES) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "$MAX_BLE_SCAN_DEVICES devices — oldest entries are being replaced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber,
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Connectable only",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = connectableOnly,
                    onCheckedChange = onConnectableOnlyChange,
                )
            }

            Spacer(Modifier.height(8.dp))
            if (devices.isEmpty()) {
                Text(
                    text = "Start a scan or clear the filter to see devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(devices, key = { it.address }) { device ->
                        BleDeviceRow(device)
                    }
                }
            }
        }
    }
}

@Composable
private fun BleDeviceRow(device: BleDeviceObservation) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val signalColor = signalQualityColor(device.rssi)
    val serviceLabels = remember(device.services) {
        device.services.mapNotNull { service ->
            when {
                service.contains("FE2C") -> "FastPair"
                service.contains("111E") || service.contains("111F") -> "HFP"
                service.contains("1812") -> "HID"
                service.contains("180F") -> "Battery"
                else -> null
            }
        }.distinct()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = device.name ?: "Unnamed device",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        val text = buildString {
                            appendLine("Name: ${device.name ?: "unknown"}")
                            appendLine("Address: ${device.address}")
                            appendLine("Address type: ${device.addressType}")
                            appendLine("RSSI: ${device.rssi} dBm")
                            appendLine("Connectable: ${device.connectable}")
                            if (device.services.isNotEmpty()) {
                                appendLine("Services: ${device.services.joinToString(", ")}")
                            }
                            device.manufacturerData?.let { appendLine("Manufacturer: $it") }
                            device.rawPayload?.let { appendLine("Raw payload: $it") }
                        }
                        clipboard.copyWithToast(context, text, "BLE device copied")
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy BLE device details",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = device.address,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${device.rssi} dBm · ${rssiToProximity(device.rssi).label} · " +
                    if (device.connectable) "connectable" else "not connectable",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = signalColor,
            )
            if (serviceLabels.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    serviceLabels.forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            device.manufacturerData?.let { manufacturer ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Manufacturer: ${manufacturer.take(32)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            device.rawPayload?.let { rawPayload ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Raw: ${rawPayload.take(48)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = NrOnSurfaceVariant,
                )
            }
            Text(
                text = "Last seen: ${device.lastSeen} · ${device.sightings} sighting(s)",
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
        }
    }
}
