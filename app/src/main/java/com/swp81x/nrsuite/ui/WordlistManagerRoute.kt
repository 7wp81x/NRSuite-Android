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
import com.swp81x.nrsuite.core.wordlist.CuratedWordlistSources

@Composable
internal fun WordlistManagerRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val libraryState by viewModel.wordlistLibraryState.collectAsState()
    val selectedWordlist by viewModel.crackerWordlist.collectAsState()
    val downloadState by viewModel.wordlistDownloadState.collectAsState()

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
        viewModel.loadWordlistDownloadState()
    }

    WordlistManagerScreen(
        state = libraryState,
        selectedWordlistUri = selectedWordlist?.uri?.toString(),
        downloadState = downloadState,
        downloadSources = CuratedWordlistSources.all,
        onRefresh = viewModel::refreshManagedWordlists,
        onImport = {
            importPicker.launch(
                arrayOf(
                    "text/plain",
                    "application/gzip",
                    "application/x-gzip",
                    "application/zip",
                    "application/octet-stream",
                    "*/*",
                ),
            )
        },
        onDownloadSource = viewModel::downloadWordlistSource,
        onCancelDownload = viewModel::cancelWordlistDownload,
        onUseDownloaded = { uri, name ->
            viewModel.setCrackerWordlist(Uri.parse(uri), name)
            onOpenCracker()
        },
        onDelete = viewModel::deleteManagedWordlist,
        onRename = viewModel::renameManagedWordlist,
        onUse = { wordlist ->
            viewModel.setCrackerWordlist(Uri.parse(wordlist.uri), wordlist.name)
            onOpenCracker()
        },
        modifier = modifier,
    )
}
