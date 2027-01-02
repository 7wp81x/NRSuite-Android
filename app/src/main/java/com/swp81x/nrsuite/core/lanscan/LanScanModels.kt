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

enum class LanRouteClass(val label: String) {
    ON_LINK("On-link"),
    ROUTED_PRIVATE("Routed private"),
    UNROUTED("No route"),
    PUBLIC("Public"),
    UNKNOWN("Unknown"),
}

enum class LanScanMode(val label: String) {
    MANUAL_TARGETS("Manual Target"),
    ROUTE_DISCOVERY("Route Discovery"),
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

data class LanTargetGroup(
    val id: String,
    val label: String,
    val hosts: List<Int> = emptyList(),
    val subnetCidr: String = "",
    val routeClass: LanRouteClass = LanRouteClass.UNKNOWN,
    /** Route-derived candidate gateway/hop for this subnet, when known. */
    val viaHopIp: String = "",
    /** 1-based traceroute hop index that produced this group, when known. */
    val hopIndex: Int? = null,
) {
    val hostCount: Int get() = hosts.size
}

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
    val targetGroups: List<LanTargetGroup> = emptyList(),
    val onlyHostsWithOpenPorts: Boolean = false,
    val requiredPorts: List<Int> = emptyList(),
    val routeHops: List<LanRouteHop> = emptyList(),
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
    val subnetGroupId: String = "",
    val subnetLabel: String = "",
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
    val targetGroups: List<LanTargetGroup> = emptyList(),
    val hiddenHostCount: Int = 0,
    val routeHops: List<LanRouteHop> = emptyList(),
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
    val stopping: Boolean = false,
    /** Raw multi-target input; kept under the historical field name for history/API compatibility. */
    val subnetCidr: String = "",
    val detectedSubnetCidr: String = "",
    val phoneIp: String = "",
    val gatewayIp: String = "",
    val profile: LanScanProfile = LanScanProfile.QUICK,
    val customPortsInput: String = DEFAULT_CUSTOM_PORTS,
    val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    val discoveryFirst: Boolean = false,
    val onlyHostsWithOpenPorts: Boolean = false,
    val requireOpenPortsEnabled: Boolean = false,
    val requiredPortsInput: String = "",
    val scanMode: LanScanMode = LanScanMode.ROUTE_DISCOVERY,
    val routeHops: List<LanRouteHop> = emptyList(),
    val routeStatus: LanRouteTraceStatus = LanRouteTraceStatus.IDLE,
    val totalHosts: Int = 0,
    val totalProbes: Int = 0,
    val completedProbes: Int = 0,
    val hiddenHostCount: Int = 0,
    val hosts: List<LanHostResult> = emptyList(),
    val targetGroups: List<LanTargetGroup> = emptyList(),
    /** Single-host port rescan state, independent from the main LAN scan. */
    val hostPortScan: LanHostPortScanState = LanHostPortScanState(),
    /** Single-host reachability/latency ping state. */
    val hostPing: LanHostPingState = LanHostPingState(),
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

/** State for a bounded single-host TCP port rescan launched from host details. */
data class LanHostPortScanState(
    val runId: Long = 0L,
    val hostIp: String = "",
    val running: Boolean = false,
    val stopping: Boolean = false,
    val completedProbes: Int = 0,
    val totalProbes: Int = 0,
    val openPorts: List<Int> = emptyList(),
    val addedPorts: List<Int> = emptyList(),
    val message: String = "",
    val error: String = "",
) {
    val isActive: Boolean get() = running || stopping
    val progressFraction: Float
        get() = if (totalProbes > 0) {
            (completedProbes.toFloat() / totalProbes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/** Bounded one-host port scan plan derived from profiles or custom port input. */
data class LanHostPortScanPlan(
    val hostIp: String,
    val hostIpInt: Int,
    val ports: List<Int>,
    val timeoutMs: Int,
    val maxConcurrent: Int,
    val rateLimitPerSecond: Int,
) {
    val totalProbes: Int get() = ports.size

    fun toLanScanPlan(): LanScanPlan = LanScanPlan(
        targetExpression = hostIp,
        targetSummary = "1 host",
        hosts = listOf(hostIpInt),
        ports = ports,
        timeoutMs = timeoutMs,
        maxConcurrent = maxConcurrent,
        rateLimitPerSecond = rateLimitPerSecond,
        discoveryFirst = false,
    )
}

data class LanHostPortScanPlanResult(
    val plan: LanHostPortScanPlan? = null,
    val error: String = "",
)

/** State for a bounded single-host TCP reachability/latency ping. */
data class LanHostPingState(
    val runId: Long = 0L,
    val hostIp: String = "",
    val running: Boolean = false,
    val latencyMs: Long? = null,
    val message: String = "",
    val error: String = "",
)

/** Common-port fallback used when a host has no known open ports. */
internal val LAN_PING_FALLBACK_PORTS = listOf(80, 443, 22, 53, 445)

enum class LanRouteTraceStatus(val label: String) {
    IDLE("Idle"),
    RESOLVING("Resolving anchor"),
    RUNNING("Tracing route"),
    COMPLETE("Complete"),
    PARTIAL("Partial"),
    NO_RESPONSE("No response"),
    MAX_HOPS("Max hops reached"),
    CANCELLED("Cancelled"),
    UNSUPPORTED("Unsupported"),
    NETWORK_ERROR("Network error"),
}

data class LanRouteHop(
    val hopNumber: Int,
    val ip: String = "",
    val ipInt: Int = 0,
    val rttSamplesMs: List<Long> = emptyList(),
    val routeClass: LanRouteClass = LanRouteClass.UNKNOWN,
) {
    val hasResponse: Boolean get() = ip.isNotBlank()
    val candidateSubnetCidr: String?
        get() = if (ipInt != 0) candidatePrivateSlash24(ipInt) else null
}

data class LanDiscoveredSubnet(
    val id: String,
    val cidr: String,
    val hopIp: String,
    val hopNumber: Int? = null,
    val hostEstimate: Int = 254,
    val routeClass: LanRouteClass = LanRouteClass.ROUTED_PRIVATE,
)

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
internal const val LAN_TOPOLOGY_FOCUS_MAX_ZOOM = 4.2f
internal const val LAN_TOPOLOGY_ROLE_SPOKE_ZOOM_THRESHOLD = 1.35f
internal const val LAN_HOST_PORT_SCAN_MAX_PORTS = 65_535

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

internal const val LAN_ROUTE_DEFAULT_MAX_HOPS = 5
internal const val LAN_ROUTE_MAX_HOPS = 8
internal const val LAN_ROUTE_PROBES_PER_HOP = 3
internal const val LAN_ROUTE_HOP_TIMEOUT_MS = 700
internal const val LAN_ROUTE_OVERALL_TIMEOUT_MS = 10_000
internal const val LAN_ROUTE_MAX_CONSECUTIVE_MISSES = 3
internal const val LAN_ROUTE_MAX_CANDIDATE_SUBNETS = 6
internal const val LAN_ROUTE_MAX_SCAN_HOSTS = 1_024
internal const val LAN_ROUTE_AUTO_MAX_SUBNETS = 4
internal const val LAN_ROUTE_GATEWAY_FALLBACK_IP = "8.8.8.8"

internal const val LAN_ROUTE_NATIVE_STATUS_RUNNING = 0
internal const val LAN_ROUTE_NATIVE_STATUS_DESTINATION = 1
internal const val LAN_ROUTE_NATIVE_STATUS_MAX_HOPS = 2
internal const val LAN_ROUTE_NATIVE_STATUS_NO_RESPONSE = 3
internal const val LAN_ROUTE_NATIVE_STATUS_CANCELLED = 4
internal const val LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED = 5
internal const val LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR = 6
internal const val LAN_ROUTE_NATIVE_STATUS_PUBLIC_HOP = 7
internal const val LAN_ROUTE_NATIVE_STATUS_TIMEOUT = 8
internal const val LAN_ROUTE_NATIVE_STATUS_UNREACHABLE = 9
