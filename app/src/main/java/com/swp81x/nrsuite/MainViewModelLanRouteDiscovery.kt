package com.swp81x.nrsuite

import android.net.ConnectivityManager
import android.util.Log
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_GATEWAY_FALLBACK_IP
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_HOP_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_MAX_HOPS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_MAX_SCAN_HOSTS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_CANCELLED
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_DESTINATION
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_MAX_HOPS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_NO_RESPONSE
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_PUBLIC_HOP
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_TIMEOUT
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_OVERALL_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LAN_ROUTE_PROBES_PER_HOP
import com.swp81x.nrsuite.core.lanscan.LanRouteClass
import com.swp81x.nrsuite.core.lanscan.LanRouteHop
import com.swp81x.nrsuite.core.lanscan.LanRouteTraceStatus
import com.swp81x.nrsuite.core.lanscan.NativeLanRouteScanner
import com.swp81x.nrsuite.core.lanscan.buildPrivateSubnetCandidates
import com.swp81x.nrsuite.core.lanscan.classifyRouteHop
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

internal fun MainViewModel.startLanRouteDiscoveryImpl() {
    if (lanRouteJob?.isActive == true || _lanRouteState.value.running) return
    if (_lanScanState.value.running) return
    val startedAtMs = System.currentTimeMillis()
    _lanRouteState.update {
        it.copy(
            running = true,
            status = LanRouteTraceStatus.RESOLVING,
            anchorLabel = "Google (google.com)",
            anchorIp = "",
            maxHops = it.maxHops.coerceIn(1, LAN_ROUTE_MAX_HOPS),
            currentHop = 0,
            hops = emptyList(),
            candidates = emptyList(),
            selectedCandidateIds = emptySet(),
            statusMessage = "Resolving Google (google.com)…",
            error = "",
            startedAtMs = startedAtMs,
            finishedAtMs = 0L,
        )
    }
    lanRouteJob = scope.launch {
        var finalError = ""
        try {
            val connectivity = app.getSystemService(ConnectivityManager::class.java)
            if (connectivity?.activeNetwork == null) {
                _lanRouteState.update {
                    it.copy(
                        running = false,
                        status = LanRouteTraceStatus.NETWORK_ERROR,
                        statusMessage = "No active network connection.",
                        error = "Connect to Wi-Fi or Ethernet before running route discovery.",
                        finishedAtMs = System.currentTimeMillis(),
                    )
                }
                return@launch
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
            val anchorLabel = if (resolved != null) {
                "Google (google.com)"
            } else {
                "Google fallback"
            }
            val targetIpText = formatIpv4(targetIp)
            _lanRouteState.update {
                it.copy(
                    anchorLabel = anchorLabel,
                    anchorIp = targetIpText,
                    status = LanRouteTraceStatus.RUNNING,
                    statusMessage = "Tracing route to $anchorLabel ($targetIpText)…",
                )
            }

            val session = NativeLanRouteScanner.open(
                targetIp = targetIp,
                maxHops = _lanRouteState.value.maxHops,
                probesPerHop = LAN_ROUTE_PROBES_PER_HOP,
                hopTimeoutMs = LAN_ROUTE_HOP_TIMEOUT_MS,
                overallTimeoutMs = LAN_ROUTE_OVERALL_TIMEOUT_MS,
                stopAtPublicHop = true,
            )
            if (session == null) {
                _lanRouteState.update {
                    it.copy(
                        running = false,
                        status = LanRouteTraceStatus.UNSUPPORTED,
                        statusMessage = "Route discovery is unavailable on this device.",
                        error = "The native UDP/TTL traceroute could not be started.",
                        finishedAtMs = System.currentTimeMillis(),
                    )
                }
                return@launch
            }
            lanRouteNativeSession = session
            Log.i(
                LAN_ROUTE_LOG_TAG,
                "Route discovery started anchor=$anchorLabel target=$targetIpText " +
                    "maxHops=${_lanRouteState.value.maxHops}",
            )

            val collected = linkedMapOf<Int, LanRouteHop>()
            while (currentCoroutineContext().isActive && !session.isDone()) {
                delay(100)
                session.poll().forEach { hop -> collected[hop.hopNumber] = hop }
                val currentHop = session.progress()
                _lanRouteState.update { state ->
                    state.copy(
                        currentHop = maxOf(state.currentHop, currentHop),
                        hops = collected.values.sortedBy { it.hopNumber },
                        statusMessage = if (currentHop > 0) {
                            "Tracing hop $currentHop of ${state.maxHops}…"
                        } else {
                            "Tracing route…"
                        },
                    )
                }
            }
            if (!currentCoroutineContext().isActive) {
                _lanRouteState.update {
                    it.copy(
                        running = false,
                        status = LanRouteTraceStatus.CANCELLED,
                        statusMessage = "Route discovery cancelled.",
                        finishedAtMs = System.currentTimeMillis(),
                    )
                }
                return@launch
            }

            session.poll().forEach { hop -> collected[hop.hopNumber] = hop }
            val nativeStatus = session.status()
            val localSubnet = _lanScanState.value.detectedSubnetCidr
            val classifiedHops = collected.values
                .map { classifyRouteHop(it, localSubnet) }
                .sortedBy { it.hopNumber }
            val candidates = buildPrivateSubnetCandidates(
                hops = classifiedHops,
                localSubnetCidr = localSubnet,
            )
            val anyResponse = classifiedHops.any { it.hasResponse }
            val anyGap = classifiedHops.any { !it.hasResponse }
            val traceStatus = when (nativeStatus) {
                LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED -> LanRouteTraceStatus.UNSUPPORTED
                LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR -> LanRouteTraceStatus.NETWORK_ERROR
                LAN_ROUTE_NATIVE_STATUS_CANCELLED -> LanRouteTraceStatus.CANCELLED
                LAN_ROUTE_NATIVE_STATUS_TIMEOUT -> LanRouteTraceStatus.PARTIAL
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
            val additionalPrivateCount = candidates.count { it.routeClass != LanRouteClass.ON_LINK }
            val statusMessage = when {
                !anyResponse -> "No hop responses. ICMP may be filtered on this network."
                additionalPrivateCount > 0 -> "Found $additionalPrivateCount additional private subnet " +
                    "candidate${if (additionalPrivateCount == 1) "" else "s"} along the route."
                candidates.isNotEmpty() ->
                    "Only the local gateway subnet responded; no additional private subnets were discovered."
                else -> "No additional private subnets discovered."
            }
            if (nativeStatus == LAN_ROUTE_NATIVE_STATUS_UNSUPPORTED) {
                finalError = "This device or network did not expose UDP/TTL route errors."
            } else if (nativeStatus == LAN_ROUTE_NATIVE_STATUS_SOCKET_ERROR) {
                finalError = "The route discovery socket could not reach the anchor."
            }
            Log.i(
                LAN_ROUTE_LOG_TAG,
                "Route discovery finished status=$nativeStatus hops=${classifiedHops.size} " +
                    "candidates=${candidates.size}",
            )
            _lanRouteState.update {
                it.copy(
                    running = false,
                    status = traceStatus,
                    currentHop = classifiedHops.lastOrNull()?.hopNumber ?: it.currentHop,
                    hops = classifiedHops,
                    candidates = candidates,
                    selectedCandidateIds = candidates.map { candidate -> candidate.id }.toSet(),
                    statusMessage = statusMessage,
                    error = finalError,
                    finishedAtMs = System.currentTimeMillis(),
                )
            }
        } catch (_: CancellationException) {
            _lanRouteState.update {
                it.copy(
                    running = false,
                    status = LanRouteTraceStatus.CANCELLED,
                    statusMessage = "Route discovery cancelled.",
                    finishedAtMs = System.currentTimeMillis(),
                )
            }
        } catch (error: Throwable) {
            Log.e(LAN_ROUTE_LOG_TAG, "Route discovery failed", error)
            _lanRouteState.update {
                it.copy(
                    running = false,
                    status = LanRouteTraceStatus.NETWORK_ERROR,
                    statusMessage = "Route discovery failed.",
                    error = error.message ?: error.javaClass.simpleName,
                    finishedAtMs = System.currentTimeMillis(),
                )
            }
        } finally {
            lanRouteNativeSession?.let { runCatching { it.close() } }
            lanRouteNativeSession = null
            lanRouteJob = null
        }
    }
}

internal fun MainViewModel.cancelLanRouteDiscoveryImpl() {
    if (!_lanRouteState.value.running) return
    lanRouteNativeSession?.cancel()
    _lanRouteState.update {
        it.copy(statusMessage = "Stopping route discovery…")
    }
    lanRouteJob?.cancel()
}

internal fun MainViewModel.toggleLanRouteCandidateImpl(
    id: String,
    selected: Boolean,
) {
    _lanRouteState.update { state ->
        if (state.candidates.none { it.id == id }) return@update state
        val updated = if (selected) {
            state.selectedCandidateIds + id
        } else {
            state.selectedCandidateIds - id
        }
        state.copy(
            selectedCandidateIds = updated,
            error = "",
        )
    }
}

/**
 * Starts the normal TCP connect scan against the selected private route
 * candidates. Each candidate is a bounded /24; the total is capped well below
 * the general scanner limit.
 */
internal fun MainViewModel.scanSelectedLanRouteSubnetsImpl(): Boolean {
    if (_lanScanState.value.running) return false
    val routeState = _lanRouteState.value
    val selected = routeState.candidates.filter { it.id in routeState.selectedCandidateIds }
    if (selected.isEmpty()) {
        _lanRouteState.update { it.copy(error = "Select at least one discovered subnet to scan.") }
        return false
    }
    val totalHosts = selected.sumOf { it.hostEstimate }
    if (totalHosts > LAN_ROUTE_MAX_SCAN_HOSTS) {
        _lanRouteState.update {
            it.copy(
                error = "Selected subnets contain about $totalHosts hosts; the route-scan cap is " +
                    "$LAN_ROUTE_MAX_SCAN_HOSTS. Select fewer subnets.",
            )
        }
        return false
    }
    val targetExpression = selected.joinToString(", ") { it.cidr }
    _lanScanState.update {
        it.copy(
            subnetCidr = targetExpression,
            error = "",
            networkNotice = "",
        )
    }
    _lanRouteState.update { it.copy(error = "") }
    startLanScanImpl()
    val started = _lanScanState.value.running
    if (!started) {
        val failure = _lanScanState.value.error.ifBlank {
            "Could not start a scan with the current Target Scan profile."
        }
        _lanRouteState.update { it.copy(error = failure) }
    }
    return started
}
