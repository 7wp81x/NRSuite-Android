package com.swp81x.nrsuite

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.wordlist.CuratedWordlistSources
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.core.wordlist.WordlistDownloadRecord
import com.swp81x.nrsuite.core.wordlist.WordlistSourceDownloader
import com.swp81x.nrsuite.core.wordlist.isWordlistFileName
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WordlistDownloadUiState(
    val running: Boolean = false,
    val activeSourceId: String? = null,
    val activeSourceName: String? = null,
    val bytesDownloaded: Long = 0L,
    val expectedBytes: Long = 0L,
    val status: String? = null,
    val error: String? = null,
    val lastDownloadedUri: String? = null,
    val lastDownloadedName: String? = null,
    val downloadedSourceIds: Set<String> = emptySet(),
) {
    val progressFraction: Float?
        get() = if (expectedBytes > 0L) {
            (bytesDownloaded.toDouble() / expectedBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
}

internal fun MainViewModel.loadWordlistDownloadStateImpl() {
    scope.launch(Dispatchers.IO) {
        val activeIds = wordlistDownloadMetadataStore.load().values
            .filter { record ->
                runCatching {
                    DocumentFile.fromSingleUri(app, Uri.parse(record.uri))?.exists() == true
                }.getOrDefault(false)
            }
            .map { it.sourceId }
            .toSet()
        _wordlistDownloadState.update { it.copy(downloadedSourceIds = activeIds) }
    }
}

internal fun MainViewModel.downloadWordlistSourceImpl(sourceId: String) {
    if (wordlistDownloadJob?.isActive == true) return
    val source = CuratedWordlistSources.byId(sourceId)
        ?: run {
            _wordlistDownloadState.update { it.copy(error = "Unknown wordlist source.") }
            return
        }
    val rootUri = _exportDirectory.value
        ?: run {
            _wordlistDownloadState.update {
                it.copy(error = "Choose the NRSuite root directory in Settings first.")
            }
            return
        }
    if (source.expectedSizeBytes > CuratedWordlistSources.MAX_SOURCE_BYTES) {
        _wordlistDownloadState.update {
            it.copy(error = "This wordlist exceeds the download size limit.")
        }
        return
    }
    val requiredCacheBytes = source.expectedSizeBytes + 1_048_576L
    val cacheUsable = app.cacheDir.usableSpace
    if (cacheUsable > 0L && cacheUsable < requiredCacheBytes) {
        _wordlistDownloadState.update {
            it.copy(error = "Not enough temporary storage for this wordlist download.")
        }
        return
    }

    _wordlistDownloadState.update {
        it.copy(
            running = true,
            activeSourceId = source.id,
            activeSourceName = source.displayName,
            bytesDownloaded = 0L,
            expectedBytes = source.expectedSizeBytes,
            status = "Downloading ${source.displayName}…",
            error = null,
            lastDownloadedUri = null,
            lastDownloadedName = null,
        )
    }
    wordlistDownloadJob = scope.launch(Dispatchers.IO) {
        var temp: File? = null
        try {
            val downloader = WordlistSourceDownloader(File(app.cacheDir, "wordlist-downloads"))
            val downloadedFile = downloader.download(source) { progress ->
                _wordlistDownloadState.update {
                    it.copy(
                        bytesDownloaded = progress.bytesDownloaded,
                        expectedBytes = progress.expectedBytes,
                    )
                }
            }
            temp = downloadedFile
            val duplicate = findManagedWordlistByHashImpl(
                rootUri = rootUri,
                sizeBytes = source.expectedSizeBytes,
                sha256 = source.expectedSha256,
            )
            if (duplicate != null) {
                wordlistDownloadMetadataStore.upsert(
                    WordlistDownloadRecord(
                        sourceId = source.id,
                        fileName = duplicate.name,
                        uri = duplicate.uri,
                        sha256 = source.expectedSha256,
                        sourceVersion = source.sourceVersion,
                        downloadedAt = System.currentTimeMillis(),
                    ),
                )
                _wordlistDownloadState.update {
                    it.copy(
                        running = false,
                        status = "Already available in NRSuite/Wordlists as ${duplicate.name}.",
                        error = null,
                        lastDownloadedUri = duplicate.uri,
                        lastDownloadedName = duplicate.name,
                        downloadedSourceIds = it.downloadedSourceIds + source.id,
                    )
                }
                return@launch
            }

            val item = storeTempWordlistInManagedDirectory(
                rootUri = rootUri,
                requestedName = source.fileName,
                temp = downloadedFile,
            )
            wordlistDownloadMetadataStore.upsert(
                WordlistDownloadRecord(
                    sourceId = source.id,
                    fileName = item.name,
                    uri = item.uri,
                    sha256 = source.expectedSha256,
                    sourceVersion = source.sourceVersion,
                    downloadedAt = System.currentTimeMillis(),
                ),
            )
            refreshManagedWordlistsImpl()
            val activeIds = wordlistDownloadMetadataStore.load()
                .filterValues { record ->
                    runCatching {
                        DocumentFile.fromSingleUri(app, Uri.parse(record.uri))?.exists() == true
                    }.getOrDefault(false)
                }
                .keys
            _wordlistDownloadState.update {
                it.copy(
                    running = false,
                    status = "Downloaded ${source.displayName} as ${item.name}.",
                    error = null,
                    lastDownloadedUri = item.uri,
                    lastDownloadedName = item.name,
                    downloadedSourceIds = activeIds,
                )
            }
            appendLog(
                "Downloaded wordlist ${item.name} from ${source.sourceName} " +
                    "(${source.licenseName}).",
                level = LogLevel.SUCCESS,
            )
        } catch (cancelled: CancellationException) {
            _wordlistDownloadState.update {
                it.copy(
                    running = false,
                    status = "Download cancelled.",
                    error = null,
                )
            }
            throw cancelled
        } catch (error: Throwable) {
            _wordlistDownloadState.update {
                it.copy(
                    running = false,
                    status = "Download failed.",
                    error = error.message ?: error.javaClass.simpleName,
                )
            }
            appendLog(
                "Wordlist download failed: ${error.message ?: error.javaClass.simpleName}",
                level = LogLevel.ERROR,
            )
        } finally {
            temp?.delete()
            wordlistDownloadJob = null
        }
    }
}

internal fun MainViewModel.cancelWordlistDownloadImpl() {
    if (wordlistDownloadJob?.isActive != true) return
    _wordlistDownloadState.update { it.copy(status = "Cancelling download…") }
    wordlistDownloadJob?.cancel()
}

private suspend fun MainViewModel.findManagedWordlistByHashImpl(
    rootUri: Uri,
    sizeBytes: Long,
    sha256: String,
): ManagedWordlist? = withContext(Dispatchers.IO) {
    val directory = ensureChildDirectory(rootUri, "Wordlists") ?: return@withContext null
    directory.listFiles()
        .asSequence()
        .filter { it.isFile && isWordlistFileName(it.name) && it.length() == sizeBytes }
        .firstOrNull { document ->
            sha256OfManagedDocument(document.uri)?.equals(sha256, ignoreCase = true) == true
        }
        ?.let { document ->
            ManagedWordlist(
                name = document.name ?: "wordlist.txt",
                uri = document.uri.toString(),
                sizeBytes = document.length(),
                lastModified = document.lastModified(),
            )
        }
}

private fun MainViewModel.sha256OfManagedDocument(uri: Uri): String? = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    app.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(128 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    } ?: throw IOException("Could not open managed wordlist.")
    digest.digest().joinToString("") { "%02x".format(it) }
}.getOrNull()
