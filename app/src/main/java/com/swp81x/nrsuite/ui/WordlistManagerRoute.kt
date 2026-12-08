package com.swp81x.nrsuite.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel

@Composable
internal fun WordlistManagerRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val libraryState by viewModel.wordlistLibraryState.collectAsState()
    val selectedWordlist by viewModel.crackerWordlist.collectAsState()

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                viewModel.app.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.importManagedWordlist(uri, null)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshManagedWordlists()
    }

    WordlistManagerScreen(
        state = libraryState,
        selectedWordlistUri = selectedWordlist?.uri?.toString(),
        onRefresh = viewModel::refreshManagedWordlists,
        onImport = { importPicker.launch(arrayOf("text/plain", "*/*")) },
        onDelete = viewModel::deleteManagedWordlist,
        onRename = viewModel::renameManagedWordlist,
        onUse = { wordlist ->
            viewModel.setCrackerWordlist(Uri.parse(wordlist.uri), wordlist.name)
            onOpenCracker()
        },
        modifier = modifier,
    )
}
