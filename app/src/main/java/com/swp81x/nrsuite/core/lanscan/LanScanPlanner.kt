package com.swp81x.nrsuite.core.lanscan

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** IPv4 subnet value object used for automatic detection and CIDR target parsing. */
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

    /** Number of scannable addresses as a Long so /0 and /1 can be rejected safely. */
    val usableHostCount: Long
        get() = when (prefixLength) {
            32 -> 1L
            31 -> 2L
            0 -> 0xFFFF_FFFEL
            else -> (1L shl (32 - prefixLength)) - 2L
        }

    val hostCount: Int
        get() = usableHostCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    fun contains(ip: Int): Boolean = (ip and mask) == network

    fun usableHosts(maxHosts: Int = LAN_SCAN_MAX_HOSTS): List<Int> {
        val count = usableHostCount.coerceAtMost(maxHosts.toLong()).toInt()
        if (count <= 0) return emptyList()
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
        val octet = parseIpv4Octet(part) ?: return null
        result = (result shl 8) or octet
    }
    return result
}

private fun parseIpv4Octet(part: String): Int? {
    if (part.isEmpty() || part.length > 3) return null
    if (part.any { it !in '0'..'9' }) return null
    val octet = part.toIntOrNull() ?: return null
    return octet.takeIf { it in 0..255 }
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

private fun ipv4Unsigned(value: Int): Long = value.toLong() and 0xFFFF_FFFFL

private val UnsignedIpv4Comparator = Comparator<Int> { first, second ->
    ipv4Unsigned(first).compareTo(ipv4Unsigned(second))
}

/** Parsed multi-target input after validation, de-duplication, merge, and sorting. */
data class LanTargetParseResult(
    val hosts: List<Int> = emptyList(),
    val rangeCount: Int = 0,
    val normalizedInput: String = "",
    val error: String = "",
) {
    val isSuccess: Boolean get() = error.isBlank() && hosts.isNotEmpty()

    val summary: String
        get() = when {
            hosts.isEmpty() -> "No hosts"
            rangeCount <= 1 -> "${hosts.size} host${if (hosts.size == 1) "" else "s"}"
            else -> "${hosts.size} host${if (hosts.size == 1) "" else "s"} from $rangeCount ranges"
        }
}

/**
 * Parses and validates comma/newline/whitespace-separated IPv4 targets.
 *
 * Supported forms:
 * - single address: `10.0.0.5`
 * - CIDR: `192.168.1.0/24`
 * - full range: `192.168.1.10-192.168.1.50`
 * - last-octet shorthand: `192.168.1.10-50`
 * - third-octet shorthand: `192.168.0-225.1` -> `192.168.0.1`..`192.168.225.1`
 *
 * The result is de-duplicated, overlapping ranges are merged, and hosts are
 * returned in unsigned IPv4 order.
 */
fun parseLanTargets(input: String): LanTargetParseResult {
    val tokens = input
        .trim()
        .split(Regex("[,;\\n\\r\\s]+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) {
        return LanTargetParseResult(
            error = "Enter at least one IPv4 target, CIDR, or range.",
        )
    }

    val ranges = mutableListOf<LongRange>()
    for (token in tokens) {
        val parsed = parseLanTargetToken(token)
        if (parsed.error.isNotBlank()) return LanTargetParseResult(error = parsed.error)
        ranges += parsed.ranges
    }

    val merged = mergeIpv4Ranges(ranges)
    val totalHosts = merged.sumOf { it.last - it.first + 1L }
    if (totalHosts <= 0L) {
        return LanTargetParseResult(error = "No scannable IPv4 hosts were found in the target list.")
    }
    if (totalHosts > LAN_SCAN_MAX_HOSTS.toLong()) {
        return LanTargetParseResult(
            error = "Target list contains $totalHosts hosts; the safety cap is " +
                "$LAN_SCAN_MAX_HOSTS hosts. Use narrower ranges or split the scan.",
        )
    }

    val hosts = ArrayList<Int>(totalHosts.toInt())
    merged.forEach { range ->
        var value = range.first
        while (value <= range.last) {
            hosts += value.toInt()
            value++
        }
    }
    return LanTargetParseResult(
        hosts = hosts,
        // A third-octet shorthand expands to many non-adjacent IPv4 intervals
        // but still represents one user-facing range. Keep the summary concise
        // by never reporting more ranges than input entries.
        rangeCount = minOf(merged.size, tokens.size),
        normalizedInput = tokens.joinToString(", "),
    )
}

private data class ParsedTokenRanges(
    val ranges: List<LongRange> = emptyList(),
    val error: String = "",
)

private fun parseLanTargetToken(token: String): ParsedTokenRanges {
    if (token.isBlank()) return ParsedTokenRanges(error = "Invalid empty target.")
    if ('/' in token) return parseCidrToken(token)
    if ('-' in token) return parseRangeToken(token)
    val ip = parseIpv4(token)
        ?: return ParsedTokenRanges(error = "Invalid IPv4 target '$token'.")
    val address = ipv4Unsigned(ip)
    return ParsedTokenRanges(ranges = listOf(address..address))
}

private fun parseCidrToken(token: String): ParsedTokenRanges {
    val parts = token.split('/')
    if (parts.size != 2) {
        return ParsedTokenRanges(error = "Invalid CIDR '$token'.")
    }
    val ip = parseIpv4(parts[0])
        ?: return ParsedTokenRanges(error = "Invalid IPv4 address in CIDR '$token'.")
    val prefix = parts[1].trim().toIntOrNull()
        ?: return ParsedTokenRanges(error = "Invalid prefix length in CIDR '$token'.")
    if (prefix !in 0..32) {
        return ParsedTokenRanges(error = "Prefix length must be 0-32 in '$token'.")
    }
    val subnet = LanIpv4Subnet.fromAddress(ip, prefix)
    val network = ipv4Unsigned(subnet.network)
    val broadcast = ipv4Unsigned(subnet.broadcast)
    val range = when (prefix) {
        32 -> network..network
        31 -> network..broadcast
        else -> (network + 1L)..(broadcast - 1L)
    }
    if (range.first > range.last) {
        return ParsedTokenRanges(error = "CIDR '$token' contains no scannable IPv4 hosts.")
    }
    return ParsedTokenRanges(ranges = listOf(range))
}

private fun parseRangeToken(token: String): ParsedTokenRanges {
    val dashParts = token.split('-')
    if (dashParts.size != 2) {
        return ParsedTokenRanges(error = "Invalid IPv4 range '$token'.")
    }
    val left = dashParts[0].trim()
    val right = dashParts[1].trim()
    if (left.isEmpty() || right.isEmpty()) {
        return ParsedTokenRanges(error = "Invalid IPv4 range '$token'.")
    }

    val leftIp = parseIpv4(left)
    val rightIp = parseIpv4(right)
    if (leftIp != null && rightIp != null) {
        val start = ipv4Unsigned(leftIp)
        val end = ipv4Unsigned(rightIp)
        if (start > end) {
            return ParsedTokenRanges(error = "Range start must not exceed end in '$token'.")
        }
        return ParsedTokenRanges(ranges = listOf(start..end))
    }

    // Last-octet shorthand: 192.168.1.10-50
    if (leftIp != null) {
        val endOctet = parseIpv4Octet(right)
            ?: return ParsedTokenRanges(error = "Invalid last octet in range '$token'.")
        val startOctet = leftIp and 0xFF
        if (endOctet < startOctet) {
            return ParsedTokenRanges(error = "Range start must not exceed end in '$token'.")
        }
        val start = ipv4Unsigned(leftIp)
        val end = (start and 0xFFFF_FF00L) + endOctet.toLong()
        return ParsedTokenRanges(ranges = listOf(start..end))
    }

    // Third-octet shorthand: 192.168.0-225.1 -> 192.168.0.1 through 192.168.225.1.
    val leftParts = left.split('.')
    val rightParts = right.split('.')
    if (leftParts.size == 3 && rightParts.size == 2) {
        val first = parseIpv4Octet(leftParts[0])
        val second = parseIpv4Octet(leftParts[1])
        val thirdStart = parseIpv4Octet(leftParts[2])
        val thirdEnd = parseIpv4Octet(rightParts[0])
        val fourth = parseIpv4Octet(rightParts[1])
        if (first != null && second != null && thirdStart != null && thirdEnd != null && fourth != null) {
            if (thirdStart > thirdEnd) {
                return ParsedTokenRanges(error = "Range start must not exceed end in '$token'.")
            }
            val ranges = (thirdStart..thirdEnd).map { third ->
                val value = (first.toLong() shl 24) or
                    (second.toLong() shl 16) or
                    (third.toLong() shl 8) or
                    fourth.toLong()
                value..value
            }
            return ParsedTokenRanges(ranges = ranges)
        }
    }

    return ParsedTokenRanges(
        error = "Invalid IPv4 range or shorthand '$token'. " +
            "Use 192.168.1.10-192.168.1.50, 192.168.1.10-50, or 192.168.0-225.1.",
    )
}

private fun mergeIpv4Ranges(ranges: List<LongRange>): List<LongRange> {
    if (ranges.isEmpty()) return emptyList()
    val sorted = ranges.filter { it.first <= it.last }.sortedBy { it.first }
    val merged = mutableListOf<LongRange>()
    for (range in sorted) {
        if (merged.isEmpty()) {
            merged += range
            continue
        }
        val previous = merged.last()
        if (range.first > previous.last + 1L) {
            merged += range
        } else if (range.last > previous.last) {
            merged[merged.lastIndex] = previous.first..range.last
        }
    }
    return merged
}

fun estimateLanScanDurationMs(
    totalProbes: Int,
    rateLimitPerSecond: Int = DEFAULT_RATE_LIMIT_PER_SECOND,
): Long {
    if (totalProbes <= 0) return 0L
    val rate = rateLimitPerSecond.coerceAtLeast(1)
    val seconds = (totalProbes.toLong() + rate - 1L) / rate
    return seconds * 1_000L
}

fun formatLanScanDuration(durationMs: Long): String {
    val totalSeconds = ((durationMs.coerceAtLeast(0L) + 999L) / 1_000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
        minutes > 0L -> "${minutes}m"
        else -> "${seconds}s"
    }
}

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
    discoveryFirst: Boolean = false,
): LanScanPlanResult {
    val parsed = parseLanTargets(subnetCidr)
    if (!parsed.isSuccess) {
        return LanScanPlanResult(
            error = parsed.error.ifBlank { "Enter at least one valid IPv4 target." },
        )
    }
    val ports = resolveLanPorts(profile, customPortsInput)
        ?: return LanScanPlanResult(
            error = if (profile == LanScanProfile.CUSTOM) {
                "Enter valid ports or ranges (1-65535, max $LAN_SCAN_MAX_PORTS ports)."
            } else {
                "Could not resolve the selected port profile."
            },
        )

    val rate = rateLimitPerSecond.coerceIn(10, 1_000)
    val probesToValidate = if (discoveryFirst) {
        parsed.hosts.size.toLong() * LAN_DISCOVERY_PORTS.size.toLong()
    } else {
        parsed.hosts.size.toLong() * ports.size.toLong()
    }
    if (probesToValidate > LAN_SCAN_MAX_PROBES.toLong()) {
        val label = if (discoveryFirst) "Discovery pass" else "Selected target/port combination"
        return LanScanPlanResult(
            error = "$label would send ${probesToValidate.coerceAtMost(Int.MAX_VALUE.toLong())} probes; " +
                "the safety cap is $LAN_SCAN_MAX_PROBES. Reduce hosts or port count.",
        )
    }

    return LanScanPlanResult(
        plan = LanScanPlan(
            targetExpression = parsed.normalizedInput,
            targetSummary = parsed.summary,
            hosts = parsed.hosts,
            ports = ports,
            timeoutMs = timeoutMs.coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS),
            maxConcurrent = maxConcurrent.coerceIn(1, 128),
            rateLimitPerSecond = rate,
            discoveryFirst = discoveryFirst,
            discoveryPorts = LAN_DISCOVERY_PORTS,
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
    .sortedWith(compareBy(UnsignedIpv4Comparator) { it.ipInt })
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
    var responded: Boolean = false,
) {
    fun merge(event: LanProbeEvent) {
        if (event.status == LanProbeStatus.FAILED) return
        responded = true
        if (event.status == LanProbeStatus.OPEN) openPorts += event.port
        latencyMs = latencyMs?.let { minOf(it, event.latencyMs) } ?: event.latencyMs
    }
}

data class LanTopologyNode(
    val id: String,
    /** IPv4 address represented by this node, or blank for the phone node. */
    val hostIp: String = "",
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
 * Deterministic radial/ring layout with the gateway at the center, the phone
 * below it, and every discovered host distributed across concentric rings.
 * Edges represent logical subnet/gateway reachability, not physical L2 links.
 */
fun buildLanTopologyLayout(result: LanScanResult): LanTopologyLayout {
    val nodes = mutableListOf<LanTopologyNode>()
    val edges = mutableListOf<LanTopologyEdge>()
    val phoneId = "phone"
    val gatewayId = "gateway"
    val centerX = 0.5f
    val centerY = 0.46f

    nodes += LanTopologyNode(
        id = phoneId,
        hostIp = "",
        label = result.phoneIp.ifBlank { "This phone" },
        subtitle = "Phone",
        role = LanHostRole.PHONE,
        isPhone = true,
        x = 0.5f,
        y = 0.92f,
    )

    val gatewayHost = result.hosts.firstOrNull {
        it.isGateway || (result.gatewayIp.isNotBlank() && it.ip == result.gatewayIp)
    }
    val effectiveGatewayIp = result.gatewayIp.ifBlank { gatewayHost?.ip.orEmpty() }
    val hasGateway = effectiveGatewayIp.isNotBlank() || gatewayHost != null
    if (hasGateway) {
        nodes += LanTopologyNode(
            id = gatewayId,
            hostIp = effectiveGatewayIp,
            label = effectiveGatewayIp.ifBlank { "Gateway" },
            subtitle = LanHostRole.GATEWAY.shortLabel,
            role = LanHostRole.GATEWAY,
            isGateway = true,
            x = centerX,
            y = centerY,
        )
        edges += LanTopologyEdge(phoneId, gatewayId)
    }

    val otherHosts = result.hosts
        .filterNot { host ->
            effectiveGatewayIp.isNotBlank() && host.ip == effectiveGatewayIp
        }
        .sortedWith(compareBy(UnsignedIpv4Comparator) { parseIpv4(it.ip) ?: 0 })

    if (otherHosts.isNotEmpty()) {
        val ringCount = when {
            otherHosts.size <= 12 -> 1
            otherHosts.size <= 40 -> 2
            otherHosts.size <= 90 -> 3
            else -> kotlin.math.ceil(kotlin.math.sqrt(otherHosts.size / 10.0)).toInt().coerceAtLeast(3)
        }
        val ringSizes = IntArray(ringCount)
        var assigned = 0
        for (ring in 0 until ringCount) {
            val remainingRings = ringCount - ring
            val remainingHosts = otherHosts.size - assigned
            val size = if (remainingRings == 1) {
                remainingHosts
            } else {
                val weight = ring + 1
                val remainingWeight = (ring + 1..ringCount).sum()
                ((remainingHosts.toDouble() * weight / remainingWeight).toInt())
                    .coerceAtLeast(1)
                    .coerceAtMost(remainingHosts - (remainingRings - 1))
            }
            ringSizes[ring] = size
            assigned += size
        }

        var hostIndex = 0
        for (ring in 0 until ringCount) {
            val ringHostCount = ringSizes[ring]
            if (ringHostCount <= 0) continue
            val progress = if (ringCount == 1) 1f else (ring + 1).toFloat() / ringCount.toFloat()
            val radiusX = 0.09f + 0.34f * progress
            val radiusY = 0.07f + 0.27f * progress
            for (position in 0 until ringHostCount) {
                val host = otherHosts[hostIndex++]
                val angle = -PI / 2.0 + (2.0 * PI * (position + 0.5) / ringHostCount)
                val x = (centerX + cos(angle) * radiusX).toFloat().coerceIn(0.06f, 0.94f)
                val y = (centerY + sin(angle) * radiusY).toFloat().coerceIn(0.06f, 0.86f)
                val id = "host-${host.ip}"
                nodes += LanTopologyNode(
                    id = id,
                    hostIp = host.ip,
                    label = host.ip,
                    subtitle = host.role.shortLabel,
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
        }
    }
    return LanTopologyLayout(nodes = nodes, edges = edges, hiddenHostCount = 0)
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
