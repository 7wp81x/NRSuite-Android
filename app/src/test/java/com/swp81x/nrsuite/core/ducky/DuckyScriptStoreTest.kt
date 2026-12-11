package com.swp81x.nrsuite.core.ducky

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuckyScriptStoreTest {
    @Test
    fun saveListGetAndDeleteRoundTrip() {
        val dir = Files.createTempDirectory("nrsuite-ducky").toFile()
        try {
            val store = DuckyScriptStore(dir)
            val saved = store.save("Open Calculator", "DELAY 250\nSTRING calc\nENTER\n")

            assertEquals("Open Calculator", saved.name)
            assertEquals("DELAY 250\nSTRING calc\nENTER\n", saved.script)
            assertTrue(saved.sizeBytes > 0)
            assertTrue(saved.sha256.length == 64)
            assertEquals(saved, store.get("Open Calculator"))
            assertEquals(listOf(saved), store.list())
            assertTrue(store.delete("Open Calculator"))
            assertTrue(store.list().isEmpty())
            assertNull(store.get("Open Calculator"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun namesWithSpacesUnicodeAndPathCharactersRemainSafe() {
        val dir = Files.createTempDirectory("nrsuite-ducky-names").toFile()
        try {
            val store = DuckyScriptStore(dir)
            val name = "München/Test: \"payload\""
            store.save(name, "REM unicode ✓\n")

            assertEquals(name, store.list().single().name)
            assertEquals("REM unicode ✓\n", store.get(name)?.script)
            assertTrue(dir.listFiles().orEmpty().all { it.parentFile == dir && it.name.endsWith(".txt") })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun duplicateContentProducesStableHashes() {
        val dir = Files.createTempDirectory("nrsuite-ducky-hash").toFile()
        try {
            val store = DuckyScriptStore(dir)
            val first = store.save("One", "STRING same\n")
            val second = store.save("Two", "STRING same\n")

            assertEquals(first.sha256, second.sha256)
            assertFalse(first.sha256 == store.save("Three", "STRING different\n").sha256)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsBlankOversizedAndEmptyDirectoryOperationsSafely() {
        val dir = Files.createTempDirectory("nrsuite-ducky-invalid").toFile()
        try {
            val store = DuckyScriptStore(dir, maxScriptBytes = 8)
            assertThrows(IllegalArgumentException::class.java) { store.save("  ", "x") }
            assertThrows(IllegalArgumentException::class.java) {
                store.save("a".repeat(DuckyScriptStore.MAX_DUCKY_SCRIPT_NAME_LENGTH + 1), "x")
            }
            assertThrows(Exception::class.java) { store.save("Too large", "123456789") }
            assertTrue(store.list().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun storesOnlyTheExpectedPerPayloadFiles() {
        val dir = Files.createTempDirectory("nrsuite-ducky-files").toFile()
        try {
            val store = DuckyScriptStore(dir)
            store.save("Payload", "STRING test\n")
            store.save("Payload 2", "STRING test 2\n")

            assertEquals(2, dir.listFiles().orEmpty().count { it.isFile && it.extension == "txt" })
            assertEquals(listOf("Payload", "Payload 2"), store.list().map { it.name })
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun assertThrows(expected: Class<out Throwable>, block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            assertTrue(
                "Expected ${expected.simpleName}, got ${error.javaClass.simpleName}",
                expected.isInstance(error),
            )
            return
        }
        throw AssertionError("Expected ${expected.simpleName} to be thrown")
    }
}
