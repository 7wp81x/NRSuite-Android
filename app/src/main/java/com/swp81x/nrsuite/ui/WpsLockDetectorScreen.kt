package com.swp81x.nrsuite.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.wps.WpsLockAccessPoint
import com.swp81x.nrsuite.core.wps.WpsLockState
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrStatusAction
import com.swp81x.nrsuite.ui.util.ouiStatusColor
import com.swp81x.nrsuite.ui.components.NetworkTargetRow
import com.swp81x.nrsuite.ui.components.SecurityPill
import com.swp81x.nrsuite.ui.components.TargetListEmptyCard
import com.swp81x.nrsuite.ui.components.TargetSelectionControl
import com.swp81x.nrsuite.ui.components.ScanningStopIcon
import com.swp81x.nrsuite.ui.components.WifiMetadataPill
import com.swp81x.nrsuite.ui.components.WifiSignalBadge
import com.swp81x.nrsuite.ui.components.WpsStatusBadge
import com.swp81x.nrsuite.ui.components.WifiMetadataPill
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.securityColor

@Composable
fun WpsLockDetectorScreen(
    connected: Boolean,
    scanning: Boolean,
    scanActive: Boolean,
    accessPoints: List<WpsLockAccessPoint>,
    error: String?,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var selectedBssid by rememberSaveable { mutableStateOf<String?>(null) }

    val filtered = remember(accessPoints, filter) {
        when (filter) {
            1 -> accessPoints.filter { it.lockState == WpsLockState.LOCKED }
            2 -> accessPoints.filter { it.lockState == WpsLockState.LIKELY_UNLOCKED }
            3 -> accessPoints.filter { it.lockState == WpsLockState.UNKNOWN }
            else -> accessPoints
        }
    }
    val selected = remember(accessPoints, selectedBssid) {
        accessPoints.firstOrNull { it.bssid.equals(selectedBssid, ignoreCase = true) }
    }
    val lockedCount = accessPoints.count { it.lockState == WpsLockState.LOCKED }
    val likelyUnlockedCount = accessPoints.count { it.lockState == WpsLockState.LIKELY_UNLOCKED }
    val unknownCount = accessPoints.count { it.lockState == WpsLockState.UNKNOWN }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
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
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.WifiFind,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "WPS Lock Detector",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NrOnSurface,
                            )
                            Text(
                                text = when {
                                    scanActive -> "Scanning WPS access points..."
                                    accessPoints.isEmpty() -> "Scan to inspect nearby WPS lock state."
                                    else -> "${accessPoints.size} WPS AP(s) · $lockedCount locked · $likelyUnlockedCount likely unlocked"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                    }
                    if (accessPoints.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SummaryCell("Locked", lockedCount.toString(), StatusRed, Modifier.weight(1f))
                            SummaryCell("Likely unlocked", likelyUnlockedCount.toString(), StatusGreen, Modifier.weight(1f))
                            SummaryCell("Unknown", unknownCount.toString(), StatusNeutral, Modifier.weight(1f))
                        }
                    }
                    error?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                        )
                    }
                }
            }

            if (shouldShowSelected(selected, accessPoints)) {
                selected?.let { ap ->
                    WpsLockDetailCard(ap)
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "WPS access points",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            color = NrOnSurface,
                        )
                        Text(
                            text = "${filtered.size}/${accessPoints.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NrFilterChip(
                            selected = filter == 0,
                            onClick = { filter = 0 },
                            label = "All",
                        )
                        NrFilterChip(
                            selected = filter == 1,
                            onClick = { filter = 1 },
                            label = "Locked",
                            selectedColor = StatusRed,
                        )
                        NrFilterChip(
                            selected = filter == 2,
                            onClick = { filter = 2 },
                            label = "Likely unlocked",
                            selectedColor = StatusGreen,
                        )
                        NrFilterChip(
                            selected = filter == 3,
                            onClick = { filter = 3 },
                            label = "Unknown",
                        )
                    }

                    if (accessPoints.isEmpty()) {
                        TargetListEmptyCard(
                            scanning = scanActive,
                            title = "No target list yet",
                            message = "Tap Scan to inspect nearby WPS access points.",
                        )
                    } else if (filtered.isEmpty()) {
                        Text(
                            text = "No WPS APs match this filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(filtered, key = { it.bssid }) { ap ->
                                WpsLockApRow(
                                    ap = ap,
                                    selected = ap.bssid.equals(selectedBssid, ignoreCase = true),
                                    onClick = {
                                        selectedBssid = if (ap.bssid.equals(selectedBssid, ignoreCase = true)) {
                                            null
                                        } else {
                                            ap.bssid
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(84.dp))
        }

        if (connected) {
            ModuleActionFab(
                onClick = { if (scanActive) onStopScan() else onScan() },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                statusAction = if (scanActive) NrStatusAction.STOP else NrStatusAction.START,
            ) {
                if (scanActive) {
                    ScanningStopIcon(
                        contentDescription = "Stop WPS lock scan",
                        tint = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    Icon(Icons.Default.Search, contentDescription = "Scan WPS access points")
                }
            }
        }
    }
}

private fun shouldShowSelected(
    selected: WpsLockAccessPoint?,
    accessPoints: List<WpsLockAccessPoint>,
): Boolean = selected != null && accessPoints.isNotEmpty()

@Composable
private fun SummaryCell(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(Modifier.padding(9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = NrOnSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.SemiBold,
                color = color,
            )
        }
    }
}

@Composable
private fun WpsLockApRow(
    ap: WpsLockAccessPoint,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NetworkTargetRow(
        ssid = ap.ssid,
        bssid = ap.bssid,
        channel = ap.channel,
        rssi = ap.rssi,
        security = ap.security,
        selected = selected,
        wps = true,
        wpsLockState = ap.lockState,
        vendor = ap.vendor,
        ouiWhitelisted = ap.ouiWhitelisted,
        ouiBlacklisted = ap.ouiBlacklisted,
        selectionControl = TargetSelectionControl.NONE,
        showSelectionIndicator = false,
        onClick = onClick,
    )
}

@Composable
private fun WpsLockDetailCard(ap: WpsLockAccessPoint) {
    val containerColor = lerp(
        MaterialTheme.colorScheme.surfaceVariant,
        StatusInfo,
        0.12f,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ap.ssid.ifBlank { "(hidden)" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                WpsStatusBadge(wps = true, wpsLockState = ap.lockState)
                Spacer(Modifier.width(4.dp))
                WifiSignalBadge(rssi = ap.rssi)
            }
            Text(
                text = ap.bssid,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = NrOnSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WifiMetadataPill(channel = ap.channel)
                SecurityPill(security = ap.security)
            }
            ap.vendor?.takeIf { it.isNotBlank() }?.let { vendor ->
                Text(
                    text = vendor,
                    style = MaterialTheme.typography.labelSmall,
                    color = ouiStatusColor(vendor, ap.ouiWhitelisted, ap.ouiBlacklisted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DetailLine("WPS version", if (ap.wpsVersion > 0) "0x%02X".format(ap.wpsVersion) else "Unknown")
            DetailLine("Config methods", "0x%04X".format(ap.configMethods))
            DetailLine("Selected registrar", if (ap.selectedRegistrar) "Yes" else "No")
            DetailLine(
                "Lock attribute",
                when {
                    !ap.wpsParsed -> "WPS IE could not be fully parsed"
                    ap.lockReported -> if (ap.apSetupLocked) "AP Setup Locked reported" else "Not locked reported"
                    else -> "Not advertised; likely unlocked"
                },
            )
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
            modifier = Modifier.width(112.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = NrOnSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
