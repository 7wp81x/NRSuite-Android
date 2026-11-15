package com.swp81x.nrsuite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.NetworkApiCheckResult
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.core.network.NetworkModeStatus
import com.swp81x.nrsuite.core.network.NetworkProfile
import com.swp81x.nrsuite.core.wifi.WIFI_AUTO_CHANNELS
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.components.StatusIndicator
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
    allowedChannels: List<Int> = emptyList(),
    status: NetworkModeStatus,
    profile: NetworkProfile,
    starting: Boolean,
    stopping: Boolean,
    apiCheck: NetworkApiCheckResult,
    apiKeyId: String,
    onProfileChange: (NetworkProfile) -> Unit,
    onStart: (NetworkProfile) -> Unit,
    onStop: () -> Unit,
    onRotateApiKey: () -> Unit,
    onClearApiKey: () -> Unit,
    onCheckApi: () -> Unit,
    onCopyApiKey: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val channels = allowedChannels.ifEmpty { WIFI_AUTO_CHANNELS }
    var modeIndex by rememberSaveable {
        mutableStateOf(if (profile.mode == NetworkModeSelection.STATION) 1 else 0)
    }
    var ssid by rememberSaveable { mutableStateOf(profile.ssid) }
    var password by rememberSaveable { mutableStateOf(profile.password) }
    var channel by rememberSaveable { mutableStateOf(profile.channel.coerceIn(1, 14)) }
    var autoStart by rememberSaveable { mutableStateOf(profile.autoStart) }
    var apiUrl by rememberSaveable { mutableStateOf(profile.apiUrl) }
    var statusExpanded by rememberSaveable { mutableStateOf(true) }

    val mode = if (modeIndex == 0) {
        NetworkModeSelection.ACCESS_POINT
    } else {
        NetworkModeSelection.STATION
    }

    LaunchedEffect(profile.apiUrl) {
        if (profile.apiUrl.isNotBlank() && apiUrl != profile.apiUrl) apiUrl = profile.apiUrl
    }
    LaunchedEffect(apiCheck.kind) {
        statusExpanded = when (apiCheck.kind) {
            NetworkApiCheckKind.READY -> false
            NetworkApiCheckKind.CHECKING,
            NetworkApiCheckKind.UNAUTHORIZED,
            NetworkApiCheckKind.UNREACHABLE,
            NetworkApiCheckKind.INVALID_RESPONSE,
            NetworkApiCheckKind.DEVICE_MISMATCH,
            NetworkApiCheckKind.VERSION_MISMATCH,
            NetworkApiCheckKind.KEY_MISMATCH,
            NetworkApiCheckKind.ERROR -> true
            NetworkApiCheckKind.IDLE -> statusExpanded
        }
    }
    LaunchedEffect(modeIndex, ssid, password, channel, autoStart, apiUrl) {
        kotlinx.coroutines.delay(500)
        onProfileChange(
            profile.copy(
                mode = mode,
                ssid = ssid,
                password = password,
                channel = channel,
                autoStart = autoStart,
                apiUrl = apiUrl,
            ),
        )
    }

    val openAp = mode == NetworkModeSelection.ACCESS_POINT && password.isEmpty()
    val apiReady = apiCheck.kind == NetworkApiCheckKind.READY

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.5.dp, NrOutline),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { statusExpanded = !statusExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Web Mode Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        StatusIndicator(
                            label = when {
                                apiCheck.kind == NetworkApiCheckKind.READY -> "API ready"
                                apiCheck.kind == NetworkApiCheckKind.CHECKING -> "Checking API…"
                                !connected && !status.running -> "USB not connected"
                                status.running && status.mode == "ap" -> "Management AP running"
                                status.running && status.mode == "sta" && status.staConnected ->
                                    "Station connected"
                                status.running && status.mode == "sta" -> "Station connecting"
                                else -> "Idle"
                            },
                            color = when {
                                apiCheck.kind == NetworkApiCheckKind.READY -> StatusGreen
                                apiCheck.kind == NetworkApiCheckKind.CHECKING -> StatusNeutral
                                apiCheck.kind in setOf(
                                    NetworkApiCheckKind.UNAUTHORIZED,
                                    NetworkApiCheckKind.UNREACHABLE,
                                    NetworkApiCheckKind.INVALID_RESPONSE,
                                    NetworkApiCheckKind.DEVICE_MISMATCH,
                                    NetworkApiCheckKind.VERSION_MISMATCH,
                                    NetworkApiCheckKind.KEY_MISMATCH,
                                    NetworkApiCheckKind.ERROR,
                                ) -> StatusRed
                                status.running && status.mode == "sta" && !status.staConnected ->
                                    StatusAmber
                                status.running -> StatusGreen
                                else -> StatusNeutral
                            },
                        )
                    }
                    Icon(
                        imageVector = if (statusExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (statusExpanded) "Collapse web mode status" else "Expand web mode status",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                NrAnimatedVisibility(visible = statusExpanded) {
                    Spacer(Modifier.height(10.dp))
                    NetworkValueRow("Mode", status.mode.ifBlank { "off" })
                    NetworkValueRow("SSID", status.ssid.ifBlank { "—" })
                    if (status.channel > 0) NetworkValueRow("Channel", status.channel.toString())
                    NetworkValueRow("IP", status.ip.ifBlank { "—" })
                    NetworkValueRow(
                        "API",
                        when {
                            status.apiUp && apiReady -> "verified"
                            status.apiUp -> "running"
                            status.apiConfigured -> "configured, not listening"
                            else -> "no persistent key"
                        },
                    )
                    if (apiKeyId.isNotBlank()) NetworkValueRow("Key ID", apiKeyId)
                    status.error?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onCheckApi,
                        enabled = apiCheck.kind != NetworkApiCheckKind.CHECKING,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (apiCheck.kind == NetworkApiCheckKind.CHECKING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check API")
                        }
                    }
                    if (apiCheck.kind != NetworkApiCheckKind.IDLE) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = apiCheck.detail.ifBlank { apiCheck.kind.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = when (apiCheck.kind) {
                                NetworkApiCheckKind.READY -> StatusGreen
                                NetworkApiCheckKind.CHECKING -> StatusNeutral
                                NetworkApiCheckKind.UNAUTHORIZED,
                                NetworkApiCheckKind.UNREACHABLE,
                                NetworkApiCheckKind.INVALID_RESPONSE,
                                NetworkApiCheckKind.DEVICE_MISMATCH,
                                NetworkApiCheckKind.VERSION_MISMATCH,
                                NetworkApiCheckKind.KEY_MISMATCH,
                                NetworkApiCheckKind.ERROR -> StatusRed
                                NetworkApiCheckKind.IDLE -> NrOnSurfaceVariant
                            },
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.5.dp, NrOutline),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Mode configuration", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                RoundedTabRow(
                    selectedIndex = modeIndex,
                    tabs = listOf("Access Point", "Station"),
                    onSelect = { modeIndex = it },
                    enabled = { !status.running && !starting && !stopping },
                )
                Spacer(Modifier.height(10.dp))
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
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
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
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Start on boot", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Restore this network mode after reboot or power loss.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoStart,
                        onCheckedChange = { autoStart = it },
                        enabled = connected && !status.running && !starting && !stopping,
                    )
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
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStart(profile.copy(mode = mode, ssid = ssid, password = password, channel = channel, autoStart = autoStart, apiUrl = apiUrl)) },
                        enabled = connected && !status.running && !starting && !stopping && ssid.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (starting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text("Start")
                        }
                    }
                    OutlinedButton(
                        onClick = onStop,
                        enabled = connected && status.running && !starting && !stopping,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (stopping) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Stop")
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.5.dp, NrOutline),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Persistent Remote API",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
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
                    onValueChange = { apiUrl = it },
                    label = { Text("API base URL") },
                    placeholder = { Text("http://192.168.4.1:8080") },
                    singleLine = true,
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
                        Text("Rotate key")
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
                    text = "Use Check API in the Web Mode Status card above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(72.dp))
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
