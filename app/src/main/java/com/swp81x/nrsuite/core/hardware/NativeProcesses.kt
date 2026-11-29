package com.swp81x.nrsuite.core.hardware

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Process deadlines and separate stderr without Android 8-only Process APIs. */
object NativeProcesses {
    fun isAlive(process: Process): Boolean = try {
        process.exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }

    @Throws(InterruptedException::class)
    fun waitFor(process: Process, timeout: Long, unit: TimeUnit): Boolean {
        val duration = unit.toNanos(timeout.coerceAtLeast(0))
        val started = System.nanoTime()
        while (isAlive(process)) {
            val remaining = duration - (System.nanoTime() - started)
            if (remaining <= 0) return false
            Thread.sleep(unitToMillis(remaining))
        }
        return true
    }

    private fun unitToMillis(nanoseconds: Long): Long =
        TimeUnit.NANOSECONDS.toMillis(nanoseconds).coerceIn(1, 50)

    fun startWithErrorFile(builder: ProcessBuilder, errorFile: File): Process {
        val output = errorFile.outputStream()
        val process = try {
            builder.start()
        } catch (failure: Exception) {
            output.close()
            throw failure
        }
        Thread {
            try {
                output.use { destination -> process.errorStream.use { it.copyTo(destination) } }
            } catch (_: IOException) {
                // Diagnostics may close while an owned process is stopping.
            }
        }.apply { isDaemon = true; name = "NRSuite-native-stderr"; start() }
        return process
    }
}
