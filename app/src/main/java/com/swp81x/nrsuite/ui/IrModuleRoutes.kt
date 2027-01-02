package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.feature.ir.IrRemoteSource
import com.swp81x.nrsuite.feature.ir.IrSearchCandidate
import com.swp81x.nrsuite.feature.ir.IrSearchRunState
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.core.session.ConnectionState

@Composable
internal fun IrRemotesRoute(
    viewModel: MainViewModel,
    openedFromFinder: Boolean,
    onOpenRemote: (String) -> Unit,
) {
    val support = rememberIrRouteSupport(viewModel)
    val irRemotes by viewModel.irRemotes.collectAsState()
    val irSelectedRemote by viewModel.irSelectedRemote.collectAsState()
    val irLoadingRemote by viewModel.irLoadingRemote.collectAsState()
    val irImporting by viewModel.irImporting.collectAsState()
    val irTransmitting by viewModel.irTransmitting.collectAsState()
    val irCapabilities by viewModel.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irTransmitBackend.collectAsState()
    val irLoopMode by viewModel.irLoopMode.collectAsState()
    val irActiveLoopSignalIds by viewModel.irActiveLoopSignalIds.collectAsState()
    val irLoopIntervalMs by viewModel.irLoopIntervalMs.collectAsState()
    val irScanProgress by viewModel.irScanProgress.collectAsState()
    val irErrorMessage by viewModel.irErrorMessage.collectAsState()

    IrScreen(
        remotes = irRemotes,
        selectedRemote = irSelectedRemote,
        loadingRemote = irLoadingRemote,
        importing = irImporting,
        transmitting = irTransmitting,
        capabilities = irCapabilities,
        esp32IrReady = support.connected != null &&
            "ir_tx" in support.deviceFeatures && support.connected.irTxGpio != null,
        txAvailable = support.replayBackendAvailable,
        backend = irTransmitBackend,
        loopMode = irLoopMode,
        activeLoopSignalIds = irActiveLoopSignalIds,
        loopIntervalMs = irLoopIntervalMs,
        scanProgress = irScanProgress,
        errorMessage = irErrorMessage,
        onImport = viewModel::importIrFile,
        onRefreshLibrary = viewModel::refreshIrLibrary,
        onOpenRemote = onOpenRemote,
        openedFromFinder = openedFromFinder,
        onToggleFavorite = viewModel::toggleIrFavorite,
        onDeleteRemote = viewModel::deleteIrRemote,
        onSendSignal = viewModel::sendIrSignal,
        onToggleSignal = viewModel::toggleIrSignal,
        onSetLoopMode = viewModel::setIrLoopMode,
        onStopTransmission = viewModel::stopIrTransmission,
        onClearMessages = viewModel::clearIrMessages,
        modifier = Modifier,
    )
}

@Composable
internal fun IrSearchRoute(
    viewModel: MainViewModel,
    onOpenMarkedRemote: (IrSearchCandidate) -> Unit,
) {
    val irRemotes by viewModel.irRemotes.collectAsState()
    val irSearchState by viewModel.irSearchState.collectAsState()
    val irCommonButtonsState by viewModel.irCommonButtonsState.collectAsState()
    val irFinderCategory by viewModel.irFinderCategory.collectAsState()
    val irFinderBrand by viewModel.irFinderBrand.collectAsState()

    IrSearchScreen(
        remotes = irRemotes,
        state = irSearchState,
        commonButtonsState = irCommonButtonsState,
        initialCategory = irFinderCategory,
        initialBrand = irFinderBrand,
        onSelectionChanged = viewModel::setIrFinderSelection,
        onPrepareCommonButtons = viewModel::prepareIrCommonButtons,
        onRefreshCommonButtons = viewModel::refreshIrCommonButtons,
        onStart = viewModel::startIrSearch,
        onPause = viewModel::pauseIrSearch,
        onResume = viewModel::resumeIrSearch,
        onPrevious = viewModel::previousIrSearch,
        onNext = viewModel::nextIrSearch,
        onManualSend = viewModel::manualSendIrSearch,
        onToggleLoop = viewModel::toggleIrSearchLoop,
        onStop = viewModel::stopIrSearch,
        onFound = viewModel::markIrSearchFound,
        onOpenMarkedRemote = { candidate ->
            if (irSearchState.runState == IrSearchRunState.RUNNING) {
                viewModel.pauseIrSearch()
            }
            onOpenMarkedRemote(candidate)
        },
        onRemoveMarkedResult = { candidate ->
            viewModel.removeIrSearchMarkedResult(
                candidate.remoteId,
                candidate.buttonName,
            )
        },
        modifier = Modifier,
    )
}

@Composable
internal fun IrReceiverRoute(viewModel: MainViewModel) {
    val support = rememberIrRouteSupport(viewModel)
    val irRemotes by viewModel.irRemotes.collectAsState()
    val irPendingCapture by viewModel.irPendingCapture.collectAsState()
    val irLearnedButtons by viewModel.irLearnedButtons.collectAsState()
    val irNextButtonNumber by viewModel.irNextButtonNumber.collectAsState()
    val irSavingReceivedRemote by viewModel.irSavingReceivedRemote.collectAsState()
    val irErrorMessage by viewModel.irErrorMessage.collectAsState()
    val suggestedReceivedRemoteName = remember(irRemotes) {
        val existing = irRemotes.asSequence()
            .filter { it.source == IrRemoteSource.RECEIVED }
            .map { it.fileName.substringBeforeLast('.').lowercase() }
            .toSet()
        var number = 1
        while ("captured_remote_%02d".format(number) in existing) number++
        "captured_remote_%02d".format(number)
    }

    IrReceiverScreen(
        esp32 = support.connected,
        pendingCapture = irPendingCapture,
        learnedButtons = irLearnedButtons,
        nextButtonNumber = irNextButtonNumber,
        suggestedRemoteFileName = suggestedReceivedRemoteName,
        savingRemote = irSavingReceivedRemote,
        txAvailable = support.replayBackendAvailable,
        errorMessage = irErrorMessage,
        onRefresh = viewModel::refreshIrEsp32Status,
        onStartReceiver = viewModel::startIrEsp32Rx,
        onStopReceiver = viewModel::stopIrEsp32Rx,
        onSavePending = viewModel::savePendingIrButton,
        onDiscardPending = viewModel::discardPendingIrButton,
        onReplayPending = viewModel::replayPendingIrButton,
        onDeleteLearned = viewModel::deleteIrLearnedButton,
        onRenameLearned = viewModel::renameIrLearnedButton,
        onReplayLearned = viewModel::replayIrLearnedButton,
        onClearLearned = viewModel::clearIrLearnedButtons,
        onSaveRemote = viewModel::saveIrLearnedRemote,
        modifier = Modifier,
    )
}

@Composable
internal fun IrJammerRoute(viewModel: MainViewModel) {
    val support = rememberIrRouteSupport(viewModel)
    val irJammerState by viewModel.irJammerState.collectAsState()
    IrJammerScreen(
        state = irJammerState,
        txAvailable = support.replayBackendAvailable,
        onStart = viewModel::startIrJammer,
        onStop = viewModel::stopIrJammer,
        modifier = Modifier,
    )
}

/**
 * Immediate crash-trigger route: remote IR GPIO state, paired remote target
 * state, database state, and configuration callbacks are collected here so
 * they never contribute locals to the navigation shell.
 */
@Composable
internal fun IrConfigRoute(
    viewModel: MainViewModel,
    onChooseRootDirectory: () -> Unit,
) {
    val support = rememberIrRouteSupport(viewModel)
    val irCapabilities by viewModel.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irTransmitBackend.collectAsState()
    val irLoopIntervalMs by viewModel.irLoopIntervalMs.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val storageAccessIssue by viewModel.storageAccessIssue.collectAsState()
    val irRemotes by viewModel.irRemotes.collectAsState()
    val irImporting by viewModel.irImporting.collectAsState()
    val irScanProgress by viewModel.irScanProgress.collectAsState()
    val irDatabaseState by viewModel.irDatabaseState.collectAsState()
    val irDatabaseMetadata by viewModel.irDatabaseMetadata.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val irRemoteGpioStatus by viewModel.irRemoteGpioStatus.collectAsState()
    val irGpioConfigTarget by viewModel.irGpioConfigTarget.collectAsState()
    val networkModeProfile by viewModel.networkModeProfile.collectAsState()
    val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val irErrorMessage by viewModel.irErrorMessage.collectAsState()
    val irStatusMessage by viewModel.irStatusMessage.collectAsState()
    val irSavingEsp32Pins by viewModel.irSavingEsp32Pins.collectAsState()

    IrConfigScreen(
        capabilities = irCapabilities,
        backend = irTransmitBackend,
        loopIntervalMs = irLoopIntervalMs,
        exportDirectoryName = exportDirectoryName,
        storageAccessIssue = storageAccessIssue,
        remoteCount = irRemotes.size,
        importing = irImporting,
        scanProgress = irScanProgress,
        irDatabaseState = irDatabaseState,
        irDatabaseMetadata = irDatabaseMetadata,
        esp32 = connectionState as? ConnectionState.Connected,
        remoteIrGpioStatus = irRemoteGpioStatus,
        irGpioConfigTarget = irGpioConfigTarget,
        remoteIrConfigReady = support.remoteIrConfigReady,
        pairedRemoteTargetId = networkModeProfile.expectedDeviceId
            .ifBlank { activeNetworkDeviceId.orEmpty() },
        errorMessage = irErrorMessage,
        statusMessage = irStatusMessage,
        savingPins = irSavingEsp32Pins,
        remoteIrReady = support.remoteIrReady,
        remoteTargetLabel = networkModeProfile.expectedDeviceId,
        rootConfigured = exportDirectoryName != "Not configured",
        onChooseRootDirectory = onChooseRootDirectory,
        onSetBackend = viewModel::setIrTransmitBackend,
        onSetLoopInterval = viewModel::setIrLoopIntervalMs,
        onRefreshCapabilities = viewModel::refreshIrCapabilities,
        onRescanLibrary = viewModel::refreshIrLibrary,
        onDownloadIrDatabase = viewModel::downloadIrDatabase,
        onRetryIrDatabaseOperation = viewModel::retryIrDatabaseOperation,
        onCancelIrDatabaseOperation = viewModel::cancelIrDatabaseOperation,
        onImportIrZip = viewModel::importIrZip,
        onDeleteIrDatabase = viewModel::deleteIrDatabase,
        onRefreshEsp32Ir = viewModel::refreshIrEsp32Status,
        onSetIrEsp32Pins = viewModel::setIrEsp32Pins,
        onSelectIrGpioTarget = viewModel::setIrGpioConfigTarget,
        onCheckRemoteApi = viewModel::checkNetworkApi,
        modifier = Modifier,
    )
}

@Composable
internal fun rememberIrUnavailableMessage(viewModel: MainViewModel): String? {
    val support = rememberIrRouteSupport(viewModel)
    val irCapabilities by viewModel.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irTransmitBackend.collectAsState()
    val hasEsp32 = support.connected != null
    val hasEsp32IrTx = "ir_tx" in support.deviceFeatures
    val esp32IrTxReady = hasEsp32 && hasEsp32IrTx && support.connected?.irTxGpio != null
    return when (irTransmitBackend) {
        IrTransmitBackend.PHONE -> if (!irCapabilities.hasEmitter) {
            "This phone does not expose an IR emitter. Switch the IR backend to ESP32 IR or use a supported phone."
        } else {
            null
        }
        IrTransmitBackend.ESP32 -> when {
            !hasEsp32 -> "ESP32 IR is selected, but no ESP32 is connected."
            !hasEsp32IrTx -> "The connected firmware does not advertise IR TX support yet."
            support.connected?.irTxGpio == null ->
                "Configure the ESP32 IR TX GPIO in IR Configuration."
            !esp32IrTxReady -> "ESP32 IR TX is not ready."
            else -> null
        }
        IrTransmitBackend.REMOTE -> if (!support.remoteIrReady) {
            "Remote IR is unavailable. Pair a Remote Mode target and make sure its firmware advertises remote_ir_tx."
        } else {
            null
        }
        IrTransmitBackend.AUTO -> when {
            esp32IrTxReady -> null
            irCapabilities.hasEmitter -> null
            !hasEsp32 -> "No phone IR emitter detected. Connect an ESP32 with IR TX support or use a phone with an IR emitter."
            !hasEsp32IrTx -> "The connected firmware does not advertise IR TX support yet."
            support.connected?.irTxGpio == null ->
                "No phone IR emitter detected. Configure the ESP32 IR TX GPIO in IR Configuration."
            else -> null
        }
    }
}
