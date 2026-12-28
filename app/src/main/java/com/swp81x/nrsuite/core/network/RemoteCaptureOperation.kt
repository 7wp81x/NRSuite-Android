package com.swp81x.nrsuite.core.network

/** The two remote capture modes that share the management-AP transition flow. */
enum class RemoteCaptureKind(val label: String) {
    HANDSHAKE("Handshake"),
    PMKID("PMKID"),
}

/**
 * Explicit lifecycle for an in-flight remote capture.
 *
 * The state is owned by the ViewModel so navigation cannot cancel or reset an
 * operation that is still running on the device.
 */
enum class RemoteCaptureOperationPhase {
    READY,
    CAPTURE_REQUESTED,
    MANAGEMENT_AP_OFFLINE_EXPECTED,
    CAPTURE_RUNNING,
    WAITING_FOR_MANAGEMENT_AP,
    RECONNECTED,
    CAPTURE_RESULT_SYNCED,
    CANCELLED,
    FAILED,
}

enum class RemoteCaptureFailureKind {
    NONE,
    API_TIMEOUT,
    CAPTURE_TIMEOUT,
    AUTH_REJECTED,
    REMOTE_MODE_OFF,
    WRONG_NETWORK,
    DEVICE_UNREACHABLE,
    DOWNLOAD_FAILED,
    CANCELLED,
}

data class RemoteCaptureOperationState(
    val phase: RemoteCaptureOperationPhase = RemoteCaptureOperationPhase.READY,
    val kind: RemoteCaptureKind? = null,
    val ssid: String = "",
    val bssid: String = "",
    val channel: Int = 6,
    val timeoutMs: Int = 0,
    val sessionId: Long = 0L,
    val startedAtMs: Long = 0L,
    val pollAttempts: Int = 0,
    val message: String = "",
    val failure: RemoteCaptureFailureKind = RemoteCaptureFailureKind.NONE,
    val updatedAtMs: Long = 0L,
) {
    /** Phases where a remote operation is actively owned by this process. */
    val isInProgress: Boolean
        get() = phase == RemoteCaptureOperationPhase.CAPTURE_REQUESTED ||
            phase == RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ||
            phase == RemoteCaptureOperationPhase.CAPTURE_RUNNING ||
            phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP

    /**
     * True while the management AP is expected/intentionally offline. During
     * this window generic "API unreachable" errors must be suppressed.
     */
    val isExpectedOffline: Boolean
        get() = phase == RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ||
            phase == RemoteCaptureOperationPhase.CAPTURE_RUNNING ||
            phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP

    val isWaitingForReconnect: Boolean
        get() = phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP

    val allowsNewOperation: Boolean
        get() = !isInProgress
}

/**
 * Bounded polling policy for a capture after the start endpoint accepted it.
 *
 * The first poll happens quickly after the firmware requests the AP
 * transition, then retries back off up to [maxDelayMs]. Polling is also
 * bounded by an overall deadline relative to the capture timeout so an
 * abandoned session cannot keep hammering the AP forever.
 */
data class RemotePollingPolicy(
    val initialDelayMs: Long = 1_000L,
    val maxDelayMs: Long = 6_000L,
    val multiplier: Double = 1.6,
    val requestTimeoutMs: Int = 2_500,
    val captureGraceMs: Long = 90_000L,
    val maxAttempts: Int = 80,
) {
    init {
        require(initialDelayMs > 0L) { "initialDelayMs must be positive" }
        require(maxDelayMs >= initialDelayMs) { "maxDelayMs must be >= initialDelayMs" }
        require(multiplier >= 1.0) { "multiplier must be >= 1.0" }
        require(requestTimeoutMs > 0) { "requestTimeoutMs must be positive" }
        require(captureGraceMs >= 0L) { "captureGraceMs must be non-negative" }
        require(maxAttempts > 0) { "maxAttempts must be positive" }
    }

    /** Delay before poll attempt [attempt] (zero-based), capped at maxDelayMs. */
    fun delayForAttempt(attempt: Int): Long {
        val safeAttempt = attempt.coerceAtLeast(0)
        var delay = initialDelayMs.toDouble()
        repeat(safeAttempt) {
            delay = (delay * multiplier).coerceAtMost(maxDelayMs.toDouble())
        }
        return delay.toLong().coerceIn(initialDelayMs, maxDelayMs)
    }

    fun deadlineAtMs(startedAtMs: Long, captureTimeoutMs: Int): Long =
        startedAtMs + captureTimeoutMs.coerceAtLeast(0) + captureGraceMs

    fun canAttempt(
        nowMs: Long,
        startedAtMs: Long,
        captureTimeoutMs: Int,
        attempt: Int,
    ): Boolean = attempt < maxAttempts &&
        nowMs < deadlineAtMs(startedAtMs, captureTimeoutMs)
}

/** Bounded remote scan policy used for cancellation and timeout handling. */
data class RemoteScanPolicy(
    val pollIntervalMs: Long = 1_000L,
    val maxConsecutiveMisses: Int = 3,
    val totalTimeoutMs: Long = 25_000L,
) {
    init {
        require(pollIntervalMs > 0L) { "pollIntervalMs must be positive" }
        require(maxConsecutiveMisses > 0) { "maxConsecutiveMisses must be positive" }
        require(totalTimeoutMs > 0L) { "totalTimeoutMs must be positive" }
    }

    fun isTimedOut(startedAtMs: Long, nowMs: Long): Boolean =
        nowMs - startedAtMs >= totalTimeoutMs

    fun shouldAbortAfterMisses(consecutiveMisses: Int): Boolean =
        consecutiveMisses >= maxConsecutiveMisses
}

internal fun RemoteCaptureOperationState.requested(
    kind: RemoteCaptureKind,
    ssid: String,
    bssid: String,
    channel: Int,
    timeoutMs: Int,
    nowMs: Long,
): RemoteCaptureOperationState = RemoteCaptureOperationState(
    phase = RemoteCaptureOperationPhase.CAPTURE_REQUESTED,
    kind = kind,
    ssid = ssid,
    bssid = bssid,
    channel = channel,
    timeoutMs = timeoutMs,
    startedAtMs = nowMs,
    message = "Requesting remote ${kind.label.lowercase()} capture…",
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.accepted(
    sessionId: Long,
    nowMs: Long,
): RemoteCaptureOperationState = copy(
    phase = RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED,
    sessionId = sessionId,
    message = "Capture accepted. The management AP is going offline…",
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.pollAttemptStarting(
    attempt: Int,
    nowMs: Long,
): RemoteCaptureOperationState = copy(
    // The firmware begins the capture window immediately after accepting the
    // request, so the first poll moves us through CAPTURE_RUNNING before a
    // transport miss can put us into WAITING_FOR_MANAGEMENT_AP.
    phase = if (phase == RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED) {
        RemoteCaptureOperationPhase.CAPTURE_RUNNING
    } else {
        phase
    },
    pollAttempts = attempt + 1,
    message = when (phase) {
        RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ->
            "Capture running on the device; management AP is offline as expected."
        RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ->
            "Waiting for the management AP to return…"
        else -> message
    },
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.transportLost(
    nowMs: Long,
): RemoteCaptureOperationState = copy(
    phase = if (isInProgress) {
        RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP
    } else {
        phase
    },
    failure = RemoteCaptureFailureKind.NONE,
    message = "Waiting for the management AP to return…",
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.reconnected(
    nowMs: Long,
): RemoteCaptureOperationState = copy(
    phase = RemoteCaptureOperationPhase.RECONNECTED,
    failure = RemoteCaptureFailureKind.NONE,
    message = "Reconnected. Fetching capture status…",
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.synced(
    nowMs: Long,
    message: String = "Capture result synced.",
): RemoteCaptureOperationState = copy(
    phase = RemoteCaptureOperationPhase.CAPTURE_RESULT_SYNCED,
    message = message,
    failure = RemoteCaptureFailureKind.NONE,
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.cancelled(
    nowMs: Long,
): RemoteCaptureOperationState = copy(
    phase = RemoteCaptureOperationPhase.CANCELLED,
    failure = RemoteCaptureFailureKind.CANCELLED,
    message = "Stopped waiting for the management AP.",
    updatedAtMs = nowMs,
)

internal fun RemoteCaptureOperationState.failed(
    failureKind: RemoteCaptureFailureKind,
    message: String,
    nowMs: Long,
): RemoteCaptureOperationState = copy(
    phase = RemoteCaptureOperationPhase.FAILED,
    failure = failureKind,
    message = message,
    updatedAtMs = nowMs,
)
