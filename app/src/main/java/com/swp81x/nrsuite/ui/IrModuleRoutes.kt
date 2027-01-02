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
    val irRemotes by viewModel.irFeature.irRemotes.collectAsState()
    val irSelectedRemote by viewModel.irFeature.irSelectedRemote.collectAsState()
    val irLoadingRemote by viewModel.irFeature.irLoadingRemote.collectAsState()
    val irImporting by viewModel.irFeature.irImporting.collectAsState()
    val irTransmitting by viewModel.irFeature.irTransmitting.collectAsState()
    val irCapabilities by viewModel.irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irFeature.irTransmitBackend.collectAsState()
    val irLoopMode by viewModel.irFeature.irLoopMode.collectAsState()
    val irActiveLoopSignalIds by viewModel.irFeature.irActiveLoopSignalIds.collectAsState()
    val irLoopIntervalMs by viewModel.irFeature.irLoopIntervalMs.collectAsState()
    val irScanProgress by viewModel.irFeature.irScanProgress.collectAsState()
    val irErrorMessage by viewModel.irFeature.irErrorMessage.collectAsState()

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
        onImport = viewModel.irFeature::importIrFile,
        onRefreshLibrary = viewModel.irFeature::refreshIrLibrary,
        onOpenRemote = onOpenRemote,
        openedFromFinder = openedFromFinder,
        onToggleFavorite = viewModel.irFeature::toggleIrFavorite,
        onDeleteRemote = viewModel.irFeature::deleteIrRemote,
        onSendSignal = viewModel.irFeature::sendIrSignal,
        onToggleSignal = viewModel.irFeature::toggleIrSignal,
        onSetLoopMode = viewModel.irFeature::setIrLoopMode,
        onStopTransmission = viewModel.irFeature::stopIrTransmission,
        onClearMessages = viewModel.irFeature::clearIrMessages,
        modifier = Modifier,
    )
}

@Composable
internal fun IrSearchRoute(
    viewModel: MainViewModel,
    onOpenMarkedRemote: (IrSearchCandidate) -> Unit,
) {
    val irRemotes by viewModel.irFeature.irRemotes.collectAsState()
    val irSearchState by viewModel.irFeature.irSearchState.collectAsState()
    val irCommonButtonsState by viewModel.irFeature.irCommonButtonsState.collectAsState()
    val irFinderCategory by viewModel.irFeature.irFinderCategory.collectAsState()
    val irFinderBrand by viewModel.irFeature.irFinderBrand.collectAsState()

    IrSearchScreen(
        remotes = irRemotes,
        state = irSearchState,
        commonButtonsState = irCommonButtonsState,
        initialCategory = irFinderCategory,
        initialBrand = irFinderBrand,
        onSelectionChanged = viewModel.irFeature::setIrFinderSelection,
        onPrepareCommonButtons = viewModel.irFeature::prepareIrCommonButtons,
        onRefreshCommonButtons = viewModel.irFeature::refreshIrCommonButtons,
        onStart = viewModel.irFeature::startIrSearch,
        onPause = viewModel.irFeature::pauseIrSearch,
        onResume = viewModel.irFeature::resumeIrSearch,
        onPrevious = viewModel.irFeature::previousIrSearch,
        onNext = viewModel.irFeature::nextIrSearch,
        onManualSend = viewModel.irFeature::manualSendIrSearch,
        onToggleLoop = viewModel.irFeature::toggleIrSearchLoop,
        onStop = viewModel.irFeature::stopIrSearch,
        onFound = viewModel.irFeature::markIrSearchFound,
        onOpenMarkedRemote = { candidate ->
            if (irSearchState.runState == IrSearchRunState.RUNNING) {
                viewModel.irFeature.pauseIrSearch()
            }
            onOpenMarkedRemote(candidate)
        },
        onRemoveMarkedResult = { candidate ->
            viewModel.irFeature.removeIrSearchMarkedResult(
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
    val irRemotes by viewModel.irFeature.irRemotes.collectAsState()
    val irPendingCapture by viewModel.irFeature.irPendingCapture.collectAsState()
    val irLearnedButtons by viewModel.irFeature.irLearnedButtons.collectAsState()
    val irNextButtonNumber by viewModel.irFeature.irNextButtonNumber.collectAsState()
    val irSavingReceivedRemote by viewModel.irFeature.irSavingReceivedRemote.collectAsState()
    val irErrorMessage by viewModel.irFeature.irErrorMessage.collectAsState()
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
        onRefresh = viewModel.irFeature::refreshIrEsp32Status,
        onStartReceiver = viewModel.irFeature::startIrEsp32Rx,
        onStopReceiver = viewModel.irFeature::stopIrEsp32Rx,
        onSavePending = viewModel.irFeature::savePendingIrButton,
        onDiscardPending = viewModel.irFeature::discardPendingIrButton,
        onReplayPending = viewModel.irFeature::replayPendingIrButton,
        onDeleteLearned = viewModel.irFeature::deleteIrLearnedButton,
        onRenameLearned = viewModel.irFeature::renameIrLearnedButton,
        onReplayLearned = viewModel.irFeature::replayIrLearnedButton,
        onClearLearned = viewModel.irFeature::clearIrLearnedButtons,
        onSaveRemote = viewModel.irFeature::saveIrLearnedRemote,
        modifier = Modifier,
    )
}

@Composable
internal fun IrJammerRoute(viewModel: MainViewModel) {
    val support = rememberIrRouteSupport(viewModel)
    val irJammerState by viewModel.irFeature.irJammerState.collectAsState()
    IrJammerScreen(
        state = irJammerState,
        txAvailable = support.replayBackendAvailable,
        onStart = viewModel.irFeature::startIrJammer,
        onStop = viewModel.irFeature::stopIrJammer,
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
    val irCapabilities by viewModel.irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irFeature.irTransmitBackend.collectAsState()
    val irLoopIntervalMs by viewModel.irFeature.irLoopIntervalMs.collectAsState()
    val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
    val storageAccessIssue by viewModel.storageAccessIssue.collectAsState()
    val irRemotes by viewModel.irFeature.irRemotes.collectAsState()
    val irImporting by viewModel.irFeature.irImporting.collectAsState()
    val irScanProgress by viewModel.irFeature.irScanProgress.collectAsState()
    val irDatabaseState by viewModel.irFeature.irDatabaseState.collectAsState()
    val irDatabaseMetadata by viewModel.irFeature.irDatabaseMetadata.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val irRemoteGpioStatus by viewModel.irFeature.irRemoteGpioStatus.collectAsState()
    val irGpioConfigTarget by viewModel.irFeature.irGpioConfigTarget.collectAsState()
    val networkModeProfile by viewModel.networkModeProfile.collectAsState()
    val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
    val irErrorMessage by viewModel.irFeature.irErrorMessage.collectAsState()
    val irStatusMessage by viewModel.irFeature.irStatusMessage.collectAsState()
    val irSavingEsp32Pins by viewModel.irFeature.irSavingEsp32Pins.collectAsState()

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
        onSetBackend = viewModel.irFeature::setIrTransmitBackend,
        onSetLoopInterval = viewModel.irFeature::setIrLoopIntervalMs,
        onRefreshCapabilities = viewModel.irFeature::refreshIrCapabilities,
        onRescanLibrary = viewModel.irFeature::refreshIrLibrary,
        onDownloadIrDatabase = viewModel.irFeature::downloadIrDatabase,
        onRetryIrDatabaseOperation = viewModel.irFeature::retryIrDatabaseOperation,
        onCancelIrDatabaseOperation = viewModel.irFeature::cancelIrDatabaseOperation,
        onImportIrZip = viewModel.irFeature::importIrZip,
        onDeleteIrDatabase = viewModel.irFeature::deleteIrDatabase,
        onRefreshEsp32Ir = viewModel.irFeature::refreshIrEsp32Status,
        onSetIrEsp32Pins = viewModel.irFeature::setIrEsp32Pins,
        onSelectIrGpioTarget = viewModel.irFeature::setIrGpioConfigTarget,
        onCheckRemoteApi = viewModel::checkNetworkApi,
        modifier = Modifier,
    )
}

@Composable
internal fun rememberIrUnavailableMessage(viewModel: MainViewModel): String? {
    val support = rememberIrRouteSupport(viewModel)
    val irCapabilities by viewModel.irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by viewModel.irFeature.irTransmitBackend.collectAsState()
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
