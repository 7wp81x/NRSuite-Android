package com.swp81x.nrsuite.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.wifi.WifiBand
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.components.WifiBandSelector
import com.swp81x.nrsuite.ui.components.ScanningStopIcon
import com.swp81x.nrsuite.ui.components.WifiMetadataPill
import com.swp81x.nrsuite.ui.components.NoTargetSelectedCard
import com.swp81x.nrsuite.ui.components.SecurityPill
import com.swp81x.nrsuite.ui.components.SelectedTargetInfoCard
import com.swp81x.nrsuite.ui.components.WifiSignalBadge
import com.swp81x.nrsuite.ui.components.WpsStatusBadge
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.util.copyWithToast
import org.json.JSONObject

@Composable
fun WifiScanScreen(
    connected: Boolean,
    scanning: Boolean,
    scanActive: Boolean,
    networks: List<JSONObject>,
    band: WifiBand,
    showBandSelector: Boolean,
    fiveGhzAvailable: Boolean,
    fiveGhzUnavailableMessage: String,
    onBandSelected: (WifiBand) -> Unit,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var configExpanded by remember { mutableStateOf(true) }
    var selectedBssid by rememberSaveable { mutableStateOf<String?>(null) }
    val visibleNetworks = remember(networks, band) {
        when (band) {
            WifiBand.AUTO -> networks
            WifiBand.BAND_2_4 -> networks.filter { it.optInt("channel", 0) in 1..14 }
            WifiBand.BAND_5 -> networks.filter { it.optInt("channel", 0) >= 36 }
        }
    }

    val selectedNetwork = visibleNetworks.firstOrNull {
        it.optString("bssid").equals(selectedBssid, ignoreCase = true)
    }

    LaunchedEffect(scanning, scanActive) {
        if (scanning || scanActive) configExpanded = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {

            if (showBandSelector) {
                ScanConfigCard(
                    expanded = configExpanded,
                    onToggle = { configExpanded = !configExpanded },
                    band = band,
                    fiveGhzAvailable = fiveGhzAvailable,
                    onBandSelected = onBandSelected,
                    onUnavailableBandClicked = {
                        Toast.makeText(context, fiveGhzUnavailableMessage, Toast.LENGTH_SHORT).show()
                    },
                )

                Spacer(Modifier.height(10.dp))
            }

            val focusedNetwork = selectedNetwork
            if (focusedNetwork == null) {
                NoTargetSelectedCard(
                    title = "No network selected",
                    message = "Tap any scan result to focus it here.",
                )
            } else {
                SelectedTargetInfoCard(
                    ssid = focusedNetwork.optString("ssid"),
                    bssid = focusedNetwork.optString("bssid"),
                    channel = focusedNetwork.optInt("channel"),
                    rssi = focusedNetwork.optInt("rssi", -100),
                    security = focusedNetwork.optString("security").ifBlank { "?" },
                    wps = focusedNetwork.optBoolean("wps"),
                    vendor = focusedNetwork.optString("vendor").takeIf { it.isNotBlank() },
                    ouiWhitelisted = focusedNetwork.optBoolean("oui_whitelisted"),
                    ouiBlacklisted = focusedNetwork.optBoolean("oui_blacklisted"),
                    onClear = { selectedBssid = null },
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Scan results (${visibleNetworks.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(Modifier.height(8.dp))

            if (visibleNetworks.isEmpty()) {
                EmptyResults(scanActive = scanActive)
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(visibleNetworks, key = { it.optString("bssid", it.toString()) }) { network ->
                        val bssid = network.optString("bssid")
                        NetworkRow(
                            network = network,
                            selected = bssid.equals(selectedBssid, ignoreCase = true),
                            onClick = {
                                selectedBssid = if (bssid.equals(selectedBssid, ignoreCase = true)) {
                                    null
                                } else {
                                    bssid
                                }
                            },
                        )
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }

        if (connected) {
            ModuleActionFab(
                onClick = { if (scanActive) onStopScan() else onScan() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                statusAction = if (scanActive) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (scanActive) {
                    ScanningStopIcon(
                        contentDescription = "Stop continuous scan",
                        tint = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    Icon(Icons.Default.Search, contentDescription = "Scan WiFi")
                }
            }
        }
    }
}

@Composable
private fun ScanConfigCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    band: WifiBand,
    fiveGhzAvailable: Boolean,
    onBandSelected: (WifiBand) -> Unit,
    onUnavailableBandClicked: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.WifiFind,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Scan configuration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Band: ${band.label}",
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

            NrAnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Band",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(6.dp))
                    WifiBandSelector(
                        selectedBand = band,
                        fiveGhzAvailable = fiveGhzAvailable,
                        onBandSelected = onBandSelected,
                        onUnavailableBandClicked = { onUnavailableBandClicked() },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyResults(
    scanActive: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (scanActive) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.WifiFind,
                    contentDescription = null,
                    tint = NrOnSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            if (scanActive) {
                Text(
                    text = "Scanning nearby networks…",
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Results will appear as access points are discovered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            } else {
                Text(
                    text = "No scan results yet.",
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = "Tap the scan button to start.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NetworkRow(
    network: JSONObject,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ssid = network.optString("ssid").ifBlank { "(hidden)" }
    val bssid = network.optString("bssid")
    val channel = network.optInt("channel")
    val rssi = network.optInt("rssi", -100)
    val security = network.optString("security").ifBlank { "?" }
    val wps = network.optBoolean("wps")
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val containerColor = if (selected) {
        lerp(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.primary, 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ssid,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (wps) {
                    Spacer(Modifier.width(4.dp))
                    WpsStatusBadge(wps = true)
                }
                Spacer(Modifier.width(4.dp))
                WifiSignalBadge(rssi = rssi)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = bssid,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurfaceVariant,
                modifier = Modifier.clickable {
                    clipboardManager.copyWithToast(context, bssid)
                },
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WifiMetadataPill(channel = channel)
                SecurityPill(security = security)
            }
        }
    }
}
