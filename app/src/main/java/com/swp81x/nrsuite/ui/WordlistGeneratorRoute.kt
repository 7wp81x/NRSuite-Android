package com.swp81x.nrsuite.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions

@Composable
internal fun WordlistGeneratorRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
    onOpenWordlistManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.wordlistGeneratorState.collectAsState()
    val exportDirectory by viewModel.exportDirectory.collectAsState()
    var pendingOptions by remember { mutableStateOf<WordlistGeneratorOptions?>(null) }
    var pendingFileName by remember { mutableStateOf("nrsuite-wordlist.txt") }

    val outputPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        val options = pendingOptions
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
            )
        }
    }

    WordlistGeneratorScreen(
        state = state,
        nativeAvailable = viewModel.wordlistGeneratorNativeAvailable,
        managedDestinationAvailable = exportDirectory != null,
        onGenerate = { options, fileName ->
            if (exportDirectory != null) {
                viewModel.startManagedWordlistGeneration(options, fileName)
            } else {
                pendingOptions = options
                pendingFileName = fileName
                outputPicker.launch(fileName)
            }
        },
        onCancel = viewModel::cancelWordlistGeneration,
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
