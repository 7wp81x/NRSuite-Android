package com.swp81x.nrsuite.core.lanscan

enum class LanScanProfile(val label: String) {
    QUICK("Quick"),
    COMMON("Common"),
    CUSTOM("Custom"),
}

enum class LanHostRole(val label: String, val shortLabel: String) {
    GATEWAY("Gateway", "Gateway"),
    ROUTER("Router", "Router"),
    CAMERA("Camera / DVR", "Camera"),
    PRINTER("Printer", "Printer"),
    NAS("NAS / File server", "NAS"),
    SERVER("Server", "Server"),
    PHONE("Phone / Tablet", "Phone"),
    IOT("IoT device", "IoT"),
    UNKNOWN("Unknown", "Unknown"),
}

enum class LanProbeStatus {
    OPEN,
    REFUSED,
    FAILED,
}

data class LanProbeEvent(
    val ip: String,
    /** IPv4 address as a packed big-endian integer for native/result interop. */
    val ipInt: Int,
    val port: Int,
    val latencyMs: Long,
    val status: LanProbeStatus,
)

data class LanNativeProgress(
    val completed: Int,
    val total: Int,
    val open: Int,
    val refused: Int,
    val failed: Int,
)

data class LanScanPlan(
    val targetExpression: String,
    val targetSummary: String,
    val hosts: List<Int>,
    val ports: List<Int>,
    val timeoutMs: Int,
    val maxConcurrent: Int,
    val rateLimitPerSecond: Int,
    val discoveryFirst: Boolean = false,
    val discoveryPorts: List<Int> = LAN_DISCOVERY_PORTS,
) {
    val totalProbes: Int get() = hosts.size * ports.size
    val discoveryProbes: Int get() = hosts.size * discoveryPorts.size
    val estimatedDurationMs: Long get() = estimateLanScanDurationMs(totalProbes, rateLimitPerSecond)
    val discoveryDurationMs: Long get() = estimateLanScanDurationMs(discoveryProbes, rateLimitPerSecond)
    val isLargeTarget: Boolean
        get() = hosts.size > LAN_SCAN_LARGE_HOST_THRESHOLD ||
            estimatedDurationMs > LAN_SCAN_LARGE_DURATION_MS
}

data class LanScanPlanResult(
    val plan: LanScanPlan? = null,
    val error: String = "",
) {
    val isSuccess: Boolean get() = plan != null
}

data class LanHostResult(
    val ip: String,
    val role: LanHostRole = LanHostRole.UNKNOWN,
    val isGateway: Boolean = false,
    val hostname: String = "",
    val openPorts: List<Int> = emptyList(),
    val latencyMs: Long? = null,
) {
    val hasOpenPorts: Boolean get() = openPorts.isNotEmpty()
}

data class LanScanResult(
    val id: String,
    val subnetCidr: String,
    val phoneIp: String = "",
    val gatewayIp: String = "",
    val startedAtMs: Long,
    val finishedAtMs: Long,
    val totalHosts: Int,
    val totalProbes: Int,
    val completedProbes: Int,
    val hosts: List<LanHostResult>,
    val cancelled: Boolean = false,
    val error: String = "",
) {
    val hostCount: Int get() = hosts.size
    val openPortCount: Int get() = hosts.sumOf { it.openPorts.size }
}

enum class LanExportFormat(val mimeType: String, val extension: String) {
    JSON("application/json", "json"),
    CSV("text/csv", "csv"),
}

data class LanScanUiState(
    val running: Boolean = false,
    /** Raw multi-target input; kept under the historical field name for history/API compatibility. */
    val subnetCidr: String = "",
    val detectedSubnetCidr: String = "",
    val phoneIp: String = "",
    val gatewayIp: String = "",
    val profile: LanScanProfile = LanScanProfile.QUICK,
    val customPortsInput: String = DEFAULT_CUSTOM_PORTS,
    val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    val discoveryFirst: Boolean = false,
    val totalHosts: Int = 0,
    val totalProbes: Int = 0,
    val completedProbes: Int = 0,
    val hosts: List<LanHostResult> = emptyList(),
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long = 0L,
    val cancelled: Boolean = false,
    val error: String = "",
    val networkNotice: String = "",
    val activeResult: LanScanResult? = null,
    val history: List<LanScanResult> = emptyList(),
    val statusMessage: String = "",
    val updatedAtMs: Long = 0L,
) {
    val progressFraction: Float
        get() = if (totalProbes > 0) {
            (completedProbes.toFloat() / totalProbes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val openPortCount: Int get() = hosts.sumOf { it.openPorts.size }
}

internal const val DEFAULT_TIMEOUT_MS = 400
internal const val DEFAULT_MAX_CONCURRENT = 64
internal const val DEFAULT_RATE_LIMIT_PER_SECOND = 200
internal const val DEFAULT_CUSTOM_PORTS = ""
internal const val LAN_SCAN_MAX_HOSTS = 65_536
internal const val LAN_SCAN_MAX_PORTS = 128
internal const val LAN_SCAN_MAX_PROBES = 1_048_576
internal const val LAN_SCAN_MAX_TIMEOUT_MS = 5_000
internal const val LAN_SCAN_MIN_TIMEOUT_MS = 100

/** Ranges above this size surface an estimated-duration warning and discovery-first hint. */
internal const val LAN_SCAN_LARGE_HOST_THRESHOLD = 512
internal const val LAN_SCAN_LARGE_DURATION_MS = 60_000L

internal const val LAN_TOPOLOGY_MIN_ZOOM = 1f
internal const val LAN_TOPOLOGY_MAX_ZOOM = 8f
internal const val LAN_TOPOLOGY_LABEL_ZOOM_THRESHOLD = 1.6f

internal val LAN_QUICK_PORTS = listOf(80, 443, 22, 445, 53, 554, 8080)
internal val LAN_COMMON_PORTS = listOf(
    21, 22, 23, 53, 80, 81, 139, 443, 445, 515, 548, 554, 631, 1883,
    2049, 3389, 5353, 8000, 8080, 8443, 8554, 8899, 9100, 34567,
)

/**
 * Small discovery pass used by the opt-in discovery-first workflow. Only
 * hosts that answer one of these TCP connect probes proceed to the selected
 * port profile.
 */
internal val LAN_DISCOVERY_PORTS = listOf(22, 53, 80, 443, 445)
