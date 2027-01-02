package com.swp81x.nrsuite

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.swp81x.nrsuite.core.lanscan.LAN_PING_FALLBACK_PORTS
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MAX_HOSTS
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MAX_PROBES
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MAX_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MIN_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LanExportFormat
import com.swp81x.nrsuite.core.lanscan.LanHostAggregate
import com.swp81x.nrsuite.core.lanscan.LanHostPingState
import com.swp81x.nrsuite.core.lanscan.LanHostPortScanPlan
import com.swp81x.nrsuite.core.lanscan.LanHostPortScanState
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanIpv4Subnet
import com.swp81x.nrsuite.core.lanscan.LanProbeStatus
import com.swp81x.nrsuite.core.lanscan.LanScanPlan
import com.swp81x.nrsuite.core.lanscan.LanScanMode
import com.swp81x.nrsuite.core.lanscan.LanScanProfile
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.LanScanUiState
import com.swp81x.nrsuite.core.lanscan.NativeLanScanner
import com.swp81x.nrsuite.core.lanscan.buildLanHostPortScanPlan
import com.swp81x.nrsuite.core.lanscan.buildLanHostResults
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.exportLanScanCsv
import com.swp81x.nrsuite.core.lanscan.exportLanScanJson
import com.swp81x.nrsuite.core.lanscan.filterLanHostsByOpenPortRule
import com.swp81x.nrsuite.core.lanscan.formatIpv4
import com.swp81x.nrsuite.core.lanscan.mergeLanHostPingLatency
import com.swp81x.nrsuite.core.lanscan.mergeLanHostPortScanResults
import com.swp81x.nrsuite.core.lanscan.parseIpv4
import com.swp81x.nrsuite.core.lanscan.scanLanWithKotlinFallback
import java.net.Inet4Address
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LAN_SCAN_LOG_TAG = "NRSuiteLan"

private val UnsignedIpv4IntComparator = Comparator<Int> { first, second ->
    (first.toLong() and 0xFFFF_FFFFL).compareTo(second.toLong() and 0xFFFF_FFFFL)
}

internal fun hasLanScanConfigChanged(
    state: LanScanUiState,
    subnetCidr: String? = null,
    profile: LanScanProfile? = null,
    customPortsInput: String? = null,
    timeoutMs: Int? = null,
    discoveryFirst: Boolean? = null,
    onlyHostsWithOpenPorts: Boolean? = null,
    requireOpenPortsEnabled: Boolean? = null,
    requiredPortsInput: String? = null,
): Boolean = (
    (subnetCidr != null && subnetCidr != state.subnetCidr) ||
        (profile != null && profile != state.profile) ||
        (customPortsInput != null && customPortsInput != state.customPortsInput) ||
        (timeoutMs != null &&
            timeoutMs.coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS) != state.timeoutMs) ||
        (discoveryFirst != null && discoveryFirst != state.discoveryFirst) ||
        (onlyHostsWithOpenPorts != null &&
            onlyHostsWithOpenPorts != state.onlyHostsWithOpenPorts) ||
        (requireOpenPortsEnabled != null &&
            requireOpenPortsEnabled != state.requireOpenPortsEnabled) ||
        (requiredPortsInput != null && requiredPortsInput != state.requiredPortsInput)
    )

internal fun MainViewModel.loadLanScanHistoryImpl() {
    val history = runCatching { lanScanHistoryStore.load() }.getOrDefault(emptyList())
    _lanScanState.update { it.copy(history = history) }
}

internal fun MainViewModel.clearLanScanHistoryImpl() {
    runCatching { lanScanHistoryStore.clear() }
        .onFailure { Log.e(LAN_SCAN_LOG_TAG, "Failed to clear scan history", it) }
    _lanScanState.update {
        it.copy(
            history = emptyList(),
            statusMessage = if (it.running) it.statusMessage else "Recent scan history cleared.",
        )
    }
}

internal fun MainViewModel.clearLanScanResultImpl() {
    if (_lanScanState.value.running) return
    lanHostPortScanNativeSession?.cancel()
    lanHostPortScanJob?.cancel()
    lanHostPortScanJob = null
    lanHostPortScanGeneration += 1L
    lanHostPingNativeSession?.cancel()
    lanHostPingJob?.cancel()
    lanHostPingJob = null
    lanHostPingGeneration += 1L
    _lanScanState.update {
        it.copy(
            stopping = false,
            totalHosts = 0,
            totalProbes = 0,
            completedProbes = 0,
            hiddenHostCount = 0,
            hosts = emptyList(),
            targetGroups = emptyList(),
            routeHops = emptyList(),
            routeStatus = com.swp81x.nrsuite.core.lanscan.LanRouteTraceStatus.IDLE,
            startedAtMs = 0L,
            finishedAtMs = 0L,
            cancelled = false,
            error = "",
            activeResult = null,
            hostPortScan = LanHostPortScanState(),
            hostPing = LanHostPingState(),
            statusMessage = "",
        )
    }
}

internal fun MainViewModel.updateLanScanConfigImpl(
    subnetCidr: String? = null,
    profile: LanScanProfile? = null,
    customPortsInput: String? = null,
    timeoutMs: Int? = null,
    discoveryFirst: Boolean? = null,
    onlyHostsWithOpenPorts: Boolean? = null,
    requireOpenPortsEnabled: Boolean? = null,
    requiredPortsInput: String? = null,
    scanMode: LanScanMode? = null,
) {
    val current = _lanScanState.value
    if (current.hostPortScan.isActive) {
        _toastMessage.value = "Stop the active host port scan before changing scan setup."
        return
    }
    if (current.hostPing.running) {
        _toastMessage.value = "Wait for the active ping to finish before changing scan setup."
        return
    }
    _lanScanState.update { state ->
        if (state.running) return@update state
        val configChanged = hasLanScanConfigChanged(
            state = state,
            subnetCidr = subnetCidr,
            profile = profile,
            customPortsInput = customPortsInput,
            timeoutMs = timeoutMs,
            discoveryFirst = discoveryFirst,
            onlyHostsWithOpenPorts = onlyHostsWithOpenPorts,
            requireOpenPortsEnabled = requireOpenPortsEnabled,
            requiredPortsInput = requiredPortsInput,
        )
        var next = state.copy(
            subnetCidr = subnetCidr ?: state.subnetCidr,
            profile = profile ?: state.profile,
            customPortsInput = customPortsInput ?: state.customPortsInput,
            timeoutMs = (timeoutMs ?: state.timeoutMs)
                .coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS),
            discoveryFirst = discoveryFirst ?: state.discoveryFirst,
            onlyHostsWithOpenPorts = onlyHostsWithOpenPorts ?: state.onlyHostsWithOpenPorts,
            requireOpenPortsEnabled = requireOpenPortsEnabled ?: state.requireOpenPortsEnabled,
            requiredPortsInput = requiredPortsInput ?: state.requiredPortsInput,
            scanMode = scanMode ?: state.scanMode,
            error = "",
        )
        val hasDisplayedResult = state.activeResult != null ||
            state.hosts.isNotEmpty() ||
            state.routeHops.isNotEmpty() ||
            state.targetGroups.isNotEmpty()
        if (configChanged && hasDisplayedResult) {
            // Scan configuration belongs to the next scan. Do not leave the
            // previous topology/hosts looking as if they were produced by the
            // newly edited configuration.
            next = next.copy(
                totalHosts = 0,
                totalProbes = 0,
                completedProbes = 0,
                hiddenHostCount = 0,
                hosts = emptyList(),
                targetGroups = emptyList(),
                routeHops = emptyList(),
                routeStatus = com.swp81x.nrsuite.core.lanscan.LanRouteTraceStatus.IDLE,
                startedAtMs = 0L,
                finishedAtMs = 0L,
                cancelled = false,
                error = "",
                activeResult = null,
                hostPortScan = LanHostPortScanState(),
                hostPing = LanHostPingState(),
                statusMessage = "",
            )
        }
        next
    }
}

/**
 * Detects the phone's current Wi-Fi/Ethernet IPv4 subnet and default gateway
 * using ConnectivityManager only. No SSID, location, or nearby-Wi-Fi
 * permission is required.
 */
internal fun MainViewModel.detectLanNetworkImpl() {
    val snapshot = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
            ?: return@runCatching LanNetworkDetection.Empty
        val candidates = buildList {
            cm.activeNetwork?.let(::add)
            runCatching { cm.allNetworks.toList() }.getOrNull()?.let(::addAll)
        }.distinct()
        val network: Network? = candidates.firstOrNull { candidate ->
            val caps = cm.getNetworkCapabilities(candidate)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        }
        if (network == null) return@runCatching LanNetworkDetection.Empty
        val linkProperties = cm.getLinkProperties(network)
        val ipv4Link = linkProperties?.linkAddresses?.firstOrNull { linkAddress ->
            val address = linkAddress.address
            address is Inet4Address && !address.isLoopbackAddress && !address.isLinkLocalAddress
        }
        val bytes = (ipv4Link?.address as? Inet4Address)?.address
        if (bytes == null || bytes.size != 4) return@runCatching LanNetworkDetection.Empty
        val ipInt = ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
        val prefixLength = ipv4Link.prefixLength.coerceIn(0, 32)
        val subnet = LanIpv4Subnet.fromAddress(ipInt, prefixLength)
        val gateway = linkProperties.routes
            .firstOrNull { it.isDefaultRoute }
            ?.gateway as? Inet4Address
        LanNetworkDetection(
            subnetCidr = subnet.cidr,
            phoneIp = formatIpv4(ipInt),
            gatewayIp = gateway?.hostAddress.orEmpty(),
            prefixLength = prefixLength,
        )
    }.getOrElse { LanNetworkDetection.Empty }

    val now = System.currentTimeMillis()
    _lanScanState.update { state ->
        if (state.running) return@update state
        if (snapshot.subnetCidr.isBlank()) {
            return@update state.copy(
                networkNotice = "Connect the phone to the target Wi-Fi or Ethernet LAN first.",
            )
        }
        val replaceSubnet = state.subnetCidr.isBlank() ||
            state.subnetCidr.trim() == state.detectedSubnetCidr.trim()
        val detectedSubnet = LanIpv4Subnet.parse(snapshot.subnetCidr)
        val notice = if (detectedSubnet != null && detectedSubnet.usableHostCount > LAN_SCAN_MAX_HOSTS) {
            "Detected ${snapshot.subnetCidr} has ${detectedSubnet.usableHostCount} addresses, " +
                "above the $LAN_SCAN_MAX_HOSTS host scan cap. Enter narrower targets."
        } else {
            ""
        }
        state.copy(
            subnetCidr = if (replaceSubnet) snapshot.subnetCidr else state.subnetCidr,
            detectedSubnetCidr = snapshot.subnetCidr,
            phoneIp = snapshot.phoneIp,
            gatewayIp = snapshot.gatewayIp,
            networkNotice = notice,
            updatedAtMs = now,
        )
    }
}

internal fun MainViewModel.startLanScanImpl() {
    if (lanScanJob?.isActive == true || _lanScanState.value.running) return
    if (_lanScanState.value.hostPortScan.isActive) {
        _toastMessage.value = "Stop the active host port scan before starting a LAN scan."
        return
    }
    if (_lanScanState.value.hostPing.running) {
        _toastMessage.value = "Wait for the active ping to finish before starting a LAN scan."
        return
    }
    val state = _lanScanState.value
    if (state.scanMode == LanScanMode.ROUTE_DISCOVERY) {
        startLanRouteDiscoveryScanImpl()
        return
    }
    val planResult = buildLanScanPlan(
        subnetCidr = state.subnetCidr,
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
    val basePlan = planResult.plan
    if (basePlan == null) {
        Log.w(LAN_SCAN_LOG_TAG, "Scan not started: ${planResult.error}")
        _lanScanState.update { it.copy(error = planResult.error, statusMessage = "") }
        return
    }
    // Do not scan the phone itself; the topology already renders it as a
    // separate node.
    val phoneIpInt = parseIpv4(state.phoneIp)
    val hosts = if (phoneIpInt != null) {
        basePlan.hosts.filterNot { it == phoneIpInt }
    } else {
        basePlan.hosts
    }
    if (hosts.isEmpty()) {
        _lanScanState.update {
            it.copy(
                error = "The selected targets only contain this phone. Choose a wider local target range.",
                statusMessage = "",
            )
        }
        return
    }
    val plan = basePlan.copy(hosts = hosts)
    val initialProbeCount = if (plan.discoveryFirst) plan.discoveryProbes else plan.totalProbes
    Log.i(
        LAN_SCAN_LOG_TAG,
        "Starting scan targets=${plan.targetExpression} summary=${plan.targetSummary} " +
            "hosts=${plan.hosts.size} ports=${plan.ports.size} probes=${plan.totalProbes} " +
            "discoveryFirst=${plan.discoveryFirst} discoveryProbes=${plan.discoveryProbes} " +
            "timeoutMs=${plan.timeoutMs} concurrency=${plan.maxConcurrent} " +
            "rate=${plan.rateLimitPerSecond}/s",
    )
    val startedAtMs = System.currentTimeMillis()
    _lanScanState.update {
        it.copy(
            running = true,
            stopping = false,
            totalHosts = plan.hosts.size,
            totalProbes = initialProbeCount,
            completedProbes = 0,
            hiddenHostCount = 0,
            hosts = emptyList(),
            targetGroups = plan.targetGroups,
            routeHops = emptyList(),
            routeStatus = com.swp81x.nrsuite.core.lanscan.LanRouteTraceStatus.IDLE,
            startedAtMs = startedAtMs,
            finishedAtMs = 0L,
            cancelled = false,
            error = "",
            activeResult = null,
            hostPortScan = LanHostPortScanState(),
            hostPing = LanHostPingState(),
            statusMessage = if (plan.discoveryFirst) {
                "Discovery pass on ${plan.targetSummary}…"
            } else {
                "Starting TCP connect scan on ${plan.targetSummary}…"
            },
        )
    }
    lanScanJob = scope.launch {
        executeLanScanImpl(plan, startedAtMs)
    }
}

internal fun MainViewModel.cancelLanScanImpl() {
    val state = _lanScanState.value
    if (!state.running || state.stopping) return
    lanScanNativeSession?.cancel()
    lanRouteNativeSession?.cancel()
    val stoppingRoute = state.scanMode == LanScanMode.ROUTE_DISCOVERY && state.totalProbes == 0
    _lanScanState.update {
        it.copy(
            stopping = true,
            statusMessage = if (stoppingRoute) "Stopping route discovery…" else "Stopping scan…",
        )
    }
    lanScanJob?.cancel()
}

internal fun MainViewModel.startHostPortScanImpl(
    hostIp: String,
    profile: LanScanProfile,
    customPortsInput: String,
    timeoutMs: Int,
) {
    if (lanScanJob?.isActive == true || _lanScanState.value.running ||
        lanHostPortScanJob?.isActive == true || _lanScanState.value.hostPortScan.isActive ||
        _lanScanState.value.hostPing.running
    ) {
        _toastMessage.value = "Stop the active scan before starting another one."
        return
    }
    val planResult = buildLanHostPortScanPlan(
        hostIp = hostIp,
        profile = profile,
        customPortsInput = customPortsInput,
        timeoutMs = timeoutMs,
    )
    val plan = planResult.plan
    if (plan == null) {
        _lanScanState.update {
            it.copy(
                hostPortScan = LanHostPortScanState(
                    hostIp = hostIp,
                    message = planResult.error,
                    error = planResult.error,
                ),
            )
        }
        return
    }
    val runId = ++lanHostPortScanGeneration
    Log.i(
        LAN_SCAN_LOG_TAG,
        "Starting host port scan host=${plan.hostIp} ports=${plan.ports.size} " +
            "timeoutMs=${plan.timeoutMs} rate=${plan.rateLimitPerSecond}/s",
    )
    _lanScanState.update {
        it.copy(
            hostPortScan = LanHostPortScanState(
                runId = runId,
                hostIp = plan.hostIp,
                running = true,
                totalProbes = plan.totalProbes,
                message = "Scanning ${plan.ports.size} port${if (plan.ports.size == 1) "" else "s"}…",
            ),
            hostPing = LanHostPingState(),
        )
    }
    lanHostPortScanJob = scope.launch {
        executeHostPortScanImpl(plan, runId)
    }
}

internal fun MainViewModel.cancelHostPortScanImpl() {
    val scan = _lanScanState.value.hostPortScan
    if (!scan.isActive || scan.stopping) return
    lanHostPortScanNativeSession?.cancel()
    _lanScanState.update {
        it.copy(
            hostPortScan = it.hostPortScan.copy(
                stopping = true,
                message = "Stopping port scan…",
            ),
        )
    }
    lanHostPortScanJob?.cancel()
}

internal fun MainViewModel.startLanHostPingImpl(hostIp: String) {
    val state = _lanScanState.value
    if (lanScanJob?.isActive == true || state.running ||
        state.hostPortScan.isActive || state.hostPing.running ||
        lanHostPingJob?.isActive == true
    ) {
        _toastMessage.value = "Wait for the active scan or ping to finish."
        return
    }
    val host = state.hosts.firstOrNull { it.ip == hostIp }
    val ipInt = parseIpv4(hostIp)
    if (host == null || ipInt == null) {
        _toastMessage.value = "Select a discovered host before pinging."
        return
    }
    val probePorts = (
        host.openPorts.take(3) + LAN_PING_FALLBACK_PORTS
        ).distinct().take(4)
    val plan = LanScanPlan(
        targetExpression = hostIp,
        targetSummary = "1 host",
        hosts = listOf(ipInt),
        ports = probePorts,
        timeoutMs = 1_000,
        maxConcurrent = probePorts.size.coerceAtLeast(1),
        rateLimitPerSecond = 200,
        discoveryFirst = false,
    )
    val runId = ++lanHostPingGeneration
    Log.i(
        LAN_SCAN_LOG_TAG,
        "Starting host ping host=$hostIp ports=${probePorts.joinToString(",")} timeoutMs=1000",
    )
    _lanScanState.update {
        it.copy(
            hostPing = LanHostPingState(
                runId = runId,
                hostIp = hostIp,
                running = true,
                message = "Pinging…",
            ),
        )
    }
    lanHostPingJob = scope.launch {
        executeLanHostPingImpl(plan, runId, hostIp)
    }
}

internal fun MainViewModel.cancelLanHostPingImpl() {
    val ping = _lanScanState.value.hostPing
    if (!ping.running) return
    lanHostPingNativeSession?.cancel()
    lanHostPingJob?.cancel()
    lanHostPingJob = null
    lanHostPingGeneration += 1L
    _lanScanState.update {
        it.copy(
            hostPing = it.hostPing.copy(
                running = false,
                message = "",
                error = "",
            ),
        )
    }
}

private suspend fun MainViewModel.executeLanHostPingImpl(
    plan: LanScanPlan,
    runId: Long,
    hostIp: String,
) {
    val aggregates = linkedMapOf<Int, LanHostAggregate>()
    var cancelled = false
    val native = NativeLanScanner.open(plan)
    lanHostPingNativeSession = native
    try {
        if (native != null) {
            while (currentCoroutineContext().isActive && !native.isDone()) {
                delay(50)
                native.poll(256).forEach { event ->
                    if (event.status != LanProbeStatus.FAILED) {
                        aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                    }
                }
                if (aggregates.values.any { it.responded }) {
                    native.cancel()
                    break
                }
            }
            if (currentCoroutineContext().isActive) {
                native.poll(512).forEach { event ->
                    if (event.status != LanProbeStatus.FAILED) {
                        aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                    }
                }
            } else {
                cancelled = true
                native.cancel()
            }
        } else {
            scanLanWithKotlinFallback(plan) { event ->
                if (event.status != LanProbeStatus.FAILED) {
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
            }
            if (!currentCoroutineContext().isActive) cancelled = true
        }
    } catch (_: CancellationException) {
        cancelled = true
        native?.cancel()
    } catch (error: Throwable) {
        Log.e(LAN_SCAN_LOG_TAG, "Host ping failed", error)
    } finally {
        runCatching { native?.close() }
        if (lanHostPingNativeSession === native) {
            lanHostPingNativeSession = null
        }
    }
    if (cancelled) return
    val latencyMs = aggregates.values
        .filter { it.responded }
        .mapNotNull { it.latencyMs }
        .minOrNull()
    _lanScanState.update { state ->
        if (state.hostPing.runId != runId) return@update state
        val updatedHosts = if (latencyMs != null) {
            mergeLanHostPingLatency(
                hosts = state.hosts,
                hostIp = hostIp,
                latencyMs = latencyMs,
            )
        } else {
            state.hosts
        }
        state.copy(
            hosts = updatedHosts,
            activeResult = state.activeResult?.copy(hosts = updatedHosts),
            hostPing = state.hostPing.copy(
                running = false,
                latencyMs = latencyMs,
                message = if (latencyMs != null) "${latencyMs}ms" else "",
                error = if (latencyMs != null) "" else "No response",
            ),
        )
    }
    if (runId == lanHostPingGeneration) {
        lanHostPingJob = null
    }
}

private suspend fun MainViewModel.executeHostPortScanImpl(
    plan: LanHostPortScanPlan,
    runId: Long,
) {
    val nativePlan = plan.toLanScanPlan()
    val aggregates = linkedMapOf<Int, LanHostAggregate>()
    var completed = 0
    var cancelled = false
    var failure = ""
    val native = NativeLanScanner.open(nativePlan)
    lanHostPortScanNativeSession = native
    Log.i(
        LAN_SCAN_LOG_TAG,
        "Host TCP scanner session started host=${plan.hostIp} " +
            "ports=${plan.ports.size} native=${native != null}",
    )
    try {
        if (native != null) {
            while (currentCoroutineContext().isActive && !native.isDone()) {
                delay(100)
                val events = native.poll(768)
                events.forEach { event ->
                    if (event.status != LanProbeStatus.FAILED) {
                        aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                    }
                }
                completed = native.progress().completed.coerceIn(0, plan.totalProbes)
                publishHostPortScanProgress(plan, runId, completed, aggregates)
            }
            if (currentCoroutineContext().isActive) {
                val events = native.poll(2048)
                events.forEach { event ->
                    if (event.status != LanProbeStatus.FAILED) {
                        aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                    }
                }
                completed = native.progress().completed.coerceIn(0, plan.totalProbes)
                publishHostPortScanProgress(plan, runId, completed, aggregates)
            } else {
                cancelled = true
                native.cancel()
            }
        } else {
            scanLanWithKotlinFallback(nativePlan) { event ->
                completed = (completed + 1).coerceAtMost(plan.totalProbes)
                if (event.status != LanProbeStatus.FAILED) {
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
                if (completed == plan.totalProbes || completed % 20 == 0) {
                    publishHostPortScanProgress(plan, runId, completed, aggregates)
                }
            }
            if (!currentCoroutineContext().isActive) cancelled = true
        }
    } catch (_: CancellationException) {
        cancelled = true
        native?.cancel()
    } catch (error: Throwable) {
        failure = error.message ?: error.javaClass.simpleName
        Log.e(LAN_SCAN_LOG_TAG, "Host port scan failed", error)
    } finally {
        runCatching { native?.close() }
        if (lanHostPortScanNativeSession === native) {
            lanHostPortScanNativeSession = null
        }
    }

    val discoveredPorts = aggregates.values
        .flatMap { it.openPorts }
        .distinct()
        .sorted()
    finishHostPortScan(
        plan = plan,
        runId = runId,
        discoveredPorts = discoveredPorts,
        completed = completed,
        cancelled = cancelled,
        failure = failure,
    )
    if (runId == lanHostPortScanGeneration) {
        lanHostPortScanJob = null
    }
}

private fun MainViewModel.publishHostPortScanProgress(
    plan: LanHostPortScanPlan,
    runId: Long,
    completed: Int,
    aggregates: Map<Int, LanHostAggregate>,
) {
    val openPorts = aggregates.values
        .flatMap { it.openPorts }
        .distinct()
        .sorted()
    _lanScanState.update { state ->
        if (state.hostPortScan.runId != runId) return@update state
        state.copy(
            hostPortScan = state.hostPortScan.copy(
                running = true,
                completedProbes = completed.coerceIn(0, plan.totalProbes),
                totalProbes = plan.totalProbes,
                openPorts = openPorts,
                message = "Scanning ports… ${completed.coerceIn(0, plan.totalProbes)}/${plan.totalProbes}",
            ),
        )
    }
}

private fun MainViewModel.finishHostPortScan(
    plan: LanHostPortScanPlan,
    runId: Long,
    discoveredPorts: List<Int>,
    completed: Int,
    cancelled: Boolean,
    failure: String,
) {
    _lanScanState.update { state ->
        if (state.hostPortScan.runId != runId) return@update state
        val existingPorts = state.hosts
            .firstOrNull { it.ip == plan.hostIp }
            ?.openPorts
            .orEmpty()
            .toSet()
        val addedPorts = if (failure.isBlank()) {
            discoveredPorts.filterNot { it in existingPorts }
        } else {
            emptyList()
        }
        val updatedHosts = if (failure.isBlank() && discoveredPorts.isNotEmpty()) {
            mergeLanHostPortScanResults(
                hosts = state.hosts,
                hostIp = plan.hostIp,
                foundPorts = discoveredPorts,
            )
        } else {
            state.hosts
        }
        val updatedActiveResult = state.activeResult?.copy(hosts = updatedHosts)
        val message = when {
            failure.isNotBlank() -> "Port scan failed."
            cancelled -> "Port scan stopped — partial results kept."
            addedPorts.isEmpty() -> "No additional open ports found."
            else -> "${addedPorts.size} new open port${if (addedPorts.size == 1) "" else "s"} found."
        }
        state.copy(
            hosts = updatedHosts,
            activeResult = updatedActiveResult,
            hostPortScan = state.hostPortScan.copy(
                running = false,
                stopping = false,
                completedProbes = completed.coerceIn(0, plan.totalProbes),
                totalProbes = plan.totalProbes,
                openPorts = discoveredPorts,
                addedPorts = addedPorts,
                message = message,
                error = failure,
            ),
        )
    }
}

private data class LanProbePhaseOutcome(
    val completed: Int,
    val cancelled: Boolean,
    val failure: String,
)

internal suspend fun MainViewModel.executeLanScanImpl(
    plan: LanScanPlan,
    startedAtMs: Long,
) {
    val aggregates = linkedMapOf<Int, LanHostAggregate>()
    var completed = 0
    var totalExecuted = 0
    var cancelled = false
    var failure = ""

    try {
        if (plan.discoveryFirst) {
            val discoveryPlan = plan.copy(
                ports = plan.discoveryPorts,
                discoveryFirst = false,
            )
            totalExecuted = discoveryPlan.totalProbes
            val discoveryOutcome = executeProbePhase(
                plan = discoveryPlan,
                aggregates = aggregates,
                completedOffset = 0,
                totalForProgress = discoveryPlan.totalProbes,
                targetHostCount = plan.hosts.size,
                statusMessage = "Discovering responsive hosts on ${plan.targetSummary}…",
            )
            completed = discoveryOutcome.completed
            cancelled = discoveryOutcome.cancelled
            failure = discoveryOutcome.failure

            if (!cancelled && failure.isBlank()) {
                val responders = aggregates.values
                    .filter { it.responded }
                    .map { it.ipInt }
                    .sortedWith(UnsignedIpv4IntComparator)
                if (responders.isNotEmpty()) {
                    val followUp = plan.copy(
                        hosts = responders,
                        discoveryFirst = false,
                    )
                    if (followUp.totalProbes.toLong() > LAN_SCAN_MAX_PROBES.toLong()) {
                        failure = "Discovery found ${responders.size} responding hosts; " +
                            "the selected port profile would exceed the $LAN_SCAN_MAX_PROBES probe safety cap."
                    } else {
                        totalExecuted += followUp.totalProbes
                        val phaseOutcome = executeProbePhase(
                            plan = followUp,
                            aggregates = aggregates,
                            completedOffset = completed,
                            totalForProgress = totalExecuted,
                            targetHostCount = plan.hosts.size,
                            statusMessage = "Scanning ${plan.ports.size} selected port" +
                                "${if (plan.ports.size == 1) "" else "s"} on ${responders.size} " +
                                "responding host${if (responders.size == 1) "" else "s"}…",
                        )
                        completed += phaseOutcome.completed
                        cancelled = phaseOutcome.cancelled
                        failure = phaseOutcome.failure
                    }
                }
            }
        } else {
            totalExecuted = plan.totalProbes
            val outcome = executeProbePhase(
                plan = plan,
                aggregates = aggregates,
                completedOffset = 0,
                totalForProgress = plan.totalProbes,
                targetHostCount = plan.hosts.size,
                statusMessage = "Scanning ${plan.targetSummary}…",
            )
            completed = outcome.completed
            cancelled = outcome.cancelled
            failure = outcome.failure
        }
    } catch (cancelledError: CancellationException) {
        cancelled = true
        lanScanNativeSession?.cancel()
    } catch (error: Throwable) {
        failure = error.message ?: error.javaClass.simpleName
        Log.e(LAN_SCAN_LOG_TAG, "LAN scan failed", error)
    } finally {
        lanScanNativeSession?.let { runCatching { it.close() } }
        lanScanNativeSession = null
    }

    val allHosts: List<LanHostResult> = buildLanHostResults(
        aggregates = aggregates,
        gatewayIp = _lanScanState.value.gatewayIp,
        targetGroups = plan.targetGroups,
    )
    val hosts = filterLanHostsByOpenPortRule(
        hosts = allHosts,
        onlyHostsWithOpenPorts = plan.onlyHostsWithOpenPorts,
        requiredPorts = plan.requiredPorts,
    )
    val hiddenHostCount = (allHosts.size - hosts.size).coerceAtLeast(0)
    val finishedAtMs = System.currentTimeMillis()
    val safeTotal = totalExecuted.coerceAtLeast(0)
    val safeCompleted = completed.coerceIn(0, safeTotal)
    val result = LanScanResult(
        id = UUID.randomUUID().toString(),
        subnetCidr = plan.targetExpression,
        phoneIp = _lanScanState.value.phoneIp,
        gatewayIp = _lanScanState.value.gatewayIp,
        startedAtMs = startedAtMs,
        finishedAtMs = finishedAtMs,
        totalHosts = plan.hosts.size,
        totalProbes = safeTotal,
        completedProbes = safeCompleted,
        hosts = hosts,
        cancelled = cancelled,
        error = failure,
        targetGroups = plan.targetGroups,
        hiddenHostCount = hiddenHostCount,
        routeHops = plan.routeHops,
    )
    val updatedHistory = if (failure.isBlank()) {
        runCatching { lanScanHistoryStore.save(result) }
            .getOrDefault(_lanScanState.value.history)
    } else {
        _lanScanState.value.history
    }
    val statusMessage = when {
        failure.isNotBlank() -> "Scan failed: $failure"
        cancelled -> "Scan cancelled after $safeCompleted probes."
        else -> "Scan complete: ${hosts.size} host${if (hosts.size == 1) "" else "s"} found."
    }
    Log.i(
        LAN_SCAN_LOG_TAG,
        "Scan finished cancelled=$cancelled completed=$safeCompleted/$safeTotal " +
            "hosts=${hosts.size} hiddenHosts=$hiddenHostCount " +
            "openPorts=${hosts.sumOf { it.openPorts.size }} " +
            "discoveryFirst=${plan.discoveryFirst} failure=${failure.ifBlank { "none" }}",
    )
    _lanScanState.update {
        it.copy(
            running = false,
            stopping = false,
            completedProbes = safeCompleted,
            totalProbes = safeTotal,
            hiddenHostCount = hiddenHostCount,
            hosts = hosts,
            targetGroups = plan.targetGroups,
            routeHops = plan.routeHops,
            finishedAtMs = finishedAtMs,
            cancelled = cancelled,
            error = failure,
            activeResult = result,
            history = updatedHistory,
            statusMessage = statusMessage,
        )
    }
    lanScanJob = null
}

private suspend fun MainViewModel.executeProbePhase(
    plan: LanScanPlan,
    aggregates: MutableMap<Int, LanHostAggregate>,
    completedOffset: Int,
    totalForProgress: Int,
    targetHostCount: Int,
    statusMessage: String,
): LanProbePhaseOutcome {
    var phaseCompleted = 0
    var cancelled = false
    var failure = ""
    val native = NativeLanScanner.open(plan)
    lanScanNativeSession = native
    if (native != null) {
        Log.i(
            LAN_SCAN_LOG_TAG,
            "Native TCP scanner session started hosts=${plan.hosts.size} " +
                "ports=${plan.ports.size} probes=${plan.totalProbes}",
        )
    } else {
        Log.w(LAN_SCAN_LOG_TAG, "Native scanner unavailable; using Kotlin fallback")
    }

    try {
        if (native != null) {
            while (currentCoroutineContext().isActive && !native.isDone()) {
                delay(100)
                val events = native.poll(768)
                events.forEach { event ->
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
                phaseCompleted = native.progress().completed.coerceIn(0, plan.totalProbes)
                publishLanScanProgress(
                    plan = plan,
                    targetHostCount = targetHostCount,
                    completed = completedOffset + phaseCompleted,
                    totalProbes = totalForProgress,
                    aggregates = aggregates,
                    statusMessage = statusMessage,
                )
            }
            if (currentCoroutineContext().isActive) {
                val events = native.poll(2048)
                events.forEach { event ->
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
                phaseCompleted = native.progress().completed.coerceIn(0, plan.totalProbes)
                publishLanScanProgress(
                    plan = plan,
                    targetHostCount = targetHostCount,
                    completed = completedOffset + phaseCompleted,
                    totalProbes = totalForProgress,
                    aggregates = aggregates,
                    statusMessage = statusMessage,
                )
            } else {
                cancelled = true
                native.cancel()
            }
        } else {
            // Native engine unavailable: bounded Kotlin fallback keeps the
            // feature usable on unusual builds/ABIs.
            scanLanWithKotlinFallback(plan) { event ->
                phaseCompleted = (phaseCompleted + 1).coerceAtMost(plan.totalProbes)
                if (event.status != LanProbeStatus.FAILED) {
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
                if (phaseCompleted == plan.totalProbes || phaseCompleted % 20 == 0) {
                    publishLanScanProgress(
                        plan = plan,
                        targetHostCount = targetHostCount,
                        completed = completedOffset + phaseCompleted,
                        totalProbes = totalForProgress,
                        aggregates = aggregates,
                        statusMessage = "$statusMessage (Kotlin fallback)",
                    )
                }
            }
            if (!currentCoroutineContext().isActive) cancelled = true
        }
    } catch (cancelledError: CancellationException) {
        cancelled = true
        native?.cancel()
    } catch (error: Throwable) {
        failure = error.message ?: error.javaClass.simpleName
        Log.e(LAN_SCAN_LOG_TAG, "LAN scan phase failed", error)
    } finally {
        runCatching { native?.close() }
        if (lanScanNativeSession === native) {
            lanScanNativeSession = null
        }
    }
    return LanProbePhaseOutcome(
        completed = phaseCompleted,
        cancelled = cancelled,
        failure = failure,
    )
}

private fun MainViewModel.publishLanScanProgress(
    plan: LanScanPlan,
    targetHostCount: Int,
    completed: Int,
    totalProbes: Int,
    aggregates: Map<Int, LanHostAggregate>,
    statusMessage: String,
) {
    val allHosts = buildLanHostResults(
        aggregates = aggregates,
        gatewayIp = _lanScanState.value.gatewayIp,
        targetGroups = plan.targetGroups,
    )
    val hosts = filterLanHostsByOpenPortRule(
        hosts = allHosts,
        onlyHostsWithOpenPorts = plan.onlyHostsWithOpenPorts,
        requiredPorts = plan.requiredPorts,
    )
    _lanScanState.update {
        it.copy(
            running = true,
            totalHosts = targetHostCount,
            totalProbes = totalProbes.coerceAtLeast(0),
            completedProbes = completed.coerceIn(0, totalProbes.coerceAtLeast(0)),
            hiddenHostCount = (allHosts.size - hosts.size).coerceAtLeast(0),
            hosts = hosts,
            targetGroups = plan.targetGroups,
            statusMessage = statusMessage,
        )
    }
}

internal fun MainViewModel.exportLanScanImpl(uri: Uri, format: LanExportFormat) {
    val result = _lanScanState.value.activeResult ?: return
    val content = when (format) {
        LanExportFormat.JSON -> exportLanScanJson(result)
        LanExportFormat.CSV -> exportLanScanCsv(result)
    }
    scope.launch {
        val exported = withContext(Dispatchers.IO) {
            runCatching {
                app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write(content)
                } ?: error("Could not open export destination")
            }.isSuccess
        }
        val message = if (exported) {
            "LAN scan exported as ${format.name}."
        } else {
            "Could not export the LAN scan."
        }
        _lanScanState.update { it.copy(statusMessage = message) }
        _toastMessage.value = message
    }
}

private data class LanNetworkDetection(
    val subnetCidr: String = "",
    val phoneIp: String = "",
    val gatewayIp: String = "",
    val prefixLength: Int = 0,
) {
    companion object {
        val Empty = LanNetworkDetection()
    }
}
