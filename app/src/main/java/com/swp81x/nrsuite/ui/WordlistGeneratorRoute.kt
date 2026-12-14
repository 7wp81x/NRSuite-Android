package com.swp81x.nrsuite.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.wordlist.SavedWordlistGeneratorConfig
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions
import com.swp81x.nrsuite.core.wordlist.WordlistOutputFormat
import com.swp81x.nrsuite.core.wordlist.normalizeWordlistOutputName

@Composable
internal fun WordlistGeneratorRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
    onOpenWordlistManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.wordlistGeneratorState.collectAsState()
    val exportDirectory by viewModel.exportDirectory.collectAsState()
    val wordlistLibrary by viewModel.wordlistLibraryState.collectAsState()
    var pendingOptions by remember { mutableStateOf<WordlistGeneratorOptions?>(null) }
    var pendingFileName by remember { mutableStateOf("nrsuite-wordlist.txt") }
    var pendingFormat by remember {
        mutableStateOf(WordlistOutputFormat.PLAIN_TEXT)
    }
    val initialGeneratorConfig = remember {
        viewModel.wordlistGeneratorPreferences.load()
    }

    fun startPendingGeneration(uri: Uri?) {
        val options = pendingOptions
        val format = pendingFormat
        pendingOptions = null
        if (uri != null && options != null) {
            runCatching {
                viewModel.app.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.startWordlistGeneration(
                options = options,
                outputUri = uri,
                outputName = pendingFileName,
                outputFormat = format,
            )
        }
    }

    val plainOutputPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            WordlistOutputFormat.PLAIN_TEXT.mimeType,
        ),
    ) { uri: Uri? -> startPendingGeneration(uri) }

    val gzipOutputPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            WordlistOutputFormat.GZIP.mimeType,
        ),
    ) { uri: Uri? -> startPendingGeneration(uri) }

    LaunchedEffect(Unit) {
        viewModel.refreshManagedWordlists()
    }

    WordlistGeneratorScreen(
        state = state,
        initialConfig = initialGeneratorConfig,
        onConfigChanged = viewModel.wordlistGeneratorPreferences::save,
        nativeAvailable = viewModel.wordlistGeneratorNativeAvailable,
        managedDestinationAvailable = exportDirectory != null,
        existingManagedWordlistNames = wordlistLibrary.wordlists.mapTo(mutableSetOf()) { it.name },
        onGenerate = { options, fileName, outputFormat, overwriteExisting ->
            val normalizedName = normalizeWordlistOutputName(fileName, outputFormat)
            if (exportDirectory != null) {
                viewModel.startManagedWordlistGeneration(
                    options = options,
                    outputName = normalizedName,
                    outputFormat = outputFormat,
                    overwriteExisting = overwriteExisting,
                )
            } else {
                pendingOptions = options
                pendingFileName = normalizedName
                pendingFormat = outputFormat
                when (outputFormat) {
                    WordlistOutputFormat.PLAIN_TEXT -> plainOutputPicker.launch(normalizedName)
                    WordlistOutputFormat.GZIP -> gzipOutputPicker.launch(normalizedName)
                }
            }
        },
        onCancel = viewModel::cancelWordlistGeneration,
        onCountExact = viewModel::countWordlistCandidates,
        onCancelExactCount = viewModel::cancelWordlistCandidateCount,
        onClearExactCount = viewModel::clearWordlistExactCount,
        onUseInCracker = {
            val uri = state.outputUri?.let(Uri::parse)
            val name = state.outputName
            if (uri != null && name != null) {
                viewModel.setCrackerWordlist(uri, name)
                onOpenCracker()
            }
        },
        onOpenWordlistManager = onOpenWordlistManager,
        modifier = modifier,
    )
}
