package com.swp81x.nrsuite.core.flasher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareFlashOffsetTest {
    @Test
    fun `parses hexadecimal offsets with and without prefix`() {
        assertEquals(0x10000L, parseFirmwareHexOffset("0x10000"))
        assertEquals(0x10000L, parseFirmwareHexOffset("10000"))
        assertEquals(0x1AL, parseFirmwareHexOffset(" 0X1a "))
        assertEquals(0L, parseFirmwareHexOffset("0"))
    }

    @Test
    fun `rejects empty negative and invalid offsets`() {
        assertNull(parseFirmwareHexOffset(""))
        assertNull(parseFirmwareHexOffset("   "))
        assertNull(parseFirmwareHexOffset("-1"))
        assertNull(parseFirmwareHexOffset("0xZZ"))
        assertNull(parseFirmwareHexOffset("0x"))
    }

    @Test
    fun `calculates custom flash range and validates known bounds`() {
        val result = validateFirmwareCustomFlashOffset(
            input = "0x10000",
            imageSize = 0x2000,
            flashSizeBytes = 4L * 1024 * 1024,
        )

        assertTrue(result.isValid)
        assertEquals(0x10000L, result.range?.startAddress)
        assertEquals(0x12000L, result.range?.endAddressExclusive)
        assertEquals(0x11FFFL, result.range?.endAddressInclusive)
        assertTrue(result.range?.boundsChecked == true)
    }

    @Test
    fun `rejects misaligned offsets`() {
        val result = validateFirmwareCustomFlashOffset(
            input = "0x10001",
            imageSize = 0x100,
            flashSizeBytes = 4L * 1024 * 1024,
        )

        assertFalse(result.isValid)
        assertTrue(result.error.orEmpty().contains("4-byte aligned"))
    }

    @Test
    fun `rejects images that run past known flash size`() {
        val result = validateFirmwareCustomFlashOffset(
            input = "0x3FF000",
            imageSize = 0x2000,
            flashSizeBytes = 4L * 1024 * 1024,
        )

        assertFalse(result.isValid)
        assertTrue(result.error.orEmpty().contains("beyond the reported"))
    }

    @Test
    fun `allows unknown flash size but reports bounds were not checked`() {
        val result = validateFirmwareCustomFlashOffset(
            input = "0x10000",
            imageSize = 0x100,
            flashSizeBytes = null,
        )

        assertTrue(result.isValid)
        assertFalse(result.range?.boundsChecked == true)
    }

    @Test
    fun `rejects empty image and offset overflow`() {
        assertFalse(
            validateFirmwareCustomFlashOffset("0x0", imageSize = 0L, flashSizeBytes = null).isValid,
        )
        assertFalse(
            validateFirmwareFlashRange(
                offset = Long.MAX_VALUE - 1L,
                imageSize = 2L,
                flashSizeBytes = null,
            ).isValid,
        )
    }

    @Test
    fun `formats fixed-width hex addresses`() {
        assertEquals("0x10000", formatFirmwareHex(0x10000L))
        assertEquals("0x0", formatFirmwareHex(0L))
    }

    @Test
    fun `write plan preserves standard zero offset and forwards custom offset`() {
        assertEquals(0L, firmwareFlashWriteOffset(null))
        assertEquals(0x10000L, firmwareFlashWriteOffset(0x10000L))
    }

    @Test
    fun `manual recovery is only offered for transport and write failures`() {
        assertTrue(
            firmwareFlashFailureAllowsManualRecovery(
                "Flash failed: Failed to connect to ROM bootloader",
            ),
        )
        assertFalse(
            firmwareFlashFailureAllowsManualRecovery(
                "Flash failed: Firmware SHA-256 verification failed before flashing",
            ),
        )
        assertFalse(
            firmwareFlashFailureAllowsManualRecovery(
                "Flash failed: Invalid custom flash offset: not aligned",
            ),
        )
        assertFalse(firmwareFlashFailureAllowsManualRecovery(null))
        assertFalse(firmwareFlashFailureAllowsManualRecovery("Flash complete at 0x0"))
    }
}
