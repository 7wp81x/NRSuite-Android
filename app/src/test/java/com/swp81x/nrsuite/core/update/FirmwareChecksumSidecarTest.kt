package com.swp81x.nrsuite.core.update

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareChecksumSidecarTest {
    private val expected = "ab".repeat(32)

    @Test
    fun `sha256 utility hashes bytes deterministically`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb924" +
                "27ae41e4649b934ca495991b7852b855",
            ChecksumUtils.sha256(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223" +
                "b00361a396177a9cb410ff61f20015ad",
            ChecksumUtils.sha256("abc".toByteArray()),
        )
    }

    @Test
    fun `sidecar round trips and rejects malformed hashes`() {
        val dir = Files.createTempDirectory("nrsuite-checksum").toFile()
        try {
            val firmware = File(dir, "firmware.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            assertTrue(writeFirmwareChecksumSidecar(firmware, expected))
            assertEquals(expected, readFirmwareChecksumSidecar(firmware))

            assertFalse(writeFirmwareChecksumSidecar(firmware, "not-a-checksum"))
            firmwareChecksumSidecarFile(firmware).writeText("not-a-checksum  firmware.bin\n")
            assertNull(readFirmwareChecksumSidecar(firmware))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `missing sidecar returns null and deletion is safe`() {
        val dir = Files.createTempDirectory("nrsuite-checksum-missing").toFile()
        try {
            val firmware = File(dir, "firmware.bin").apply { writeBytes(byteArrayOf(1)) }
            assertNull(readFirmwareChecksumSidecar(firmware))
            deleteFirmwareChecksumSidecar(firmware)
            assertFalse(firmwareChecksumSidecarFile(firmware).exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
