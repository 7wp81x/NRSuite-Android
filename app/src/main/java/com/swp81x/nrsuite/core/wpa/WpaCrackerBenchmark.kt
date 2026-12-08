package com.swp81x.nrsuite.core.wpa

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WpaCrackerBenchmarkResult(
    val kotlinCandidatesPerSecond: Double,
    val nativeCandidatesPerSecond: Double,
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
 * This intentionally benchmarks only the bounded verification hot loop. Wordlist
 * I/O, session persistence, progress callbacks, and UI work are excluded.
 */
internal object WpaCrackerBenchmarkRunner {
    suspend fun run(): WpaCrackerBenchmarkResult? = withContext(Dispatchers.Default) {
        if (!NativeWpaCracker.isAvailable) return@withContext null

        val handshake = benchmarkHandshake()
        val candidates = List(BATCH_SIZE) { index ->
            "nrsuite-benchmark-candidate-%02d".format(index)
        }

        // Warm both paths before measuring so provider/JNI startup costs do not
        // dominate the first timed batch.
        WpaHandshakeVerifier.verifyBatch(handshake, SSID, candidates)
        NativeWpaCracker.verifyBatch(handshake, SSID, candidates)

        val kotlinRate = measure {
            WpaHandshakeVerifier.verifyBatch(handshake, SSID, candidates)
        }
        val nativeRate = measure {
            NativeWpaCracker.verifyBatch(handshake, SSID, candidates)
        }
        WpaCrackerBenchmarkResult(
            kotlinCandidatesPerSecond = kotlinRate,
            nativeCandidatesPerSecond = nativeRate,
        )
    }

    private inline fun measure(verifyBatch: () -> Unit): Double {
        var batches = 0L
        val start = System.nanoTime()
        var elapsedMs: Long
        do {
            verifyBatch()
            batches++
            elapsedMs = (System.nanoTime() - start) / 1_000_000L
        } while (elapsedMs < MIN_MEASURE_MS && batches < MAX_BATCHES)
        val elapsedNanos = (System.nanoTime() - start).coerceAtLeast(1L)
        val tested = batches * BATCH_SIZE
        return tested.toDouble() * 1_000_000_000.0 / elapsedNanos.toDouble()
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
    private const val MIN_MEASURE_MS = 400L
    private const val MAX_BATCHES = 16L
}
