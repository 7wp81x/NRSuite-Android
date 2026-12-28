package com.swp81x.nrsuite

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MAX_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MIN_PREFIX
import com.swp81x.nrsuite.core.lanscan.LAN_SCAN_MIN_TIMEOUT_MS
import com.swp81x.nrsuite.core.lanscan.LanExportFormat
import com.swp81x.nrsuite.core.lanscan.LanHostAggregate
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanIpv4Subnet
import com.swp81x.nrsuite.core.lanscan.LanProbeStatus
import com.swp81x.nrsuite.core.lanscan.LanScanPlan
import com.swp81x.nrsuite.core.lanscan.LanScanProfile
import com.swp81x.nrsuite.core.lanscan.LanScanResult
import com.swp81x.nrsuite.core.lanscan.NativeLanScanner
import com.swp81x.nrsuite.core.lanscan.buildLanHostResults
import com.swp81x.nrsuite.core.lanscan.buildLanScanPlan
import com.swp81x.nrsuite.core.lanscan.exportLanScanCsv
import com.swp81x.nrsuite.core.lanscan.exportLanScanJson
import com.swp81x.nrsuite.core.lanscan.formatIpv4
import com.swp81x.nrsuite.core.lanscan.parseIpv4
import com.swp81x.nrsuite.core.lanscan.scanLanWithKotlinFallback
import java.net.Inet4Address
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LAN_SCAN_LOG_TAG = "NRSuiteLan"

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
    _lanScanState.update {
        it.copy(
            totalHosts = 0,
            totalProbes = 0,
            completedProbes = 0,
            hosts = emptyList(),
            startedAtMs = 0L,
            finishedAtMs = 0L,
            cancelled = false,
            error = "",
            activeResult = null,
            statusMessage = "",
        )
    }
}

internal fun MainViewModel.updateLanScanConfigImpl(
    subnetCidr: String? = null,
    profile: LanScanProfile? = null,
    customPortsInput: String? = null,
    timeoutMs: Int? = null,
) {
    _lanScanState.update { state ->
        if (state.running) {
            state
        } else {
            state.copy(
                subnetCidr = subnetCidr ?: state.subnetCidr,
                profile = profile ?: state.profile,
                customPortsInput = customPortsInput ?: state.customPortsInput,
                timeoutMs = (timeoutMs ?: state.timeoutMs)
                    .coerceIn(LAN_SCAN_MIN_TIMEOUT_MS, LAN_SCAN_MAX_TIMEOUT_MS),
                error = "",
            )
        }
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
        val notice = if (snapshot.prefixLength < LAN_SCAN_MIN_PREFIX) {
            "Detected ${snapshot.subnetCidr} is larger than the /$LAN_SCAN_MIN_PREFIX scan limit. " +
                "Enter a narrower CIDR."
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
    val state = _lanScanState.value
    val planResult = buildLanScanPlan(
        subnetCidr = state.subnetCidr,
        profile = state.profile,
        customPortsInput = state.customPortsInput,
        timeoutMs = state.timeoutMs,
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
                error = "The selected CIDR only contains this phone. Choose a wider local subnet.",
                statusMessage = "",
            )
        }
        return
    }
    val plan = basePlan.copy(hosts = hosts)
    Log.i(
        LAN_SCAN_LOG_TAG,
        "Starting scan subnet=${plan.subnet.cidr} hosts=${plan.hosts.size} " +
            "ports=${plan.ports.size} probes=${plan.totalProbes} " +
            "timeoutMs=${plan.timeoutMs} concurrency=${plan.maxConcurrent} " +
            "rate=${plan.rateLimitPerSecond}/s",
    )
    val startedAtMs = System.currentTimeMillis()
    _lanScanState.update {
        it.copy(
            running = true,
            subnetCidr = plan.subnet.cidr,
            totalHosts = plan.hosts.size,
            totalProbes = plan.totalProbes,
            completedProbes = 0,
            hosts = emptyList(),
            startedAtMs = startedAtMs,
            finishedAtMs = 0L,
            cancelled = false,
            error = "",
            activeResult = null,
            statusMessage = "Starting TCP connect scan on ${plan.subnet.cidr}…",
        )
    }
    lanScanJob = scope.launch {
        executeLanScanImpl(plan, startedAtMs)
    }
}

internal fun MainViewModel.cancelLanScanImpl() {
    if (!_lanScanState.value.running) return
    lanScanNativeSession?.cancel()
    _lanScanState.update { it.copy(statusMessage = "Stopping scan…") }
    lanScanJob?.cancel()
}

private suspend fun MainViewModel.executeLanScanImpl(
    plan: LanScanPlan,
    startedAtMs: Long,
) {
    val aggregates = linkedMapOf<Int, LanHostAggregate>()
    var completed = 0
    var cancelled = false
    var failure = ""
    val native = NativeLanScanner.open(plan)
    lanScanNativeSession = native
    if (native != null) {
        Log.i(LAN_SCAN_LOG_TAG, "Native TCP scanner session started")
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
                val progress = native.progress()
                completed = progress.completed.coerceIn(0, plan.totalProbes)
                publishLanScanProgress(
                    plan = plan,
                    completed = completed,
                    aggregates = aggregates,
                    gatewayIp = _lanScanState.value.gatewayIp,
                    statusMessage = if (completed == 0) {
                        "Starting TCP connect scan on ${plan.subnet.cidr}…"
                    } else {
                        "Scanning ${plan.subnet.cidr}…"
                    },
                )
            }
            if (currentCoroutineContext().isActive) {
                val events = native.poll(2048)
                events.forEach { event ->
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
                completed = native.progress().completed.coerceIn(0, plan.totalProbes)
            } else {
                cancelled = true
                native.cancel()
            }
        } else {
            // Native engine unavailable: bounded Kotlin fallback keeps the
            // feature usable on unusual builds/ABIs.
            scanLanWithKotlinFallback(plan) { event ->
                completed = (completed + 1).coerceAtMost(plan.totalProbes)
                if (event.status != LanProbeStatus.FAILED) {
                    aggregates.getOrPut(event.ipInt) { LanHostAggregate(event.ipInt) }.merge(event)
                }
                if (completed == plan.totalProbes || completed % 20 == 0) {
                    publishLanScanProgress(
                        plan = plan,
                        completed = completed,
                        aggregates = aggregates,
                        gatewayIp = _lanScanState.value.gatewayIp,
                        statusMessage = "Scanning ${plan.subnet.cidr}… (Kotlin fallback)",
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
        Log.e(LAN_SCAN_LOG_TAG, "LAN scan failed", error)
    } finally {
        runCatching { native?.close() }
        lanScanNativeSession = null
        val hosts: List<LanHostResult> = buildLanHostResults(
            aggregates = aggregates,
            gatewayIp = _lanScanState.value.gatewayIp,
        )
        val finishedAtMs = System.currentTimeMillis()
        val result = LanScanResult(
            id = UUID.randomUUID().toString(),
            subnetCidr = plan.subnet.cidr,
            phoneIp = _lanScanState.value.phoneIp,
            gatewayIp = _lanScanState.value.gatewayIp,
            startedAtMs = startedAtMs,
            finishedAtMs = finishedAtMs,
            totalHosts = plan.hosts.size,
            totalProbes = plan.totalProbes,
            completedProbes = completed.coerceIn(0, plan.totalProbes),
            hosts = hosts,
            cancelled = cancelled,
            error = failure,
        )
        val updatedHistory = if (failure.isBlank()) {
            runCatching { lanScanHistoryStore.save(result) }
                .getOrDefault(_lanScanState.value.history)
        } else {
            _lanScanState.value.history
        }
        val statusMessage = when {
            failure.isNotBlank() -> "Scan failed: $failure"
            cancelled -> "Scan cancelled after ${completed.coerceIn(0, plan.totalProbes)} probes."
            else -> "Scan complete: ${hosts.size} host${if (hosts.size == 1) "" else "s"} found."
        }
        Log.i(
            LAN_SCAN_LOG_TAG,
            "Scan finished cancelled=$cancelled completed=$completed/${plan.totalProbes} " +
                "hosts=${hosts.size} openPorts=${hosts.sumOf { it.openPorts.size }} " +
                "failure=${failure.ifBlank { "none" }}",
        )
        _lanScanState.update {
            it.copy(
                running = false,
                completedProbes = completed.coerceIn(0, plan.totalProbes),
                hosts = hosts,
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
}

private fun MainViewModel.publishLanScanProgress(
    plan: LanScanPlan,
    completed: Int,
    aggregates: Map<Int, LanHostAggregate>,
    gatewayIp: String,
    statusMessage: String,
) {
    val hosts = buildLanHostResults(aggregates, gatewayIp)
    _lanScanState.update {
        it.copy(
            running = true,
            totalHosts = plan.hosts.size,
            totalProbes = plan.totalProbes,
            completedProbes = completed.coerceIn(0, plan.totalProbes),
            hosts = hosts,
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
