package com.swp81x.nrsuite.core.ducky

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

enum class DuckyScriptSource(val label: String) {
    DOWNLOADED("Downloaded"),
    USER_ADDED("User added"),
}

data class DuckyScriptEntry(
    val name: String,
    val script: String,
    val sizeBytes: Long,
    val updatedAt: Long,
    val sha256: String,
    val source: DuckyScriptSource = DuckyScriptSource.USER_ADDED,
    val localUri: String? = null,
    val catalogPayloadId: String? = null,
)

/**
 * File-backed DuckyScript payload library.
 *
 * Each payload is stored as a UTF-8 text file named with a URL-safe Base64
 * encoding of its display name. This keeps arbitrary user names safe on disk
 * without requiring a separate index that can drift from the payload files.
 */
class DuckyScriptStore(
    private val directory: File,
    private val maxScriptBytes: Int = MAX_DUCKY_SCRIPT_BYTES,
) {
    fun list(): List<DuckyScriptEntry> {
        if (!directory.exists()) return emptyList()
        return directory.listFiles()
            .orEmpty()
            .asSequence()
            .filter { it.isFile && it.extension.equals("txt", ignoreCase = true) }
            .mapNotNull { file -> runCatching { readEntry(file) }.getOrNull() }
            .sortedBy { it.name.lowercase(Locale.US) }
            .toList()
    }

    fun get(name: String): DuckyScriptEntry? {
        val cleanName = validateName(name)
        val file = fileFor(cleanName)
        if (!file.isFile) return null
        return runCatching { readEntry(file) }.getOrNull()
    }

    fun save(name: String, script: String): DuckyScriptEntry {
        val cleanName = validateName(name)
        val bytes = script.toByteArray(Charsets.UTF_8)
        if (bytes.size > maxScriptBytes) {
            throw IOException("DuckyScript exceeds the ${maxScriptBytes / 1024} KB limit.")
        }
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the DuckyScript library directory.")
        }

        val target = fileFor(cleanName)
        val temp = File.createTempFile("ducky-", ".tmp", directory)
        try {
            temp.writeBytes(bytes)
            if (target.exists() && !target.delete()) {
                throw IOException("Could not replace the existing DuckyScript file.")
            }
            if (!temp.renameTo(target)) {
                throw IOException("Could not finalize the DuckyScript file.")
            }
        } finally {
            if (temp.exists()) runCatching { temp.delete() }
        }
        return readEntry(target)
    }

    fun delete(name: String): Boolean {
        val cleanName = validateName(name)
        val file = fileFor(cleanName)
        return file.isFile && file.delete()
    }

    private fun readEntry(file: File): DuckyScriptEntry {
        val encodedName = file.nameWithoutExtension
        val decodedName = Base64.getUrlDecoder().decode(encodedName)
            .toString(Charsets.UTF_8)
        val bytes = file.readBytes()
        if (bytes.size > maxScriptBytes) {
            throw IOException("DuckyScript exceeds the library size limit.")
        }
        val script = bytes.toString(Charsets.UTF_8)
        return DuckyScriptEntry(
            name = decodedName,
            script = script,
            sizeBytes = bytes.size.toLong(),
            updatedAt = file.lastModified(),
            sha256 = sha256(bytes),
        )
    }

    private fun fileFor(name: String): File {
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(name.toByteArray(Charsets.UTF_8))
        return File(directory, "$encoded.txt")
    }

    private fun validateName(rawName: String): String {
        val name = rawName.trim()
        if (name.isBlank()) throw IllegalArgumentException("Script name cannot be blank.")
        if (name.length > MAX_DUCKY_SCRIPT_NAME_LENGTH) {
            throw IllegalArgumentException(
                "Script name must be ${MAX_DUCKY_SCRIPT_NAME_LENGTH} characters or fewer.",
            )
        }
        if (name.any { it.isISOControl() }) {
            throw IllegalArgumentException("Script name contains unsupported characters.")
        }
        return name
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val MAX_DUCKY_SCRIPT_BYTES = 256 * 1024
        const val MAX_DUCKY_SCRIPT_NAME_LENGTH = 128
    }
}
