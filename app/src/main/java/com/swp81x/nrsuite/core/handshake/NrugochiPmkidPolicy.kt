package com.swp81x.nrsuite.core.handshake

internal const val NRUGOCHI_PMKID_MAX_TARGETS_PER_CHANNEL = 4
internal const val NRUGOCHI_PMKID_MIN_DELAY_MS = 1_000L
internal const val NRUGOCHI_PMKID_MAX_DELAY_MS = 30_000L
internal const val NRUGOCHI_PMKID_DEFAULT_DELAY_MS = 8_000L
internal const val NRUGOCHI_PMKID_RETRY_AFTER_MS = 2_500L
internal const val NRUGOCHI_PMKID_DEFINITIVE_GRACE_MS = 1_000L

/**
 * Selects the strongest compatible PMKID candidates for a channel PMKID stage.
 * The shared timeout is per channel, so the candidate count is deliberately
 * bounded to keep channel dwell time predictable.
 */
internal fun selectNrugochiPmkidTargets(
    eligible: List<AutoHandshakeTarget>,
    maxTargets: Int = NRUGOCHI_PMKID_MAX_TARGETS_PER_CHANNEL,
): List<AutoHandshakeTarget> {
    if (maxTargets <= 0) return emptyList()
    return eligible
        .asSequence()
        .filter { it.inRange }
        .filter { it.status != AutoHandshakeTargetStatus.CAPTURED }
        .filter { it.target.ssid.isNotBlank() }
        .filter { it.target.ssid.toByteArray(Charsets.UTF_8).size <= 32 }
        .filter { AutoHandshakeRanker.isSupportedSecurity(it.target.security) }
        .sortedWith(
            compareByDescending<AutoHandshakeTarget> { it.target.rssi }
                .thenByDescending { it.score },
        )
        .take(maxTargets)
        .toList()
}

internal fun clampNrugochiPmkidWaitMs(waitMs: Long): Long =
    if (waitMs <= 0L) {
        NRUGOCHI_PMKID_DEFAULT_DELAY_MS
    } else {
        waitMs.coerceIn(NRUGOCHI_PMKID_MIN_DELAY_MS, NRUGOCHI_PMKID_MAX_DELAY_MS)
    }

/**
 * Early-exit policy for the shared channel PMKID window. Callers set
 * [definitiveSinceMs] once every targeted AP has either a valid PMKID, an
 * all-zero PMKID, or an M1 without a PMKID. A short grace period allows a
 * follow-up M1 to arrive before moving to handshake fallback.
 */
internal fun shouldExitNrugochiPmkidWindow(
    allDefinitive: Boolean,
    definitiveSinceMs: Long,
    nowMs: Long,
    graceMs: Long = NRUGOCHI_PMKID_DEFINITIVE_GRACE_MS,
): Boolean = allDefinitive &&
    definitiveSinceMs > 0L &&
    nowMs - definitiveSinceMs >= graceMs
