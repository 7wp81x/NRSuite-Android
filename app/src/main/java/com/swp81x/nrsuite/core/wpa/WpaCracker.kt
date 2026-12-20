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
        val recentCandidatesPerSecond: Double,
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
        val effectiveBackend = resolveBackend(backend)
        val nativeFailed = AtomicBoolean(false)
        return crackWithVerifier(
            ssid = ssid,
            wordlist = wordlist,
            initialTested = initialTested,
            shouldStop = shouldStop,
            shouldPause = shouldPause,
            workerCount = workerCount,
            onProgress = onProgress,
            verifyBatch = { candidates ->
                verifyCandidates(
                    handshake = handshake,
                    ssid = ssid,
                    candidates = candidates,
                    backend = effectiveBackend,
                    nativeFailed = nativeFailed,
                )
            },
        )
    }

    suspend fun crackPmkid(
        pmkid: CapturedPmkid,
        ssid: String,
        wordlist: BufferedReader,
        initialTested: Long = 0L,
        shouldStop: () -> Boolean,
        shouldPause: () -> Boolean = { false },
        workerCount: Int? = null,
        onProgress: (Progress) -> Unit,
    ): String? {
        if (!pmkid.isValid || ssid.isBlank()) return null
        return crackWithVerifier(
            ssid = ssid,
            wordlist = wordlist,
            initialTested = initialTested,
            shouldStop = shouldStop,
            shouldPause = shouldPause,
            workerCount = workerCount,
            onProgress = onProgress,
            verifyBatch = { candidates -> PmkidVerifier.verifyBatch(pmkid, ssid, candidates) },
        )
    }

    private suspend fun crackWithVerifier(
        ssid: String,
        wordlist: BufferedReader,
        initialTested: Long,
        shouldStop: () -> Boolean,
        shouldPause: () -> Boolean,
        workerCount: Int?,
        onProgress: (Progress) -> Unit,
        verifyBatch: (List<String>) -> String?,
    ): String? {
        val startNanos = System.nanoTime()
        val tested = AtomicLong(initialTested)
        val found = AtomicReference<String?>(null)
        val channel = Channel<String>(capacity = WORK_QUEUE_CAPACITY)
        val parallelism = (workerCount ?: defaultWorkerCount()).coerceIn(1, maxWorkerCount)
        val progressReporter = ProgressReporter(
            startNanos = startNanos,
            initialTested = initialTested,
            onProgress = onProgress,
        )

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
                                    val match = verifyBatch(batch)
                                    batch.clear()
                                    if (match != null) {
                                        found.compareAndSet(null, match)
                                        channel.close()
                                        break
                                    }
                                    progressReporter.maybeEmit(tested.get())
                                }

                                if ((testedNow - initialTested) % PROGRESS_CHECK_INTERVAL == 0L) {
                                    progressReporter.maybeEmit(tested.get())
                                }
                            }

                            if (batch.isNotEmpty() && !shouldStop() && found.get() == null) {
                                val match = verifyBatch(batch)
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

        progressReporter.emit(tested.get(), force = true)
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

    private class ProgressReporter(
        private val startNanos: Long,
        initialTested: Long,
        private val onProgress: (Progress) -> Unit,
    ) {
        private var lastEmitNanos = startNanos
        private var lastTested = initialTested

        @Synchronized
        fun maybeEmit(tested: Long) {
            val now = System.nanoTime()
            if (now - lastEmitNanos < UI_PROGRESS_INTERVAL_NS) return
            emitLocked(tested, now)
        }

        @Synchronized
        fun emit(tested: Long, force: Boolean) {
            val now = System.nanoTime()
            if (!force && now - lastEmitNanos < UI_PROGRESS_INTERVAL_NS) return
            emitLocked(tested, now)
        }

        private fun emitLocked(tested: Long, now: Long) {
            val elapsedNanos = (now - startNanos).coerceAtLeast(1L)
            val recentNanos = (now - lastEmitNanos).coerceAtLeast(1L)
            val elapsedMs = elapsedNanos / 1_000_000L
            val overallRate = tested.toDouble() * 1_000_000_000.0 / elapsedNanos.toDouble()
            val recentRate = (tested - lastTested).coerceAtLeast(0L).toDouble() *
                1_000_000_000.0 / recentNanos.toDouble()
            onProgress(
                Progress(
                    tested = tested,
                    elapsedMs = elapsedMs,
                    candidatesPerSecond = overallRate,
                    recentCandidatesPerSecond = recentRate,
                ),
            )
            lastEmitNanos = now
            lastTested = tested
        }
    }

    val availableProcessors: Int
        get() = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    val maxWorkerCount: Int
        get() = availableProcessors.coerceAtMost(MAX_WORKERS)

    fun defaultWorkerCount(): Int =
        availableProcessors.coerceAtMost(DEFAULT_WORKERS)

    private const val WORK_QUEUE_CAPACITY = 64
    private const val BATCH_SIZE = 64
    private const val UI_PROGRESS_INTERVAL_NS = 500_000_000L
    private const val PROGRESS_CHECK_INTERVAL = 64L
    private const val DEFAULT_WORKERS = 4
    private const val MAX_WORKERS = 8
    private const val PAUSE_POLL_MS = 25L
}
