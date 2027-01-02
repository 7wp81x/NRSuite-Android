package com.swp81x.nrsuite

import android.net.ConnectivityManager
import android.util.Log
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_AUTO_MAX_SUBNETS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_DEFAULT_MAX_HOPS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_GATEWAY_FALLBACK_IP
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_HOP_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_MAX_SCAN_HOSTS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_CANCELLED
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_DESTINATION
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_MAX_HOPS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_NO_RESPONSE
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_PUBLIC_HOP
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_TIMEOUT
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_UNREACHABLE
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_OVERALL_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_PROBES_PER_HOP
import com.swp81x.nrsuite.core.lanscan.LanDiscoveredSubnet
import com.swp81x.nrsuite.core.lanscan.LanHostPortScanState
import com.swp81x.nrsuite.core.lanscan.LanRouteClass
import com.swp81x.nrsuite.core.lanscan.LanRouteHop
import com.swp81x.nrsuite.core.lanscan.LanRouteTraceStatus
import com.swp81x.nrsuite.core.lanscan.LanScanMode
import com.swp81x.nrsuite.core.lanscan.LanScanPlan
import com.swp81x.nrsuite.core.lanscan.NativeLanRouteScanner
import com.swp81x.nrsuite.core.lanscan.NativeLanRouteSession
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.buildPrivateSubnetCandidates
import com.swp81x.nrsuite.core.lanscan.classifyRouteHop
import com.swp81x.nrsuite.core.lanscan.collapseConsecutiveDuplicateRouteHops
import com.swp81x.nrsuite.core.lanscan.formatIpv4
import com.swp81x.nrsuite.core.lanscan.parseIpv4
import java.net.Inet4Address
import java.net.InetAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LAN_ROUTE_LOG_TAG = "NRSuiteLan"

/**
 * Route Discovery mode runs inside the normal scan owner. It resolves the
 * Google anchor, traces the private hop chain, derives bounded /24 candidates,
 * and then immediately runs the configured TCP connect scan against them.
 */
internal fun MainViewModel.startLanRouteDiscoveryScanImpl() {
    if (lanScanJob?.isActive == true || _lanScanState.value.running) return
    if (_lanScanState.value.hostPortScan.isActive) {
        _toastMessage.value = "Stop the active host port scan before starting route discovery."
        return
    }
    if (_lanScanState.value.hostPing.running) {
        _toastMessage.value = "Wait for the active ping to finish before starting route discovery."
        return
    }
    val state = _lanScanState.value

    // Fail fast on invalid port/profile settings before sending route probes.
    val validation = buildLanScanPlan(
        subnetCidr = "127.0.0.1",
        profile = state.profile,
        customPortsInput = state.customPortsInput,
        timeoutMs = state.timeoutMs,
        discoveryFirst = state.discoveryFirst,
        localSubnetCidr = state.detectedSubnetCidr,
        networkAvailable = state.phoneIp.isNotBlank(),
        onlyHostsWithOpenPorts = state.onlyHostsWithOpenPorts,
        requireOpenPortsEnabled = state.requireOpenPortsEnabled,
        requiredPortsInput = state.requiredPortsInput,
    )
    if (validation.plan == null) {
        _lanScanState.update {
            it.copy(
                running = false,
                stopping = false,
                error = validation.error,
                statusMessage = "",
                routeStatus = LanRouteTraceStatus.IDLE,
            )
        }
        return
    }

    val startedAtMs = System.currentTimeMillis()
    _lanScanState.update {
        it.copy(
            running = true,
            stopping = false,
            scanMode = LanScanMode.ROUTE_DISCOVERY,
            totalHosts = 0,
            totalProbes = 0,
            completedProbes = 0,
            hiddenHostCount = 0,
            hosts = emptyList(),
            targetGroups = emptyList(),
            routeHops = emptyList(),
            routeStatus = LanRouteTraceStatus.RESOLVING,
            startedAtMs = startedAtMs,
            finishedAtMs = 0L,
            cancelled = false,
            error = "",
            activeResult = null,
            hostPortScan = LanHostPortScanState(),
            hostPing = com.swp81x.nrsuite.core.lanscan.LanHostPingState(),
            statusMessage = "Resolving Google (google.com)…",
        )
    }
    lanScanJob = scope.launch {
        executeRouteDiscoveryScanImpl(startedAtMs)
    }
}

private suspend fun MainViewModel.executeRouteDiscoveryScanImpl(startedAtMs: Long) {
    var session: NativeLanRouteSession? = null
    val collected = linkedMapOf<Int, LanRouteHop>()
    try {
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        if (connectivity?.activeNetwork == null) {
            _lanScanState.update {
                it.copy(
                    running = false,
                    stopping = false,
                    routeStatus = LanRouteTraceStatus.NETWORK_ERROR,
                    statusMessage = "No active network connection.",
                    error = "Connect to Wi-Fi or Ethernet before running route discovery.",
                    finishedAtMs = System.currentTimeMillis(),
                )
            }
            return
        }

        val resolved = withTimeoutOrNull(3_000L) {
            withContext(Dispatchers.IO) {
                runCatching {
                    InetAddress.getAllByName("google.com")
                        .filterIsInstance<Inet4Address>()
                        .firstOrNull()
                        ?.address
                        ?.let { bytes ->
                            if (bytes.size != 4) return@runCatching null
                            ((bytes[0].toInt() and 0xFF) shl 24) or
                                ((bytes[1].toInt() and 0xFF) shl 16) or
                                ((bytes[2].toInt() and 0xFF) shl 8) or
                                (bytes[3].toInt() and 0xFF)
                        }
                }.getOrNull()
            }
        }
        val fallbackIp = parseIpv4(LAN_ROUTE_GATEWAY_FALLBACK_IP)!!
        val targetIp = resolved ?: fallbackIp
        val anchorLabel = if (resolved != null) "Google (google.com)" else "Google fallback"
        val targetIpText = formatIpv4(targetIp)
        _lanScanState.update {
            it.copy(
                routeStatus = LanRouteTraceStatus.RUNNING,
                statusMessage = "Tracing route to $anchorLabel ($targetIpText)… hop 0/$LAN_ROUTE_DEFAULT_MAX_HOPS",
            )
        }

        session = NativeLanRouteScanner.open(
            targetIp = targetIp,
            maxHops = LAN_ROUTE_DEFAULT_MAX_HOPS,
            probesPerHop = LAN_ROUTE_PROBES_PER_HOP,
            hopTimeoutMs = LAN_ROUTE_HOP_TIMEOUT_MS,
            overallTimeoutMs = LAN_ROUTE_OVERALL_TIMEOUT_MS,
            stopAtPublicHop = true,
        )
        if (session == null) {
            val fallbackPlan = prepareRouteFallbackScan(
                localSubnet = _lanScanState.value.detectedSubnetCidr,
                classifiedHops = emptyList(),
                traceStatus = LanRouteTraceStatus.UNSUPPORTED,
                reason = "Route discovery is unavailable on this device.",
                originalError = "The native UDP/TTL traceroute could not be started.",
            )
            if (fallbackPlan != null) {
                executeLanScanImpl(fallbackPlan, startedAtMs)
            }
            return
        }
        lanRouteNativeSession = session
        Log.i(
            LAN_ROUTE_LOG_TAG,
            "Route discovery started anchor=$anchorLabel target=$targetIpText " +
                "maxHops=$LAN_ROUTE_DEFAULT_MAX_HOPS",
        )

        while (currentCoroutineContext().isActive && !session.isDone()) {
            delay(100)
            session.poll().forEach { hop -> collected[hop.hopNumber] = hop }
            val currentHop = session.progress().coerceIn(0, LAN_ROUTE_DEFAULT_MAX_HOPS)
            _lanScanState.update { state ->
                state.copy(
                    routeHops = collapseConsecutiveDuplicateRouteHops(
                        collected.values.sortedBy { it.hopNumber },
                    ),
                    statusMessage = "Tracing route to $anchorLabel ($targetIpText)… " +
                        "hop $currentHop/$LAN_ROUTE_DEFAULT_MAX_HOPS",
                )
            }
        }
        if (!currentCoroutineContext().isActive) {
            _lanScanState.update {
                it.copy(
                    running = false,
                    stopping = false,
                    routeStatus = LanRouteTraceStatus.CANCELLED,
                    statusMessage = "Route discovery cancelled.",
                    finishedAtMs = System.currentTimeMillis(),
                )
            }
            return
        }

        session.poll().forEach { hop -> collected[hop.hopNumber] = hop }
        val nativeStatus = session.status()
        val localSubnet = _lanScanState.value.detectedSubnetCidr
        val rawHops = collected.values.sortedBy { it.hopNumber }
        val normalizedHops = collapseConsecutiveDuplicateRouteHops(rawHops)
        val classifiedHops = normalizedHops
            .map { classifyRouteHop(it, localSubnet) }
            .sortedBy { it.hopNumber }
        val allCandidates = buildPrivateSubnetCandidates(
            hops = classifiedHops,
            localSubnetCidr = localSubnet,
        )
        val selectedCandidates = selectRouteCandidatesForScan(allCandidates)
        val anyResponse = classifiedHops.any { it.hasResponse }
        val anyGap = classifiedHops.any { !it.hasResponse }
        val traceStatus = when (nativeStatus) {
            LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED -> LanRouteTraceStatus.UNSUPPORTED
            LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR -> LanRouteTraceStatus.NETWORK_ERROR
            LAN_ROUTE_NATIVE_STATUS_CANCELLED -> LanRouteTraceStatus.CANCELLED
            LAN_ROUTE_NATIVE_STATUS_TIMEOUT -> LanRouteTraceStatus.PARTIAL
            LAN_ROUTE_NATIVE_STATUS_UNREACHABLE -> LanRouteTraceStatus.PARTIAL
            else -> when {
                !anyResponse -> LanRouteTraceStatus.NO_RESPONSE
                nativeStatus == LAN_ROUTE_NATIVE_STATUS_MAX_HOPS -> LanRouteTraceStatus.MAX_HOPS
                nativeStatus == LAN_ROUTE_NATIVE_STATUS_PUBLIC_HOP ->
                    if (anyGap) LanRouteTraceStatus.PARTIAL else LanRouteTraceStatus.COMPLETE
                nativeStatus == LAN_ROUTE_NATIVE_STATUS_DESTINATION ->
                    if (anyGap) LanRouteTraceStatus.PARTIAL else LanRouteTraceStatus.COMPLETE
                nativeStatus == LAN_ROUTE_NATIVE_STATUS_NO_RESPONSE || anyGap -> LanRouteTraceStatus.PARTIAL
                else -> LanRouteTraceStatus.COMPLETE
            }
        }
        val additionalCount = allCandidates.count { it.routeClass != LanRouteClass.ON_LINK }
        Log.i(
            LAN_ROUTE_LOG_TAG,
            "Route hops: " + classifiedHops.joinToString(" | ") { hop ->
                "#${hop.hopNumber}:${hop.ip.ifBlank { "*" }}:${hop.routeClass.name}"
            },
        )
        Log.i(
            LAN_ROUTE_LOG_TAG,
            "Route discovery finished status=$nativeStatus rawHops=${rawHops.size} " +
                "hops=${classifiedHops.size} " +
                "privateCandidates=${allCandidates.size} selected=${selectedCandidates.size} " +
                "additionalPrivate=$additionalCount",
        )

        suspend fun runLocalFallbackOrFail(
            status: LanRouteTraceStatus,
            reason: String,
            error: String,
        ) {
            val fallbackPlan = prepareRouteFallbackScan(
                localSubnet = localSubnet,
                classifiedHops = classifiedHops,
                traceStatus = status,
                reason = reason,
                originalError = error,
            )
            if (fallbackPlan == null) return
            val activeSession = session
            lanRouteNativeSession = null
            if (activeSession != null) runCatching { activeSession.close() }
            session = null
            executeLanScanImpl(fallbackPlan, startedAtMs)
        }

        if (nativeStatus == LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED) {
            runLocalFallbackOrFail(
                status = traceStatus,
                reason = "Route discovery is not supported on this device/network.",
                error = "This device or network did not expose UDP/TTL route errors.",
            )
            return
        }
        if (nativeStatus == LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR) {
            runLocalFallbackOrFail(
                status = traceStatus,
                reason = "Route discovery could not reach the Google anchor.",
                error = "The route discovery socket could not reach the anchor.",
            )
            return
        }
        if (!anyResponse) {
            runLocalFallbackOrFail(
                status = LanRouteTraceStatus.NO_RESPONSE,
                reason = "No route hop responses; ICMP may be filtered on this network.",
                error = "No route hops responded; TCP scan was not started.",
            )
            return
        }
        if (selectedCandidates.isEmpty()) {
            runLocalFallbackOrFail(
                status = traceStatus,
                reason = "No private subnet candidates were discovered.",
                error = "Route discovery found no scannable private /24 subnets.",
            )
            return
        }

        val routeStatusMessage = if (additionalCount > 0) {
            "Found $additionalCount additional private subnet candidate" +
                "${if (additionalCount == 1) "" else "s"}; starting TCP scan…"
        } else {
            "Only the local gateway subnet was discovered; starting local TCP scan…"
        }
        _lanScanState.update {
            it.copy(
                routeHops = classifiedHops,
                routeStatus = traceStatus,
                statusMessage = routeStatusMessage,
            )
        }

        val selectedTargets = selectedCandidates.joinToString(", ") { it.cidr }
        val planResult = buildLanScanPlan(
            subnetCidr = selectedTargets,
            profile = _lanScanState.value.profile,
            customPortsInput = _lanScanState.value.customPortsInput,
            timeoutMs = _lanScanState.value.timeoutMs,
            discoveryFirst = _lanScanState.value.discoveryFirst,
            localSubnetCidr = localSubnet,
            networkAvailable = _lanScanState.value.phoneIp.isNotBlank(),
            onlyHostsWithOpenPorts = _lanScanState.value.onlyHostsWithOpenPorts,
            requireOpenPortsEnabled = _lanScanState.value.requireOpenPortsEnabled,
            requiredPortsInput = _lanScanState.value.requiredPortsInput,
        )
        var plan = planResult.plan
        if (plan == null) {
            finalizeRouteFailure(
                traceStatus = traceStatus,
                hops = classifiedHops,
                statusMessage = "Route subnets were found, but the scan setup is invalid.",
                error = planResult.error,
            )
            return
        }
        val phoneIpInt = parseIpv4(_lanScanState.value.phoneIp)
        val scanHosts = if (phoneIpInt != null) {
            plan.hosts.filterNot { it == phoneIpInt }
        } else {
            plan.hosts
        }
        if (scanHosts.isEmpty()) {
            finalizeRouteFailure(
                traceStatus = traceStatus,
                hops = classifiedHops,
                statusMessage = "Discovered route subnets only contain this phone.",
                error = "No scannable hosts remain after excluding the phone IP.",
            )
            return
        }
        plan = attachRouteMetadata(
            plan = plan.copy(hosts = scanHosts),
            candidates = selectedCandidates,
            hops = classifiedHops,
        )
        val initialProbes = if (plan.discoveryFirst) plan.discoveryProbes else plan.totalProbes
        _lanScanState.update {
            it.copy(
                running = true,
                stopping = false,
                totalHosts = plan.hosts.size,
                totalProbes = initialProbes,
                completedProbes = 0,
                hosts = emptyList(),
                targetGroups = plan.targetGroups,
                routeHops = classifiedHops,
                routeStatus = traceStatus,
                statusMessage = "Starting TCP scan on ${plan.targetSummary}…",
            )
        }
        val activeSession = session
        lanRouteNativeSession = null
        if (activeSession != null) runCatching { activeSession.close() }
        session = null
        executeLanScanImpl(plan, startedAtMs)
    } catch (_: CancellationException) {
        _lanScanState.update {
            it.copy(
                running = false,
                stopping = false,
                routeStatus = LanRouteTraceStatus.CANCELLED,
                routeHops = collapseConsecutiveDuplicateRouteHops(
                    collected.values.sortedBy { hop -> hop.hopNumber },
                ),
                statusMessage = "Route discovery cancelled.",
                finishedAtMs = System.currentTimeMillis(),
            )
        }
    } catch (error: Throwable) {
        Log.e(LAN_ROUTE_LOG_TAG, "Route discovery failed", error)
        _lanScanState.update {
            it.copy(
                running = false,
                stopping = false,
                routeStatus = LanRouteTraceStatus.NETWORK_ERROR,
                routeHops = collapseConsecutiveDuplicateRouteHops(
                    collected.values.sortedBy { hop -> hop.hopNumber },
                ),
                statusMessage = "Route discovery failed.",
                error = error.message ?: error.javaClass.simpleName,
                finishedAtMs = System.currentTimeMillis(),
            )
        }
    } finally {
        runCatching { session?.close() }
        if (lanRouteNativeSession === session) {
            lanRouteNativeSession = null
        }
        if (_lanScanState.value.routeStatus == LanRouteTraceStatus.RESOLVING ||
            _lanScanState.value.routeStatus == LanRouteTraceStatus.RUNNING
        ) {
            _lanScanState.update { it.copy(statusMessage = it.statusMessage.ifBlank { "Route discovery stopped." }) }
        }
        if (!_lanScanState.value.running) {
            lanScanJob = null
        }
    }
}

/**
 * Builds a local-subnet fallback plan when route discovery cannot provide
 * usable hop/subnet data. This keeps Route Discovery safe as the default mode
 * on networks where ICMP/UDP route errors are filtered.
 */
private suspend fun MainViewModel.prepareRouteFallbackScan(
    localSubnet: String,
    classifiedHops: List<LanRouteHop>,
    traceStatus: LanRouteTraceStatus,
    reason: String,
    originalError: String,
): LanScanPlan? {
    val state = _lanScanState.value
    val fallbackSubnet = localSubnet.ifBlank { state.detectedSubnetCidr }
    if (fallbackSubnet.isBlank()) {
        finalizeRouteFailure(
            traceStatus = traceStatus,
            hops = classifiedHops,
            statusMessage = "$reason No local subnet was detected for fallback.",
            error = originalError,
        )
        return null
    }
    val planResult = buildLanScanPlan(
        subnetCidr = fallbackSubnet,
        profile = state.profile,
        customPortsInput = state.customPortsInput,
        timeoutMs = state.timeoutMs,
        discoveryFirst = state.discoveryFirst,
        localSubnetCidr = fallbackSubnet,
        networkAvailable = state.phoneIp.isNotBlank(),
        onlyHostsWithOpenPorts = state.onlyHostsWithOpenPorts,
        requireOpenPortsEnabled = state.requireOpenPortsEnabled,
        requiredPortsInput = state.requiredPortsInput,
    )
    var plan = planResult.plan
    if (plan == null) {
        finalizeRouteFailure(
            traceStatus = traceStatus,
            hops = classifiedHops,
            statusMessage = "$reason Local-subnet fallback could not start.",
            error = planResult.error,
        )
        return null
    }
    val phoneIpInt = parseIpv4(state.phoneIp)
    val scanHosts = if (phoneIpInt != null) {
        plan.hosts.filterNot { it == phoneIpInt }
    } else {
        plan.hosts
    }
    if (scanHosts.isEmpty()) {
        finalizeRouteFailure(
            traceStatus = traceStatus,
            hops = classifiedHops,
            statusMessage = "$reason The detected local subnet contains only this phone.",
            error = "No scannable hosts remain in the detected local subnet.",
        )
        return null
    }
    plan = plan.copy(hosts = scanHosts, routeHops = classifiedHops)
    val initialProbes = if (plan.discoveryFirst) plan.discoveryProbes else plan.totalProbes
    _lanScanState.update {
        it.copy(
            running = true,
            stopping = false,
            totalHosts = plan.hosts.size,
            totalProbes = initialProbes,
            completedProbes = 0,
            hiddenHostCount = 0,
            hosts = emptyList(),
            targetGroups = plan.targetGroups,
            routeHops = classifiedHops,
            routeStatus = traceStatus,
            statusMessage = "$reason Falling back to local subnet $fallbackSubnet…",
            finishedAtMs = 0L,
            cancelled = false,
            error = "",
            activeResult = null,
        )
    }
    return plan
}

private fun MainViewModel.finalizeRouteFailure(
    traceStatus: LanRouteTraceStatus,
    hops: List<LanRouteHop>,
    statusMessage: String,
    error: String,
) {
    _lanScanState.update {
        it.copy(
            running = false,
            stopping = false,
            routeStatus = traceStatus,
            routeHops = hops,
            statusMessage = statusMessage,
            error = error,
            finishedAtMs = System.currentTimeMillis(),
        )
    }
}

internal fun selectRouteCandidatesForScan(
    candidates: List<LanDiscoveredSubnet>,
): List<LanDiscoveredSubnet> {
    val selected = mutableListOf<LanDiscoveredSubnet>()
    var totalHosts = 0
    for (candidate in candidates) {
        if (selected.size >= LAN_ROUTE_AUTO_MAX_SUBNETS) break
        if (totalHosts + candidate.hostEstimate > LAN_ROUTE_MAX_SCAN_HOSTS) break
        selected += candidate
        totalHosts += candidate.hostEstimate
    }
    return selected
}

private fun attachRouteMetadata(
    plan: LanScanPlan,
    candidates: List<LanDiscoveredSubnet>,
    hops: List<LanRouteHop>,
): LanScanPlan {
    val candidateByCidr = candidates.associateBy { it.cidr }
    val groups = plan.targetGroups.map { group ->
        val candidate = candidateByCidr[group.subnetCidr]
            ?: candidates.firstOrNull { it.cidr == group.subnetCidr }
        val matchingHop = candidate?.let { selected ->
            selected.hopNumber?.let { hopNumber ->
                hops.firstOrNull { hop -> hop.hopNumber == hopNumber }
            } ?: hops.firstOrNull { hop -> hop.ip == selected.hopIp }
        }
        group.copy(
            viaHopIp = candidate?.hopIp.orEmpty(),
            hopIndex = candidate?.hopNumber ?: matchingHop?.hopNumber,
        )
    }
    return plan.copy(
        targetGroups = groups,
        routeHops = hops,
    )
}
