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
    val groups: List<LanTargetGroup> = emptyList(),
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
    val tokenSpecs = mutableListOf<ParsedTokenRanges>()
    for (token in tokens) {
        val parsed = parseLanTargetToken(token)
        if (parsed.error.isNotBlank()) return LanTargetParseResult(error = parsed.error)
        tokenSpecs += parsed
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
        groups = buildLanTargetGroups(tokens, tokenSpecs, hosts),
    )
}

private data class ParsedTokenRanges(
    val ranges: List<LongRange> = emptyList(),
    val explicitSubnet: LanIpv4Subnet? = null,
    val error: String = "",
)

private fun buildLanTargetGroups(
    tokens: List<String>,
    specs: List<ParsedTokenRanges>,
    hosts: List<Int>,
): List<LanTargetGroup> {
    val mergedSpecs = specs.map { mergeIpv4Ranges(it.ranges) }
    val assigned = List(tokens.size) { mutableListOf<Int>() }
    for (host in hosts) {
        val value = ipv4Unsigned(host)
        for (index in tokens.indices) {
            if (rangesContain(mergedSpecs[index], value)) {
                assigned[index] += host
                break
            }
        }
    }
    return tokens.indices.mapNotNull { index ->
        val groupHosts = assigned[index]
        if (groupHosts.isEmpty()) return@mapNotNull null
        val explicit = specs[index].explicitSubnet
        val uniformSlash24 = if (explicit == null) inferUniformSlash24(groupHosts) else ""
        val subnetCidr = explicit?.cidr ?: uniformSlash24
        val label = when {
            explicit != null -> explicit.cidr
            uniformSlash24.isNotBlank() && groupHosts.size > 1 -> uniformSlash24
            else -> tokens[index]
        }
        LanTargetGroup(
            id = "group-$index",
            label = label,
            hosts = groupHosts,
            subnetCidr = subnetCidr,
        )
    }
}

private fun rangesContain(ranges: List<LongRange>, value: Long): Boolean {
    var low = 0
    var high = ranges.lastIndex
    while (low <= high) {
        val middle = (low + high) ushr 1
        val range = ranges[middle]
        when {
            value < range.first -> high = middle - 1
            value > range.last -> low = middle + 1
            else -> return true
        }
    }
    return false
}

private fun inferUniformSlash24(hosts: List<Int>): String {
    if (hosts.size <= 1) return ""
    val firstNetwork = ipv4Unsigned(hosts.first()) and 0xFFFF_FF00L
    return if (hosts.all { (ipv4Unsigned(it) and 0xFFFF_FF00L) == firstNetwork }) {
        "${formatIpv4(firstNetwork.toInt())}/24"
    } else {
        ""
    }
}

fun isPrivateIpv4(ip: Int): Boolean {
    val value = ipv4Unsigned(ip)
    return value in 0x0A00_0000L..0x0AFF_FFFFL || // 10.0.0.0/8
        value in 0xAC10_0000L..0xAC1F_FFFFL || // 172.16.0.0/12
        value in 0xC0A8_0000L..0xC0A8_FFFFL // 192.168.0.0/16
}

fun candidatePrivateSlash24(ip: Int): String? {
    if (!isPrivateIpv4(ip)) return null
    val network = (ipv4Unsigned(ip) and 0xFFFF_FF00L).toInt()
    return "${formatIpv4(network)}/24"
}

/** Classifies target groups using the phone's connected subnet and route availability. */
fun classifyLanTargetGroups(
    groups: List<LanTargetGroup>,
    localSubnetCidr: String,
    networkAvailable: Boolean,
): List<LanTargetGroup> {
    val localSubnet = LanIpv4Subnet.parse(localSubnetCidr)
    return groups.map { group ->
        val allOnLink = localSubnet != null &&
            group.hosts.isNotEmpty() &&
            group.hosts.all(localSubnet::contains)
        val hasPrivate = group.hosts.any(::isPrivateIpv4)
        val hasPublic = group.hosts.any { !isPrivateIpv4(it) }
        val routeClass = when {
            allOnLink -> LanRouteClass.ON_LINK
            !networkAvailable -> LanRouteClass.UNROUTED
            hasPrivate && !hasPublic -> LanRouteClass.ROUTED_PRIVATE
            hasPublic -> LanRouteClass.PUBLIC
            else -> LanRouteClass.UNKNOWN
        }
        group.copy(routeClass = routeClass)
    }
}

/** Converts responding private route hops to deduplicated /24 scan candidates. */
fun buildPrivateSubnetCandidates(
    hops: List<LanRouteHop>,
    localSubnetCidr: String = "",
    maxCandidates: Int = LAN_ROUTE_MAX_CANDIDATE_SUBNETS,
): List<LanDiscoveredSubnet> {
    val localSubnet = LanIpv4Subnet.parse(localSubnetCidr)
    val seen = linkedSetOf<String>()
    val result = mutableListOf<LanDiscoveredSubnet>()
    for (hop in hops.sortedBy { it.hopNumber }) {
        if (!hop.hasResponse) continue
        val cidr = hop.candidateSubnetCidr ?: continue
        if (!seen.add(cidr)) continue
        val hopIpInt = parseIpv4(hop.ip) ?: 0
        val routeClass = if (hop.routeClass == LanRouteClass.ON_LINK ||
            localSubnet?.contains(hopIpInt) == true
        ) {
            LanRouteClass.ON_LINK
        } else {
            LanRouteClass.ROUTED_PRIVATE
        }
        result += LanDiscoveredSubnet(
            id = "subnet-${result.size}",
            cidr = cidr,
            hopIp = hop.ip,
            hopNumber = hop.hopNumber,
            hostEstimate = 254,
            routeClass = routeClass,
        )
        if (result.size >= maxCandidates) break
    }
    return result
}

/**
 * Collapses consecutive identical responding hops. Non-consecutive repeated IPs
 * (for example a bridged WISP path A -> B -> A) remain distinct because the
 * detached host topology needs both hop nodes.
 */
fun collapseConsecutiveDuplicateRouteHops(
    hops: List<LanRouteHop>,
): List<LanRouteHop> {
    val sorted = hops.sortedBy { it.hopNumber }
    val result = ArrayList<LanRouteHop>(sorted.size)
    var lastRespondingIp: String? = null
    for (hop in sorted) {
        if (hop.hasResponse) {
            if (lastRespondingIp != null && hop.ip == lastRespondingIp) {
                continue
            }
            lastRespondingIp = hop.ip
        }
        result += hop
    }
    return result
}

fun classifyRouteHop(
    hop: LanRouteHop,
    localSubnetCidr: String = "",
): LanRouteHop {
    if (!hop.hasResponse) return hop
    val routeClass = when {
        !isPrivateIpv4(hop.ipInt) -> LanRouteClass.PUBLIC
        LanIpv4Subnet.parse(localSubnetCidr)?.contains(hop.ipInt) == true -> LanRouteClass.ON_LINK
        else -> LanRouteClass.ROUTED_PRIVATE
    }
    return hop.copy(routeClass = routeClass)
}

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
    return ParsedTokenRanges(ranges = listOf(range), explicitSubnet = subnet)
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
fun parseLanPortList(
    input: String,
    maxPorts: Int = LAN_SCAN_MAX_PORTS,
): List<Int>? {
    val effectiveMax = maxPorts.coerceAtLeast(1)
    val normalized = input.replace(Regex("\\s*-\\s*"), "-")
    val tokens = normalized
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
            if (end - start + 1 > effectiveMax) return null
            for (port in start..end) ports += port
        } else {
            return null
        }
    }
    if (ports.isEmpty() || ports.size > effectiveMax) return null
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
    localSubnetCidr: String = "",
    networkAvailable: Boolean = false,
    onlyHostsWithOpenPorts: Boolean = false,
    requireOpenPortsEnabled: Boolean = false,
    requiredPortsInput: String = "",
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
    val requiredPorts = if (requiredPortsInput.isBlank()) {
        if (requireOpenPortsEnabled) {
            return LanScanPlanResult(
                error = "Enter at least one required port (for example 80,22,21).",
            )
        }
        emptyList()
    } else {
        parseLanPortList(requiredPortsInput)
            ?: return LanScanPlanResult(
                error = "Enter valid required ports or ranges (1-65535, max $LAN_SCAN_MAX_PORTS ports).",
            )
    }
    val effectivePorts = (ports + requiredPorts).distinct().sorted()
    if (effectivePorts.size > LAN_SCAN_MAX_PORTS) {
        return LanScanPlanResult(
            error = "Selected profile plus required ports exceed the $LAN_SCAN_MAX_PORTS port safety cap.",
        )
    }
    val effectiveDiscoveryPorts = (LAN_DISCOVERY_PORTS + requiredPorts).distinct().sorted()

    val rate = rateLimitPerSecond.coerceIn(10, 1_000)
    val probesToValidate = if (discoveryFirst) {
        parsed.hosts.size.toLong() * effectiveDiscoveryPorts.size.toLong()
    } else {
        parsed.hosts.size.toLong() * effectivePorts.size.toLong()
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
            ports = effectivePorts,
            timeoutMs = timeoutMs.coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS),
            maxConcurrent = maxConcurrent.coerceIn(1, 128),
            rateLimitPerSecond = rate,
            discoveryFirst = discoveryFirst,
            discoveryPorts = effectiveDiscoveryPorts,
            targetGroups = classifyLanTargetGroups(
                groups = parsed.groups,
                localSubnetCidr = localSubnetCidr,
                networkAvailable = networkAvailable,
            ),
            onlyHostsWithOpenPorts = onlyHostsWithOpenPorts,
            requiredPorts = requiredPorts,
        ),
    )
}

/**
 * Builds a bounded single-host TCP connect scan plan. The main scanner already
 * establishes authorized LAN use, so this reuses the same engine and profile
 * vocabulary without a second confirmation flow.
 */
fun buildLanHostPortScanPlan(
    hostIp: String,
    profile: LanScanProfile,
    customPortsInput: String,
    timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    rateLimitPerSecond: Int = DEFAULT_RATE_LIMIT_PER_SECOND,
): LanHostPortScanPlanResult {
    val ipInt = parseIpv4(hostIp)
        ?: return LanHostPortScanPlanResult(error = "Enter a valid IPv4 host address.")
    val ports = when (profile) {
        LanScanProfile.QUICK -> LAN_QUICK_PORTS
        LanScanProfile.COMMON -> LAN_COMMON_PORTS
        LanScanProfile.CUSTOM -> parseLanPortList(
            input = customPortsInput,
            maxPorts = LAN_HOST_PORT_SCAN_MAX_PORTS,
        ) ?: return LanHostPortScanPlanResult(
            error = "Enter valid ports or ranges (1-65535, max $LAN_HOST_PORT_SCAN_MAX_PORTS ports).",
        )
    }.distinct().sorted()
    if (ports.isEmpty()) {
        return LanHostPortScanPlanResult(error = "No ports selected for the host scan.")
    }
    if (ports.size > LAN_HOST_PORT_SCAN_MAX_PORTS) {
        return LanHostPortScanPlanResult(
            error = "Select at most $LAN_HOST_PORT_SCAN_MAX_PORTS ports for a single-host scan.",
        )
    }
    val effectiveTimeout = timeoutMs.coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS)
    return LanHostPortScanPlanResult(
        plan = LanHostPortScanPlan(
            hostIp = formatIpv4(ipInt),
            hostIpInt = ipInt,
            ports = ports,
            timeoutMs = effectiveTimeout,
            maxConcurrent = minOf(DEFAULT_MAX_CONCURRENT, ports.size.coerceAtLeast(1)),
            rateLimitPerSecond = rateLimitPerSecond.coerceIn(10, 1_000),
        ),
    )
}

/**
 * Merges newly discovered ports for one host into the active host list and
 * recomputes its role with the same weighted heuristics as the main scan.
 */
fun mergeLanHostPortScanResults(
    hosts: List<LanHostResult>,
    hostIp: String,
    foundPorts: Collection<Int>,
): List<LanHostResult> = hosts.map { host ->
    if (host.ip != hostIp) {
        host
    } else {
        val mergedPorts = (host.openPorts + foundPorts).distinct().sorted()
        host.copy(
            openPorts = mergedPorts,
            role = guessLanHostRole(
                openPorts = mergedPorts,
                hostname = host.hostname,
                isGateway = host.isGateway,
            ),
        )
    }
}

/** Updates the measured latency for one host without disturbing other fields. */
fun mergeLanHostPingLatency(
    hosts: List<LanHostResult>,
    hostIp: String,
    latencyMs: Long,
): List<LanHostResult> = hosts.map { host ->
    if (host.ip == hostIp) host.copy(latencyMs = latencyMs) else host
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
    if (lowerHost.contains("router") || lowerHost.contains("gateway")) {
        return LanHostRole.ROUTER
    }

    fun score(vararg weights: Pair<Int, Int>): Int = weights.sumOf { (port, weight) ->
        if (port in ports) weight else 0
    }

    val scores = linkedMapOf(
        LanHostRole.CAMERA to score(
            554 to 5, 8554 to 5, 8899 to 4, 34567 to 5,
        ),
        LanHostRole.PRINTER to score(
            9100 to 5, 631 to 5, 515 to 5, 5357 to 4,
        ),
        LanHostRole.NAS to score(
            445 to 4, 139 to 3, 548 to 5, 2049 to 5, 5000 to 3, 5001 to 3,
        ),
        LanHostRole.SERVER to score(
            22 to 5, 23 to 3, 3389 to 5, 21 to 2,
            1433 to 5, 3306 to 5, 5432 to 5, 6379 to 5, 27017 to 5,
            80 to 1, 443 to 1, 8080 to 1, 8443 to 1,
        ),
        LanHostRole.IOT to score(
            1883 to 5, 8883 to 5, 5353 to 2,
        ),
        LanHostRole.PHONE to score(
            62078 to 6,
        ),
    )
    val best = scores.maxByOrNull { it.value }
    return if (best != null && best.value >= 3) best.key else LanHostRole.UNKNOWN
}

fun buildLanHostResults(
    aggregates: Map<Int, LanHostAggregate>,
    gatewayIp: String,
    targetGroups: List<LanTargetGroup> = emptyList(),
): List<LanHostResult> {
    val groupById = HashMap<Int, LanTargetGroup>()
    targetGroups.forEach { group ->
        group.hosts.forEach { host -> groupById.putIfAbsent(host, group) }
    }
    return aggregates.values
        .sortedWith(compareBy(UnsignedIpv4Comparator) { it.ipInt })
        .map { aggregate ->
            val ip = formatIpv4(aggregate.ipInt)
            val gateway = gatewayIp.isNotBlank() && ip == gatewayIp
            val ports = aggregate.openPorts.sorted()
            val group = groupById[aggregate.ipInt]
            LanHostResult(
                ip = ip,
                role = guessLanHostRole(ports, isGateway = gateway),
                isGateway = gateway,
                openPorts = ports,
                latencyMs = aggregate.latencyMs,
                subnetGroupId = group?.id.orEmpty(),
                subnetLabel = group?.label.orEmpty(),
            )
        }
}

/** Applies the final-result open-port host inclusion rules. */
fun filterLanHostsByOpenPortRule(
    hosts: List<LanHostResult>,
    onlyHostsWithOpenPorts: Boolean,
    requiredPorts: List<Int>,
): List<LanHostResult> = when {
    requiredPorts.isNotEmpty() -> hosts.filter { host ->
        requiredPorts.any { port -> port in host.openPorts }
    }
    onlyHostsWithOpenPorts -> hosts.filter { it.openPorts.isNotEmpty() }
    else -> hosts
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
    /** IPv4 address represented by this node, or blank for phone/cluster nodes. */
    val hostIp: String = "",
    val label: String,
    val subtitle: String,
    val role: LanHostRole,
    val isPhone: Boolean = false,
    val isGateway: Boolean = false,
    val isCluster: Boolean = false,
    val isHop: Boolean = false,
    val hopNumber: Int? = null,
    val groupId: String = "",
    val x: Float,
    val y: Float,
    /** Owning hop/gateway node id for branch focus grouping; blank for infrastructure nodes. */
    val parentNodeId: String = "",
    /** 1-based route hop index of the owning branch, when known. */
    val parentHopIndex: Int? = null,
    /** Outer host-ring radius in normalized layout units; zero when there are no hosts. */
    val ringRadius: Float = 0f,
    /** Compact route-subnet label (e.g. 192.168.50.0/24) for hop nodes. */
    val networkLabel: String = "",
) {
    val isHostNode: Boolean
        get() = hostIp.isNotBlank() && !isPhone && !isGateway && !isHop && !isCluster

    val isFocusTarget: Boolean
        get() = isHop || isGateway
}

enum class LanTopologyEdgeKind {
    INFRASTRUCTURE,
    LOCAL,
    ROUTED,
}

data class LanTopologyEdge(
    val fromId: String,
    val toId: String,
    val kind: LanTopologyEdgeKind = LanTopologyEdgeKind.INFRASTRUCTURE,
)

/** Non-interactive subnet group caption attached to its owning host ring. */
data class LanTopologyGroupLabel(
    val groupId: String,
    val label: String,
    val x: Float,
    val y: Float,
    /** Hop/gateway node id whose rings this caption belongs to. */
    val parentNodeId: String = "",
    /** 1-based route hop index of the owning branch, when known. */
    val parentHopIndex: Int? = null,
    /** Outer host-ring radius in normalized layout units. */
    val radius: Float = 0f,
)

data class LanTopologyLayout(
    val nodes: List<LanTopologyNode>,
    val edges: List<LanTopologyEdge>,
    val hiddenHostCount: Int = 0,
    val groupLabels: List<LanTopologyGroupLabel> = emptyList(),
)

private const val TOPOLOGY_HOST_ARC_SPACING = 0.040f
private const val TOPOLOGY_RING_STEP = 0.050f
private const val TOPOLOGY_INNER_RING_RADIUS = 0.055f
private const val TOPOLOGY_ROUTE_GAP = 0.075f
private const val TOPOLOGY_CAPTION_GAP = 0.030f
private const val TOPOLOGY_MIN_BRANCH_RADIUS = 0.030f
private const val TOPOLOGY_LAYOUT_FILL = 0.94f
private const val TOPOLOGY_LAYOUT_PADDING = 0.08f
private const val TOPOLOGY_MAX_RINGS = 160

private data class RadialRingPlan(
    val radii: List<Float>,
    val capacities: List<Int>,
    val hostCounts: List<Int>,
) {
    val outerRadius: Float get() = radii.lastOrNull() ?: 0f
}

private data class TopologyOwnerGroup(
    val group: LanTargetGroup,
    val hosts: List<LanHostResult>,
    val edgeKind: LanTopologyEdgeKind,
)

private data class TopologyOwner(
    val id: String,
    val label: String,
    val subtitle: String,
    val role: LanHostRole,
    val hostIp: String,
    val isGateway: Boolean,
    val isHop: Boolean,
    val hopNumber: Int?,
    val isPhone: Boolean = false,
    val groups: MutableList<TopologyOwnerGroup> = mutableListOf(),
    var x: Float = 0f,
    var y: Float = 0f,
    var ringPlan: RadialRingPlan = RadialRingPlan(emptyList(), emptyList(), emptyList()),
)

private data class TopologyHostPlacement(
    val host: LanHostResult,
    val ownerId: String,
    val groupId: String,
    val edgeKind: LanTopologyEdgeKind,
    val parentHopIndex: Int?,
    var x: Float = 0f,
    var y: Float = 0f,
)

/** Builds concentric rings whose capacity grows with each ring's circumference. */
private fun buildRadialRingPlan(hostCount: Int): RadialRingPlan {
    if (hostCount <= 0) return RadialRingPlan(emptyList(), emptyList(), emptyList())
    val radii = mutableListOf<Float>()
    val capacities = mutableListOf<Int>()
    var totalCapacity = 0
    var ring = 0
    while (totalCapacity < hostCount && ring < TOPOLOGY_MAX_RINGS) {
        val radius = TOPOLOGY_INNER_RING_RADIUS + ring * TOPOLOGY_RING_STEP
        val capacity = kotlin.math.floor(
            (2.0 * PI * radius / TOPOLOGY_HOST_ARC_SPACING),
        ).toInt().coerceAtLeast(1)
        radii += radius
        capacities += capacity
        totalCapacity += capacity
        ring++
    }
    return RadialRingPlan(
        radii = radii,
        capacities = capacities,
        hostCounts = distributeHostCountsAcrossRings(hostCount, capacities),
    )
}

private fun distributeHostCountsAcrossRings(
    hostCount: Int,
    capacities: List<Int>,
): List<Int> {
    if (capacities.isEmpty()) return emptyList()
    if (hostCount <= 0) return List(capacities.size) { 0 }
    val totalCapacity = capacities.sum().coerceAtLeast(1)
    val result = IntArray(capacities.size)
    val fractions = ArrayList<Pair<Int, Double>>(capacities.size)
    var assigned = 0
    for (index in capacities.indices) {
        val exact = hostCount.toDouble() * capacities[index].toDouble() / totalCapacity.toDouble()
        val base = exact.toInt().coerceAtMost(capacities[index])
        result[index] = base
        assigned += base
        fractions += index to (exact - base)
    }
    var remaining = hostCount - assigned
    fractions.sortedWith(
        compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first },
    ).forEach { (index, _) ->
        if (remaining > 0 && result[index] < capacities[index]) {
            result[index]++
            remaining--
        }
    }
    var index = 0
    while (remaining > 0 && index < result.size) {
        while (remaining > 0 && result[index] < capacities[index]) {
            result[index]++
            remaining--
        }
        index++
    }
    return result.toList()
}

/**
 * Deterministic logical topology with hop-centered radial host rings.
 *
 * - Route hops form the vertical route chain as graph nodes. Each hop owns its
 *   discovered subnet hosts in concentric multi-rings around it; adjacent hops
 *   are spaced by their ring radii plus a route gap.
 * - Local ON_LINK hosts orbit the actual gateway node (#1 when route discovery
 *   identifies the first hop as the gateway).
 * - Repeated IP hops remain distinct nodes (`hop-1`, `hop-3`) and parent lookup
 *   always prefers the declared hop index before the hop IP.
 * - Subnet ancestry is rendered from declared target groups even when a host
 *   filter temporarily hides all hosts in a group.
 */
fun buildLanTopologyLayout(result: LanScanResult): LanTopologyLayout {
    val phoneId = "phone"
    val phoneLabel = result.phoneIp.ifBlank { "This phone" }
    val edges = mutableListOf<LanTopologyEdge>()
    val virtualNodes = mutableListOf<LanTopologyNode>()
    val virtualGroupLabels = mutableListOf<LanTopologyGroupLabel>()
    val owners = LinkedHashMap<String, TopologyOwner>()
    val chainOrder = mutableListOf<String>()

    val gatewayHost = result.hosts.firstOrNull {
        it.isGateway || (result.gatewayIp.isNotBlank() && it.ip == result.gatewayIp)
    }
    val privateHops = result.routeHops
        .filter { it.hasResponse && it.routeClass != LanRouteClass.PUBLIC }
        .sortedBy { it.hopNumber }
    val repeatedHopIps = privateHops.groupingBy { it.ip }.eachCount()
        .filterValues { it > 1 }
        .keys
    val fallbackGateway = privateHops.firstOrNull {
        it.hopNumber == 1 || it.routeClass == LanRouteClass.ON_LINK
    }?.ip.orEmpty()
    val effectiveGatewayIp = result.gatewayIp.ifBlank { fallbackGateway }
    val hasGateway = effectiveGatewayIp.isNotBlank() || gatewayHost != null

    val fallbackGroup = LanTargetGroup(
        id = "group-0",
        label = result.subnetCidr.ifBlank { "LAN" },
        hosts = result.hosts.mapNotNull { parseIpv4(it.ip) },
        routeClass = LanRouteClass.ON_LINK,
    )
    val declaredGroups = result.targetGroups.ifEmpty { listOf(fallbackGroup) }
    val groupById = declaredGroups.associateBy { it.id }

    val otherHosts = result.hosts
        .filterNot { host ->
            effectiveGatewayIp.isNotBlank() && host.ip == effectiveGatewayIp
        }
        .sortedWith(compareBy(UnsignedIpv4Comparator) { parseIpv4(it.ip) ?: 0 })

    val hostsByGroup = LinkedHashMap<String, MutableList<LanHostResult>>()
    declaredGroups.forEach { group -> hostsByGroup[group.id] = mutableListOf() }
    val fallbackHostList = mutableListOf<LanHostResult>()
    for (host in otherHosts) {
        val ipInt = parseIpv4(host.ip) ?: 0
        val group = groupById[host.subnetGroupId]
            ?: declaredGroups.firstOrNull { candidate -> candidate.hosts.any { it == ipInt } }
        if (group != null) {
            hostsByGroup.getOrPut(group.id) { mutableListOf() } += host
        } else {
            fallbackHostList += host
        }
    }

    val firstHop = privateHops.firstOrNull()
    val firstIsGateway = firstHop != null && (
        firstHop.hopNumber == 1 ||
            firstHop.routeClass == LanRouteClass.ON_LINK ||
            firstHop.ip == effectiveGatewayIp
        )
    val hopNodeByNumber = HashMap<Int, String>()
    val hopNodeByIp = HashMap<String, String>()

    if (privateHops.isNotEmpty()) {
        if (!firstIsGateway && hasGateway) {
            val gatewayId = "gateway"
            owners[gatewayId] = TopologyOwner(
                id = gatewayId,
                label = effectiveGatewayIp.ifBlank { "Gateway" },
                subtitle = LanHostRole.GATEWAY.shortLabel,
                role = LanHostRole.GATEWAY,
                hostIp = effectiveGatewayIp,
                isGateway = true,
                isHop = false,
                hopNumber = null,
            )
            chainOrder += gatewayId
        }
        privateHops.forEachIndexed { index, hop ->
            val hopIsGateway = index == 0 && firstIsGateway
            val repeated = hop.ip in repeatedHopIps
            val subtitle = when {
                hopIsGateway && repeated -> "Gateway · repeated IP"
                hopIsGateway -> "Gateway"
                repeated -> "Router hop · repeated IP"
                else -> "Router hop"
            }
            val id = "hop-${hop.hopNumber}"
            owners[id] = TopologyOwner(
                id = id,
                label = hop.ip,
                subtitle = subtitle,
                role = if (hopIsGateway) LanHostRole.GATEWAY else LanHostRole.ROUTER,
                hostIp = hop.ip,
                isGateway = hopIsGateway,
                isHop = true,
                hopNumber = hop.hopNumber,
            )
            chainOrder += id
            hopNodeByNumber[hop.hopNumber] = id
            hopNodeByIp.putIfAbsent(hop.ip, id)
        }
    } else if (hasGateway) {
        val gatewayId = "gateway"
        owners[gatewayId] = TopologyOwner(
            id = gatewayId,
            label = effectiveGatewayIp.ifBlank { "Gateway" },
            subtitle = LanHostRole.GATEWAY.shortLabel,
            role = LanHostRole.GATEWAY,
            hostIp = effectiveGatewayIp,
            isGateway = true,
            isHop = false,
            hopNumber = null,
        )
        chainOrder += gatewayId
    }

    val gatewayNodeId = when {
        privateHops.isNotEmpty() && firstIsGateway -> {
            hopNodeByNumber[privateHops.first().hopNumber]
                ?: chainOrder.firstOrNull()
                ?: phoneId
        }
        owners.containsKey("gateway") -> "gateway"
        else -> phoneId
    }

    fun ensurePhoneOwner(): TopologyOwner = owners.getOrPut(phoneId) {
        TopologyOwner(
            id = phoneId,
            label = phoneLabel,
            subtitle = "Phone",
            role = LanHostRole.PHONE,
            hostIp = "",
            isGateway = false,
            isHop = false,
            hopNumber = null,
            isPhone = true,
        )
    }

    fun addOwnerGroup(
        ownerId: String,
        group: LanTargetGroup,
        hosts: List<LanHostResult>,
        edgeKind: LanTopologyEdgeKind,
    ) {
        val owner = owners[ownerId] ?: if (ownerId == phoneId) ensurePhoneOwner() else null
        if (owner != null) {
            owner.groups += TopologyOwnerGroup(
                group = group,
                hosts = hosts,
                edgeKind = edgeKind,
            )
        }
    }

    declaredGroups.forEach { group ->
        // Parent lookup by explicit hop index first. IP-only matching is only a
        // fallback for records that do not carry a hop number. Repeated IP hops
        // therefore stay attached to the correct distinct hop node.
        val parentId = group.hopIndex?.let { hopNodeByNumber[it] }
            ?: group.viaHopIp.takeIf { it.isNotBlank() }?.let { hopNodeByIp[it] }
            ?: gatewayNodeId
        val edgeKind = if (group.routeClass == LanRouteClass.ON_LINK) {
            LanTopologyEdgeKind.LOCAL
        } else {
            LanTopologyEdgeKind.ROUTED
        }
        addOwnerGroup(
            ownerId = parentId,
            group = group,
            hosts = hostsByGroup[group.id].orEmpty(),
            edgeKind = edgeKind,
        )
    }
    if (fallbackHostList.isNotEmpty()) {
        addOwnerGroup(
            ownerId = gatewayNodeId,
            group = fallbackGroup,
            hosts = fallbackHostList,
            edgeKind = LanTopologyEdgeKind.LOCAL,
        )
    }

    owners.values.forEach { owner ->
        owner.ringPlan = buildRadialRingPlan(owner.groups.sumOf { it.hosts.size })
    }

    val positionedChain = if (owners.containsKey(phoneId)) {
        listOf(phoneId) + chainOrder.filterNot { it == phoneId }
    } else {
        chainOrder
    }
    positionedChain.forEachIndexed { index, id ->
        val owner = owners[id] ?: return@forEachIndexed
        owner.x = 0f
        owner.y = if (index == 0) {
            0f
        } else {
            val previous = owners[positionedChain[index - 1]] ?: return@forEachIndexed
            previous.y + previous.ringPlan.outerRadius + owner.ringPlan.outerRadius +
                TOPOLOGY_ROUTE_GAP
        }
    }

    val phoneOwner = owners[phoneId]
    val phoneVirtualX = 0f
    val phoneVirtualY = when {
        phoneOwner != null -> phoneOwner.y
        positionedChain.isNotEmpty() -> {
            val first = owners[positionedChain.first()]!!
            first.y - (
                first.ringPlan.outerRadius.coerceAtLeast(TOPOLOGY_MIN_BRANCH_RADIUS) +
                    TOPOLOGY_ROUTE_GAP
                )
        }
        else -> 0f
    }

    var previousOwnerId = phoneId
    positionedChain.forEachIndexed { index, id ->
        if (id == phoneId) {
            previousOwnerId = phoneId
            return@forEachIndexed
        }
        val owner = owners[id] ?: return@forEachIndexed
        val fromId = if (index == 0) phoneId else previousOwnerId
        val edgeKind = when {
            fromId == phoneId && owner.isGateway -> LanTopologyEdgeKind.INFRASTRUCTURE
            fromId == phoneId -> LanTopologyEdgeKind.LOCAL
            else -> LanTopologyEdgeKind.ROUTED
        }
        edges += LanTopologyEdge(fromId, id, edgeKind)
        previousOwnerId = id
    }
    if (positionedChain.isEmpty() && phoneOwner == null) {
        // No hops/gateway yet: the phone node still exists as a standalone root.
    }

    virtualNodes += LanTopologyNode(
        id = phoneId,
        hostIp = "",
        label = phoneLabel,
        subtitle = "Phone",
        role = LanHostRole.PHONE,
        isPhone = true,
        x = phoneVirtualX,
        y = phoneVirtualY,
        ringRadius = phoneOwner?.ringPlan?.outerRadius ?: 0f,
    )

    owners.values.forEach { owner ->
        if (owner.id == phoneId) return@forEach
        val integratedNetworkLabel = if (owner.isHop && owner.groups.size == 1) {
            owner.groups.first().group.label
        } else {
            ""
        }
        virtualNodes += LanTopologyNode(
            id = owner.id,
            hostIp = owner.hostIp,
            label = owner.label,
            subtitle = owner.subtitle,
            role = owner.role,
            isGateway = owner.isGateway,
            isHop = owner.isHop,
            hopNumber = owner.hopNumber,
            x = owner.x,
            y = owner.y,
            ringRadius = owner.ringPlan.outerRadius,
            networkLabel = integratedNetworkLabel,
        )
    }

    owners.values.forEach { owner ->
        val placements = owner.groups.flatMap { ownerGroup ->
            ownerGroup.hosts.map { host ->
                TopologyHostPlacement(
                    host = host,
                    ownerId = owner.id,
                    groupId = ownerGroup.group.id,
                    edgeKind = ownerGroup.edgeKind,
                    parentHopIndex = owner.hopNumber,
                )
            }
        }
        val plan = owner.ringPlan
        var placementIndex = 0
        for (ringIndex in plan.radii.indices) {
            val ringRadius = plan.radii[ringIndex]
            val ringHostCount = plan.hostCounts.getOrElse(ringIndex) { 0 }
            if (ringHostCount <= 0) continue
            for (position in 0 until ringHostCount) {
                val placement = placements.getOrNull(placementIndex) ?: break
                placementIndex++
                val angle = (-PI / 2.0 + 2.0 * PI * (position + 0.5) / ringHostCount)
                    .toFloat()
                placement.x = owner.x + cos(angle.toDouble()).toFloat() * ringRadius
                placement.y = owner.y + sin(angle.toDouble()).toFloat() * ringRadius
            }
        }
        placements.forEach { placement ->
            val id = "host-${placement.host.ip}"
            virtualNodes += LanTopologyNode(
                id = id,
                hostIp = placement.host.ip,
                label = placement.host.ip,
                subtitle = placement.host.role.shortLabel,
                role = placement.host.role,
                groupId = placement.groupId,
                x = placement.x,
                y = placement.y,
                parentNodeId = placement.ownerId,
                parentHopIndex = placement.parentHopIndex,
            )
            edges += LanTopologyEdge(placement.ownerId, id, placement.edgeKind)
        }

        val captionGroups = if (owner.isHop && owner.groups.size == 1) {
            emptyList()
        } else {
            owner.groups
        }
        captionGroups.forEachIndexed { groupIndex, ownerGroup ->
            // Shared-owner groups are spread around the ring.
            val angle = if (captionGroups.size == 1) {
                0.0
            } else {
                -PI / 2.0 + 2.0 * PI * groupIndex / captionGroups.size.toDouble()
            }
            val ringRadius = if (owner.ringPlan.outerRadius > 0f) {
                owner.ringPlan.outerRadius
            } else {
                TOPOLOGY_MIN_BRANCH_RADIUS + TOPOLOGY_CAPTION_GAP
            }
            val captionRadius = ringRadius + TOPOLOGY_CAPTION_GAP
            virtualGroupLabels += LanTopologyGroupLabel(
                groupId = ownerGroup.group.id,
                label = ownerGroup.group.label,
                x = owner.x + cos(angle).toFloat() * captionRadius,
                y = owner.y + sin(angle).toFloat() * captionRadius,
                parentNodeId = owner.id,
                parentHopIndex = owner.hopNumber,
                radius = ringRadius,
            )
        }
    }

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    fun includePoint(x: Float, y: Float, radius: Float) {
        minX = kotlin.math.min(minX, x - radius)
        minY = kotlin.math.min(minY, y - radius)
        maxX = kotlin.math.max(maxX, x + radius)
        maxY = kotlin.math.max(maxY, y + radius)
    }
    virtualNodes.forEach { node ->
        val extent = if (node.isPhone || node.isHop || node.isGateway) {
            node.ringRadius.coerceAtLeast(TOPOLOGY_MIN_BRANCH_RADIUS)
        } else {
            TOPOLOGY_MIN_BRANCH_RADIUS * 0.5f
        }
        includePoint(node.x, node.y, extent)
    }
    virtualGroupLabels.forEach { label ->
        includePoint(label.x, label.y, TOPOLOGY_MIN_BRANCH_RADIUS * 0.5f)
    }
    if (!minX.isFinite()) {
        includePoint(0f, 0f, TOPOLOGY_MIN_BRANCH_RADIUS)
    }

    val spanX = (maxX - minX) + TOPOLOGY_LAYOUT_PADDING
    val spanY = (maxY - minY) + TOPOLOGY_LAYOUT_PADDING
    val scale = TOPOLOGY_LAYOUT_FILL / kotlin.math.max(spanX, spanY).coerceAtLeast(0.1f)
    val centerX = (minX + maxX) / 2f
    val centerY = (minY + maxY) / 2f

    // The chain is constructed top-to-bottom in virtual space, then mirrored
    // so the phone sits at the bottom and route hops climb upward.
    val normalizedNodes = virtualNodes.map { node ->
        node.copy(
            x = (0.5f + (node.x - centerX) * scale).coerceIn(0.01f, 0.99f),
            y = (0.5f - (node.y - centerY) * scale).coerceIn(0.01f, 0.99f),
            ringRadius = node.ringRadius * scale,
        )
    }
    val normalizedGroupLabels = virtualGroupLabels.map { label ->
        label.copy(
            x = (0.5f + (label.x - centerX) * scale).coerceIn(0.01f, 0.99f),
            y = (0.5f - (label.y - centerY) * scale).coerceIn(0.01f, 0.99f),
            radius = label.radius * scale,
        )
    }

    return LanTopologyLayout(
        nodes = normalizedNodes,
        edges = edges,
        hiddenHostCount = 0,
        groupLabels = normalizedGroupLabels,
    )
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
                    put("subnet_group", host.subnetLabel)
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
