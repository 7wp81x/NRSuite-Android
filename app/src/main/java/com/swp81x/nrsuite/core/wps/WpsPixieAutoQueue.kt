package com.swp81x.nrsuite.core.wps

import com.swp81x.nrsuite.core.wifi.NetworkTarget

/** Hard lower bound for every Pixie attempt, in dBm (not dBi). */
internal const val WPS_PIXIE_RSSI_CAP_DBM = -75

enum class WpsPixieAutoTargetStatus {
    QUEUED,
    RUNNING,
    PIN_RECOVERED,
    PSK_RECOVERED,
    FAILED,
    SKIPPED,
}

data class WpsPixieAutoTarget(
    val target: NetworkTarget,
    val status: WpsPixieAutoTargetStatus = WpsPixieAutoTargetStatus.QUEUED,
    val message: String = "Queued",
    val pin: String? = null,
    val psk: String? = null,
)

internal fun isWpsPixieRssiEligible(rssi: Int): Boolean = rssi >= WPS_PIXIE_RSSI_CAP_DBM

/**
 * Builds an Auto Pixie queue from the current scan snapshot only.
 *
 * Ineligible targets are retained as [WpsPixieAutoTargetStatus.SKIPPED] so the
 * UI can explain why they will not be attempted. Non-WPS and unsupported
 * security targets are omitted entirely.
 */
internal fun buildWpsPixieAutoQueue(
    targets: List<NetworkTarget>,
): List<WpsPixieAutoTarget> = targets
    .asSequence()
    .filter(::isActionableWpsPixieTarget)
    .distinctBy { it.bssid.lowercase() }
    .sortedWith(
        compareByDescending<NetworkTarget> { it.rssi }
            .thenBy { it.ssid.lowercase() }
            .thenBy { it.bssid.lowercase() },
    )
    .map { target ->
        if (isWpsPixieRssiEligible(target.rssi)) {
            WpsPixieAutoTarget(
                target = target,
                status = WpsPixieAutoTargetStatus.QUEUED,
                message = "Queued · strongest targets first",
            )
        } else {
            WpsPixieAutoTarget(
                target = target,
                status = WpsPixieAutoTargetStatus.SKIPPED,
                message = "Skipped · RSSI below $WPS_PIXIE_RSSI_CAP_DBM dBm",
            )
        }
    }
    .toList()
