package com.swp81x.nrsuite.feature.ir.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.feature.ir.IrRemoteSource
import com.swp81x.nrsuite.feature.ir.IrSearchCandidate
import com.swp81x.nrsuite.feature.ir.IrSearchRunState
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.feature.ir.api.IrFeatureApi
import com.swp81x.nrsuite.feature.ir.api.IrRouteSupport

@Composable
fun IrRemotesRoute(
    irFeature: IrFeatureApi,
    support: IrRouteSupport,
    openedFromFinder: Boolean,
    onOpenRemote: (String) -> Unit,
) {
    val irRemotes by irFeature.irRemotes.collectAsState()
    val irSelectedRemote by irFeature.irSelectedRemote.collectAsState()
    val irLoadingRemote by irFeature.irLoadingRemote.collectAsState()
    val irImporting by irFeature.irImporting.collectAsState()
    val irTransmitting by irFeature.irTransmitting.collectAsState()
    val irCapabilities by irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by irFeature.irTransmitBackend.collectAsState()
    val irLoopMode by irFeature.irLoopMode.collectAsState()
    val irActiveLoopSignalIds by irFeature.irActiveLoopSignalIds.collectAsState()
    val irLoopIntervalMs by irFeature.irLoopIntervalMs.collectAsState()
    val irScanProgress by irFeature.irScanProgress.collectAsState()
    val irErrorMessage by irFeature.irErrorMessage.collectAsState()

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
        onImport = irFeature::importIrFile,
        onRefreshLibrary = irFeature::refreshIrLibrary,
        onOpenRemote = onOpenRemote,
        openedFromFinder = openedFromFinder,
        onToggleFavorite = irFeature::toggleIrFavorite,
        onDeleteRemote = irFeature::deleteIrRemote,
        onSendSignal = irFeature::sendIrSignal,
        onToggleSignal = irFeature::toggleIrSignal,
        onSetLoopMode = irFeature::setIrLoopMode,
        onStopTransmission = irFeature::stopIrTransmission,
        onClearMessages = irFeature::clearIrMessages,
        modifier = Modifier,
    )
}

@Composable
fun IrSearchRoute(
    irFeature: IrFeatureApi,
    onOpenMarkedRemote: (IrSearchCandidate) -> Unit,
) {
    val irRemotes by irFeature.irRemotes.collectAsState()
    val irSearchState by irFeature.irSearchState.collectAsState()
    val irCommonButtonsState by irFeature.irCommonButtonsState.collectAsState()
    val irFinderCategory by irFeature.irFinderCategory.collectAsState()
    val irFinderBrand by irFeature.irFinderBrand.collectAsState()

    IrSearchScreen(
        remotes = irRemotes,
        state = irSearchState,
        commonButtonsState = irCommonButtonsState,
        initialCategory = irFinderCategory,
        initialBrand = irFinderBrand,
        onSelectionChanged = irFeature::setIrFinderSelection,
        onPrepareCommonButtons = irFeature::prepareIrCommonButtons,
        onRefreshCommonButtons = irFeature::refreshIrCommonButtons,
        onStart = irFeature::startIrSearch,
        onPause = irFeature::pauseIrSearch,
        onResume = irFeature::resumeIrSearch,
        onPrevious = irFeature::previousIrSearch,
        onNext = irFeature::nextIrSearch,
        onManualSend = irFeature::manualSendIrSearch,
        onToggleLoop = irFeature::toggleIrSearchLoop,
        onStop = irFeature::stopIrSearch,
        onFound = irFeature::markIrSearchFound,
        onOpenMarkedRemote = { candidate ->
            if (irSearchState.runState == IrSearchRunState.RUNNING) {
                irFeature.pauseIrSearch()
            }
            onOpenMarkedRemote(candidate)
        },
        onRemoveMarkedResult = { candidate ->
            irFeature.removeIrSearchMarkedResult(
                candidate.remoteId,
                candidate.buttonName,
            )
        },
        modifier = Modifier,
    )
}

@Composable
fun IrReceiverRoute(
    irFeature: IrFeatureApi,
    support: IrRouteSupport,
) {
    val irRemotes by irFeature.irRemotes.collectAsState()
    val irPendingCapture by irFeature.irPendingCapture.collectAsState()
    val irLearnedButtons by irFeature.irLearnedButtons.collectAsState()
    val irNextButtonNumber by irFeature.irNextButtonNumber.collectAsState()
    val irSavingReceivedRemote by irFeature.irSavingReceivedRemote.collectAsState()
    val irErrorMessage by irFeature.irErrorMessage.collectAsState()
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
        onRefresh = irFeature::refreshIrEsp32Status,
        onStartReceiver = irFeature::startIrEsp32Rx,
        onStopReceiver = irFeature::stopIrEsp32Rx,
        onSavePending = irFeature::savePendingIrButton,
        onDiscardPending = irFeature::discardPendingIrButton,
        onReplayPending = irFeature::replayPendingIrButton,
        onDeleteLearned = irFeature::deleteIrLearnedButton,
        onRenameLearned = irFeature::renameIrLearnedButton,
        onReplayLearned = irFeature::replayIrLearnedButton,
        onClearLearned = irFeature::clearIrLearnedButtons,
        onSaveRemote = irFeature::saveIrLearnedRemote,
        modifier = Modifier,
    )
}

@Composable
fun IrJammerRoute(
    irFeature: IrFeatureApi,
    support: IrRouteSupport,
) {
    val irJammerState by irFeature.irJammerState.collectAsState()
    IrJammerScreen(
        state = irJammerState,
        txAvailable = support.replayBackendAvailable,
        onStart = irFeature::startIrJammer,
        onStop = irFeature::stopIrJammer,
        modifier = Modifier,
    )
}

/**
 * IR configuration route. App-level storage/network state is supplied by the
 * composition root so this module never depends on MainViewModel.
 */
@Composable
fun IrConfigRoute(
    irFeature: IrFeatureApi,
    support: IrRouteSupport,
    exportDirectoryName: String,
    storageAccessIssue: String?,
    esp32: ConnectionState.Connected?,
    pairedRemoteTargetId: String,
    remoteTargetLabel: String,
    onChooseRootDirectory: () -> Unit,
    onCheckRemoteApi: () -> Unit,
) {
    val irCapabilities by irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by irFeature.irTransmitBackend.collectAsState()
    val irLoopIntervalMs by irFeature.irLoopIntervalMs.collectAsState()
    val irRemotes by irFeature.irRemotes.collectAsState()
    val irImporting by irFeature.irImporting.collectAsState()
    val irScanProgress by irFeature.irScanProgress.collectAsState()
    val irDatabaseState by irFeature.irDatabaseState.collectAsState()
    val irDatabaseMetadata by irFeature.irDatabaseMetadata.collectAsState()
    val irRemoteGpioStatus by irFeature.irRemoteGpioStatus.collectAsState()
    val irGpioConfigTarget by irFeature.irGpioConfigTarget.collectAsState()
    val irErrorMessage by irFeature.irErrorMessage.collectAsState()
    val irStatusMessage by irFeature.irStatusMessage.collectAsState()
    val irSavingEsp32Pins by irFeature.irSavingEsp32Pins.collectAsState()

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
        esp32 = esp32,
        remoteIrGpioStatus = irRemoteGpioStatus,
        irGpioConfigTarget = irGpioConfigTarget,
        remoteIrConfigReady = support.remoteIrConfigReady,
        pairedRemoteTargetId = pairedRemoteTargetId,
        errorMessage = irErrorMessage,
        statusMessage = irStatusMessage,
        savingPins = irSavingEsp32Pins,
        remoteIrReady = support.remoteIrReady,
        remoteTargetLabel = remoteTargetLabel,
        rootConfigured = exportDirectoryName != "Not configured",
        onChooseRootDirectory = onChooseRootDirectory,
        onSetBackend = irFeature::setIrTransmitBackend,
        onSetLoopInterval = irFeature::setIrLoopIntervalMs,
        onRefreshCapabilities = irFeature::refreshIrCapabilities,
        onRescanLibrary = irFeature::refreshIrLibrary,
        onDownloadIrDatabase = irFeature::downloadIrDatabase,
        onRetryIrDatabaseOperation = irFeature::retryIrDatabaseOperation,
        onCancelIrDatabaseOperation = irFeature::cancelIrDatabaseOperation,
        onImportIrZip = irFeature::importIrZip,
        onDeleteIrDatabase = irFeature::deleteIrDatabase,
        onRefreshEsp32Ir = irFeature::refreshIrEsp32Status,
        onSetIrEsp32Pins = irFeature::setIrEsp32Pins,
        onSelectIrGpioTarget = irFeature::setIrGpioConfigTarget,
        onCheckRemoteApi = onCheckRemoteApi,
        modifier = Modifier,
    )
}

@Composable
fun rememberIrUnavailableMessage(
    irFeature: IrFeatureApi,
    support: IrRouteSupport,
): String? {
    val irCapabilities by irFeature.irCapabilities.collectAsState()
    val irTransmitBackend by irFeature.irTransmitBackend.collectAsState()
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
