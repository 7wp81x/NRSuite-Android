package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.toNetworkTargetOrNull
import org.json.JSONObject

@Composable
internal fun WifiAutoAuditRoute(
    viewModel: MainViewModel,
    networks: List<JSONObject>,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.wifiAutoAuditState.collectAsState()
    val wordlistLibrary by viewModel.wordlistLibraryState.collectAsState()
    val targets = remember(networks) {
        networks.mapNotNull { it.toNetworkTargetOrNull() }
    }
    WifiAutoAuditScreen(
        state = state,
        networks = targets,
        managedWordlists = wordlistLibrary.wordlists,
        onScan = viewModel::scanWifiAutoAuditNetworks,
        onSelectTarget = viewModel::selectWifiAutoAuditTarget,
        onSelectWordlist = viewModel::selectWifiAutoAuditWordlist,
        onCaptureTimeoutChange = viewModel::setWifiAutoAuditCaptureTimeoutSeconds,
        onRefreshWordlists = viewModel::refreshManagedWordlists,
        onStart = viewModel::startWifiAutoAudit,
        onPause = viewModel::pauseWifiAutoAudit,
        onResume = viewModel::resumeWifiAutoAudit,
        onSkip = viewModel::skipWifiAutoAuditStage,
        onStop = viewModel::stopWifiAutoAudit,
        onResumeSession = viewModel::resumeWifiAutoAuditSession,
        onClearSessions = viewModel::clearWifiAutoAuditSessions,
        modifier = modifier,
    )
}
