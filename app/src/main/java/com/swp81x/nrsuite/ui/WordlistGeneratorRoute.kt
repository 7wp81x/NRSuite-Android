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
    modifier: Modifier = Modifier,
) {
    val state by viewModel.wordlistGeneratorState.collectAsState()
    var pendingOptions by remember { mutableStateOf<WordlistGeneratorOptions?>(null) }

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
                outputName = uri.lastPathSegment?.substringAfterLast('/')
                    ?: "nrsuite-wordlist.txt",
            )
        }
    }

    WordlistGeneratorScreen(
        state = state,
        nativeAvailable = viewModel.wordlistGeneratorNativeAvailable,
        onGenerate = { options ->
            pendingOptions = options
            outputPicker.launch("nrsuite-wordlist-${System.currentTimeMillis()}.txt")
        },
        onCancel = viewModel::cancelWordlistGeneration,
        modifier = modifier,
    )
}
