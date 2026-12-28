package com.swp81x.nrsuite.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.swp81x.nrsuite.core.defense.isLikelyInfrastructureVendor
import com.swp81x.nrsuite.ui.theme.CategoryDetectionBlue
import com.swp81x.nrsuite.ui.theme.NrAccent
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusInfo
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

/**
 * Shared signal bands used by scan rows, target selectors, and signal icons.
 *
 * Thresholds are intentionally practical for Wi-Fi RSSI ranges: nearby APs
 * commonly sit around -55 to -65 dBm, so a -50 dBm "near" cutoff hides the
 * excellent state on most real scans.
 */
fun signalQualityBars(rssi: Int): Int = when {
    rssi >= -55 -> 4
    rssi >= -67 -> 3
    rssi >= -78 -> 2
    rssi >= -88 -> 1
    else -> 0
}

/**
 * Scan-context signal quality. Stronger is better here, so this is not the
 * same color scale as threat proximity for deauth/rogue AP alerts.
 */
@Composable
fun signalQualityColor(rssi: Int): Color = when (signalQualityBars(rssi)) {
    4 -> StatusGreen
    3 -> StatusInfo
    2 -> StatusAmber
    1 -> StatusNeutral
    else -> StatusRed
}

fun signalQualityLabel(rssi: Int): String = when (signalQualityBars(rssi)) {
    4 -> "Excellent"
    3 -> "Good"
    2 -> "Fair"
    1 -> "Weak"
    else -> "Very weak"
}

/** Compact band label used by scan metadata pills. */
fun compactWifiBandLabel(channel: Int): String = if (channel >= 36) "5GHz" else "2.4GHz"

fun wifiMetadataLabel(channel: Int): String =
    "${compactWifiBandLabel(channel)} · ch $channel"

/**
 * Threat proximity used by deauth/rogue AP detection: closer means more urgent.
 */
@Composable
fun threatProximityColor(rssi: Int): Color = when {
    rssi >= -50 -> StatusRed
    rssi >= -65 -> StatusAmber
    else -> StatusNeutral
}

@Composable
fun securityColor(security: String): Color {
    val normalized = security.uppercase()
    return when {
        "OPEN" in normalized -> StatusRed
        "WEP" in normalized -> StatusRed
        "WPS" in normalized -> StatusAmber
        "WPA3" in normalized -> NrAccent
        "WPA2" in normalized -> NrAccent
        "WPA" in normalized -> StatusAmber
        else -> StatusNeutral
    }
}

@Composable
fun ouiStatusColor(
    vendor: String?,
    whitelisted: Boolean,
    blacklisted: Boolean,
): Color = when {
    blacklisted -> StatusRed
    whitelisted -> NrAccent
    isLikelyInfrastructureVendor(vendor) -> CategoryDetectionBlue
    !vendor.isNullOrBlank() -> StatusNeutral
    else -> StatusNeutral
}
