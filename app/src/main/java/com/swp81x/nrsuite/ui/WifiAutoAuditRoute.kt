package com.swp81x.nrsuite.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.ContinuousScanMode
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.onWifiAutoAuditScreenClosedImpl
import com.swp81x.nrsuite.onWifiAutoAuditScreenOpenedImpl
import com.swp81x.nrsuite.toNetworkTargetOrNull
import org.json.JSONObject

@Composable
internal fun WifiAutoAuditRoute(
    viewModel: MainViewModel,
    networks: List<JSONObject>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    ContinuousScanRouteEffect(viewModel, ContinuousScanMode.TARGETS)
    val state by viewModel.wifiAutoAuditState.collectAsState()
    val scanActive by viewModel.wifiContinuousScanActive.collectAsState()
    val moduleStartPending by viewModel.moduleStartPending.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val wordlistLibrary by viewModel.wordlistLibraryState.collectAsState()
    val htmlTemplates by viewModel.htmlTemplates.collectAsState()
    val evilTwinHtmlName by viewModel.evilTwinHtmlName.collectAsState()
    val evilTwinHtmlSize by viewModel.evilTwinHtmlSelectedSize.collectAsState()
    val evilTwinHtmlUploading by viewModel.evilTwinHtmlUploading.collectAsState()
    val evilTwinHtmlProgress by viewModel.evilTwinHtmlUploadProgress.collectAsState()
    val evilTwinHtmlComplete by viewModel.evilTwinHtmlComplete.collectAsState()
    val htmlTemplateMessage by viewModel.htmlTemplateMessage.collectAsState()
    val htmlTemplateMessageIsError by viewModel.htmlTemplateMessageIsError.collectAsState()
    val targets = remember(networks) {
        networks.mapNotNull { it.toNetworkTargetOrNull() }
    }
    val htmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setWifiAutoAuditCustomHtmlFile(uri, null)
        }
    }
    val wordlistPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setWifiAutoAuditCustomWordlist(uri, null)
        }
    }
    DisposableEffect(Unit) {
        viewModel.onWifiAutoAuditScreenOpenedImpl()
        onDispose { viewModel.onWifiAutoAuditScreenClosedImpl() }
    }
    WifiAutoAuditScreen(
        state = state,
        connected = connectionState is ConnectionState.Connected,
        networks = targets,
        managedWordlists = wordlistLibrary.wordlists,
        htmlTemplates = htmlTemplates,
        evilTwinHtmlName = evilTwinHtmlName,
        evilTwinHtmlSize = evilTwinHtmlSize,
        evilTwinHtmlUploading = evilTwinHtmlUploading,
        evilTwinHtmlProgress = evilTwinHtmlProgress,
        evilTwinHtmlComplete = evilTwinHtmlComplete,
        htmlTemplateMessage = htmlTemplateMessage,
        htmlTemplateMessageIsError = htmlTemplateMessageIsError,
        scanActive = scanActive,
        moduleStartPending = moduleStartPending,
        onScan = viewModel::startContinuousTargetScan,
        onStopScan = viewModel::stopContinuousScan,
        onSelectTarget = viewModel::selectWifiAutoAuditTarget,
        onSelectWordlist = viewModel::selectWifiAutoAuditWordlist,
        onCaptureTimeoutChange = viewModel::setWifiAutoAuditCaptureTimeoutSeconds,
        onWpsPixieEnabledChange = viewModel::setWifiAutoAuditWpsPixieEnabled,
        onWpsTimeoutChange = viewModel::setWifiAutoAuditWpsTimeoutSeconds,
        onPmkidEnabledChange = viewModel::setWifiAutoAuditPmkidEnabled,
        onCrackerEnabledChange = viewModel::setWifiAutoAuditCrackerEnabled,
        onEvilTwinEnabledChange = viewModel::setWifiAutoAuditEvilTwinEnabled,
        onEvilTwinTimeoutChange = viewModel::setWifiAutoAuditEvilTwinTimeoutSeconds,
        onDeauthAssistEnabledChange = viewModel::setWifiAutoAuditDeauthAssistEnabled,
        onDeauthCountChange = viewModel::setWifiAutoAuditDeauthCount,
        onRefreshWordlists = viewModel::refreshManagedWordlists,
        onRefreshHtmlTemplates = viewModel::refreshHtmlTemplates,
        onUseHtmlTemplate = viewModel::useHtmlTemplateForEvilTwin,
        onChooseEvilTwinHtml = {
            htmlPicker.launch(arrayOf("text/html", "text/plain", "application/octet-stream"))
        },
        onChooseCustomWordlist = {
            wordlistPicker.launch(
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
        onClearCustomWordlist = viewModel::clearWifiAutoAuditCustomWordlist,
        onStart = viewModel::startWifiAutoAudit,
        onPause = viewModel::pauseWifiAutoAudit,
        onResume = viewModel::resumeWifiAutoAudit,
        onSkip = viewModel::skipWifiAutoAuditStage,
        onStop = viewModel::stopWifiAutoAudit,
        onResumeSession = viewModel::resumeWifiAutoAuditSession,
        onDeleteSession = viewModel::deleteWifiAutoAuditSession,
        onClearSessions = viewModel::clearWifiAutoAuditSessions,
        modifier = modifier,
    )
}
