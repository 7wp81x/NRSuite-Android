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
fun parseLanPortList(input: String): List<Int>? {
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
)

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

/** Non-interactive subnet group caption drawn around a host cluster. */
data class LanTopologyGroupLabel(
    val groupId: String,
    val label: String,
    val x: Float,
    val y: Float,
)

data class LanTopologyLayout(
    val nodes: List<LanTopologyNode>,
    val edges: List<LanTopologyEdge>,
    val hiddenHostCount: Int = 0,
    val groupLabels: List<LanTopologyGroupLabel> = emptyList(),
)

/** Deterministic ring allocation that scales with host count. */
private fun ringSizesFor(hostCount: Int): IntArray {
    val ringCount = kotlin.math.ceil(hostCount / 15.0).toInt().coerceIn(1, 12)
    val ringSizes = IntArray(ringCount)
    var assigned = 0
    for (ring in 0 until ringCount) {
        val remainingRings = ringCount - ring
        val remainingHosts = hostCount - assigned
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
    return ringSizes
}

private fun placeGroupHosts(
    nodes: MutableList<LanTopologyNode>,
    edges: MutableList<LanTopologyEdge>,
    hosts: List<LanHostResult>,
    group: LanTargetGroup,
    centerX: Float,
    centerY: Float,
    maxRadiusX: Float,
    maxRadiusY: Float,
    parentId: String,
    edgeKind: LanTopologyEdgeKind,
    clampTop: Float = 0.04f,
    clampBottom: Float = 0.92f,
) {
    if (hosts.isEmpty()) return
    val ringSizes = ringSizesFor(hosts.size)
    val ringCount = ringSizes.size
    var hostIndex = 0
    for (ring in 0 until ringCount) {
        val ringHostCount = ringSizes[ring]
        if (ringHostCount <= 0) continue
        val progress = if (ringCount == 1) 1f else (ring + 1).toFloat() / ringCount.toFloat()
        val radiusX = maxRadiusX * (0.24f + 0.76f * progress)
        val radiusY = maxRadiusY * (0.24f + 0.76f * progress)
        for (position in 0 until ringHostCount) {
            val host = hosts[hostIndex++]
            val angle = -PI / 2.0 + (2.0 * PI * (position + 0.5) / ringHostCount)
            val x = (centerX + cos(angle) * radiusX).toFloat().coerceIn(0.03f, 0.97f)
            val y = (centerY + sin(angle) * radiusY).toFloat().coerceIn(clampTop, clampBottom)
            val id = "host-${host.ip}"
            nodes += LanTopologyNode(
                id = id,
                hostIp = host.ip,
                label = host.ip,
                subtitle = host.role.shortLabel,
                role = host.role,
                groupId = group.id,
                x = x,
                y = y,
            )
            edges += LanTopologyEdge(parentId, id, edgeKind)
        }
    }
}

/**
 * Deterministic logical topology.
 *
 * - Single local subnet: phone -> gateway -> hosts in nested rings.
 * - Multi-subnet manual scan: local ON_LINK hosts fold into the gateway; routed
 *   subnet clusters attach directly to the gateway.
 * - Route Discovery: the private hop chain is rendered as a vertical route
 *   spine with subnet clusters branching beside their source hop. Repeated hop
 *   IPs remain distinct nodes and are disambiguated by hop number.
 * - Subnet ancestry is rendered from declared target groups even when a host
 *   filter temporarily hides all hosts in a group.
 */
fun buildLanTopologyLayout(result: LanScanResult): LanTopologyLayout {
    val nodes = mutableListOf<LanTopologyNode>()
    val edges = mutableListOf<LanTopologyEdge>()
    val groupLabels = mutableListOf<LanTopologyGroupLabel>()
    val phoneId = "phone"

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

    val hierarchical = privateHops.isNotEmpty() ||
        declaredGroups.size > 1 ||
        declaredGroups.any { it.routeClass != LanRouteClass.ON_LINK }

    nodes += LanTopologyNode(
        id = phoneId,
        hostIp = "",
        label = result.phoneIp.ifBlank { "This phone" },
        subtitle = "Phone",
        role = LanHostRole.PHONE,
        isPhone = true,
        x = 0.5f,
        y = 0.96f,
    )

    if (!hierarchical) {
        val group = declaredGroups.first()
        val gatewayId = "gateway"
        val gatewayX = 0.5f
        val gatewayY = 0.46f
        if (hasGateway) {
            nodes += LanTopologyNode(
                id = gatewayId,
                hostIp = effectiveGatewayIp,
                label = effectiveGatewayIp.ifBlank { "Gateway" },
                subtitle = LanHostRole.GATEWAY.shortLabel,
                role = LanHostRole.GATEWAY,
                isGateway = true,
                x = gatewayX,
                y = gatewayY,
            )
            edges += LanTopologyEdge(phoneId, gatewayId, LanTopologyEdgeKind.INFRASTRUCTURE)
        }
        placeGroupHosts(
            nodes = nodes,
            edges = edges,
            hosts = otherHosts,
            group = group,
            centerX = gatewayX,
            centerY = if (hasGateway) gatewayY else 0.48f,
            maxRadiusX = 0.34f,
            maxRadiusY = 0.27f,
            parentId = if (hasGateway) gatewayId else phoneId,
            edgeKind = LanTopologyEdgeKind.LOCAL,
            clampBottom = 0.90f,
        )
        return LanTopologyLayout(
            nodes = nodes,
            edges = edges,
            hiddenHostCount = 0,
            groupLabels = groupLabels,
        )
    }

    val hopNodeByIp = HashMap<String, String>()
    val hopNodeByNumber = HashMap<Int, String>()
    val nodeById = HashMap<String, LanTopologyNode>()
    var gatewayNodeId = phoneId
    var gatewayX = 0.5f
    var gatewayY = 0.82f

    fun addHopNode(
        hop: LanRouteHop,
        x: Float,
        y: Float,
        firstIsGateway: Boolean,
    ): String {
        val id = "hop-${hop.hopNumber}"
        val repeated = hop.ip in repeatedHopIps
        val subtitle = when {
            firstIsGateway && repeated -> "Gateway · repeated IP"
            firstIsGateway -> "Gateway"
            repeated -> "Router hop · repeated IP"
            else -> "Router hop"
        }
        val node = LanTopologyNode(
            id = id,
            hostIp = hop.ip,
            label = hop.ip,
            subtitle = subtitle,
            role = if (firstIsGateway) LanHostRole.GATEWAY else LanHostRole.ROUTER,
            isGateway = firstIsGateway,
            isHop = true,
            hopNumber = hop.hopNumber,
            x = x,
            y = y,
        )
        nodes += node
        nodeById[id] = node
        hopNodeByNumber[hop.hopNumber] = id
        hopNodeByIp.putIfAbsent(hop.ip, id)
        return id
    }

    if (privateHops.isNotEmpty()) {
        val firstHop = privateHops.first()
        val firstIsGateway = firstHop.hopNumber == 1 ||
            firstHop.routeClass == LanRouteClass.ON_LINK ||
            firstHop.ip == effectiveGatewayIp
        val remainingHops = privateHops.drop(1)

        if (!firstIsGateway && hasGateway) {
            val gatewayId = "gateway"
            val node = LanTopologyNode(
                id = gatewayId,
                hostIp = effectiveGatewayIp,
                label = effectiveGatewayIp.ifBlank { "Gateway" },
                subtitle = LanHostRole.GATEWAY.shortLabel,
                role = LanHostRole.GATEWAY,
                isGateway = true,
                x = gatewayX,
                y = gatewayY,
            )
            nodes += node
            nodeById[gatewayId] = node
            edges += LanTopologyEdge(phoneId, gatewayId, LanTopologyEdgeKind.INFRASTRUCTURE)
            gatewayNodeId = gatewayId
        }

        var previousId = if (gatewayNodeId != phoneId) gatewayNodeId else phoneId
        if (firstIsGateway) {
            val firstId = addHopNode(firstHop, gatewayX, gatewayY, firstIsGateway = true)
            edges += LanTopologyEdge(
                phoneId,
                firstId,
                LanTopologyEdgeKind.LOCAL,
            )
            gatewayNodeId = firstId
            previousId = firstId
        } else {
            // Add the first hop as the start of the spine below the gateway.
            val spineStartY = if (remainingHops.isEmpty()) 0.64f else 0.68f
            val firstId = addHopNode(firstHop, 0.27f, spineStartY, firstIsGateway = false)
            edges += LanTopologyEdge(previousId, firstId, LanTopologyEdgeKind.ROUTED)
            previousId = firstId
        }

        val hopsForSpine = if (firstIsGateway) remainingHops else remainingHops
        val alreadyPlacedFirst = !firstIsGateway
        val spineHops = if (alreadyPlacedFirst) remainingHops else hopsForSpine
        val spineTop = if (alreadyPlacedFirst) 0.50f else 0.66f
        val spineBottom = 0.12f
        spineHops.forEachIndexed { index, hop ->
            val y = if (spineHops.size == 1) {
                spineTop
            } else {
                (spineTop - (spineTop - spineBottom) * index / (spineHops.size - 1).toFloat())
                    .coerceIn(0.10f, 0.72f)
            }
            val id = addHopNode(hop, 0.27f, y, firstIsGateway = false)
            edges += LanTopologyEdge(previousId, id, LanTopologyEdgeKind.ROUTED)
            previousId = id
        }
    } else if (hasGateway) {
        gatewayNodeId = "gateway"
        gatewayX = 0.5f
        gatewayY = 0.82f
        val node = LanTopologyNode(
            id = gatewayNodeId,
            hostIp = effectiveGatewayIp,
            label = effectiveGatewayIp.ifBlank { "Gateway" },
            subtitle = LanHostRole.GATEWAY.shortLabel,
            role = LanHostRole.GATEWAY,
            isGateway = true,
            x = gatewayX,
            y = gatewayY,
        )
        nodes += node
        nodeById[gatewayNodeId] = node
        edges += LanTopologyEdge(phoneId, gatewayNodeId, LanTopologyEdgeKind.INFRASTRUCTURE)
    }

    val localGroups = declaredGroups.filter { it.routeClass == LanRouteClass.ON_LINK }
    val routedGroups = declaredGroups.filter { it.routeClass != LanRouteClass.ON_LINK }

    localGroups.forEach { group ->
        val hasRoutedNeighbors = routedGroups.isNotEmpty() || privateHops.isNotEmpty()
        placeGroupHosts(
            nodes = nodes,
            edges = edges,
            hosts = hostsByGroup[group.id].orEmpty(),
            group = group,
            centerX = gatewayX,
            centerY = gatewayY,
            maxRadiusX = if (hasRoutedNeighbors) 0.16f else 0.34f,
            maxRadiusY = if (hasRoutedNeighbors) 0.055f else 0.24f,
            parentId = gatewayNodeId,
            edgeKind = LanTopologyEdgeKind.LOCAL,
            clampTop = if (hasRoutedNeighbors) 0.73f else 0.66f,
            clampBottom = 0.93f,
        )
    }

    if (routedGroups.isNotEmpty()) {
        if (privateHops.isNotEmpty()) {
            // Route-aware branch layout: hosts connect directly to their source
            // hop. The subnet is shown as a non-interactive group caption rather
            // than an extra graph node/edge.
            val groupLaneX = 0.78f
            val orderedGroups = routedGroups.sortedWith(
                compareBy<LanTargetGroup> { it.hopIndex ?: Int.MAX_VALUE }
                    .thenBy { it.label },
            )
            val count = orderedGroups.size
            orderedGroups.forEachIndexed { index, group ->
                val centerY = if (count == 1) {
                    0.50f
                } else {
                    (0.74f - 0.58f * index / (count - 1).toFloat()).coerceIn(0.16f, 0.74f)
                }
                val parentId = group.hopIndex?.let { hopNodeByNumber[it] }
                    ?: hopNodeByIp[group.viaHopIp]
                    ?: gatewayNodeId
                val radiusY = if (count >= 3) 0.065f else 0.08f
                groupLabels += LanTopologyGroupLabel(
                    groupId = group.id,
                    label = group.label,
                    x = groupLaneX,
                    y = (centerY - radiusY - 0.025f).coerceAtLeast(0.03f),
                )
                placeGroupHosts(
                    nodes = nodes,
                    edges = edges,
                    hosts = hostsByGroup[group.id].orEmpty(),
                    group = group,
                    centerX = groupLaneX,
                    centerY = centerY,
                    maxRadiusX = 0.15f,
                    maxRadiusY = radiusY,
                    parentId = parentId,
                    edgeKind = LanTopologyEdgeKind.ROUTED,
                    clampTop = 0.03f,
                    clampBottom = 0.91f,
                )
            }
        } else {
            // Manual multi-subnet layout: no route hops are known. Host groups
            // are arranged in a compact upper grid and connect directly to the
            // local gateway; the subnet caption preserves group identity.
            val columnCount = kotlin.math.ceil(kotlin.math.sqrt(routedGroups.size.toDouble())).toInt()
                .coerceAtLeast(1)
            val rowCount = kotlin.math.ceil(routedGroups.size.toDouble() / columnCount.toDouble()).toInt()
            routedGroups.forEachIndexed { index, group ->
                val column = index % columnCount
                val row = index / columnCount
                val centerX = if (columnCount == 1) {
                    0.5f
                } else {
                    (0.18f + 0.64f * column / (columnCount - 1).toFloat()).coerceIn(0.18f, 0.82f)
                }
                val centerY = if (rowCount == 1) {
                    0.38f
                } else {
                    (0.16f + 0.26f * row / (rowCount - 1).toFloat()).coerceIn(0.14f, 0.46f)
                }
                val radiusY = if (rowCount == 1) 0.14f else 0.075f
                groupLabels += LanTopologyGroupLabel(
                    groupId = group.id,
                    label = group.label,
                    x = centerX,
                    y = (centerY - radiusY - 0.025f).coerceAtLeast(0.03f),
                )
                placeGroupHosts(
                    nodes = nodes,
                    edges = edges,
                    hosts = hostsByGroup[group.id].orEmpty(),
                    group = group,
                    centerX = centerX,
                    centerY = centerY,
                    maxRadiusX = if (columnCount == 1) 0.28f else 0.11f,
                    maxRadiusY = radiusY,
                    parentId = gatewayNodeId,
                    edgeKind = LanTopologyEdgeKind.ROUTED,
                    clampTop = 0.03f,
                    clampBottom = 0.58f,
                )
            }
        }
    }

    if (fallbackHostList.isNotEmpty()) {
        placeGroupHosts(
            nodes = nodes,
            edges = edges,
            hosts = fallbackHostList,
            group = fallbackGroup,
            centerX = gatewayX,
            centerY = gatewayY,
            maxRadiusX = 0.16f,
            maxRadiusY = 0.055f,
            parentId = gatewayNodeId,
            edgeKind = LanTopologyEdgeKind.LOCAL,
            clampTop = 0.72f,
            clampBottom = 0.93f,
        )
    }

    return LanTopologyLayout(
        nodes = nodes,
        edges = edges,
        hiddenHostCount = 0,
        groupLabels = groupLabels,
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
