package com.swp81x.nrsuite.core.lanscan

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** IPv4 subnet value object used for both automatic detection and manual CIDR input. */
data class LanIpv4Subnet(val network: Int, val prefixLength: Int) {
    init {
        require(prefixLength in 0..32) { "IPv4 prefix must be 0..32" }
    }

    val mask: Int
        get() = if (prefixLength == 0) 0 else (-1 shl (32 - prefixLength))

    val broadcast: Int
        get() = network or mask.inv()

    val cidr: String
        get() = "${formatIpv4(network)}/$prefixLength"

    val hostCount: Int
        get() = when {
            prefixLength == 32 -> 1
            prefixLength == 31 -> 2
            prefixLength == 0 -> 0
            else -> ((1L shl (32 - prefixLength)) - 2L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }

    fun contains(ip: Int): Boolean = (ip and mask) == network

    fun usableHosts(maxHosts: Int = LAN_SCAN_MAX_HOSTS): List<Int> {
        if (prefixLength < LAN_SCAN_MIN_PREFIX) return emptyList()
        val count = hostCount.coerceAtMost(maxHosts)
        return when (prefixLength) {
            32 -> listOf(network)
            31 -> listOf(network, broadcast)
            else -> List(count) { index -> network + 1 + index }
        }
    }

    companion object {
        fun fromAddress(ip: Int, prefixLength: Int): LanIpv4Subnet {
            require(prefixLength in 0..32) { "IPv4 prefix must be 0..32" }
            val mask = if (prefixLength == 0) 0 else (-1 shl (32 - prefixLength))
            return LanIpv4Subnet(network = ip and mask, prefixLength = prefixLength)
        }

        fun parse(value: String): LanIpv4Subnet? {
            val trimmed = value.trim()
            if (trimmed.isBlank()) return null
            val parts = trimmed.split('/')
            if (parts.size != 2) return null
            val ip = parseIpv4(parts[0].trim()) ?: return null
            val prefix = parts[1].trim().toIntOrNull() ?: return null
            if (prefix !in 0..32) return null
            return fromAddress(ip, prefix)
        }
    }
}

fun parseIpv4(value: String): Int? {
    val parts = value.trim().split('.')
    if (parts.size != 4) return null
    var result = 0
    for (part in parts) {
        if (part.isEmpty() || part.length > 3) return null
        if (part.any { it !in '0'..'9' }) return null
        val octet = part.toIntOrNull() ?: return null
        if (octet !in 0..255) return null
        result = (result shl 8) or octet
    }
    return result
}

fun formatIpv4(value: Int): String = listOf(
    (value ushr 24) and 0xFF,
    (value ushr 16) and 0xFF,
    (value ushr 8) and 0xFF,
    value and 0xFF,
).joinToString(".")

fun ipv4ToBytes(value: Int): ByteArray = byteArrayOf(
    ((value ushr 24) and 0xFF).toByte(),
    ((value ushr 16) and 0xFF).toByte(),
    ((value ushr 8) and 0xFF).toByte(),
    (value and 0xFF).toByte(),
)

fun resolveLanPorts(profile: LanScanProfile, customInput: String): List<Int>? = when (profile) {
    LanScanProfile.QUICK -> LAN_QUICK_PORTS
    LanScanProfile.COMMON -> LAN_COMMON_PORTS
    LanScanProfile.CUSTOM -> parseLanPortList(customInput)
}

/**
 * Parses comma/space/newline separated ports and inclusive ranges, for example
 * `22,80,443,8000-8010`. Sorted and de-duplicated; capped to keep scans bounded.
 */
fun parseLanPortList(input: String): List<Int>? {
    val tokens = input
        .split(',', ' ', '\n', '\t')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    val ports = sortedSetOf<Int>()
    for (token in tokens) {
        val rangeParts = token.split('-')
        if (rangeParts.size == 1) {
            val port = rangeParts[0].toIntOrNull() ?: return null
            if (port !in 1..65535) return null
            ports += port
        } else if (rangeParts.size == 2) {
            val start = rangeParts[0].toIntOrNull() ?: return null
            val end = rangeParts[1].toIntOrNull() ?: return null
            if (start !in 1..65535 || end !in 1..65535 || end < start) return null
            if (end - start + 1 > LAN_SCAN_MAX_PORTS) return null
            for (port in start..end) ports += port
        } else {
            return null
        }
    }
    if (ports.isEmpty() || ports.size > LAN_SCAN_MAX_PORTS) return null
    return ports.toList()
}

fun buildLanScanPlan(
    subnetCidr: String,
    profile: LanScanProfile,
    customPortsInput: String,
    timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    maxConcurrent: Int = DEFAULT_MAX_CONCURRENT,
    rateLimitPerSecond: Int = DEFAULT_RATE_LIMIT_PER_SECOND,
): LanScanPlanResult {
    val subnet = LanIpv4Subnet.parse(subnetCidr)
        ?: return LanScanPlanResult(error = "Enter a valid IPv4 CIDR such as 192.168.1.0/24.")
    if (subnet.prefixLength < LAN_SCAN_MIN_PREFIX) {
        return LanScanPlanResult(
            error = "Subnet is too large. Use /$LAN_SCAN_MIN_PREFIX or smaller (max $LAN_SCAN_MAX_HOSTS hosts).",
        )
    }
    val hosts = subnet.usableHosts()
    if (hosts.isEmpty()) {
        return LanScanPlanResult(error = "This CIDR does not contain scannable IPv4 hosts.")
    }
    val ports = resolveLanPorts(profile, customPortsInput)
        ?: return LanScanPlanResult(
            error = if (profile == LanScanProfile.CUSTOM) {
                "Enter valid ports or ranges (1-65535, max $LAN_SCAN_MAX_PORTS ports)."
            } else {
                "Could not resolve the selected port profile."
            },
        )
    val total = hosts.size.toLong() * ports.size.toLong()
    if (total > LAN_SCAN_MAX_PROBES) {
        return LanScanPlanResult(
            error = "Too many probes ($total). Reduce the subnet or port count; max is $LAN_SCAN_MAX_PROBES.",
        )
    }
    return LanScanPlanResult(
        plan = LanScanPlan(
            subnet = subnet,
            hosts = hosts,
            ports = ports,
            timeoutMs = timeoutMs.coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS),
            maxConcurrent = maxConcurrent.coerceIn(1, 128),
            rateLimitPerSecond = rateLimitPerSecond.coerceIn(10, 1_000),
        ),
    )
}

fun lanServiceName(port: Int): String = when (port) {
    21 -> "FTP"
    22 -> "SSH"
    23 -> "Telnet"
    53 -> "DNS"
    80 -> "HTTP"
    81 -> "HTTP-alt"
    139 -> "NetBIOS"
    443 -> "HTTPS"
    445 -> "SMB"
    515 -> "LPD"
    548 -> "AFP"
    554 -> "RTSP"
    631 -> "IPP"
    1883 -> "MQTT"
    2049 -> "NFS"
    3389 -> "RDP"
    5353 -> "mDNS"
    8000 -> "HTTP-alt"
    8080 -> "HTTP-proxy"
    8443 -> "HTTPS-alt"
    8554 -> "RTSP-alt"
    8899 -> "HTTP-alt"
    9100 -> "RAW print"
    34567 -> "DVR"
    62078 -> "Apple lockdownd"
    else -> "TCP"
}

fun guessLanHostRole(
    openPorts: Collection<Int>,
    hostname: String = "",
    isGateway: Boolean = false,
): LanHostRole {
    if (isGateway) return LanHostRole.GATEWAY
    val ports = openPorts.toSet()
    val lowerHost = hostname.lowercase()
    return when {
        ports.any { it in setOf(554, 8554, 8899, 34567) } -> LanHostRole.CAMERA
        ports.any { it in setOf(9100, 631, 515) } -> LanHostRole.PRINTER
        ports.any { it in setOf(445, 139, 548, 2049) } -> LanHostRole.NAS
        lowerHost.contains("router") || lowerHost.contains("gateway") -> LanHostRole.ROUTER
        ports.any { it in setOf(21, 22, 23) } -> LanHostRole.SERVER
        ports.any { it in setOf(80, 443, 8080, 8443, 3389) } -> LanHostRole.SERVER
        ports.any { it in setOf(1883, 5353) } -> LanHostRole.IOT
        ports.contains(62078) -> LanHostRole.PHONE
        else -> LanHostRole.UNKNOWN
    }
}

fun buildLanHostResults(
    aggregates: Map<Int, LanHostAggregate>,
    gatewayIp: String,
): List<LanHostResult> = aggregates.values
    .sortedBy { it.ipInt }
    .map { aggregate ->
        val ip = formatIpv4(aggregate.ipInt)
        val gateway = gatewayIp.isNotBlank() && ip == gatewayIp
        val ports = aggregate.openPorts.sorted()
        LanHostResult(
            ip = ip,
            role = guessLanHostRole(ports, isGateway = gateway),
            isGateway = gateway,
            openPorts = ports,
            latencyMs = aggregate.latencyMs,
        )
    }

data class LanHostAggregate(
    val ipInt: Int,
    val openPorts: MutableSet<Int> = sortedSetOf(),
    var latencyMs: Long? = null,
) {
    fun merge(event: LanProbeEvent) {
        if (event.status == LanProbeStatus.OPEN) openPorts += event.port
        latencyMs = latencyMs?.let { minOf(it, event.latencyMs) } ?: event.latencyMs
    }
}

data class LanTopologyNode(
    val id: String,
    val label: String,
    val subtitle: String,
    val role: LanHostRole,
    val isPhone: Boolean = false,
    val isGateway: Boolean = false,
    val x: Float,
    val y: Float,
)

data class LanTopologyEdge(
    val fromId: String,
    val toId: String,
)

data class LanTopologyLayout(
    val nodes: List<LanTopologyNode>,
    val edges: List<LanTopologyEdge>,
    val hiddenHostCount: Int = 0,
)

/**
 * Deterministic logical layout: phone at the bottom, gateway above it, and
 * discovered hosts in a ring. Edges represent subnet/gateway reachability, not
 * physical L2 topology.
 */
fun buildLanTopologyLayout(
    result: LanScanResult,
    maxHosts: Int = 20,
): LanTopologyLayout {
    val nodes = mutableListOf<LanTopologyNode>()
    val edges = mutableListOf<LanTopologyEdge>()
    val phoneId = "phone"
    val gatewayId = "gateway"
    val phoneLabel = result.phoneIp.ifBlank { "This phone" }
    nodes += LanTopologyNode(
        id = phoneId,
        label = "Phone",
        subtitle = phoneLabel,
        role = LanHostRole.PHONE,
        isPhone = true,
        x = 0.5f,
        y = 0.90f,
    )

    val gatewayHost = result.hosts.firstOrNull {
        result.gatewayIp.isNotBlank() && it.ip == result.gatewayIp
    }
    val hasGateway = result.gatewayIp.isNotBlank() || gatewayHost != null
    if (hasGateway) {
        nodes += LanTopologyNode(
            id = gatewayId,
            label = "Gateway",
            subtitle = result.gatewayIp.ifBlank { gatewayHost?.ip.orEmpty() },
            role = LanHostRole.GATEWAY,
            isGateway = true,
            x = 0.5f,
            y = 0.13f,
        )
        edges += LanTopologyEdge(phoneId, gatewayId)
    }

    val otherHosts = result.hosts
        .filterNot { host -> result.gatewayIp.isNotBlank() && host.ip == result.gatewayIp }
        .sortedBy { parseIpv4(it.ip) ?: 0 }
    val shown = otherHosts.take(maxHosts.coerceAtLeast(0))
    val hidden = otherHosts.size - shown.size
    val count = shown.size
    shown.forEachIndexed { index, host ->
        val angle = if (count == 1) {
            PI
        } else {
            PI + (2.0 * PI * (index + 0.5) / count)
        }
        val x = (0.5 + cos(angle) * 0.39).toFloat().coerceIn(0.08f, 0.92f)
        val y = (0.52 + sin(angle) * 0.24).toFloat().coerceIn(0.30f, 0.78f)
        val id = "host-${host.ip}"
        nodes += LanTopologyNode(
            id = id,
            label = host.ip.substringAfterLast('.', host.ip),
            subtitle = host.role.label,
            role = host.role,
            x = x,
            y = y,
        )
        if (hasGateway) {
            edges += LanTopologyEdge(gatewayId, id)
        } else {
            edges += LanTopologyEdge(phoneId, id)
        }
    }
    return LanTopologyLayout(nodes = nodes, edges = edges, hiddenHostCount = hidden)
}

fun exportLanScanJson(result: LanScanResult): String {
    val root = org.json.JSONObject().apply {
        put("id", result.id)
        put("subnet_cidr", result.subnetCidr)
        put("phone_ip", result.phoneIp)
        put("gateway_ip", result.gatewayIp)
        put("started_at_ms", result.startedAtMs)
        put("finished_at_ms", result.finishedAtMs)
        put("total_hosts", result.totalHosts)
        put("total_probes", result.totalProbes)
        put("completed_probes", result.completedProbes)
        put("cancelled", result.cancelled)
        put("error", result.error)
        val hostsArray = org.json.JSONArray()
        result.hosts.forEach { host ->
            hostsArray.put(
                org.json.JSONObject().apply {
                    put("ip", host.ip)
                    put("role", host.role.name)
                    put("is_gateway", host.isGateway)
                    put("hostname", host.hostname)
                    put("latency_ms", host.latencyMs ?: org.json.JSONObject.NULL)
                    put("open_ports", org.json.JSONArray(host.openPorts))
                },
            )
        }
        put("hosts", hostsArray)
    }
    return root.toString(2)
}

fun exportLanScanCsv(result: LanScanResult): String {
    val header = "ip,gateway,role,hostname,latency_ms,open_ports,services"
    val rows = result.hosts.map { host ->
        listOf(
            host.ip,
            if (host.isGateway) "true" else "false",
            host.role.label,
            host.hostname,
            host.latencyMs?.toString().orEmpty(),
            host.openPorts.joinToString(" "),
            host.openPorts.joinToString(" ") { "$it/${lanServiceName(it)}" },
        ).joinToString(",") { csvEscape(it) }
    }
    return (listOf(header) + rows).joinToString("\n") + "\n"
}

private fun csvEscape(value: String): String {
    if (value.none { it == ',' || it == '"' || it == '\n' || it == '\r' }) return value
    return "\"" + value.replace("\"", "\"\"") + "\""
}
