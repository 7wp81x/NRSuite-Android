package com.swp81x.nrsuite.feature.ir.presentation

import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.feature.ir.IrDatabaseMetadata
import com.swp81x.nrsuite.feature.ir.IrDatabasePhase
import com.swp81x.nrsuite.feature.ir.IrDatabaseUiState
import com.swp81x.nrsuite.feature.ir.IrGpioConfigTarget
import com.swp81x.nrsuite.feature.ir.IrGpioStatusSnapshot
import com.swp81x.nrsuite.feature.ir.IrPhoneCapabilities
import com.swp81x.nrsuite.feature.ir.IrScanProgress
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IrConfigScreen(
    capabilities: IrPhoneCapabilities,
    backend: IrTransmitBackend,
    loopIntervalMs: Int,
    exportDirectoryName: String,
    storageAccessIssue: String? = null,
    remoteCount: Int,
    importing: Boolean,
    scanProgress: IrScanProgress?,
    irDatabaseState: IrDatabaseUiState,
    irDatabaseMetadata: IrDatabaseMetadata?,
    esp32: ConnectionState.Connected?,
    remoteIrGpioStatus: IrGpioStatusSnapshot? = null,
    irGpioConfigTarget: IrGpioConfigTarget = IrGpioConfigTarget.USB,
    remoteIrConfigReady: Boolean = false,
    pairedRemoteTargetId: String = "",
    errorMessage: String?,
    statusMessage: String? = null,
    savingPins: Boolean = false,
    remoteIrReady: Boolean = false,
    remoteTargetLabel: String = "",
    rootConfigured: Boolean = true,
    onChooseRootDirectory: () -> Unit = {},
    onSetBackend: (IrTransmitBackend) -> Unit,
    onSetLoopInterval: (Int) -> Unit,
    onRefreshCapabilities: () -> Unit,
    onRescanLibrary: () -> Unit,
    onDownloadIrDatabase: () -> Unit,
    onRetryIrDatabaseOperation: () -> Unit,
    onCancelIrDatabaseOperation: () -> Unit,
    onImportIrZip: (Uri) -> Unit,
    onDeleteIrDatabase: () -> Unit,
    onRefreshEsp32Ir: () -> Unit,
    onSetIrEsp32Pins: (txGpio: Int, rxGpio: Int) -> Unit,
    onSelectIrGpioTarget: (IrGpioConfigTarget) -> Unit = {},
    onCheckRemoteApi: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var backendMenu by remember { mutableStateOf(false) }
    var intervalMenu by remember { mutableStateOf(false) }
    var deleteDatabaseDialog by remember { mutableStateOf(false) }
    var txPinMenu by remember { mutableStateOf(false) }
    var rxPinMenu by remember { mutableStateOf(false) }
    var gpioTargetMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var selectedTxGpio by rememberSaveable { mutableIntStateOf(-1) }
    var selectedRxGpio by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(pairedRemoteTargetId, remoteIrConfigReady) {
        if (pairedRemoteTargetId.isNotBlank() && !remoteIrConfigReady) {
            onCheckRemoteApi()
        }
    }
    LaunchedEffect(irGpioConfigTarget, esp32 != null, remoteIrConfigReady) {
        when {
            irGpioConfigTarget == IrGpioConfigTarget.REMOTE &&
                !remoteIrConfigReady && esp32 != null -> onSelectIrGpioTarget(IrGpioConfigTarget.USB)
            irGpioConfigTarget == IrGpioConfigTarget.USB &&
                esp32 == null && remoteIrConfigReady -> onSelectIrGpioTarget(IrGpioConfigTarget.REMOTE)
        }
    }
    LaunchedEffect(irGpioConfigTarget, remoteIrConfigReady) {
        if (irGpioConfigTarget == IrGpioConfigTarget.REMOTE && remoteIrConfigReady) {
            onRefreshEsp32Ir()
        }
    }
    LaunchedEffect(
        irGpioConfigTarget,
        esp32?.deviceId,
        esp32?.irTxGpio,
        esp32?.irRxGpio,
        remoteIrGpioStatus?.txGpio,
        remoteIrGpioStatus?.rxGpio,
    ) {
        if (irGpioConfigTarget == IrGpioConfigTarget.REMOTE) {
            selectedTxGpio = remoteIrGpioStatus?.txGpio ?: -1
            selectedRxGpio = remoteIrGpioStatus?.rxGpio ?: -1
        } else {
            selectedTxGpio = esp32?.irTxGpio ?: -1
            selectedRxGpio = esp32?.irRxGpio ?: -1
        }
    }
    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let(onImportIrZip)
    }
    val databaseRunning = irDatabaseState.running

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "IR backend",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Spacer(Modifier.height(10.dp))
                Box {
                    OutlinedButton(
                        onClick = { backendMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when (backend) {
                                IrTransmitBackend.AUTO -> "Auto (local)"
                                IrTransmitBackend.PHONE -> "Phone IR"
                                IrTransmitBackend.ESP32 -> "ESP32 IR (USB)"
                                IrTransmitBackend.REMOTE -> "Remote API (ESP32)"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose IR backend")
                    }
                    DropdownMenu(
                        expanded = backendMenu,
                        onDismissRequest = { backendMenu = false },
                    ) {
                        IrTransmitBackend.entries.forEach { item ->
                            val itemEnabled = item != IrTransmitBackend.REMOTE || remoteIrReady
                            val helperColor = NrOnSurfaceVariant.copy(
                                alpha = if (itemEnabled) 1f else 0.55f,
                            )
                            DropdownMenuItem(
                                enabled = itemEnabled,
                                text = {
                                    Column {
                                        Text(
                                            when (item) {
                                                IrTransmitBackend.AUTO -> "Auto (local)"
                                                IrTransmitBackend.PHONE -> "Phone IR"
                                                IrTransmitBackend.ESP32 -> "ESP32 IR (USB)"
                                                IrTransmitBackend.REMOTE -> "Remote API (ESP32)"
                                            },
                                        )
                                        when (item) {
                                            IrTransmitBackend.ESP32 -> Text(
                                                text = "Uses the connected ESP32 IR TX GPIO",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = helperColor,
                                            )
                                            IrTransmitBackend.REMOTE -> Text(
                                                text = if (remoteIrReady) {
                                                    "Uses the paired Remote API target"
                                                } else {
                                                    "Pair a Remote Mode target and update its firmware"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = helperColor,
                                            )
                                            else -> Unit
                                        }
                                    }
                                },
                                onClick = {
                                    onSetBackend(item)
                                    backendMenu = false
                                },
                            )
                        }
                    }
                }
                if (backend == IrTransmitBackend.REMOTE) {
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IrAvailabilityBadge(ready = remoteIrReady)
                        Text(
                            text = when {
                                remoteIrReady && remoteTargetLabel.isNotBlank() ->
                                    "Target $remoteTargetLabel"
                                remoteIrReady ->
                                    "Paired Remote Mode target"
                                else ->
                                    "Pair a Remote Mode target and update its firmware."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (errorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = StatusRed.copy(alpha = 0.10f)),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (statusMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = StatusGreen.copy(alpha = 0.10f)),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusGreen,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Phone IR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = onRefreshCapabilities) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (capabilities.hasEmitter) "Emitter detected" else "No emitter detected",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (capabilities.hasEmitter) StatusGreen else StatusAmber,
                )
                if (capabilities.carrierRanges.isNotEmpty()) {
                    Text(
                        text = capabilities.carrierRanges.joinToString { "${it.first}-${it.last} Hz" },
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                val usbAvailable = esp32 != null
                val remoteAvailable = remoteIrConfigReady
                val usingRemote = irGpioConfigTarget == IrGpioConfigTarget.REMOTE
                val activeTxGpio = if (usingRemote) {
                    remoteIrGpioStatus?.txGpio ?: -1
                } else {
                    esp32?.irTxGpio ?: -1
                }
                val activeRxGpio = if (usingRemote) {
                    remoteIrGpioStatus?.rxGpio ?: -1
                } else {
                    esp32?.irRxGpio ?: -1
                }
                val activeTxChoices = if (usingRemote) {
                    remoteIrGpioStatus?.txGpios.orEmpty()
                } else {
                    esp32?.irTxGpios.orEmpty()
                }
                val activeRxChoices = if (usingRemote) {
                    remoteIrGpioStatus?.rxGpios.orEmpty()
                } else {
                    esp32?.irRxGpios.orEmpty()
                }
                val activeRxActive = if (usingRemote) {
                    remoteIrGpioStatus?.rxActive == true
                } else {
                    esp32?.irRxActive == true
                }
                val hasIrTx = if (usingRemote) {
                    remoteAvailable && remoteIrGpioStatus != null
                } else {
                    esp32 != null && "ir_tx" in esp32.features
                }
                val hasIrRx = if (usingRemote) {
                    remoteAvailable && remoteIrGpioStatus != null
                } else {
                    esp32 != null && "ir_rx" in esp32.features
                }
                val showTargetSelector =
                    usbAvailable || remoteAvailable || pairedRemoteTargetId.isNotBlank()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ESP32 IR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = onRefreshEsp32Ir,
                        enabled = usbAvailable || remoteAvailable,
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
                Spacer(Modifier.height(6.dp))

                if (showTargetSelector) {
                    Text(
                        text = "IR GPIO source",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box {
                        OutlinedButton(
                            onClick = { gpioTargetMenu = true },
                            enabled = usbAvailable || remoteAvailable,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = when (irGpioConfigTarget) {
                                    IrGpioConfigTarget.USB ->
                                        if (usbAvailable) "USB" else "USB (not connected)"
                                    IrGpioConfigTarget.REMOTE ->
                                        if (remoteAvailable) "Remote API" else "Remote API (unavailable)"
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Choose IR GPIO configuration source",
                            )
                        }
                        DropdownMenu(
                            expanded = gpioTargetMenu,
                            onDismissRequest = { gpioTargetMenu = false },
                        ) {
                            DropdownMenuItem(
                                enabled = usbAvailable,
                                text = {
                                    Column {
                                        Text("USB")
                                        Text(
                                            text = if (usbAvailable) {
                                                esp32?.deviceId ?: "Connected ESP32"
                                            } else {
                                                "No USB ESP32 connected"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NrOnSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    gpioTargetMenu = false
                                    onSelectIrGpioTarget(IrGpioConfigTarget.USB)
                                },
                            )
                            DropdownMenuItem(
                                enabled = remoteAvailable,
                                text = {
                                    Column {
                                        Text("Remote API")
                                        Text(
                                            text = if (remoteAvailable) {
                                                remoteTargetLabel.ifBlank { "Paired ESP32" }
                                            } else {
                                                "Pair/verify a Remote Mode target with IR config support"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NrOnSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    gpioTargetMenu = false
                                    onSelectIrGpioTarget(IrGpioConfigTarget.REMOTE)
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (!usbAvailable && !remoteAvailable) {
                    Text(
                        text = if (pairedRemoteTargetId.isNotBlank()) {
                            "No IR GPIO source is ready. Checking/verifying the Remote API target…"
                        } else {
                            "No ESP32 connected. Connect a supported device over USB or pair a Remote Mode target."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                } else {
                    Text(
                        text = if (usingRemote) {
                            "Remote API · ${remoteTargetLabel.ifBlank { "paired ESP32" }}"
                        } else {
                            "Connected: ${esp32?.chip ?: "ESP32"} · ${esp32?.firmwareVersion ?: "unknown firmware"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = when {
                            usingRemote && remoteIrGpioStatus == null ->
                                "Loading remote IR configuration…"
                            usingRemote && !remoteIrConfigReady ->
                                "Remote IR configuration is unavailable. Verify Remote Mode and update firmware."
                            usingRemote -> "Remote firmware supports IR GPIO configuration."
                            hasIrTx && hasIrRx -> "Firmware advertises IR RX/TX support."
                            else -> "Firmware does not advertise both IR RX/TX features. Update the firmware."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!usingRemote && !(hasIrTx && hasIrRx)) StatusAmber else NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("IR TX GPIO", style = MaterialTheme.typography.labelMedium)
                    Box {
                        OutlinedButton(
                            onClick = { txPinMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = hasIrTx && activeTxChoices.isNotEmpty(),
                        ) {
                            Text(
                                text = if (selectedTxGpio >= 0) {
                                    "GPIO $selectedTxGpio"
                                } else {
                                    "Select TX GPIO"
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose IR TX GPIO")
                        }
                        DropdownMenu(expanded = txPinMenu, onDismissRequest = { txPinMenu = false }) {
                            activeTxChoices.forEach { gpio ->
                                DropdownMenuItem(
                                    text = { Text("GPIO $gpio") },
                                    onClick = {
                                        selectedTxGpio = gpio
                                        txPinMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("IR RX GPIO", style = MaterialTheme.typography.labelMedium)
                    Box {
                        OutlinedButton(
                            onClick = { rxPinMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = hasIrRx && activeRxChoices.isNotEmpty(),
                        ) {
                            Text(
                                text = if (selectedRxGpio >= 0) {
                                    "GPIO $selectedRxGpio"
                                } else {
                                    "Select RX GPIO"
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose IR RX GPIO")
                        }
                        DropdownMenu(expanded = rxPinMenu, onDismissRequest = { rxPinMenu = false }) {
                            activeRxChoices.forEach { gpio ->
                                DropdownMenuItem(
                                    text = { Text("GPIO $gpio") },
                                    onClick = {
                                        selectedRxGpio = gpio
                                        rxPinMenu = false
                                    },
                                )
                            }
                        }
                    }
                    if (selectedTxGpio >= 0 && selectedTxGpio == selectedRxGpio) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "TX and RX must use different GPIOs.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusRed,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val gpioChanged = selectedTxGpio != activeTxGpio ||
                        selectedRxGpio != activeRxGpio
                    Button(
                        onClick = { onSetIrEsp32Pins(selectedTxGpio, selectedRxGpio) },
                        enabled = hasIrTx && hasIrRx && !savingPins &&
                            selectedTxGpio >= 0 && selectedRxGpio >= 0 &&
                            selectedTxGpio != selectedRxGpio && gpioChanged,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        when {
                            savingPins -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Saving...")
                            }
                            !gpioChanged && selectedTxGpio >= 0 && selectedRxGpio >= 0 -> {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Saved")
                            }
                            else -> Text(
                                if (usingRemote) {
                                    "Save remote IR GPIO configuration"
                                } else {
                                    "Save IR GPIO configuration"
                                },
                            )
                        }
                    }
                    Text(
                        text = "RX state: ${if (activeRxActive) "active" else "stopped"} · " +
                            "safe GPIOs: ${activeTxChoices.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "Flipper-IRDB",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Source: github.com/7wp81x/Flipper-IRDB",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = if (rootConfigured) {
                        "NRSuite root: $exportDirectoryName"
                    } else {
                        "NRSuite root is not configured"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (rootConfigured) NrOnSurfaceVariant else StatusAmber,
                )
                if (storageAccessIssue != null) {
                    Text(
                        text = storageAccessIssue,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber,
                    )
                }
                Text(
                    text = "Storage: NRSuite/IR/Database/Flipper-IRDB",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = "$remoteCount indexed remote(s) total",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusGreen,
                )

                if (irDatabaseMetadata != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Archive version: ${irDatabaseMetadata.archiveVersion.ifBlank { "unknown" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = "Downloaded: ${formatIrDatabaseTimestamp(irDatabaseMetadata.downloadedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = "Indexed: ${formatIrDatabaseTimestamp(irDatabaseMetadata.indexedAtMs)} · " +
                            "${irDatabaseMetadata.extractedFiles} files · " +
                            "${irDatabaseMetadata.indexedRemotes} remotes",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }

                if (irDatabaseState.running || irDatabaseState.phase == IrDatabasePhase.FAILED ||
                    irDatabaseState.phase == IrDatabasePhase.CANCELLED ||
                    irDatabaseState.phase == IrDatabasePhase.COMPLETED
                ) {
                    Spacer(Modifier.height(10.dp))
                    val statusText = irDatabaseState.errorMessage
                        ?: irDatabaseState.message
                        ?: when (irDatabaseState.phase) {
                            IrDatabasePhase.DOWNLOADING -> "Downloading Flipper-IRDB..."
                            IrDatabasePhase.EXTRACTING -> "Extracting Flipper-IRDB..."
                            IrDatabasePhase.INDEXING -> "Indexing Flipper-IRDB..."
                            IrDatabasePhase.COMPLETED -> "Flipper-IRDB operation completed."
                            IrDatabasePhase.CANCELLED -> "Flipper-IRDB operation cancelled."
                            IrDatabasePhase.FAILED -> "Flipper-IRDB operation failed."
                            IrDatabasePhase.IDLE -> ""
                        }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (irDatabaseState.phase) {
                            IrDatabasePhase.FAILED -> StatusRed
                            IrDatabasePhase.CANCELLED -> StatusAmber
                            IrDatabasePhase.COMPLETED -> StatusGreen
                            else -> NrOnSurfaceVariant
                        },
                    )
                    if (irDatabaseState.retryAttempt > 0 && irDatabaseState.running) {
                        Text(
                            text = "Retry ${irDatabaseState.retryAttempt}/" +
                                "${irDatabaseState.maxRetryAttempts} after a connection interruption.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                        )
                    }
                    // A manual rescan reports detailed file progress through scanProgress.
                    // Do not also render the generic database-phase bar for the same
                    // INDEXING operation, otherwise the screen shows two progress bars.
                    val showDatabaseProgress = irDatabaseState.running &&
                        !(irDatabaseState.phase == IrDatabasePhase.INDEXING && scanProgress != null)
                    if (showDatabaseProgress) {
                        Spacer(Modifier.height(6.dp))
                        when (irDatabaseState.phase) {
                            IrDatabasePhase.DOWNLOADING -> {
                                val percent = irDatabaseState.downloadPercent
                                if (percent == null) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "Downloaded ${formatIrDatabaseBytes(irDatabaseState.downloadedBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        progress = { percent / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = "${formatIrDatabaseBytes(irDatabaseState.downloadedBytes)} / " +
                                            formatIrDatabaseBytes(irDatabaseState.totalBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                            }
                            IrDatabasePhase.EXTRACTING -> {
                                val percent = irDatabaseState.extractionPercent
                                if (percent == null) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(
                                        progress = { percent / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = "${irDatabaseState.extractedFiles}/" +
                                            "${irDatabaseState.totalFiles} files · ${percent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                            }
                            else -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        irDatabaseState.currentItem?.takeIf { it.isNotBlank() }?.let { item ->
                            Text(
                                text = item,
                                style = MaterialTheme.typography.labelSmall,
                                color = NrOnSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                scanProgress?.let { progress ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (progress.discovering) {
                            "Discovering IR files · ${progress.discoveredCount} entries · " +
                                (progress.currentFile ?: "")
                        } else {
                            "Scanning ${progress.scanned}/${progress.total} · ${progress.percent}% " +
                                (progress.currentFile ?: "")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (progress.discovering) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { progress.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                if (!rootConfigured) {
                    Button(
                        onClick = {
                            Toast.makeText(
                                context,
                                "Choose a writable NRSuite root folder in the system picker.",
                                Toast.LENGTH_SHORT,
                            ).show()
                            onChooseRootDirectory()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Grant storage access")
                    }
                    Spacer(Modifier.height(6.dp))
                } else if (databaseRunning) {
                    Button(
                        onClick = onCancelIrDatabaseOperation,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Cancel IR database operation")
                    }
                } else {
                    if (irDatabaseState.canRetry) {
                        Button(
                            onClick = onRetryIrDatabaseOperation,
                            enabled = !importing,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Retry / resume IR database operation")
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Button(
                        onClick = onDownloadIrDatabase,
                        enabled = !importing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (irDatabaseMetadata == null) {
                                "Download Flipper-IRDB"
                            } else {
                                "Update Flipper-IRDB"
                            },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        zipPicker.launch(
                            arrayOf("application/zip", "application/octet-stream", "*/*"),
                        )
                    },
                    enabled = rootConfigured && !databaseRunning && !importing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Import IR ZIP")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onRescanLibrary,
                    enabled = rootConfigured && !databaseRunning && !importing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Scanning...")
                    } else {
                        Text("Rescan IR library")
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { deleteDatabaseDialog = true },
                    enabled = rootConfigured && !databaseRunning && !importing &&
                        (irDatabaseMetadata != null || irDatabaseState.phase == IrDatabasePhase.COMPLETED),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete Flipper-IRDB")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "Loop settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Box {
                    OutlinedButton(
                        onClick = { intervalMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Loop interval: $loopIntervalMs ms", modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose loop interval")
                    }
                    DropdownMenu(expanded = intervalMenu, onDismissRequest = { intervalMenu = false }) {
                        listOf(100, 250, 500, 1000, 1500, 2000).forEach { interval ->
                            DropdownMenuItem(
                                text = { Text("$interval ms") },
                                onClick = {
                                    onSetLoopInterval(interval)
                                    intervalMenu = false
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }

    if (deleteDatabaseDialog) {
        AlertDialog(
            onDismissRequest = { deleteDatabaseDialog = false },
            title = { Text("Delete Flipper-IRDB?") },
            text = {
                Text(
                    "This removes NRSuite/IR/Database/Flipper-IRDB and its indexed remotes. " +
                        "Other imported IR files are not affected.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteDatabaseDialog = false
                        onDeleteIrDatabase()
                    },
                ) {
                    Text("Delete", color = StatusRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDatabaseDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

private fun formatIrDatabaseTimestamp(value: Long): String {
    if (value <= 0L) return "unknown"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(value))
}

private fun formatIrDatabaseBytes(value: Long): String {
    if (value <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var scaled = value.toDouble()
    var unit = 0
    while (scaled >= 1024.0 && unit < units.lastIndex) {
        scaled /= 1024.0
        unit++
    }
    return if (unit == 0) {
        "${value} B"
    } else {
        String.format(Locale.getDefault(), "%.1f %s", scaled, units[unit])
    }
}

@Composable
private fun IrAvailabilityBadge(ready: Boolean) {
    val color = if (ready) StatusGreen else StatusAmber
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(99.dp),
    ) {
        Text(
            text = if (ready) "Ready" else "Unavailable",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
