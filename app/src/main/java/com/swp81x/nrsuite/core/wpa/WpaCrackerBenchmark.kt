package com.swp81x.nrsuite.core.wpa

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WpaCrackerBenchmarkResult(
    val kotlinCandidatesPerSecond: Double,
    val nativeCandidatesPerSecond: Double,
    val durationSeconds: Int,
    val workers: Int,
) {
    val nativeSpeedup: Double
        get() = if (kotlinCandidatesPerSecond > 0.0) {
            nativeCandidatesPerSecond / kotlinCandidatesPerSecond
        } else {
            0.0
        }
}

/**
 * Measures both backends against the same synthetic, non-matching handshake.
 *
 * Wordlist I/O, persistence, and UI work are excluded. The same worker count
 * is used for each backend so the result reflects parallel scaling.
 */
internal object WpaCrackerBenchmarkRunner {
    suspend fun run(
        durationSeconds: Int,
        workerCount: Int,
    ): WpaCrackerBenchmarkResult? = withContext(Dispatchers.Default) {
        if (!NativeWpaCracker.isAvailable) return@withContext null

        val seconds = durationSeconds.coerceIn(1, MAX_DURATION_SECONDS)
        val workers = workerCount.coerceIn(1, WpaCracker.maxWorkerCount)
        val handshake = benchmarkHandshake()
        val candidateBatch = List(BATCH_SIZE) { index ->
            "nrsuite-benchmark-candidate-%02d".format(index)
        }

        WpaHandshakeVerifier.verifyBatch(handshake, SSID, candidateBatch)
        NativeWpaCracker.verifyBatch(handshake, SSID, candidateBatch)

        val kotlinRate = measure(
            durationSeconds = seconds,
            workers = workers,
        ) {
            if (WpaHandshakeVerifier.verifyBatch(handshake, SSID, candidateBatch) != null) {
                error("Benchmark candidate unexpectedly matched")
            }
        }
        val nativeRate = measure(
            durationSeconds = seconds,
            workers = workers,
        ) {
            if (NativeWpaCracker.verifyBatch(handshake, SSID, candidateBatch) != null) {
                error("Benchmark candidate unexpectedly matched")
            }
        }
        WpaCrackerBenchmarkResult(
            kotlinCandidatesPerSecond = kotlinRate,
            nativeCandidatesPerSecond = nativeRate,
            durationSeconds = seconds,
            workers = workers,
        )
    }

    private suspend fun measure(
        durationSeconds: Int,
        workers: Int,
        verifyBatch: () -> Unit,
    ): Double = coroutineScope {
        val tested = AtomicLong(0L)
        val start = System.nanoTime()
        val deadline = start + durationSeconds * 1_000_000_000L
        val jobs = (0 until workers).map {
            launch(Dispatchers.Default) {
                while (isActive && System.nanoTime() < deadline) {
                    verifyBatch()
                    tested.addAndGet(BATCH_SIZE.toLong())
                }
            }
        }
        jobs.joinAll()
        val elapsed = (System.nanoTime() - start).coerceAtLeast(1L)
        tested.get().toDouble() * 1_000_000_000.0 / elapsed.toDouble()
    }

    private fun benchmarkHandshake(): WpaHandshake {
        val bssid = byteArrayOf(0x02, 0x00, 0x00, 0x00, 0x00, 0x01)
        val station = byteArrayOf(0x02, 0x00, 0x00, 0x00, 0x00, 0x02)
        val aNonce = ByteArray(32) { (it * 3 + 1).toByte() }
        val sNonce = ByteArray(32) { (it * 5 + 7).toByte() }
        val eapol = ByteArray(128) { (it * 11 + 13).toByte() }
        val mic = ByteArray(16) { (it * 17 + 19).toByte() }
        return WpaHandshake(
            m1Bssid = bssid,
            m1Station = station,
            aNonce = aNonce,
            m1ReplayCounter = 1L,
            m2Bssid = bssid,
            m2Station = station,
            sNonce = sNonce,
            eapolM2 = eapol,
            mic = mic,
            m2ReplayCounter = 1L,
            keyDescriptorVersion = 2,
        )
    }

    private const val SSID = "NRSuite-Benchmark"
    private const val BATCH_SIZE = 32
    private const val MAX_DURATION_SECONDS = 30
}
