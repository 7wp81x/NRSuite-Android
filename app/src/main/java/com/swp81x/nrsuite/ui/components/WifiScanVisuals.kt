package com.swp81x.nrsuite.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NoEncryption
import androidx.compose.material.icons.filled.NetworkWifi
import androidx.compose.material.icons.filled.NetworkWifi1Bar
import androidx.compose.material.icons.filled.NetworkWifi2Bar
import androidx.compose.material.icons.filled.NetworkWifi3Bar
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.SignalWifi0Bar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material.icons.filled.WifiProtectedSetup
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.core.wps.WpsLockState
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import com.swp81x.nrsuite.ui.util.ouiStatusColor
import com.swp81x.nrsuite.ui.util.securityColor
import com.swp81x.nrsuite.ui.util.signalQualityBars
import com.swp81x.nrsuite.ui.util.signalQualityColor
import com.swp81x.nrsuite.ui.util.signalQualityLabel
import com.swp81x.nrsuite.ui.util.wifiMetadataLabel

private val PillTextStyle
    @Composable get() = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontFamily = FontFamily.Monospace,
    )

/** Neutral compact chip for stable AP metadata (band and channel). */
@Composable
fun WifiMetadataPill(
    channel: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        text = wifiMetadataLabel(channel),
        style = PillTextStyle,
        fontWeight = FontWeight.Medium,
        color = NrOnSurfaceVariant,
        maxLines = 1,
        modifier = modifier
            .background(
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                RoundedCornerShape(50),
            )
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/** Semantic compact chip for the AP security mode. */
@Composable
fun SecurityPill(
    security: String,
    modifier: Modifier = Modifier,
) {
    val label = security.ifBlank { "?" }
    val normalized = label.uppercase()
    val open = normalized.contains("OPEN") || normalized.contains("NONE")
    val tint = securityColor(label)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .semantics { contentDescription = "Security $label" }
            .background(tint.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Icon(
            imageVector = if (open) Icons.Default.NoEncryption else Icons.Default.Lock,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(11.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            style = PillTextStyle,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
fun WifiSignalIcon(
    rssi: Int,
    modifier: Modifier = Modifier,
    iconSize: Dp = 14.dp,
    tint: Color = signalQualityColor(rssi),
) {
    val icon = when (signalQualityBars(rssi)) {
        4 -> Icons.Default.NetworkWifi
        3 -> Icons.Default.NetworkWifi3Bar
        2 -> Icons.Default.NetworkWifi2Bar
        1 -> Icons.Default.NetworkWifi1Bar
        else -> Icons.Default.SignalWifi0Bar
    }
    Icon(
        imageVector = icon,
        contentDescription = "Signal $rssi dBm, ${signalQualityLabel(rssi)}",
        tint = tint,
        modifier = modifier.size(iconSize),
    )
}

/** Compact Wi-Fi icon + dBm badge shared by all scan result rows. */
@Composable
fun WifiSignalBadge(
    rssi: Int,
    modifier: Modifier = Modifier,
) {
    val tint = signalQualityColor(rssi)
    val quality = signalQualityLabel(rssi)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .semantics { contentDescription = "Signal $rssi dBm, $quality" }
            .background(tint.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        WifiSignalIcon(rssi = rssi, iconSize = 13.dp, tint = tint)
        Spacer(Modifier.width(3.dp))
        Text(
            text = "$rssi dBm",
            style = PillTextStyle,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * Icon-led WPS status badge. Lock state is only shown for WPS-related modules
 * (Pixie, Lock Detector, Attempt Detector, and selected target info cards).
 */
@Composable
fun WpsStatusBadge(
    wps: Boolean,
    wpsLockState: WpsLockState? = null,
    modifier: Modifier = Modifier,
    wpsColor: Color = StatusAmber,
) {
    if (!wps && wpsLockState == null) return

    val icon = when (wpsLockState) {
        WpsLockState.LOCKED -> Icons.Default.Lock
        WpsLockState.LIKELY_UNLOCKED -> Icons.Default.LockOpen
        WpsLockState.UNKNOWN -> Icons.Default.QuestionMark
        null -> Icons.Default.WifiProtectedSetup
    }
    val tint = when (wpsLockState) {
        WpsLockState.LOCKED -> StatusRed
        WpsLockState.LIKELY_UNLOCKED -> StatusGreen
        WpsLockState.UNKNOWN -> StatusNeutral
        null -> wpsColor
    }
    val description = when (wpsLockState) {
        WpsLockState.LOCKED -> "WPS locked"
        WpsLockState.LIKELY_UNLOCKED -> "WPS likely unlocked"
        WpsLockState.UNKNOWN -> "WPS lock state unknown"
        null -> "WPS enabled"
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .semantics { contentDescription = description }
            .background(tint.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = "WPS",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

/** Shared selected-target information card used above target lists. */
@Composable
fun SelectedTargetInfoCard(
    ssid: String,
    bssid: String,
    channel: Int,
    rssi: Int,
    security: String,
    wps: Boolean = false,
    wpsLockState: WpsLockState? = null,
    vendor: String? = null,
    ouiWhitelisted: Boolean = false,
    ouiBlacklisted: Boolean = false,
    wpsColor: Color = StatusAmber,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val containerColor = lerp(
        MaterialTheme.colorScheme.surfaceVariant,
        StatusInfo,
        0.12f,
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ssid.ifBlank { "(hidden)" },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (wps || wpsLockState != null) {
                    Spacer(Modifier.width(4.dp))
                    WpsStatusBadge(
                        wps = wps,
                        wpsLockState = wpsLockState,
                        wpsColor = wpsColor,
                    )
                }
                Spacer(Modifier.width(4.dp))
                WifiSignalBadge(rssi = rssi)
            }
            Text(
                text = bssid,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                ),
                color = NrOnSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WifiMetadataPill(channel = channel)
                SecurityPill(security = security)
            }
            if (!vendor.isNullOrBlank()) {
                Text(
                    text = vendor,
                    style = MaterialTheme.typography.labelSmall,
                    color = ouiStatusColor(vendor, ouiWhitelisted, ouiBlacklisted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onClear != null) {
                Text(
                    text = "Clear selection",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onClear() },
                )
            }
        }
    }
}

/** Always-visible Wi-Fi Scan placeholder when no AP is focused. */
@Composable
fun NoTargetSelectedCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

/** Shared empty/loading card for target lists. */
@Composable
fun TargetListEmptyCard(
    scanning: Boolean,
    modifier: Modifier = Modifier,
    title: String = "No target list yet",
    message: String = "Tap “Scan WiFi networks” to populate the list.",
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurfaceVariant),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (scanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.WifiFind,
                    contentDescription = null,
                    tint = NrOnSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.size(6.dp))
            if (scanning) {
                Text(
                    text = "No target list yet",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Scanning nearby networks… Results will appear here automatically.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Breathing stop icon used while continuous scanning is active. */
@Composable
fun ScanningStopIcon(
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = StatusRed,
) {
    val transition = rememberInfiniteTransition(label = "scanning-stop-pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanning-stop-alpha",
    )
    Icon(
        imageVector = Icons.Default.Stop,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.alpha(pulseAlpha),
    )
}
