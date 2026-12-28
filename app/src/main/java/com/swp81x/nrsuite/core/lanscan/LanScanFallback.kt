package com.swp81x.nrsuite.core.lanscan

import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Small Kotlin fallback used only if the native scanner library cannot be
 * loaded. The native engine is the primary path because it avoids allocating
 * thousands of blocking sockets per scan.
 */
internal suspend fun scanLanWithKotlinFallback(
    plan: LanScanPlan,
    onEvent: suspend (LanProbeEvent) -> Unit,
) = coroutineScope {
    val total = plan.totalProbes
    if (total <= 0) return@coroutineScope
    val nextIndex = AtomicInteger(0)
    val rateMutex = Mutex()
    var nextDispatchNs = System.nanoTime()
    val events = Channel<LanProbeEvent>(capacity = 256)
    val collector = launch {
        for (event in events) onEvent(event)
    }
    val workerCount = minOf(plan.maxConcurrent, total).coerceAtLeast(1)
    val workers = List(workerCount) {
        launch(Dispatchers.IO) {
            while (isActive) {
                val index = nextIndex.getAndIncrement()
                if (index >= total) break
                val host = plan.hosts[index / plan.ports.size]
                val port = plan.ports[index % plan.ports.size]
                val waitMs = rateMutex.withLock {
                    val now = System.nanoTime()
                    val intervalNs = 1_000_000_000L / plan.rateLimitPerSecond.coerceAtLeast(1)
                    val wait = ((nextDispatchNs - now).coerceAtLeast(0L)) / 1_000_000L
                    nextDispatchNs = maxOf(now, nextDispatchNs) + intervalNs
                    wait
                }
                if (waitMs > 0L) delay(waitMs)
                events.send(probeTcpFallback(host, port, plan.timeoutMs))
            }
        }
    }
    workers.joinAll()
    events.close()
    collector.join()
}

private fun probeTcpFallback(ipInt: Int, port: Int, timeoutMs: Int): LanProbeEvent {
    val startedNs = System.nanoTime()
    val socket = Socket()
    val status = try {
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(formatIpv4(ipInt), port), timeoutMs)
        LanProbeStatus.OPEN
    } catch (_: SocketTimeoutException) {
        LanProbeStatus.FAILED
    } catch (error: ConnectException) {
        if (error.message?.contains("unreachable", ignoreCase = true) == true) {
            LanProbeStatus.FAILED
        } else {
            LanProbeStatus.REFUSED
        }
    } catch (_: NoRouteToHostException) {
        LanProbeStatus.FAILED
    } catch (_: IOException) {
        LanProbeStatus.FAILED
    } finally {
        runCatching { socket.close() }
    }
    val latencyMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
    return LanProbeEvent(
        ip = formatIpv4(ipInt),
        ipInt = ipInt,
        port = port,
        latencyMs = latencyMs,
        status = status,
    )
}
