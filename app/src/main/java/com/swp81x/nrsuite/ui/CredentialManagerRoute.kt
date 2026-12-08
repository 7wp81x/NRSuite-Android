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
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist

@Composable
internal fun CredentialManagerRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sessions by viewModel.credentialSessions.collectAsState()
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

    CredentialManagerScreen(
        sessions = sessions,
        selectedWordlistUri = selectedWordlist?.uri?.toString(),
        wordlistLibrary = libraryState,
        onDeleteSession = viewModel::deleteCredentialSession,
        onClearAll = viewModel::clearCredentialSessions,
        onRemoveDuplicates = viewModel::removeDuplicateCredentialSessions,
        onRefreshWordlists = viewModel::refreshManagedWordlists,
        onImportWordlist = { importPicker.launch(arrayOf("text/plain", "*/*")) },
        onDeleteWordlist = viewModel::deleteManagedWordlist,
        onRenameWordlist = viewModel::renameManagedWordlist,
        onUseWordlist = { wordlist: ManagedWordlist ->
            viewModel.setCrackerWordlist(Uri.parse(wordlist.uri), wordlist.name)
            onOpenCracker()
        },
        modifier = modifier,
    )
}
