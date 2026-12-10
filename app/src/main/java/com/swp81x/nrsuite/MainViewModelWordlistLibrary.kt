package com.swp81x.nrsuite

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.core.wordlist.WORDLIST_FILE_EXTENSIONS
import com.swp81x.nrsuite.core.wordlist.isWordlistFileName
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WordlistLibraryUiState(
    val loading: Boolean = false,
    val rootConfigured: Boolean = false,
    val wordlists: List<ManagedWordlist> = emptyList(),
    val message: String? = null,
    val error: String? = null,
)

internal fun MainViewModel.refreshManagedWordlistsImpl() {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _wordlistLibraryState.value = WordlistLibraryUiState(
            rootConfigured = false,
            error = "Choose the NRSuite root directory in Settings.",
        )
        return
    }
    _wordlistLibraryState.update { it.copy(loading = true, error = null, rootConfigured = true) }
    scope.launch(Dispatchers.IO) {
        runCatching {
            val directory = ensureChildDirectory(rootUri, "Wordlists")
                ?: throw IOException("Could not open or create NRSuite/Wordlists.")
            directory.listFiles()
                .asSequence()
                .filter { it.isFile }
                .filter { isWordlistFileName(it.name) }
                .map {
                    ManagedWordlist(
                        name = it.name ?: "wordlist.txt",
                        uri = it.uri.toString(),
                        sizeBytes = it.length(),
                        lastModified = it.lastModified(),
                    )
                }
                .sortedBy { it.name.lowercase() }
                .toList()
        }.onSuccess { wordlists ->
            _wordlistLibraryState.value = WordlistLibraryUiState(
                loading = false,
                rootConfigured = true,
                wordlists = wordlists,
                message = if (wordlists.isEmpty()) {
                    "No wordlists found in NRSuite/Wordlists."
                } else {
                    "${wordlists.size} managed wordlist(s)."
                },
            )
        }.onFailure { error ->
            _wordlistLibraryState.value = WordlistLibraryUiState(
                loading = false,
                rootConfigured = true,
                error = error.message ?: error.javaClass.simpleName,
            )
        }
    }
}

internal fun MainViewModel.importManagedWordlistImpl(uri: Uri, suppliedName: String?) {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _wordlistLibraryState.update {
            it.copy(error = "Choose the NRSuite root directory in Settings.")
        }
        return
    }
    _wordlistLibraryState.update { it.copy(loading = true, error = null, message = null) }
    scope.launch(Dispatchers.IO) {
        runCatching {
            val sourceName = selectDocumentDisplayName(
                suppliedName = suppliedName,
                queriedName = queryDocumentDisplayNameImpl(uri),
                uriLastPathSegment = uri.lastPathSegment,
                fallback = "wordlist.txt",
            )
            validatePlainTextWordlist(uri)
            val directory = ensureChildDirectory(rootUri, "Wordlists")
                ?: throw IOException("Could not open or create NRSuite/Wordlists.")
            val targetName = uniqueWordlistName(directory, safeWordlistName(sourceName))
            val target = directory.createFile("text/plain", targetName)
                ?: throw IOException("Could not create $targetName in NRSuite/Wordlists.")
            try {
                val input = app.contentResolver.openInputStream(uri)
                    ?: throw IOException("Could not open the selected wordlist.")
                val output = app.contentResolver.openOutputStream(target.uri, "wt")
                    ?: throw IOException("Could not write $targetName.")
                input.use { source -> output.use { sink -> source.copyTo(sink, 256 * 1024) } }
            } catch (error: Throwable) {
                runCatching { target.delete() }
                throw error
            }
            targetName
        }.onSuccess { name ->
            appendLog("Imported wordlist $name.", level = LogLevel.SUCCESS)
            _wordlistLibraryState.update {
                it.copy(loading = false, message = "Imported $name.")
            }
            refreshManagedWordlistsImpl()
        }.onFailure { error ->
            _wordlistLibraryState.update {
                it.copy(
                    loading = false,
                    error = "Wordlist import failed: ${error.message ?: error.javaClass.simpleName}",
                )
            }
        }
    }
}

internal fun MainViewModel.deleteManagedWordlistImpl(uriString: String) {
    scope.launch(Dispatchers.IO) {
        runCatching {
            val document = DocumentFile.fromSingleUri(app, Uri.parse(uriString))
                ?: throw IOException("Wordlist no longer exists.")
            if (!document.delete()) throw IOException("Storage provider refused to delete the wordlist.")
        }.onSuccess {
            _wordlistLibraryState.update { it.copy(message = "Wordlist deleted.") }
            refreshManagedWordlistsImpl()
        }.onFailure { error ->
            _wordlistLibraryState.update {
                it.copy(error = error.message ?: error.javaClass.simpleName)
            }
        }
    }
}

internal fun MainViewModel.renameManagedWordlistImpl(uriString: String, newName: String) {
    val cleanName = safeWordlistName(newName)
    scope.launch(Dispatchers.IO) {
        runCatching {
            val document = DocumentFile.fromSingleUri(app, Uri.parse(uriString))
                ?: throw IOException("Wordlist no longer exists.")
            val parent = document.parentFile
                ?: throw IOException("Could not access the Wordlists directory.")
            val existing = parent.findFile(cleanName)
            if (existing != null && !existing.uri.toString().equals(uriString, ignoreCase = true)) {
                throw IOException("A wordlist named $cleanName already exists.")
            }
            if (!document.renameTo(cleanName)) {
                throw IOException("Storage provider refused to rename the wordlist.")
            }
        }.onSuccess {
            _wordlistLibraryState.update { it.copy(message = "Wordlist renamed.") }
            refreshManagedWordlistsImpl()
        }.onFailure { error ->
            _wordlistLibraryState.update {
                it.copy(error = error.message ?: error.javaClass.simpleName)
            }
        }
    }
}

internal fun uniqueWordlistName(directory: DocumentFile, requested: String): String {
    if (directory.findFile(requested) == null) return requested
    val base = requested.substringBeforeLast('.', requested)
    val extension = requested.substringAfterLast('.', "txt")
    var index = 1
    while (true) {
        val candidate = "$base ($index).$extension"
        if (directory.findFile(candidate) == null) return candidate
        index++
    }
}

internal fun safeWordlistName(raw: String): String {
    val cleaned = raw.trim()
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim('.', ' ')
        .ifBlank { "wordlist.txt" }
    val extension = cleaned.substringAfterLast('.', "")
        .lowercase()
    return if (extension in WORDLIST_FILE_EXTENSIONS) {
        if (cleaned.contains('.')) cleaned else "$cleaned.txt"
    } else {
        "${cleaned.substringBeforeLast('.', cleaned)}.txt"
    }
}

internal suspend fun MainViewModel.storeTempWordlistInManagedDirectory(
    rootUri: Uri,
    requestedName: String,
    temp: File,
): ManagedWordlist = withContext(Dispatchers.IO) {
    if (!temp.exists() || temp.length() == 0L) {
        throw IOException("Generated or downloaded wordlist is empty.")
    }
    val directory = ensureChildDirectory(rootUri, "Wordlists")
        ?: throw IOException("Could not open or create NRSuite/Wordlists.")
    val targetName = uniqueWordlistName(directory, safeWordlistName(requestedName))
    val target = directory.createFile("text/plain", targetName)
        ?: throw IOException("Could not create $targetName in NRSuite/Wordlists.")
    try {
        val output = app.contentResolver.openOutputStream(target.uri, "wt")
            ?: throw IOException("Could not write $targetName.")
        temp.inputStream().use { source ->
            output.use { sink -> source.copyTo(sink, 256 * 1024) }
        }
    } catch (error: Throwable) {
        runCatching { target.delete() }
        throw error
    }
    ManagedWordlist(
        name = target.name ?: targetName,
        uri = target.uri.toString(),
        sizeBytes = target.length(),
        lastModified = target.lastModified(),
    )
}

private fun MainViewModel.validatePlainTextWordlist(uri: Uri) {
    val input = app.contentResolver.openInputStream(uri)
        ?: throw IOException("Could not open the selected wordlist.")
    val sample = input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var remaining = 64 * 1024
        while (remaining > 0) {
            val read = stream.read(buffer, 0, minOf(buffer.size, remaining))
            if (read < 0) break
            output.write(buffer, 0, read)
            remaining -= read
        }
        output.toByteArray()
    }
    if (sample.isEmpty()) throw IOException("The wordlist is empty.")
    if (sample.any { it == 0.toByte() }) throw IOException("Binary files are not supported.")
    val text = runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(sample))
            .toString()
    }.getOrElse {
        throw IOException("The selected file is not valid UTF-8 text.")
    }
    if (text.lineSequence().none { it.isNotBlank() }) {
        throw IOException("The wordlist has no non-empty lines.")
    }
}
