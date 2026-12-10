package com.swp81x.nrsuite

import android.net.Uri
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.wordlist.NativeWordlistGenerator
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorStatus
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
    val duplicates: Long = 0L,
    val skipped: Long = 0L,
    val bytesWritten: Long = 0L,
    val outputName: String? = null,
    val outputUri: String? = null,
    val managedOutput: Boolean = false,
    val status: String = "Configure tokens and generate a wordlist.",
    val error: String? = null,
    val completed: Boolean = false,
    val limitReached: Boolean = false,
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
) {
    startWordlistGenerationInternal(
        options = options,
        fallbackOutputName = outputName,
        destination = WordlistGenerationDestination.Saf(outputUri),
    )
}

internal fun MainViewModel.startManagedWordlistGenerationImpl(
    options: WordlistGeneratorOptions,
    requestedName: String,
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
        destination = WordlistGenerationDestination.Managed(rootUri, requestedName),
    )
}

private fun MainViewModel.startWordlistGenerationInternal(
    options: WordlistGeneratorOptions,
    fallbackOutputName: String,
    destination: WordlistGenerationDestination,
) {
    if (_wordlistGeneratorRunning.value) return
    val validationError = options.validationError()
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

    val safeOutputName = safeWordlistName(fallbackOutputName)
    val temp = File(app.cacheDir, "wordlist-gen-${System.currentTimeMillis()}.txt")
    _wordlistGeneratorRunning.value = true
    _wordlistGeneratorState.value = WordlistGeneratorUiState(
        running = true,
        outputName = safeOutputName,
        status = "Generating…",
    )
    wordlistGeneratorJob = scope.launch(Dispatchers.IO) {
        val poll = launch {
            while (isActive && _wordlistGeneratorRunning.value) {
                val progress = NativeWordlistGenerator.progress()
                _wordlistGeneratorState.update { state ->
                    state.copy(
                        generated = progress.generated,
                        duplicates = progress.duplicates,
                        skipped = progress.skipped,
                        bytesWritten = progress.bytesWritten,
                    )
                }
                delay(200L)
            }
        }
        try {
            val result = NativeWordlistGenerator.generate(options, temp.absolutePath)
            poll.cancel()
            _wordlistGeneratorState.update {
                it.copy(
                    generated = result.generated,
                    duplicates = result.duplicates,
                    skipped = result.skipped,
                    bytesWritten = result.bytesWritten,
                )
            }
            when (result.status) {
                WordlistGeneratorStatus.SUCCESS,
                WordlistGeneratorStatus.LIMIT_REACHED,
                -> {
                    val saved = when (destination) {
                        is WordlistGenerationDestination.Saf -> {
                            copyGeneratedFileToUri(temp, destination.uri)
                            SavedGeneratedWordlist(
                                name = safeOutputName,
                                uri = destination.uri.toString(),
                                managed = false,
                            )
                        }
                        is WordlistGenerationDestination.Managed -> {
                            val item = storeTempWordlistInManagedDirectory(
                                rootUri = destination.rootUri,
                                requestedName = destination.requestedName,
                                temp = temp,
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
                            status = buildString {
                                append("Generated ${result.generated} candidates")
                                if (limitReached) append("; limit reached")
                                append(". Saved as ${saved.name}.")
                            },
                            completed = true,
                            limitReached = limitReached,
                            error = null,
                        )
                    }
                    appendLog(
                        "Wordlist generated: ${result.generated} candidate(s), " +
                            "${result.duplicates} duplicate(s), ${result.bytesWritten} bytes " +
                            "to ${saved.name}.",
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
            _wordlistGeneratorRunning.value = false
            _wordlistGeneratorState.update { it.copy(running = false) }
            wordlistGeneratorJob = null
        }
    }
}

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
