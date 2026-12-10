package com.swp81x.nrsuite.core.portal

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class HtmlTemplate(
    val id: String,
    val name: String,
    val uri: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * SAF-backed HTML template library under <NRSuite root>/Portals.
 *
 * The app stores the original display filename in the managed directory
 * instead of renaming the copy to an opaque generated ID. The same library is
 * shared by USB/Remote Captive Portal and Evil Twin; each feature only keeps
 * its own selected-template state.
 */
class HtmlTemplateStore(private val context: Context) {
    fun scan(rootUri: Uri): List<HtmlTemplate> {
        val directory = ensurePortalsDirectory(rootUri)
        return directory.listFiles()
            .asSequence()
            .filter { it.isFile }
            .filter { isHtmlTemplateFileName(it.name) }
            .map { document ->
                val name = document.name ?: "template.html"
                val size = document.length()
                HtmlTemplate(
                    id = document.uri.toString(),
                    name = name,
                    uri = document.uri.toString(),
                    sizeBytes = size,
                    sha256 = if (size in 1..MAX_TEMPLATE_BYTES) {
                        sha256Of(document.uri)
                    } else {
                        ""
                    },
                    createdAt = document.lastModified(),
                    updatedAt = document.lastModified(),
                )
            }
            .sortedWith(
                compareBy<HtmlTemplate> { it.name.lowercase() }
                    .thenByDescending { it.updatedAt },
            )
            .toList()
    }

    fun import(rootUri: Uri, name: String, input: InputStream): HtmlTemplate {
        val bytes = readBounded(input)
        require(bytes.isNotEmpty()) { "Template file is empty." }
        require(bytes.size <= MAX_TEMPLATE_BYTES) {
            "Template exceeds the ${MAX_TEMPLATE_BYTES / 1024} KB firmware limit."
        }
        validateUtf8(bytes)
        val sha256 = sha256Hex(bytes)
        val existing = scan(rootUri)
        val duplicate = existing.firstOrNull { it.sha256.equals(sha256, ignoreCase = true) }
        require(duplicate == null) {
            "Duplicate HTML content is already saved as '${duplicate?.name}'."
        }

        val directory = ensurePortalsDirectory(rootUri)
        val targetName = uniqueHtmlTemplateName(directory, normalizeHtmlTemplateName(name))
        val target = directory.createFile("text/html", targetName)
            ?: throw IOException("Could not create $targetName in NRSuite/Portals.")
        try {
            val output = context.contentResolver.openOutputStream(target.uri, "wt")
                ?: throw IOException("Could not write $targetName.")
            output.use { sink -> sink.write(bytes) }
        } catch (error: Throwable) {
            runCatching { target.delete() }
            throw error
        }
        val now = System.currentTimeMillis()
        return HtmlTemplate(
            id = target.uri.toString(),
            name = target.name ?: targetName,
            uri = target.uri.toString(),
            sizeBytes = target.length(),
            sha256 = sha256,
            createdAt = now,
            updatedAt = now,
        )
    }

    fun rename(id: String, newName: String) {
        val document = DocumentFile.fromSingleUri(context, Uri.parse(id))
            ?: throw IOException("Template no longer exists.")
        val parent = document.parentFile
            ?: throw IOException("Could not access NRSuite/Portals.")
        val targetName = normalizeHtmlTemplateName(newName)
        val existing = parent.findFile(targetName)
        if (existing != null && !existing.uri.toString().equals(id, ignoreCase = true)) {
            throw IOException("A template named $targetName already exists.")
        }
        if (!document.renameTo(targetName)) {
            throw IOException("Storage provider refused to rename the template.")
        }
    }

    fun delete(id: String) {
        val document = DocumentFile.fromSingleUri(context, Uri.parse(id))
            ?: throw IOException("Template no longer exists.")
        if (!document.delete()) {
            throw IOException("Storage provider refused to delete the template.")
        }
    }

    fun uri(template: HtmlTemplate): Uri = Uri.parse(template.uri)

    private fun ensurePortalsDirectory(rootUri: Uri): DocumentFile {
        val root = DocumentFile.fromTreeUri(context, rootUri)
            ?: throw IOException("Could not open the NRSuite root directory.")
        val existing = root.findFile(PORTALS_DIRECTORY)
        if (existing != null) {
            if (!existing.isDirectory) {
                throw IOException("NRSuite/Portals is not a directory.")
            }
            return existing
        }
        return root.createDirectory(PORTALS_DIRECTORY)
            ?: throw IOException("Could not create NRSuite/Portals.")
    }

    private fun sha256Of(uri: Uri): String = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.orEmpty()
    }.getOrDefault("")

    private fun readBounded(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        input.use { source ->
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_TEMPLATE_BYTES) {
                    throw IOException(
                        "Template exceeds the ${MAX_TEMPLATE_BYTES / 1024} KB firmware limit.",
                    )
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray()
    }

    private fun validateUtf8(bytes: ByteArray) {
        runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes))
        }.getOrElse {
            throw IOException("The selected template is not valid UTF-8 text.")
        }
    }

    companion object {
        const val MAX_TEMPLATE_BYTES = 24 * 1024
        const val WARN_TEMPLATE_BYTES = 16 * 1024
        private const val PORTALS_DIRECTORY = "Portals"

        fun isHtmlTemplateFileName(name: String?): Boolean {
            val extension = name
                ?.substringAfterLast('.', missingDelimiterValue = "")
                ?.lowercase()
                ?: return false
            return extension == "html" || extension == "htm"
        }

        fun normalizeHtmlTemplateName(raw: String): String {
            val cleaned = raw
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringAfterLast(':')
                .trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim('.', ' ')
                .take(80)
                .ifBlank { "template.html" }
            val extension = cleaned.substringAfterLast('.', "").lowercase()
            return when (extension) {
                "html", "htm" -> cleaned
                else -> "${cleaned.substringBeforeLast('.', cleaned)}.html"
            }
        }

        private fun uniqueHtmlTemplateName(directory: DocumentFile, requested: String): String {
            if (directory.findFile(requested) == null) return requested
            val extension = requested.substringAfterLast('.', "html")
            val base = requested.substringBeforeLast('.', requested)
            var index = 1
            while (true) {
                val candidate = "$base ($index).$extension"
                if (directory.findFile(candidate) == null) return candidate
                index++
            }
        }

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
    }
}
