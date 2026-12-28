package com.swp81x.nrsuite.core.lanscan

import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JNI bridge to the native IPv4 TCP connect scanner.
 *
 * The native engine owns a bounded worker pool, a global rate limiter, and a
 * cancellation flag. Kotlin only polls completed probe events and progress, so
 * no JNI callbacks happen on worker threads.
 */
internal object NativeLanScanner {
    private val nativeReady: Boolean by lazy {
        runCatching {
            System.loadLibrary("nrsuitelan")
            nativeSelfTest() == 1
        }.getOrDefault(false)
    }

    val isAvailable: Boolean get() = nativeReady

    fun open(plan: LanScanPlan): NativeLanScanSession? {
        if (!nativeReady || plan.hosts.isEmpty() || plan.ports.isEmpty()) return null
        val handle = runCatching { nativeCreate() }.getOrNull() ?: 0L
        if (handle == 0L) return null
        val started = runCatching {
            nativeStart(
                handle = handle,
                hosts = plan.hosts.toIntArray(),
                ports = plan.ports.toIntArray(),
                connectTimeoutMs = plan.timeoutMs,
                maxConcurrent = plan.maxConcurrent,
                rateLimitPerSecond = plan.rateLimitPerSecond,
            )
        }.getOrDefault(false)
        if (!started) {
            runCatching { nativeDestroy(handle) }
            return null
        }
        return NativeLanScanSession(handle, plan.totalProbes)
    }

    @Suppress("unused")
    private external fun nativeSelfTest(): Int

    @Suppress("unused")
    private external fun nativeCreate(): Long

    @Suppress("unused")
    private external fun nativeStart(
        handle: Long,
        hosts: IntArray,
        ports: IntArray,
        connectTimeoutMs: Int,
        maxConcurrent: Int,
        rateLimitPerSecond: Int,
    ): Boolean

    @Suppress("unused")
    internal external fun nativePoll(handle: Long, maxEvents: Int): IntArray

    @Suppress("unused")
    internal external fun nativeProgress(handle: Long): LongArray

    @Suppress("unused")
    internal external fun nativeIsDone(handle: Long): Boolean

    @Suppress("unused")
    internal external fun nativeCancel(handle: Long)

    @Suppress("unused")
    internal external fun nativeDestroy(handle: Long)
}

internal class NativeLanScanSession(
    private val handle: Long,
    val totalProbes: Int,
) : Closeable {
    private val closed = AtomicBoolean(false)

    fun poll(maxEvents: Int = 512): List<LanProbeEvent> {
        if (closed.get() || handle == 0L) return emptyList()
        val raw = runCatching { NativeLanScanner.nativePoll(handle, maxEvents.coerceIn(1, 2048)) }
            .getOrDefault(IntArray(0))
        if (raw.size < 4) return emptyList()
        val count = raw.size / 4
        return List(count) { index ->
            val base = index * 4
            val ipInt = raw[base]
            val port = raw[base + 1]
            val latencyMs = raw[base + 2].toLong().coerceAtLeast(0L)
            val status = if (raw[base + 3] == STATUS_OPEN) {
                LanProbeStatus.OPEN
            } else {
                LanProbeStatus.REFUSED
            }
            LanProbeEvent(
                ip = formatIpv4(ipInt),
                ipInt = ipInt,
                port = port,
                latencyMs = latencyMs,
                status = status,
            )
        }
    }

    fun progress(): LanNativeProgress {
        if (closed.get() || handle == 0L) {
            return LanNativeProgress(0, totalProbes, 0, 0, 0)
        }
        val raw = runCatching { NativeLanScanner.nativeProgress(handle) }
            .getOrDefault(LongArray(0))
        return LanNativeProgress(
            completed = raw.getOrNull(0)?.toInt()?.coerceAtLeast(0) ?: 0,
            total = raw.getOrNull(1)?.toInt()?.coerceAtLeast(0) ?: totalProbes,
            open = raw.getOrNull(2)?.toInt()?.coerceAtLeast(0) ?: 0,
            refused = raw.getOrNull(3)?.toInt()?.coerceAtLeast(0) ?: 0,
            failed = raw.getOrNull(4)?.toInt()?.coerceAtLeast(0) ?: 0,
        )
    }

    fun isDone(): Boolean {
        if (closed.get() || handle == 0L) return true
        return runCatching { NativeLanScanner.nativeIsDone(handle) }.getOrDefault(true)
    }

    fun cancel() {
        if (!closed.get() && handle != 0L) {
            runCatching { NativeLanScanner.nativeCancel(handle) }
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true) && handle != 0L) {
            runCatching { NativeLanScanner.nativeDestroy(handle) }
        }
    }

    private companion object {
        const val STATUS_OPEN = 1
    }
}
