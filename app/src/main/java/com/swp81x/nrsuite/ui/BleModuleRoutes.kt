package com.swp81x.nrsuite.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.ble.BleScanOwner
import com.swp81x.nrsuite.core.session.ConnectionState

@Composable
internal fun TrackerDetectorModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val bleScanRunning by viewModel.bleScanRunning.collectAsState()
    val bleScanOwner by viewModel.bleScanOwner.collectAsState()
    val trackerObservations by viewModel.trackerObservations.collectAsState()
    TrackerDetectorScreen(
        connected = connectionState is ConnectionState.Connected,
        scanning = bleScanRunning && bleScanOwner == BleScanOwner.TRACKER_DETECTOR,
        trackers = trackerObservations,
        onStart = { viewModel.startBleScan(true, BleScanOwner.TRACKER_DETECTOR) },
        onStop = { viewModel.stopBleScan(BleScanOwner.TRACKER_DETECTOR) },
        onClear = viewModel::clearTrackers,
        modifier = Modifier,
    )
}

@Composable
internal fun BleProfileModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val bleProfileRunning by viewModel.bleProfileRunning.collectAsState()
    val bleScanStarting by viewModel.bleScanStarting.collectAsState()
    val bleScanRunning by viewModel.bleScanRunning.collectAsState()
    val bleScanStopping by viewModel.bleScanStopping.collectAsState()
    val bleScanOwner by viewModel.bleScanOwner.collectAsState()
    val bleScanActive by viewModel.bleScanActive.collectAsState()
    val bleScanDevices by viewModel.bleScanDevices.collectAsState()
    val bleProfileTarget by viewModel.bleProfileTarget.collectAsState()
    val bleProfileServices by viewModel.bleProfileServices.collectAsState()
    val bleProfileStatus by viewModel.bleProfileStatus.collectAsState()
    BleProfileScreen(
        connected = connectionState is ConnectionState.Connected,
        running = bleProfileRunning,
        scanStarting = bleScanStarting && bleScanOwner == BleScanOwner.PROFILE,
        scanRunning = bleScanRunning && bleScanOwner == BleScanOwner.PROFILE,
        scanStopping = bleScanStopping && bleScanOwner == BleScanOwner.PROFILE,
        target = bleProfileTarget,
        devices = bleScanDevices,
        services = bleProfileServices,
        status = bleProfileStatus,
        onSelectTarget = viewModel::selectBleProfileTarget,
        onStartScan = { viewModel.startBleScan(bleScanActive, BleScanOwner.PROFILE) },
        onStopScan = { viewModel.stopBleScan(BleScanOwner.PROFILE) },
        onStart = viewModel::startBleProfile,
        onStop = viewModel::stopBleProfile,
        onClear = viewModel::clearBleProfile,
        modifier = Modifier,
    )
}

@Composable
internal fun BleScannerModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val bleScanStarting by viewModel.bleScanStarting.collectAsState()
    val bleScanRunning by viewModel.bleScanRunning.collectAsState()
    val bleScanStopping by viewModel.bleScanStopping.collectAsState()
    val bleScanOwner by viewModel.bleScanOwner.collectAsState()
    val bleScanActive by viewModel.bleScanActive.collectAsState()
    val bleScanDevices by viewModel.bleScanDevices.collectAsState()
    BleScannerScreen(
        connected = connectionState is ConnectionState.Connected,
        running = bleScanRunning && bleScanOwner == BleScanOwner.SCANNER,
        starting = bleScanStarting && bleScanOwner == BleScanOwner.SCANNER,
        stopping = bleScanStopping && bleScanOwner == BleScanOwner.SCANNER,
        active = bleScanActive,
        devices = bleScanDevices,
        onActiveChange = viewModel::setBleScanActive,
        onStart = { viewModel.startBleScan(bleScanActive, BleScanOwner.SCANNER) },
        onStop = { viewModel.stopBleScan(BleScanOwner.SCANNER) },
        onClear = viewModel::clearBleScan,
        modifier = Modifier,
    )
}

@Composable
internal fun BleHidModuleRoute(viewModel: MainViewModel) {
    val context = LocalContext.current
    val connectionState by viewModel.connectionState.collectAsState()
    val bleAdvertising by viewModel.bleAdvertising.collectAsState()
    val bleSessionActive by viewModel.bleSessionActive.collectAsState()
    val bleLinkConnected by viewModel.bleLinkConnected.collectAsState()
    val bleConnected by viewModel.bleConnected.collectAsState()
    val blePeer by viewModel.blePeer.collectAsState()
    val blePayloadName by viewModel.blePayloadName.collectAsState()
    val duckyScripts by viewModel.duckyScriptMap.collectAsState()
    val bleModifiers by viewModel.bleModifiers.collectAsState()
    val bleModifierHold by viewModel.bleModifierHold.collectAsState()
    val bleScriptRunning by viewModel.bleScriptRunning.collectAsState()
    val bleLowHeapWarning by viewModel.bleLowHeapWarning.collectAsState()
    val deviceRestarting by viewModel.deviceRestarting.collectAsState()
    val blePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.setBlePayload(uri, null)
        }
    }
    val connected = connectionState as? ConnectionState.Connected
    BleScreen(
        connected = connected != null,
        advertising = bleAdvertising,
        sessionActive = bleSessionActive,
        linkConnected = bleLinkConnected,
        bleConnected = bleConnected,
        peer = blePeer,
        selectedPayloadName = blePayloadName,
        savedScripts = duckyScripts,
        modifiers = bleModifiers,
        modifierHold = bleModifierHold,
        bleScriptRunning = bleScriptRunning,
        lowHeapWarning = bleLowHeapWarning,
        canRestartEsp32 = "reboot" in connected?.features.orEmpty(),
        restartInProgress = deviceRestarting,
        onDismissLowHeapWarning = viewModel::dismissBleLowHeapWarning,
        onRestartEsp32 = viewModel::restartEsp32,
        onUseSavedScript = viewModel::useBleSavedScript,
        onChoosePayload = { blePicker.launch(arrayOf("text/plain", "*/*")) },
        onClearPayload = viewModel::clearBlePayload,
        onStartAdvertising = viewModel::startBle,
        onStop = viewModel::stopBle,
        onRunPayload = viewModel::runBlePayload,
        onRealtimeInput = viewModel::sendBleRealtimeInput,
        onSpecialKey = viewModel::sendBleSpecialKey,
        onModifierChange = viewModel::setBleModifier,
        onModifierHoldChange = viewModel::setBleModifierHold,
        onMouseMove = viewModel::sendBleMouseMove,
        onMouseScroll = viewModel::sendBleMouseScroll,
        onMouseButton = viewModel::sendBleMouseButton,
        modifier = Modifier,
    )
}

@Composable
internal fun MeshModuleRoute(viewModel: MainViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val meshInitialized by viewModel.meshInitialized.collectAsState()
    val meshRole by viewModel.meshRole.collectAsState()
    val meshActive by viewModel.meshActive.collectAsState()
    val meshSessionId by viewModel.meshSessionId.collectAsState()
    val meshNodeId by viewModel.meshNodeId.collectAsState()
    val meshChannel by viewModel.meshChannel.collectAsState()
    val meshPassphrase by viewModel.meshPassphrase.collectAsState()
    val meshKeyId by viewModel.meshKeyId.collectAsState()
    val meshPassphraseMatch by viewModel.meshPassphraseMatch.collectAsState()
    val meshCheckingPassphrase by viewModel.meshCheckingPassphrase.collectAsState()
    val meshProvisioning by viewModel.meshProvisioning.collectAsState()
    val meshActionInProgress by viewModel.meshActionInProgress.collectAsState()
    val meshSetupMessage by viewModel.meshSetupMessage.collectAsState()
    val meshLastError by viewModel.meshLastError.collectAsState()
    val meshHasStoredCredentials by viewModel.meshHasStoredCredentials.collectAsState()
    val meshStoredKeyId by viewModel.meshStoredKeyId.collectAsState()
    val meshHasGlobalCredentials by viewModel.meshHasGlobalCredentials.collectAsState()
    val meshGlobalKeyId by viewModel.meshGlobalKeyId.collectAsState()
    val meshNodes by viewModel.meshNodes.collectAsState()
    MeshScreen(
        connected = connectionState is ConnectionState.Connected,
        initialized = meshInitialized,
        role = meshRole,
        active = meshActive,
        sessionId = meshSessionId,
        nodeId = meshNodeId,
        channel = meshChannel,
        passphrase = meshPassphrase,
        keyId = meshKeyId,
        passphraseMatch = meshPassphraseMatch,
        checkingPassphrase = meshCheckingPassphrase,
        provisioning = meshProvisioning,
        actionInProgress = meshActionInProgress,
        setupMessage = meshSetupMessage,
        lastError = meshLastError,
        hasStoredCredentials = meshHasStoredCredentials,
        storedKeyId = meshStoredKeyId,
        hasGlobalCredentials = meshHasGlobalCredentials,
        globalKeyId = meshGlobalKeyId,
        nodes = meshNodes,
        onRefresh = viewModel::refreshMeshStatus,
        onPassphraseChange = viewModel::setMeshPassphrase,
        onKeyIdChange = viewModel::setMeshKeyId,
        onChannelChange = viewModel::setMeshChannel,
        onCheckPassphrase = viewModel::verifyMeshPassphrase,
        onProvision = viewModel::provisionMesh,
        onProvisionWithSavedCredentials = viewModel::provisionMeshWithSavedCredentials,
        onAuthenticateAndActivate = viewModel::authenticateAndActivateMesh,
        onAuthenticateStored = viewModel::authenticateAndActivateStoredMesh,
        onDeactivate = viewModel::deactivateMesh,
        onApplyChannel = viewModel::changeMeshChannel,
        onForgetPassphrase = viewModel::forgetMeshPassphrase,
        onClearKeys = viewModel::clearMeshKeys,
        onClearNodes = viewModel::clearMeshNodes,
        onClearSetupMessage = viewModel::clearMeshSetupMessage,
        onClearError = viewModel::clearMeshError,
        modifier = Modifier,
    )
}
