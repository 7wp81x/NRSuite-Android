package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel

@Composable
internal fun CredentialManagerRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val sessions by viewModel.credentialSessions.collectAsState()
    CredentialManagerScreen(
        sessions = sessions,
        onDeleteSession = viewModel::deleteCredentialSession,
        onClearAll = viewModel::clearCredentialSessions,
        onRemoveDuplicates = viewModel::removeDuplicateCredentialSessions,
        modifier = modifier,
    )
}
