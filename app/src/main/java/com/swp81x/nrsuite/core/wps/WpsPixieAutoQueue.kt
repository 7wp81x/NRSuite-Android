package com.swp81x.nrsuite.core.wps

import com.swp81x.nrsuite.core.wifi.NetworkTarget

/** Recommended minimum signal for a reliable Pixie attempt, in dBm. */
internal const val WPS_PIXIE_RECOMMENDED_RSSI_DBM = -75

enum class WpsPixieAutoQueuePolicy {
    RECOMMENDED_ONLY,
    INCLUDE_WEAK,
}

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

internal fun isWpsPixieRssiRecommended(rssi: Int): Boolean =
    rssi >= WPS_PIXIE_RECOMMENDED_RSSI_DBM

/** Compatibility alias for callers that previously treated this as a hard cap. */
internal fun isWpsPixieRssiEligible(rssi: Int): Boolean =
    isWpsPixieRssiRecommended(rssi)

/**
 * Builds an Auto Pixie queue from the current scan snapshot only.
 *
 * Weak targets are retained so the UI can warn and let the user opt into trying
 * them. By default they remain [WpsPixieAutoTargetStatus.SKIPPED] for the
 * recommended-only policy. Non-WPS and unsupported security targets are omitted.
 */
internal fun buildWpsPixieAutoQueue(
    targets: List<NetworkTarget>,
    policy: WpsPixieAutoQueuePolicy = WpsPixieAutoQueuePolicy.RECOMMENDED_ONLY,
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
        when {
            isWpsPixieRssiRecommended(target.rssi) -> WpsPixieAutoTarget(
                target = target,
                status = WpsPixieAutoTargetStatus.QUEUED,
                message = "Queued · strongest targets first",
            )
            policy == WpsPixieAutoQueuePolicy.INCLUDE_WEAK -> WpsPixieAutoTarget(
                target = target,
                status = WpsPixieAutoTargetStatus.QUEUED,
                message = "Queued · weak signal (${target.rssi} dBm; recommended " +
                    "$WPS_PIXIE_RECOMMENDED_RSSI_DBM dBm or stronger)",
            )
            else -> WpsPixieAutoTarget(
                target = target,
                status = WpsPixieAutoTargetStatus.SKIPPED,
                message = "Skipped · RSSI below $WPS_PIXIE_RECOMMENDED_RSSI_DBM dBm",
            )
        }
    }
    .toList()
