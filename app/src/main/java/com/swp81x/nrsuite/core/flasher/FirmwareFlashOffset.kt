package com.swp81x.nrsuite.core.flasher

import java.util.Locale

internal const val FIRMWARE_FLASH_OFFSET_ALIGNMENT_BYTES = 4L
internal const val MAX_FIRMWARE_FLASH_OFFSET = Int.MAX_VALUE.toLong()

data class FirmwareFlashRange(
    val startAddress: Long,
    val imageSize: Long,
    val endAddressExclusive: Long,
    val flashSizeBytes: Long?,
) {
    val endAddressInclusive: Long
        get() = endAddressExclusive - 1L

    val boundsChecked: Boolean
        get() = flashSizeBytes != null && flashSizeBytes > 0L
}

data class FirmwareCustomOffsetValidation(
    val range: FirmwareFlashRange? = null,
    val error: String? = null,
) {
    val isValid: Boolean
        get() = range != null && error == null
}

internal fun parseFirmwareHexOffset(input: String): Long? {
    val normalized = input.trim()
        .removePrefix("0x")
        .removePrefix("0X")
    if (normalized.isBlank()) return null
    if (normalized.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
        return null
    }
    return normalized.toLongOrNull(16)?.takeIf { it >= 0L }
}

internal fun validateFirmwareCustomFlashOffset(
    input: String,
    imageSize: Long,
    flashSizeBytes: Long?,
): FirmwareCustomOffsetValidation {
    val offset = parseFirmwareHexOffset(input)
        ?: return FirmwareCustomOffsetValidation(
            error = "Enter a valid non-negative hexadecimal offset (for example 0x10000).",
        )
    return validateFirmwareFlashRange(
        offset = offset,
        imageSize = imageSize,
        flashSizeBytes = flashSizeBytes,
    )
}

internal fun validateFirmwareFlashRange(
    offset: Long,
    imageSize: Long,
    flashSizeBytes: Long?,
): FirmwareCustomOffsetValidation {
    if (offset < 0L) {
        return FirmwareCustomOffsetValidation(error = "Flash offset must be non-negative.")
    }
    if (offset > MAX_FIRMWARE_FLASH_OFFSET) {
        return FirmwareCustomOffsetValidation(
            error = "Flash offset is too large for the ESP32 ROM flasher.",
        )
    }
    if (offset % FIRMWARE_FLASH_OFFSET_ALIGNMENT_BYTES != 0L) {
        return FirmwareCustomOffsetValidation(
            error = "Flash offset must be ${FIRMWARE_FLASH_OFFSET_ALIGNMENT_BYTES}-byte aligned.",
        )
    }
    if (imageSize <= 0L) {
        return FirmwareCustomOffsetValidation(
            error = "The selected firmware image is empty or its size is unavailable.",
        )
    }
    if (offset > Long.MAX_VALUE - imageSize) {
        return FirmwareCustomOffsetValidation(error = "Flash range overflows the address space.")
    }

    val endAddressExclusive = offset + imageSize
    if (flashSizeBytes != null && flashSizeBytes > 0L) {
        if (offset >= flashSizeBytes) {
            return FirmwareCustomOffsetValidation(
                error = "Flash offset is outside the reported ${formatFirmwareHex(flashSizeBytes)} flash.",
            )
        }
        if (endAddressExclusive > flashSizeBytes) {
            return FirmwareCustomOffsetValidation(
                error = "Image ends at ${formatFirmwareHex(endAddressExclusive)} beyond the " +
                    "reported ${formatFirmwareHex(flashSizeBytes)} flash.",
            )
        }
    }

    return FirmwareCustomOffsetValidation(
        range = FirmwareFlashRange(
            startAddress = offset,
            imageSize = imageSize,
            endAddressExclusive = endAddressExclusive,
            flashSizeBytes = flashSizeBytes?.takeIf { it > 0L },
        ),
    )
}

internal fun formatFirmwareHex(value: Long): String =
    "0x" + value.toString(16).uppercase(Locale.US)

/**
 * Resolve the ROM flasher write address. Standard merged-image flashes keep
 * their historical 0x0 address; advanced custom-offset mode supplies the
 * already-validated offset explicitly.
 */
internal fun firmwareFlashWriteOffset(customOffset: Long?): Long = customOffset ?: 0L

/**
 * Manual bootloader recovery only helps when the serial/ROM handshake or write
 * path failed. Checksum, image, and offset validation failures must be fixed
 * before retrying, otherwise manual recovery just repeats the same safe abort.
 */
internal fun firmwareFlashFailureAllowsManualRecovery(status: String?): Boolean {
    if (status?.startsWith("Flash failed") != true) return false
    val normalized = status.lowercase(Locale.US)
    return !normalized.contains("sha-256 verification failed") &&
        !normalized.contains("invalid custom flash offset") &&
        !normalized.contains("firmware image targets") &&
        !normalized.contains("could not read the selected firmware image")
}
