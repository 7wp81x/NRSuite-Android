package com.swp81x.nrsuite.core.wpa

/**
 * Estimates remaining seconds using the current target's byte progress and the
 * same wordlist being reused for every remaining selected target.
 */
fun estimateCrackerEtaSeconds(
    tested: Long,
    targetFraction: Double,
    currentTargetIndex: Int,
    targetCount: Int,
    candidatesPerSecond: Double,
): Long? {
    if (tested <= 0L ||
        targetCount <= 0 ||
        currentTargetIndex !in 0 until targetCount ||
        candidatesPerSecond <= 0.0 ||
        targetFraction !in MIN_FRACTION..1.0
    ) {
        return null
    }
    val estimatedTargetTotal = (tested.toDouble() / targetFraction)
        .coerceAtLeast(tested.toDouble())
    val remainingCurrent = (estimatedTargetTotal - tested).coerceAtLeast(0.0)
    val remainingTargets = (targetCount - currentTargetIndex - 1).coerceAtLeast(0)
    val remainingCandidates = remainingCurrent + estimatedTargetTotal * remainingTargets
    return (remainingCandidates / candidatesPerSecond)
        .toLong()
        .coerceAtLeast(0L)
}

private const val MIN_FRACTION = 0.005
