package com.swp81x.nrsuite.core.hardware

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class NativeProcessesTest {
    private class PendingProcess : Process() {
        @Volatile var running = true
        override fun getOutputStream() = ByteArrayOutputStream()
        override fun getInputStream() = ByteArrayInputStream(byteArrayOf())
        override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
        override fun waitFor(): Int { while (running) Thread.sleep(1); return 0 }
        override fun exitValue(): Int { if (running) throw IllegalThreadStateException(); return 0 }
        override fun destroy() { running = false }
    }

    @Test fun liveAndExitedProcessesAreDistinguished() {
        val process = PendingProcess()
        assertTrue(NativeProcesses.isAlive(process))
        process.running = false
        assertFalse(NativeProcesses.isAlive(process))
    }

    @Test fun zeroDeadlineDoesNotWaitForALiveProcess() {
        assertFalse(NativeProcesses.waitFor(PendingProcess(), 0, TimeUnit.MILLISECONDS))
    }

    @Test fun completionBeforeDeadlineIsObserved() {
        val process = PendingProcess()
        val worker = Thread { Thread.sleep(20); process.running = false }.apply { start() }
        try { assertTrue(NativeProcesses.waitFor(process, 2, TimeUnit.SECONDS)) }
        finally { worker.join() }
    }

    @Test fun stderrIsDrainedWithoutMixingWithStdout() {
        val folder = Files.createTempDirectory("native-process-test").toFile()
        try {
            val java = File(System.getProperty("java.home"), "bin/" + if (System.getProperty("os.name").startsWith("Windows")) "java.exe" else "java")
            val diagnostics = File(folder, "stderr.txt")
            val process = NativeProcesses.startWithErrorFile(ProcessBuilder(java.absolutePath, "-version"), diagnostics)
            assertTrue(NativeProcesses.waitFor(process, 10, TimeUnit.SECONDS))
            assertTrue(process.inputStream.readBytes().isEmpty())
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (diagnostics.length() == 0L && System.nanoTime() < deadline) Thread.sleep(10)
            assertTrue(diagnostics.readText().contains("version"))
        } finally { folder.deleteRecursively() }
    }
}
