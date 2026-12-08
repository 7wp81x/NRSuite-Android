package com.swp81x.nrsuite.core.wpa

import java.io.BufferedReader
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException

/**
 * Offline wordlist runner for WPA2-PSK handshakes.
 *
 * Kotlin keeps ownership of the wordlist, validation, pause/stop, progress,
 * and result lifecycle. The optional native backend receives only bounded
 * batches of already-validated passphrases.
 */
object WpaCracker {

    data class Progress(
        val tested: Long,
        val elapsedMs: Long,
        val candidatesPerSecond: Double,
    )

    suspend fun crack(
        handshake: WpaHandshake,
        ssid: String,
        wordlist: BufferedReader,
        initialTested: Long = 0L,
        shouldStop: () -> Boolean,
        shouldPause: () -> Boolean = { false },
        backend: WpaCrackerBackend = WpaCrackerBackend.KOTLIN,
        workerCount: Int? = null,
        onProgress: (Progress) -> Unit,
    ): String? {
        if (!handshake.isComplete || ssid.isBlank()) return null

        val startNanos = System.nanoTime()
        val tested = AtomicLong(initialTested)
        val found = AtomicReference<String?>(null)
        val channel = Channel<String>(capacity = WORK_QUEUE_CAPACITY)
        val parallelism = (workerCount ?: defaultWorkerCount()).coerceIn(1, maxWorkerCount)
        val effectiveBackend = resolveBackend(backend)
        val nativeFailed = AtomicBoolean(false)

        try {
            coroutineScope {
                val producer = launch(Dispatchers.IO) {
                    try {
                        var firstLine = true
                        while (!shouldStop() && found.get() == null) {
                            awaitWhilePaused(shouldStop, shouldPause)
                            if (shouldStop()) break
                            var candidate = wordlist.readLine() ?: break
                            if (firstLine) {
                                candidate = candidate.removePrefix("\uFEFF")
                                firstLine = false
                            }
                            if (candidate.isEmpty()) continue
                            channel.send(candidate)
                        }
                    } catch (_: ClosedSendChannelException) {
                        // A worker found the password and closed the queue.
                    } finally {
                        channel.close()
                    }
                }

                repeat(parallelism) {
                    launch(Dispatchers.Default) {
                        val batch = ArrayList<String>(BATCH_SIZE)
                        try {
                            for (candidate in channel) {
                                awaitWhilePaused(shouldStop, shouldPause)
                                if (shouldStop() || found.get() != null) break

                                val testedNow = tested.incrementAndGet()
                                if (WpaHandshakeVerifier.isValidPassphrase(candidate)) {
                                    batch.add(candidate)
                                }

                                if (batch.size >= BATCH_SIZE) {
                                    val match = verifyCandidates(
                                        handshake = handshake,
                                        ssid = ssid,
                                        candidates = batch,
                                        backend = effectiveBackend,
                                        nativeFailed = nativeFailed,
                                    )
                                    batch.clear()
                                    if (match != null) {
                                        found.compareAndSet(null, match)
                                        channel.close()
                                        break
                                    }
                                    emitProgress(startNanos, testedNow, onProgress)
                                }

                                if ((testedNow - initialTested) % PROGRESS_INTERVAL == 0L) {
                                    emitProgress(startNanos, testedNow, onProgress)
                                }
                            }

                            if (batch.isNotEmpty() && !shouldStop() && found.get() == null) {
                                val match = verifyCandidates(
                                    handshake = handshake,
                                    ssid = ssid,
                                    candidates = batch,
                                    backend = effectiveBackend,
                                    nativeFailed = nativeFailed,
                                )
                                if (match != null) {
                                    found.compareAndSet(null, match)
                                    channel.close()
                                }
                            }
                        } finally {
                            channel.close()
                        }
                    }
                }

                producer.join()
            }
        } finally {
            runCatching { wordlist.close() }
        }

        emitProgress(startNanos, tested.get(), onProgress)
        return found.get()
    }

    private fun verifyCandidates(
        handshake: WpaHandshake,
        ssid: String,
        candidates: List<String>,
        backend: WpaCrackerBackend,
        nativeFailed: AtomicBoolean,
    ): String? {
        if (backend == WpaCrackerBackend.NATIVE && !nativeFailed.get()) {
            try {
                return NativeWpaCracker.verifyBatch(handshake, ssid, candidates)
            } catch (_: Throwable) {
                // Keep the run alive on the Kotlin path if the native bridge is
                // unavailable on a particular ABI/device.
                nativeFailed.set(true)
            }
        }
        return WpaHandshakeVerifier.verifyBatch(handshake, ssid, candidates)
    }

    private fun resolveBackend(requested: WpaCrackerBackend): WpaCrackerBackend = when {
        requested == WpaCrackerBackend.KOTLIN -> WpaCrackerBackend.KOTLIN
        NativeWpaCracker.isAvailable -> WpaCrackerBackend.NATIVE
        else -> WpaCrackerBackend.KOTLIN
    }

    private suspend fun awaitWhilePaused(
        shouldStop: () -> Boolean,
        shouldPause: () -> Boolean,
    ) {
        while (shouldPause() && !shouldStop()) {
            delay(PAUSE_POLL_MS)
        }
    }

    private fun emitProgress(
        startNanos: Long,
        tested: Long,
        onProgress: (Progress) -> Unit,
    ) {
        val elapsedNanos = (System.nanoTime() - startNanos).coerceAtLeast(1L)
        val elapsedMs = elapsedNanos / 1_000_000L
        val perSecond = if (elapsedMs > 0) {
            (tested.toDouble() * 1000.0) / elapsedMs.toDouble()
        } else {
            0.0
        }
        onProgress(Progress(tested, elapsedMs, perSecond))
    }

    val availableProcessors: Int
        get() = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    val maxWorkerCount: Int
        get() = availableProcessors.coerceAtMost(MAX_WORKERS)

    fun defaultWorkerCount(): Int =
        availableProcessors.coerceAtMost(DEFAULT_WORKERS)

    private const val WORK_QUEUE_CAPACITY = 64
    private const val BATCH_SIZE = 64
    private const val PROGRESS_INTERVAL = 25L
    private const val DEFAULT_WORKERS = 4
    private const val MAX_WORKERS = 8
    private const val PAUSE_POLL_MS = 25L
}
