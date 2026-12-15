package com.swp81x.nrsuite

import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.wordlist.NativeWordlistGenerator
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorStatus
import com.swp81x.nrsuite.core.wordlist.WordlistOutputFormat
import com.swp81x.nrsuite.core.wordlist.estimateWordlistGeneration
import com.swp81x.nrsuite.core.wordlist.gzipWordlistFile
import com.swp81x.nrsuite.core.wordlist.normalizeWordlistOutputName
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WordlistGeneratorUiState(
    val running: Boolean = false,
    val generated: Long = 0L,
    val processed: Long = 0L,
    val duplicates: Long = 0L,
    val skipped: Long = 0L,
    val bytesWritten: Long = 0L,
    val outputName: String? = null,
    val outputUri: String? = null,
    val managedOutput: Boolean = false,
    val outputFormat: WordlistOutputFormat = WordlistOutputFormat.PLAIN_TEXT,
    val outputSizeBytes: Long = 0L,
    val status: String = "Configure tokens and generate a wordlist.",
    val error: String? = null,
    val completed: Boolean = false,
    val limitReached: Boolean = false,
    val counting: Boolean = false,
    val exactCount: Long? = null,
    val exactBytes: Long? = null,
    val exactCountStatus: String? = null,
    val exactCountLimitReached: Boolean = false,
    val exactCountOptions: WordlistGeneratorOptions? = null,
)

private sealed interface WordlistGenerationDestination {
    data class Saf(val uri: Uri) : WordlistGenerationDestination
    data class Managed(val rootUri: Uri, val requestedName: String) : WordlistGenerationDestination
}

private data class SavedGeneratedWordlist(
    val name: String,
    val uri: String,
    val managed: Boolean,
)

internal fun MainViewModel.startWordlistGenerationImpl(
    options: WordlistGeneratorOptions,
    outputUri: Uri,
    outputName: String,
    outputFormat: WordlistOutputFormat,
    overwriteExisting: Boolean = false,
) {
    startWordlistGenerationInternal(
        options = options,
        fallbackOutputName = outputName,
        outputFormat = outputFormat,
        overwriteExisting = overwriteExisting,
        destination = WordlistGenerationDestination.Saf(outputUri),
    )
}

internal fun MainViewModel.startManagedWordlistGenerationImpl(
    options: WordlistGeneratorOptions,
    requestedName: String,
    outputFormat: WordlistOutputFormat,
    overwriteExisting: Boolean = false,
) {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _wordlistGeneratorState.value = _wordlistGeneratorState.value.copy(
            error = "Choose the NRSuite root directory in Settings, or use the SAF fallback.",
        )
        return
    }
    startWordlistGenerationInternal(
        options = options,
        fallbackOutputName = requestedName,
        outputFormat = outputFormat,
        overwriteExisting = overwriteExisting,
        destination = WordlistGenerationDestination.Managed(rootUri, requestedName),
    )
}

private fun MainViewModel.startWordlistGenerationInternal(
    options: WordlistGeneratorOptions,
    fallbackOutputName: String,
    outputFormat: WordlistOutputFormat,
    overwriteExisting: Boolean,
    destination: WordlistGenerationDestination,
) {
    if (_wordlistGeneratorRunning.value) return
    val normalizedOptions = options.normalized()
    val validationError = normalizedOptions.validationError()
    if (validationError != null) {
        _wordlistGeneratorState.value = _wordlistGeneratorState.value.copy(error = validationError)
        return
    }
    if (!wordlistGeneratorNativeAvailable) {
        _wordlistGeneratorState.value = _wordlistGeneratorState.value.copy(
            error = "Native wordlist generator is unavailable on this device.",
        )
        return
    }
    val storageError = wordlistStoragePreflightError(normalizedOptions)
    if (storageError != null) {
        _wordlistGeneratorState.value = _wordlistGeneratorState.value.copy(error = storageError)
        return
    }

    val safeOutputName = safeWordlistName(
        normalizeWordlistOutputName(fallbackOutputName, outputFormat),
    )
    val temp = File(app.cacheDir, "wordlist-gen-${System.currentTimeMillis()}.txt")
    var compressedTemp: File? = null
    _wordlistGeneratorRunning.value = true
    _wordlistGeneratorState.value = WordlistGeneratorUiState(
        running = true,
        outputName = safeOutputName,
        outputFormat = outputFormat,
        status = "Generating…",
    )
    wordlistGeneratorJob = scope.launch(Dispatchers.IO) {
        // Exact-output previews are optional. If the user starts generation
        // while one is running, cancel it and wait for the native generator to
        // release its lock before entering the real generation pass.
        val activeCountJob = wordlistCountJob
        if (activeCountJob != null) {
            NativeWordlistGenerator.cancel()
            activeCountJob.join()
        }
        if (!_wordlistGeneratorRunning.value) {
            runCatching { temp.delete() }
            return@launch
        }
        _wordlistGeneratorState.update { it.copy(counting = false) }
        val poll = launch {
            while (isActive && _wordlistGeneratorRunning.value) {
                val progress = NativeWordlistGenerator.progress()
                _wordlistGeneratorState.update { state ->
                    state.copy(
                        generated = progress.generated,
                        processed = progress.processed,
                        duplicates = progress.duplicates,
                        skipped = progress.skipped,
                        bytesWritten = progress.bytesWritten,
                    )
                }
                delay(200L)
            }
        }
        try {
            val result = NativeWordlistGenerator.generate(normalizedOptions, temp.absolutePath)
            poll.cancel()
            _wordlistGeneratorState.update {
                it.copy(
                    generated = result.generated,
                    processed = result.processed,
                    duplicates = result.duplicates,
                    skipped = result.skipped,
                    bytesWritten = result.bytesWritten,
                )
            }
            when (result.status) {
                WordlistGeneratorStatus.SUCCESS,
                WordlistGeneratorStatus.LIMIT_REACHED,
                -> {
                    val artifact = if (outputFormat == WordlistOutputFormat.GZIP) {
                        File(
                            app.cacheDir,
                            "wordlist-gen-${System.currentTimeMillis()}.txt.gz",
                        ).also { target ->
                            gzipWordlistFile(temp, target)
                            compressedTemp = target
                        }
                    } else {
                        temp
                    }
                    val saved = when (destination) {
                        is WordlistGenerationDestination.Saf -> {
                            copyGeneratedFileToUri(artifact, destination.uri)
                            SavedGeneratedWordlist(
                                name = safeOutputName,
                                uri = destination.uri.toString(),
                                managed = false,
                            )
                        }
                        is WordlistGenerationDestination.Managed -> {
                            val item = storeTempWordlistInManagedDirectory(
                                rootUri = destination.rootUri,
                                requestedName = safeOutputName,
                                temp = artifact,
                                overwriteExisting = overwriteExisting,
                            )
                            refreshManagedWordlistsImpl()
                            SavedGeneratedWordlist(
                                name = item.name,
                                uri = item.uri,
                                managed = true,
                            )
                        }
                    }
                    val limitReached = result.status == WordlistGeneratorStatus.LIMIT_REACHED
                    _wordlistGeneratorState.update {
                        it.copy(
                            outputName = saved.name,
                            outputUri = saved.uri,
                            managedOutput = saved.managed,
                            outputFormat = outputFormat,
                            outputSizeBytes = artifact.length(),
                            status = if (limitReached) {
                                "Generation completed at the 500 MB output cap."
                            } else {
                                "Generation completed."
                            },
                            completed = true,
                            limitReached = limitReached,
                            error = null,
                        )
                    }
                    appendLog(
                        "Wordlist generated: ${result.generated} candidate(s), " +
                            "${result.duplicates} duplicate(s), ${result.bytesWritten} plaintext bytes; " +
                            "saved ${artifact.length()} bytes as ${saved.name} (${outputFormat.label}).",
                        level = LogLevel.SUCCESS,
                    )
                }

                WordlistGeneratorStatus.CANCELLED -> {
                    _wordlistGeneratorState.update {
                        it.copy(status = "Generation cancelled.", error = null)
                    }
                }

                WordlistGeneratorStatus.INVALID_INPUT -> error("Invalid generator input.")
                WordlistGeneratorStatus.IO_ERROR -> error("Could not write the generated wordlist.")
                WordlistGeneratorStatus.BUSY -> error("A wordlist generation is already running.")
                WordlistGeneratorStatus.MEMORY_ERROR -> error("Not enough memory for deduplication.")
                WordlistGeneratorStatus.UNAVAILABLE -> error("Native generator unavailable.")
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            _wordlistGeneratorState.update {
                it.copy(
                    status = "Generation failed.",
                    error = error.message ?: error.javaClass.simpleName,
                )
            }
        } finally {
            poll.cancel()
            runCatching { temp.delete() }
            compressedTemp?.let { runCatching { it.delete() } }
            _wordlistGeneratorRunning.value = false
            _wordlistGeneratorState.update { it.copy(running = false) }
            wordlistGeneratorJob = null
        }
    }
}

internal fun MainViewModel.countWordlistCandidatesImpl(options: WordlistGeneratorOptions) {
    if (_wordlistGeneratorRunning.value || _wordlistGeneratorState.value.counting) return
    val normalized = options.normalized()
    val validationError = normalized.validationError()
    if (validationError != null) {
        _wordlistGeneratorState.update {
            it.copy(exactCountStatus = validationError, exactCount = null, exactBytes = null)
        }
        return
    }
    _wordlistGeneratorState.update {
        it.copy(
            counting = true,
            exactCount = null,
            exactBytes = null,
            exactCountStatus = "Counting…",
            exactCountLimitReached = false,
            exactCountOptions = normalized,
            processed = 0L,
        )
    }
    wordlistCountJob = scope.launch(Dispatchers.IO) {
        val poll = launch {
            while (isActive && _wordlistGeneratorState.value.counting) {
                val progress = NativeWordlistGenerator.progress()
                _wordlistGeneratorState.update {
                    it.copy(
                        processed = progress.processed,
                        bytesWritten = progress.bytesWritten,
                        exactCountStatus = "Counting… ${progress.processed} candidate(s) checked",
                    )
                }
                delay(200L)
            }
        }
        try {
            val result = NativeWordlistGenerator.generate(
                options = normalized,
                outputPath = COUNT_ONLY_SINK_PATH,
                countOnly = true,
            )
            poll.cancel()
            when (result.status) {
                WordlistGeneratorStatus.SUCCESS,
                WordlistGeneratorStatus.LIMIT_REACHED,
                -> {
                    val limitReached = result.status == WordlistGeneratorStatus.LIMIT_REACHED
                    _wordlistGeneratorState.update {
                        it.copy(
                            exactCount = result.generated,
                            exactBytes = result.bytesWritten,
                            exactCountLimitReached = limitReached,
                            exactCountStatus = if (limitReached) {
                                "Exact count reached the 500 MB output cap."
                            } else {
                                "Exact count complete."
                            },
                        )
                    }
                    appendLog(
                        "Wordlist exact count: ${result.generated} candidate(s), " +
                            "${result.bytesWritten} output bytes" +
                            if (limitReached) " at the 500 MB cap." else ".",
                    )
                }
                WordlistGeneratorStatus.CANCELLED -> {
                    _wordlistGeneratorState.update {
                        it.copy(exactCountStatus = "Exact count cancelled.")
                    }
                }
                else -> {
                    _wordlistGeneratorState.update {
                        it.copy(exactCountStatus = "Exact count failed.")
                    }
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            _wordlistGeneratorState.update {
                it.copy(exactCountStatus = error.message ?: error.javaClass.simpleName)
            }
        } finally {
            poll.cancel()
            wordlistCountJob = null
            _wordlistGeneratorState.update { it.copy(counting = false) }
        }
    }
}

internal fun MainViewModel.cancelWordlistCandidateCountImpl() {
    if (!_wordlistGeneratorState.value.counting) return
    NativeWordlistGenerator.cancel()
    _wordlistGeneratorState.update { it.copy(exactCountStatus = "Cancelling exact count…") }
}

internal fun MainViewModel.clearWordlistExactCountImpl() {
    if (_wordlistGeneratorState.value.counting) return
    _wordlistGeneratorState.update {
        it.copy(
            exactCount = null,
            exactBytes = null,
            exactCountStatus = null,
            exactCountLimitReached = false,
            exactCountOptions = null,
        )
    }
}

private const val COUNT_ONLY_SINK_PATH = "/dev/null"

private fun MainViewModel.wordlistStoragePreflightError(
    options: com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions,
): String? {
    val estimate = estimateWordlistGeneration(options)
    val estimatedBytes = minOf(
        options.maxOutputBytes,
        estimate.estimatedOutputBytes.coerceAtLeast(options.minLength.toLong() + 1L),
    )
    val requiredBytes = estimatedBytes + STORAGE_HEADROOM_BYTES
    val cacheFree = runCatching { app.cacheDir.usableSpace }.getOrNull()
    if (cacheFree != null && cacheFree < requiredBytes) {
        return "Not enough cache storage to generate this wordlist. " +
            "Need ${formatGeneratorBytes(requiredBytes)}, available ${formatGeneratorBytes(cacheFree)}."
    }
    val targetFree = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val storage = app.getSystemService(StorageManager::class.java)
            storage?.getAllocatableBytes(StorageManager.UUID_DEFAULT)
        } else {
            Environment.getExternalStorageDirectory().usableSpace
        }
    }.getOrNull()
    if (targetFree != null && targetFree < requiredBytes) {
        return "Not enough target storage to generate this wordlist. " +
            "Need ${formatGeneratorBytes(requiredBytes)}, available ${formatGeneratorBytes(targetFree)}."
    }
    return null
}

private fun formatGeneratorBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1_048_576L -> "${formatGeneratorOneDecimal(safe / 1_048_576.0)} MB"
        safe >= 1_024L -> "${formatGeneratorOneDecimal(safe / 1_024.0)} KB"
        else -> "$safe B"
    }
}

private fun formatGeneratorOneDecimal(value: Double): String {
    val tenths = kotlin.math.round(value * 10.0).toLong()
    return "${tenths / 10}.${kotlin.math.abs(tenths % 10)}"
}

private const val STORAGE_HEADROOM_BYTES = 64L * 1024L * 1024L

internal fun MainViewModel.cancelWordlistGenerationImpl() {
    if (!_wordlistGeneratorRunning.value) return
    NativeWordlistGenerator.cancel()
    _wordlistGeneratorState.update { it.copy(status = "Cancelling…") }
}

private suspend fun MainViewModel.copyGeneratedFileToUri(temp: File, outputUri: Uri) {
    withContext(Dispatchers.IO) {
        if (!temp.exists() || temp.length() == 0L) {
            throw IOException("Generated wordlist is empty.")
        }
        val output = app.contentResolver.openOutputStream(outputUri, "wt")
            ?: throw IOException("Could not open the selected output file.")
        output.use { destination ->
            temp.inputStream().use { source -> source.copyTo(destination, 256 * 1024) }
        }
    }
}

private fun formatGeneratedWordlistSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}
