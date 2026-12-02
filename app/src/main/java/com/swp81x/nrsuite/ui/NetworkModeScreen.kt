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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.core.network.NetworkModeStatus
import com.swp81x.nrsuite.core.network.NetworkProfile
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.StatusIndicator
import com.swp81x.nrsuite.ui.components.WebModeStatusCard
import com.swp81x.nrsuite.ui.components.WifiChannelStepper
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

@Composable
fun NetworkModeScreen(
    connected: Boolean,
    mode: NetworkModeSelection,
    allowedChannels: List<Int> = emptyList(),
    status: NetworkModeStatus,
    profile: NetworkProfile,
    starting: Boolean,
    stopping: Boolean,
    apiKeyId: String,
    onProfileChange: (NetworkProfile) -> Unit,
    onStart: (NetworkProfile) -> Unit,
    onStop: () -> Unit,
    onRotateApiKey: () -> Unit,
    onClearApiKey: () -> Unit,
    onCopyApiKey: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
) {
    val channels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    var ssid by rememberSaveable { mutableStateOf(profile.ssid) }
    var password by rememberSaveable { mutableStateOf(profile.password) }
    var channel by rememberSaveable { mutableStateOf(profile.channel.coerceIn(1, 14)) }
    var hiddenSsid by rememberSaveable { mutableStateOf(profile.hiddenSsid) }
    var apiUrl by rememberSaveable { mutableStateOf(profile.apiUrl) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmStart by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var managementExpanded by rememberSaveable { mutableStateOf(true) }
    var apiPairingExpanded by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(profile.expectedDeviceId, profile.mode) {
        ssid = profile.ssid
        password = profile.password
        channel = profile.channel.coerceIn(1, 14)
        hiddenSsid = profile.hiddenSsid
        apiUrl = profile.apiUrl
    }
    LaunchedEffect(profile.apiUrl) {
        // API status polling can populate an initially blank URL, but it must
        // never overwrite a URL the user is currently editing.
        if (profile.apiUrl.isNotBlank() && apiUrl.isBlank()) apiUrl = profile.apiUrl
    }
    LaunchedEffect(ssid, password, channel, hiddenSsid, apiUrl) {
        kotlinx.coroutines.delay(500)
        onProfileChange(
            profile.copy(
                mode = mode,
                ssid = ssid,
                password = password,
                channel = channel,
                hiddenSsid = hiddenSsid,
                autoStart = true,
                apiUrl = apiUrl,
            ),
        )
    }

    val openAp = mode == NetworkModeSelection.ACCESS_POINT && password.isEmpty()
    val remoteStatus = LocalRemoteStatus.current
    val remoteApiActive = status.running || remoteStatus.remoteModeActive ||
        remoteStatus.kind == RemoteStatusKind.READY
    LaunchedEffect(remoteApiActive) {
        // Keep the diagnostic/config cards out of the way while Remote Mode is
        // live. They become editable again only after the API is inactive.
        managementExpanded = !remoteApiActive
        apiPairingExpanded = !remoteApiActive
    }

    Box(modifier = if (embedded) modifier.fillMaxWidth() else modifier.fillMaxSize()) {
    Column(
        modifier = (if (embedded) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
        }),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (embedded) {
            WebModeStatusCard(status = remoteStatus)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.5.dp, NrOutline),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (mode == NetworkModeSelection.ACCESS_POINT) {
                                "Management AP"
                            } else {
                                "Client Wi-Fi"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Device: ${profile.expectedDeviceId.ifBlank { "not paired" }}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { managementExpanded = !managementExpanded }) {
                        Icon(
                            imageVector = if (managementExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (managementExpanded) {
                                "Collapse management AP settings"
                            } else {
                                "Expand management AP settings"
                            },
                        )
                    }
                }
                NrAnimatedVisibility(visible = managementExpanded) {
                Column {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it.take(32) },
                    label = { Text("SSID") },
                    singleLine = true,
                    enabled = connected && !status.running && !starting && !stopping,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(64) },
                    label = { Text(if (mode == NetworkModeSelection.ACCESS_POINT) "Password (optional)" else "Password") },
                    singleLine = true,
                    enabled = connected && !status.running && !starting && !stopping,
                    visualTransformation = if (passwordVisible) {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Default.VisibilityOff
                                } else {
                                    Icons.Default.Visibility
                                },
                                contentDescription = if (passwordVisible) {
                                    "Hide password"
                                } else {
                                    "Show password"
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mode == NetworkModeSelection.ACCESS_POINT) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Channel",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = channel.toString(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    WifiChannelStepper(
                        value = channel,
                        enabled = connected && !status.running && !starting && !stopping,
                        onChannelChange = { channel = it },
                        allowedChannels = channels,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Hide SSID", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Hidden SSID is obfuscation, not a security control.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = hiddenSsid,
                            onCheckedChange = { hiddenSsid = it },
                            enabled = connected && !status.running && !starting && !stopping,
                        )
                    }
                }
                if (openAp) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Open management AP: the API key travels over an unencrypted link. " +
                            "Use only in a controlled lab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber,
                    )
                }
                }
                }
            }
        }

        if (mode == NetworkModeSelection.ACCESS_POINT) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.5.dp, NrOutline),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Remote API / Pairing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Network mode: ${status.mode.ifBlank { "off" }} · " +
                                "API ${if (status.apiUp) "up" else "not listening"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { apiPairingExpanded = !apiPairingExpanded }) {
                        Icon(
                            imageVector = if (apiPairingExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (apiPairingExpanded) {
                                "Collapse Remote API pairing settings"
                            } else {
                                "Expand Remote API pairing settings"
                            },
                        )
                    }
                }
                NrAnimatedVisibility(visible = apiPairingExpanded) {
                Column {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "The API key is generated over USB and stored encrypted in the app. " +
                        "The device stores only a hash. Clearing app data requires re-pairing over USB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiUrl,
                    onValueChange = {
                        if (mode != NetworkModeSelection.ACCESS_POINT) apiUrl = it
                    },
                    label = { Text("API base URL") },
                    placeholder = { Text("http://192.168.4.1") },
                    singleLine = true,
                    readOnly = mode == NetworkModeSelection.ACCESS_POINT,
                    supportingText = {
                        if (mode == NetworkModeSelection.ACCESS_POINT) {
                            Text("Fixed at the management AP address for Remote Mode.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRotateApiKey,
                        enabled = connected,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Change key")
                    }
                    OutlinedButton(
                        onClick = onClearApiKey,
                        enabled = connected && status.apiConfigured,
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(onClick = onCopyApiKey) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy API key", modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Use the Remote API status card above to check connectivity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                RemoteAuthorizedUseWarning()
                }
                }
            }
        }
        }

        if (embedded && connected) {
            NrPrimaryButton(
                text = when {
                    starting -> "Starting Remote Mode…"
                    stopping -> "Stopping Remote Mode…"
                    status.running -> "Stop Remote Mode"
                    else -> "Start Remote Mode"
                },
                onClick = {
                    if (status.running) confirmStop = true else confirmStart = true
                },
                enabled = connected && !starting && !stopping &&
                    (status.running || ssid.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!embedded) Spacer(Modifier.height(96.dp))
    }

    if (connected && !embedded) {
    ModuleActionFab(
        onClick = {
            if (status.running) confirmStop = true else confirmStart = true
        },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(20.dp),
        enabled = connected && !starting && !stopping &&
            (status.running || ssid.isNotBlank()),
        statusAction = if (status.running) NrStatusAction.STOP else NrStatusAction.START,
    ) {
        if (starting || stopping) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Icon(
                imageVector = if (status.running) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (status.running) "Stop Web Mode" else "Start Web Mode",
            )
        }
    }
    }
    }

    if (confirmStart) {
        AlertDialog(
            onDismissRequest = { confirmStart = false },
            title = { Text(if (mode == NetworkModeSelection.ACCESS_POINT) "Start Remote Mode?" else "Start Client Mode?") },
            text = {
                Text(
                    if (mode == NetworkModeSelection.ACCESS_POINT) {
                        "The device will start its management AP and authenticated Remote API. " +
                            "Radio-dependent USB modules will be unavailable until Remote Mode is stopped. " +
                            "No reboot is required."
                    } else {
                        "The device will join the selected Wi-Fi network for USB-controlled " +
                            "Client Mode / AP+STA workflows. No reboot is required."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStart = false
                        onStart(
                            profile.copy(
                                mode = mode,
                                ssid = ssid,
                                password = password,
                                channel = channel,
                                hiddenSsid = hiddenSsid,
                                autoStart = true,
                                apiUrl = apiUrl,
                            ),
                        )
                    },
                ) { Text("Start") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStart = false }) { Text("Cancel") }
            },
        )
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(if (mode == NetworkModeSelection.ACCESS_POINT) "Stop Remote Mode?" else "Stop Client Mode?") },
            text = {
                Text(
                    if (mode == NetworkModeSelection.ACCESS_POINT) {
                        "This stops the management AP and Remote API, restores local radio modules, " +
                            "and disables start-on-boot."
                    } else {
                        "This disconnects the client Wi-Fi link, restores local radio modules, " +
                            "and disables start-on-boot."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmStop = false
                        onStop()
                    },
                ) { Text("Stop") }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun NetworkValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = NrOnSurfaceVariant,
            modifier = Modifier.width(72.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
    }
}
