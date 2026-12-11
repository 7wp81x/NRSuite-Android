package com.swp81x.nrsuite.core.update

import java.io.File

/**
 * Sidecar checksum for downloaded firmware files. Download-time verification
 * pins the expected hash locally so the flasher can re-check the bytes before
 * writing, even after an app restart.
 */
internal fun firmwareChecksumSidecarFile(firmwareFile: File): File =
    File(firmwareFile.parentFile, "${firmwareFile.name}.sha256")

internal fun readFirmwareChecksumSidecar(firmwareFile: File): String? {
    val sidecar = firmwareChecksumSidecarFile(firmwareFile)
    if (!sidecar.isFile) return null
    return runCatching {
        ChecksumUtils.expectedHashFor(
            sumsText = sidecar.readText(),
            fileName = firmwareFile.name,
        )
    }.getOrNull()?.takeIf(::isFirmwareSha256Hex)
}

internal fun writeFirmwareChecksumSidecar(
    firmwareFile: File,
    expectedSha256: String,
): Boolean {
    if (!isFirmwareSha256Hex(expectedSha256) || !firmwareFile.isFile) return false
    val sidecar = firmwareChecksumSidecarFile(firmwareFile)
    return runCatching {
        sidecar.writeText("${expectedSha256.lowercase()}  ${firmwareFile.name}\n")
        true
    }.getOrDefault(false)
}

internal fun deleteFirmwareChecksumSidecar(firmwareFile: File) {
    runCatching { firmwareChecksumSidecarFile(firmwareFile).delete() }
}

internal fun isFirmwareSha256Hex(value: String): Boolean =
    value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
