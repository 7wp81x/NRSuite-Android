package com.swp81x.nrsuite.core.lanscan

import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JNI bridge to the native unprivileged UDP/TTL route discovery engine.
 *
 * The engine uses ordinary UDP sockets with IP_TTL and IP_RECVERR; it never
 * opens raw sockets. Kotlin only polls completed hops and progress.
 */
internal object NativeLanRouteScanner {
    private val nativeReady: Boolean by lazy {
        runCatching {
            System.loadLibrary("nrsuitelan")
            nativeTraceSelfTest() == 1
        }.getOrDefault(false)
    }

    val isAvailable: Boolean get() = nativeReady

    fun open(
        targetIp: Int,
        maxHops: Int,
        probesPerHop: Int,
        hopTimeoutMs: Int,
        overallTimeoutMs: Int,
        stopAtPublicHop: Boolean,
    ): NativeLanRouteSession? {
        if (!nativeReady || targetIp == 0) return null
        val handle = runCatching { nativeTraceCreate() }.getOrNull() ?: 0L
        if (handle == 0L) return null
        val started = runCatching {
            nativeTraceStart(
                handle = handle,
                targetIp = targetIp,
                maxHops = maxHops,
                probesPerHop = probesPerHop,
                hopTimeoutMs = hopTimeoutMs,
                overallTimeoutMs = overallTimeoutMs,
                stopAtPublicHop = stopAtPublicHop,
            )
        }.getOrDefault(false)
        if (!started) {
            runCatching { nativeTraceDestroy(handle) }
            return null
        }
        return NativeLanRouteSession(handle)
    }

    @Suppress("unused")
    private external fun nativeTraceSelfTest(): Int

    @Suppress("unused")
    private external fun nativeTraceCreate(): Long

    @Suppress("unused")
    private external fun nativeTraceStart(
        handle: Long,
        targetIp: Int,
        maxHops: Int,
        probesPerHop: Int,
        hopTimeoutMs: Int,
        overallTimeoutMs: Int,
        stopAtPublicHop: Boolean,
    ): Boolean

    @Suppress("unused")
    external fun nativeTracePoll(handle: Long): IntArray

    @Suppress("unused")
    external fun nativeTraceProgress(handle: Long): IntArray

    @Suppress("unused")
    external fun nativeTraceStatus(handle: Long): Int

    @Suppress("unused")
    external fun nativeTraceIsDone(handle: Long): Boolean

    @Suppress("unused")
    external fun nativeTraceCancel(handle: Long)

    @Suppress("unused")
    external fun nativeTraceDestroy(handle: Long)
}

internal class NativeLanRouteSession(
    private val handle: Long,
) : Closeable {
    private val closed = AtomicBoolean(false)

    fun poll(): List<LanRouteHop> {
        if (closed.get() || handle == 0L) return emptyList()
        val raw = NativeLanRouteScanner.nativeTracePoll(handle)
        if (raw.size < 6) return emptyList()
        val count = raw.size / 6
        return buildList(count) {
            for (index in 0 until count) {
                val base = index * 6
                val hopNumber = raw[base]
                val ipInt = raw[base + 1]
                val rtts = buildList {
                    for (sample in 0..2) {
                        val value = raw[base + 2 + sample]
                        if (value >= 0) add(value.toLong())
                    }
                }
                add(
                    LanRouteHop(
                        hopNumber = hopNumber,
                        ip = if (ipInt != 0) formatIpv4(ipInt) else "",
                        ipInt = ipInt,
                        rttSamplesMs = rtts,
                    ),
                )
            }
        }
    }

    fun progress(): Int {
        if (closed.get() || handle == 0L) return 0
        val raw = NativeLanRouteScanner.nativeTraceProgress(handle)
        return raw.getOrNull(0)?.coerceAtLeast(0) ?: 0
    }

    fun status(): Int {
        if (closed.get() || handle == 0L) return LAN_ROUTE_NATIVE_STATUS_CANCELLED
        return NativeLanRouteScanner.nativeTraceStatus(handle)
    }

    fun isDone(): Boolean {
        if (closed.get() || handle == 0L) return true
        return NativeLanRouteScanner.nativeTraceIsDone(handle)
    }

    fun cancel() {
        if (!closed.get() && handle != 0L) {
            runCatching { NativeLanRouteScanner.nativeTraceCancel(handle) }
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true) && handle != 0L) {
            runCatching { NativeLanRouteScanner.nativeTraceDestroy(handle) }
        }
    }
}
